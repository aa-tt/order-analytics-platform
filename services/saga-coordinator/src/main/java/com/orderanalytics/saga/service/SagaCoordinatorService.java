package com.orderanalytics.saga.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.cloud.spring.pubsub.core.PubSubTemplate;
import com.google.cloud.spring.pubsub.integration.inbound.PubSubInboundChannelAdapter;
import com.orderanalytics.saga.model.SagaState;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.integration.annotation.ServiceActivator;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Saga Coordinator implementing choreography-based saga pattern
 * 
 * Saga Flow:
 * 1. ORDER_CREATED → Reserve Inventory
 * 2. INVENTORY_RESERVED → Process Payment
 * 3. PAYMENT_COMPLETED → Create Shipment
 * 4. SHIPMENT_CREATED → Confirm Order
 * 5. Any failure → Execute compensation
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class SagaCoordinatorService {
    
    private final WebClient.Builder webClientBuilder;
    private final ObjectMapper objectMapper;
    private final Map<String, SagaState> sagaStates = new ConcurrentHashMap<>();
    
    @Value("${services.order-service.url}")
    private String orderServiceUrl;
    
    @Value("${services.payment-service.url}")
    private String paymentServiceUrl;
    
    @Value("${services.inventory-service.url}")
    private String inventoryServiceUrl;
    
    @Value("${services.shipping-service.url}")
    private String shippingServiceUrl;
    
    /**
     * Listen to order-events topic for saga coordination
     */
    @ServiceActivator(inputChannel = "orderEventsChannel")
    public void handleOrderEvent(@Payload String message) {
        try {
            Map<String, Object> event = objectMapper.readValue(message, Map.class);
            String eventType = (String) event.get("eventType");
            String correlationId = (String) event.get("correlationId");
            
            log.info("Received event: {} for correlation: {}", eventType, correlationId);
            
            switch (eventType) {
                case "ORDER_CREATED" -> handleOrderCreated(event);
                case "INVENTORY_RESERVED" -> handleInventoryReserved(event);
                case "INVENTORY_RESERVATION_FAILED" -> handleInventoryFailed(event);
                case "PAYMENT_COMPLETED" -> handlePaymentCompleted(event);
                case "PAYMENT_FAILED" -> handlePaymentFailed(event);
                case "SHIPMENT_CREATED" -> handleShipmentCreated(event);
                case "SHIPMENT_FAILED" -> handleShipmentFailed(event);
                default -> log.warn("Unknown event type: {}", eventType);
            }
        } catch (Exception e) {
            log.error("Error processing event", e);
        }
    }
    
    /**
     * Step 1: Order Created → Reserve Inventory
     */
    private void handleOrderCreated(Map<String, Object> event) {
        String correlationId = (String) event.get("correlationId");
        String orderId = (String) event.get("orderId");
        String productId = (String) event.get("productId");
        Integer quantity = (Integer) event.get("quantity");
        
        log.info("Step 1: Reserving inventory for order: {}", orderId);
        
        sagaStates.put(correlationId, SagaState.builder()
            .correlationId(correlationId)
            .orderId(orderId)
            .step("RESERVE_INVENTORY")
            .build());
        
        webClientBuilder.build()
            .post()
            .uri(inventoryServiceUrl + "/api/v1/inventory/reserve")
            .bodyValue(Map.of(
                "orderId", orderId,
                "productId", productId,
                "quantity", quantity
            ))
            .retrieve()
            .bodyToMono(Map.class)
            .timeout(Duration.ofSeconds(10))
            .subscribe(
                response -> log.info("Inventory reserved: {}", response),
                error -> {
                    log.error("Inventory reservation failed", error);
                    compensateOrder(correlationId, "Inventory reservation failed");
                }
            );
    }
    
    /**
     * Step 2: Inventory Reserved → Process Payment
     */
    private void handleInventoryReserved(Map<String, Object> event) {
        String correlationId = (String) event.get("correlationId");
        String orderId = (String) event.get("orderId");
        String reservationId = (String) event.get("reservationId");
        Object totalAmount = event.get("totalAmount");
        
        log.info("Step 2: Processing payment for order: {}", orderId);
        
        SagaState state = sagaStates.get(correlationId);
        if (state != null) {
            state.setStep("PROCESS_PAYMENT");
            state.setReservationId(reservationId);
        }
        
        // Update order with reservation ID
        webClientBuilder.build()
            .put()
            .uri(orderServiceUrl + "/api/v1/orders/saga/reservation?correlationId={id}&reservationId={resId}",
                correlationId, reservationId)
            .retrieve()
            .bodyToMono(Void.class)
            .subscribe();
        
        // Process payment
        webClientBuilder.build()
            .post()
            .uri(paymentServiceUrl + "/api/v1/payments")
            .bodyValue(Map.of(
                "orderId", orderId,
                "amount", totalAmount
            ))
            .retrieve()
            .bodyToMono(Map.class)
            .timeout(Duration.ofSeconds(10))
            .subscribe(
                response -> log.info("Payment processed: {}", response),
                error -> {
                    log.error("Payment failed", error);
                    compensateInventory(correlationId, reservationId);
                }
            );
    }
    
    /**
     * Step 3: Payment Completed → Create Shipment
     */
    private void handlePaymentCompleted(Map<String, Object> event) {
        String correlationId = (String) event.get("correlationId");
        String orderId = (String) event.get("orderId");
        String paymentId = (String) event.get("paymentId");
        
        log.info("Step 3: Creating shipment for order: {}", orderId);
        
        SagaState state = sagaStates.get(correlationId);
        if (state != null) {
            state.setStep("CREATE_SHIPMENT");
            state.setPaymentId(paymentId);
        }
        
        // Update order with payment ID
        webClientBuilder.build()
            .put()
            .uri(orderServiceUrl + "/api/v1/orders/saga/payment?correlationId={id}&paymentId={payId}",
                correlationId, paymentId)
            .retrieve()
            .bodyToMono(Void.class)
            .subscribe();
        
        // Confirm inventory reservation
        webClientBuilder.build()
            .put()
            .uri(inventoryServiceUrl + "/api/v1/inventory/confirm")
            .bodyValue(Map.of("orderId", orderId))
            .retrieve()
            .bodyToMono(Void.class)
            .subscribe();
        
        // Create shipment
        webClientBuilder.build()
            .post()
            .uri(shippingServiceUrl + "/api/v1/shipments")
            .bodyValue(Map.of(
                "orderId", orderId,
                "correlationId", correlationId,
                "carrier", "FedEx"
            ))
            .retrieve()
            .bodyToMono(Map.class)
            .timeout(Duration.ofSeconds(10))
            .subscribe(
                response -> log.info("Shipment created: {}", response),
                error -> {
                    log.error("Shipment creation failed", error);
                    compensatePayment(correlationId, paymentId);
                }
            );
    }
    
    /**
     * Step 4: Shipment Created → Confirm Order (Saga Success)
     */
    private void handleShipmentCreated(Map<String, Object> event) {
        String correlationId = (String) event.get("correlationId");
        String orderId = (String) event.get("orderId");
        String shipmentId = (String) event.get("shipmentId");
        
        log.info("Step 4: Confirming order: {} (Saga Success)", orderId);
        
        // Update order with shipment ID
        webClientBuilder.build()
            .put()
            .uri(orderServiceUrl + "/api/v1/orders/saga/shipment?correlationId={id}&shipmentId={shipId}",
                correlationId, shipmentId)
            .retrieve()
            .bodyToMono(Void.class)
            .subscribe();
        
        // Mark saga as complete
        sagaStates.remove(correlationId);
        log.info("✅ Saga completed successfully for order: {}", orderId);
    }
    
    // Compensation Handlers
    
    private void handleInventoryFailed(Map<String, Object> event) {
        String correlationId = (String) event.get("correlationId");
        log.error("❌ Saga failed at inventory step for correlation: {}", correlationId);
        compensateOrder(correlationId, "Inventory not available");
    }
    
    private void handlePaymentFailed(Map<String, Object> event) {
        String correlationId = (String) event.get("correlationId");
        SagaState state = sagaStates.get(correlationId);
        log.error("❌ Saga failed at payment step for correlation: {}", correlationId);
        if (state != null && state.getReservationId() != null) {
            compensateInventory(correlationId, state.getReservationId());
        }
    }
    
    private void handleShipmentFailed(Map<String, Object> event) {
        String correlationId = (String) event.get("correlationId");
        SagaState state = sagaStates.get(correlationId);
        log.error("❌ Saga failed at shipment step for correlation: {}", correlationId);
        if (state != null) {
            if (state.getPaymentId() != null) {
                compensatePayment(correlationId, state.getPaymentId());
            }
            if (state.getReservationId() != null) {
                compensateInventory(correlationId, state.getReservationId());
            }
        }
    }
    
    private void compensateOrder(String correlationId, String reason) {
        log.warn("Compensating order for correlation: {}", correlationId);
        webClientBuilder.build()
            .put()
            .uri(orderServiceUrl + "/api/v1/orders/saga/cancel?correlationId={id}&reason={reason}",
                correlationId, reason)
            .retrieve()
            .bodyToMono(Void.class)
            .subscribe(
                v -> log.info("Order cancelled: {}", correlationId),
                error -> log.error("Failed to cancel order", error)
            );
        sagaStates.remove(correlationId);
    }
    
    private void compensateInventory(String correlationId, String reservationId) {
        log.warn("Compensating inventory reservation: {}", reservationId);
        webClientBuilder.build()
            .put()
            .uri(inventoryServiceUrl + "/api/v1/inventory/release")
            .bodyValue(Map.of("reservationId", reservationId))
            .retrieve()
            .bodyToMono(Void.class)
            .subscribe(
                v -> log.info("Inventory released: {}", reservationId),
                error -> log.error("Failed to release inventory", error)
            );
    }
    
    private void compensatePayment(String correlationId, String paymentId) {
        log.warn("Compensating payment: {}", paymentId);
        webClientBuilder.build()
            .put()
            .uri(paymentServiceUrl + "/api/v1/payments/refund")
            .bodyValue(Map.of("paymentId", paymentId))
            .retrieve()
            .bodyToMono(Void.class)
            .subscribe(
                v -> log.info("Payment refunded: {}", paymentId),
                error -> log.error("Failed to refund payment", error)
            );
    }
}

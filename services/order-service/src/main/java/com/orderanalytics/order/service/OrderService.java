package com.orderanalytics.order.service;

import com.orderanalytics.order.dto.CreateOrderRequest;
import com.orderanalytics.order.dto.OrderEvent;
import com.orderanalytics.order.dto.OrderResponse;
import com.orderanalytics.order.model.Order;
import com.orderanalytics.order.repository.OrderRepository;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.reactor.circuitbreaker.operator.CircuitBreakerOperator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Order Service implementing reactive patterns with event-driven architecture
 * 
 * Features:
 * - Reactive database access with R2DBC
 * - Event publishing to Pub/Sub
 * - Circuit breaker pattern for resilience
 * - Saga pattern support with correlation ID
 * - Backpressure handling
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class OrderService {
    
    private final OrderRepository orderRepository;
    private final OrderEventPublisher eventPublisher;
    private final io.github.resilience4j.circuitbreaker.CircuitBreaker circuitBreaker;
    
    /**
     * Create new order and initiate saga
     */
    @Transactional
    public Mono<OrderResponse> createOrder(CreateOrderRequest request) {
        log.info("Creating order for customer: {} product: {}", 
            request.getCustomerId(), request.getProductId());
        
        String orderId = "ORD-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        String correlationId = UUID.randomUUID().toString();
        BigDecimal totalAmount = request.getUnitPrice().multiply(new BigDecimal(request.getQuantity()));
        
        Order order = Order.builder()
            .orderId(orderId)
            .customerId(request.getCustomerId())
            .customerEmail(request.getCustomerEmail())
            .productId(request.getProductId())
            .productName(request.getProductName())
            .quantity(request.getQuantity())
            .unitPrice(request.getUnitPrice())
            .totalAmount(totalAmount)
            .status(Order.OrderStatus.PENDING)
            .shippingAddress(request.getShippingAddress())
            .correlationId(correlationId)
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .build();
        
        return orderRepository.save(order)
            .flatMap(savedOrder -> {
                // Publish ORDER_CREATED event to start saga
                OrderEvent event = buildOrderEvent(savedOrder, "ORDER_CREATED");
                return eventPublisher.publishOrderEvent(event)
                    .thenReturn(savedOrder);
            })
            .map(this::toOrderResponse)
            .transformDeferred(CircuitBreakerOperator.of(circuitBreaker))
            .doOnSuccess(response -> log.info("Order created: {} with correlation: {}", 
                response.getOrderId(), response.getCorrelationId()))
            .doOnError(error -> log.error("Failed to create order", error));
    }
    
    /**
     * Get order by ID
     */
    public Mono<OrderResponse> getOrderById(String orderId) {
        log.debug("Fetching order: {}", orderId);
        
        return orderRepository.findByOrderId(orderId)
            .map(this::toOrderResponse)
            .transformDeferred(CircuitBreakerOperator.of(circuitBreaker))
            .doOnSuccess(response -> log.debug("Order found: {}", orderId))
            .switchIfEmpty(Mono.error(new RuntimeException("Order not found: " + orderId)));
    }
    
    /**
     * Get all orders for a customer
     */
    public Flux<OrderResponse> getCustomerOrders(String customerId) {
        log.debug("Fetching orders for customer: {}", customerId);
        
        return orderRepository.findByCustomerId(customerId)
            .map(this::toOrderResponse)
            .transformDeferred(CircuitBreakerOperator.of(circuitBreaker))
            .doOnComplete(() -> log.debug("Retrieved orders for customer: {}", customerId));
    }
    
    /**
     * Get all orders
     */
    public Flux<OrderResponse> getAllOrders() {
        log.debug("Fetching all orders");
        
        return orderRepository.findAll()
            .map(this::toOrderResponse)
            .transformDeferred(CircuitBreakerOperator.of(circuitBreaker))
            .doOnComplete(() -> log.debug("Retrieved all orders"));
    }
    
    /**
     * Update order status - called by saga coordinator
     */
    @Transactional
    public Mono<OrderResponse> updateOrderStatus(String correlationId, Order.OrderStatus newStatus) {
        log.info("Updating order status to {} for correlation: {}", newStatus, correlationId);
        
        return orderRepository.findByCorrelationId(correlationId)
            .flatMap(order -> {
                order.setStatus(newStatus);
                order.setUpdatedAt(LocalDateTime.now());
                return orderRepository.save(order);
            })
            .flatMap(updatedOrder -> {
                // Publish status change event
                OrderEvent event = buildOrderEvent(updatedOrder, mapStatusToEvent(newStatus));
                return eventPublisher.publishOrderEvent(event)
                    .thenReturn(updatedOrder);
            })
            .map(this::toOrderResponse)
            .transformDeferred(CircuitBreakerOperator.of(circuitBreaker))
            .doOnSuccess(response -> log.info("Order status updated: {} -> {}", 
                response.getOrderId(), response.getStatus()));
    }
    
    /**
     * Update order with payment ID
     */
    @Transactional
    public Mono<OrderResponse> updatePaymentId(String correlationId, String paymentId) {
        log.info("Updating payment ID for correlation: {}", correlationId);
        
        return orderRepository.findByCorrelationId(correlationId)
            .flatMap(order -> {
                order.setPaymentId(paymentId);
                order.setStatus(Order.OrderStatus.PAYMENT_COMPLETED);
                order.setUpdatedAt(LocalDateTime.now());
                return orderRepository.save(order);
            })
            .map(this::toOrderResponse)
            .doOnSuccess(response -> log.info("Payment ID updated for order: {}", response.getOrderId()));
    }
    
    /**
     * Update order with reservation ID
     */
    @Transactional
    public Mono<OrderResponse> updateReservationId(String correlationId, String reservationId) {
        log.info("Updating reservation ID for correlation: {}", correlationId);
        
        return orderRepository.findByCorrelationId(correlationId)
            .flatMap(order -> {
                order.setReservationId(reservationId);
                order.setStatus(Order.OrderStatus.INVENTORY_RESERVED);
                order.setUpdatedAt(LocalDateTime.now());
                return orderRepository.save(order);
            })
            .map(this::toOrderResponse)
            .doOnSuccess(response -> log.info("Reservation ID updated for order: {}", response.getOrderId()));
    }
    
    /**
     * Update order with shipment ID
     */
    @Transactional
    public Mono<OrderResponse> updateShipmentId(String correlationId, String shipmentId) {
        log.info("Updating shipment ID for correlation: {}", correlationId);
        
        return orderRepository.findByCorrelationId(correlationId)
            .flatMap(order -> {
                order.setShipmentId(shipmentId);
                order.setStatus(Order.OrderStatus.SHIPPED);
                order.setUpdatedAt(LocalDateTime.now());
                return orderRepository.save(order);
            })
            .flatMap(updatedOrder -> {
                // Publish ORDER_SHIPPED event
                OrderEvent event = buildOrderEvent(updatedOrder, "ORDER_SHIPPED");
                return eventPublisher.publishOrderEvent(event)
                    .thenReturn(updatedOrder);
            })
            .map(this::toOrderResponse)
            .doOnSuccess(response -> log.info("Shipment ID updated for order: {}", response.getOrderId()));
    }
    
    /**
     * Cancel order - compensation action
     */
    @Transactional
    public Mono<OrderResponse> cancelOrder(String correlationId, String reason) {
        log.warn("Cancelling order for correlation: {} - Reason: {}", correlationId, reason);
        
        return orderRepository.findByCorrelationId(correlationId)
            .flatMap(order -> {
                order.setStatus(Order.OrderStatus.CANCELLED);
                order.setUpdatedAt(LocalDateTime.now());
                return orderRepository.save(order);
            })
            .flatMap(cancelledOrder -> {
                // Publish ORDER_CANCELLED event
                OrderEvent event = buildOrderEvent(cancelledOrder, "ORDER_CANCELLED");
                return eventPublisher.publishOrderEvent(event)
                    .thenReturn(cancelledOrder);
            })
            .map(this::toOrderResponse)
            .doOnSuccess(response -> log.info("Order cancelled: {}", response.getOrderId()));
    }
    
    /**
     * Mark order as failed - saga failed
     */
    @Transactional
    public Mono<OrderResponse> markOrderFailed(String correlationId) {
        log.error("Marking order as failed for correlation: {}", correlationId);
        
        return orderRepository.findByCorrelationId(correlationId)
            .flatMap(order -> {
                order.setStatus(Order.OrderStatus.FAILED);
                order.setUpdatedAt(LocalDateTime.now());
                return orderRepository.save(order);
            })
            .flatMap(failedOrder -> {
                // Publish ORDER_FAILED event
                OrderEvent event = buildOrderEvent(failedOrder, "ORDER_FAILED");
                return eventPublisher.publishOrderEvent(event)
                    .thenReturn(failedOrder);
            })
            .map(this::toOrderResponse)
            .doOnSuccess(response -> log.error("Order marked as failed: {}", response.getOrderId()));
    }
    
    // Helper methods
    
    private OrderEvent buildOrderEvent(Order order, String eventType) {
        return OrderEvent.builder()
            .eventType(eventType)
            .orderId(order.getOrderId())
            .customerId(order.getCustomerId())
            .productId(order.getProductId())
            .quantity(order.getQuantity())
            .totalAmount(order.getTotalAmount())
            .status(order.getStatus().name())
            .correlationId(order.getCorrelationId())
            .timestamp(LocalDateTime.now())
            .paymentId(order.getPaymentId())
            .reservationId(order.getReservationId())
            .shipmentId(order.getShipmentId())
            .build();
    }
    
    private String mapStatusToEvent(Order.OrderStatus status) {
        return switch (status) {
            case CONFIRMED -> "ORDER_CONFIRMED";
            case SHIPPED -> "ORDER_SHIPPED";
            case DELIVERED -> "ORDER_DELIVERED";
            case CANCELLED -> "ORDER_CANCELLED";
            case FAILED -> "ORDER_FAILED";
            default -> "ORDER_STATUS_UPDATED";
        };
    }
    
    private OrderResponse toOrderResponse(Order order) {
        return OrderResponse.builder()
            .orderId(order.getOrderId())
            .customerId(order.getCustomerId())
            .customerEmail(order.getCustomerEmail())
            .productId(order.getProductId())
            .productName(order.getProductName())
            .quantity(order.getQuantity())
            .unitPrice(order.getUnitPrice())
            .totalAmount(order.getTotalAmount())
            .status(order.getStatus())
            .shippingAddress(order.getShippingAddress())
            .paymentId(order.getPaymentId())
            .reservationId(order.getReservationId())
            .shipmentId(order.getShipmentId())
            .createdAt(order.getCreatedAt())
            .updatedAt(order.getUpdatedAt())
            .correlationId(order.getCorrelationId())
            .build();
    }
}

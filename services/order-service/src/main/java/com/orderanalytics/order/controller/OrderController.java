package com.orderanalytics.order.controller;

import com.orderanalytics.order.dto.CreateOrderRequest;
import com.orderanalytics.order.dto.OrderResponse;
import com.orderanalytics.order.model.Order;
import com.orderanalytics.order.service.OrderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/v1/orders")
@RequiredArgsConstructor
@Slf4j
public class OrderController {
    
    private final OrderService orderService;
    
    @PostMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<OrderResponse> createOrder(@Valid @RequestBody CreateOrderRequest request) {
        log.info("Received create order request for customer: {}", request.getCustomerId());
        return orderService.createOrder(request);
    }
    
    @GetMapping(value = "/{orderId}", produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<OrderResponse> getOrder(@PathVariable String orderId) {
        log.info("Received get order request: {}", orderId);
        return orderService.getOrderById(orderId);
    }
    
    @GetMapping(value = "/customer/{customerId}", produces = MediaType.APPLICATION_JSON_VALUE)
    public Flux<OrderResponse> getCustomerOrders(@PathVariable String customerId) {
        log.info("Received get customer orders request: {}", customerId);
        return orderService.getCustomerOrders(customerId);
    }
    
    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public Flux<OrderResponse> getAllOrders() {
        log.info("Received get all orders request");
        return orderService.getAllOrders();
    }
    
    @GetMapping(value = "/stream", produces = MediaType.APPLICATION_NDJSON_VALUE)
    public Flux<OrderResponse> streamOrders() {
        log.info("Streaming all orders");
        return orderService.getAllOrders()
            .delayElements(java.time.Duration.ofMillis(100)); // Backpressure demonstration
    }
    
    @GetMapping("/health")
    public Mono<String> health() {
        return Mono.just("Order Service is healthy");
    }
    
    // Saga coordinator endpoints
    
    @PutMapping("/saga/status")
    public Mono<OrderResponse> updateOrderStatus(
        @RequestParam String correlationId,
        @RequestParam Order.OrderStatus status
    ) {
        log.info("Saga update: correlation={} status={}", correlationId, status);
        return orderService.updateOrderStatus(correlationId, status);
    }
    
    @PutMapping("/saga/payment")
    public Mono<OrderResponse> updatePaymentId(
        @RequestParam String correlationId,
        @RequestParam String paymentId
    ) {
        log.info("Saga payment update: correlation={} paymentId={}", correlationId, paymentId);
        return orderService.updatePaymentId(correlationId, paymentId);
    }
    
    @PutMapping("/saga/reservation")
    public Mono<OrderResponse> updateReservationId(
        @RequestParam String correlationId,
        @RequestParam String reservationId
    ) {
        log.info("Saga reservation update: correlation={} reservationId={}", correlationId, reservationId);
        return orderService.updateReservationId(correlationId, reservationId);
    }
    
    @PutMapping("/saga/shipment")
    public Mono<OrderResponse> updateShipmentId(
        @RequestParam String correlationId,
        @RequestParam String shipmentId
    ) {
        log.info("Saga shipment update: correlation={} shipmentId={}", correlationId, shipmentId);
        return orderService.updateShipmentId(correlationId, shipmentId);
    }
    
    @PutMapping("/saga/cancel")
    public Mono<OrderResponse> cancelOrder(
        @RequestParam String correlationId,
        @RequestParam(required = false) String reason
    ) {
        log.warn("Saga cancel: correlation={} reason={}", correlationId, reason);
        return orderService.cancelOrder(correlationId, reason != null ? reason : "Unknown");
    }
    
    @PutMapping("/saga/fail")
    public Mono<OrderResponse> failOrder(@RequestParam String correlationId) {
        log.error("Saga fail: correlation={}", correlationId);
        return orderService.markOrderFailed(correlationId);
    }
}

package com.orderanalytics.payment.controller;

import com.orderanalytics.payment.dto.PaymentRequest;
import com.orderanalytics.payment.dto.PaymentResponse;
import com.orderanalytics.payment.service.PaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;
    
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<PaymentResponse> processPayment(@Valid @RequestBody PaymentRequest request) {
        return paymentService.processPayment(request);
    }
    
    @GetMapping("/order/{orderId}")
    public Mono<PaymentResponse> getPaymentByOrderId(@PathVariable String orderId) {
        return paymentService.getPaymentByOrderId(orderId);
    }
    
    @GetMapping("/customer/{customerId}")
    public Flux<PaymentResponse> getPaymentsByCustomerId(@PathVariable String customerId) {
        return paymentService.getPaymentsByCustomerId(customerId);
    }
    
    @GetMapping("/health")
    public Mono<String> health() {
        return Mono.just("Payment Service is running");
    }
}

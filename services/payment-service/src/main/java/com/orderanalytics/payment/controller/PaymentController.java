package com.orderanalytics.payment.controller;

import com.orderanalytics.payment.dto.PaymentRequest;
import com.orderanalytics.payment.dto.PaymentResponse;
import com.orderanalytics.payment.service.PaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
@Slf4j
public class PaymentController {

    private final PaymentService paymentService;
    
    @PostMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<PaymentResponse> processPayment(@Valid @RequestBody PaymentRequest request) {
        log.info("Received process payment request for order: {}", request.getOrderId());
        return paymentService.processPayment(request);
    }
    
    @GetMapping(value = "", produces = MediaType.APPLICATION_JSON_VALUE)
    public Flux<PaymentResponse> getAllPayments() {
        log.info("Received get all payments request");
        return paymentService.getAllPayments();
    }
    
    @GetMapping(value = "/list", produces = MediaType.APPLICATION_JSON_VALUE)
    public Flux<PaymentResponse> listAllPayments() {
        log.info("Received list all payments request");
        return paymentService.getAllPayments();
    }
    
    @GetMapping(value = "/order/{orderId}", produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<PaymentResponse> getPaymentByOrderId(@PathVariable String orderId) {
        return paymentService.getPaymentByOrderId(orderId);
    }
    
    @GetMapping(value = "/customer/{customerId}", produces = MediaType.APPLICATION_JSON_VALUE)
    public Flux<PaymentResponse> getPaymentsByCustomerId(@PathVariable String customerId) {
        return paymentService.getPaymentsByCustomerId(customerId);
    }
    
    @GetMapping("/health")
    public Mono<String> health() {
        return Mono.just("Payment Service is running");
    }
    
    @GetMapping("/test")
    public Mono<String> test() {
        return Mono.just("Test endpoint works!");
    }
}

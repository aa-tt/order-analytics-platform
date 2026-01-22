package com.orderanalytics.gateway.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.util.Map;

@RestController
@RequestMapping("/fallback")
public class FallbackController {

    @GetMapping("/order-service")
    public Mono<ResponseEntity<Map<String, String>>> orderServiceFallback() {
        return Mono.just(ResponseEntity
            .status(HttpStatus.SERVICE_UNAVAILABLE)
            .body(Map.of(
                "error", "Order service is temporarily unavailable",
                "message", "Please try again later"
            )));
    }

    @GetMapping("/payment-service")
    public Mono<ResponseEntity<Map<String, String>>> paymentServiceFallback() {
        return Mono.just(ResponseEntity
            .status(HttpStatus.SERVICE_UNAVAILABLE)
            .body(Map.of(
                "error", "Payment service is temporarily unavailable",
                "message", "Please try again later"
            )));
    }

    @GetMapping("/inventory-service")
    public Mono<ResponseEntity<Map<String, String>>> inventoryServiceFallback() {
        return Mono.just(ResponseEntity
            .status(HttpStatus.SERVICE_UNAVAILABLE)
            .body(Map.of(
                "error", "Inventory service is temporarily unavailable",
                "message", "Please try again later"
            )));
    }

    @GetMapping("/shipping-service")
    public Mono<ResponseEntity<Map<String, String>>> shippingServiceFallback() {
        return Mono.just(ResponseEntity
            .status(HttpStatus.SERVICE_UNAVAILABLE)
            .body(Map.of(
                "error", "Shipping service is temporarily unavailable",
                "message", "Please try again later"
            )));
    }

    @GetMapping("/default")
    public Mono<ResponseEntity<Map<String, String>>> defaultFallback() {
        return Mono.just(ResponseEntity
            .status(HttpStatus.SERVICE_UNAVAILABLE)
            .body(Map.of(
                "error", "Service is temporarily unavailable",
                "message", "Please try again later"
            )));
    }
}

package com.orderanalytics.shipping.controller;

import com.orderanalytics.shipping.dto.ShipmentRequest;
import com.orderanalytics.shipping.dto.ShipmentResponse;
import com.orderanalytics.shipping.service.ShipmentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/shipments")
@RequiredArgsConstructor
public class ShipmentController {

    private final ShipmentService shipmentService;
    
    @PostMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<ShipmentResponse> createShipment(@Valid @RequestBody ShipmentRequest request) {
        return shipmentService.createShipment(request);
    }
    
    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public Flux<ShipmentResponse> getAllShipments() {
        return shipmentService.getAllShipments();
    }
    
    @GetMapping(value = "/list", produces = MediaType.APPLICATION_JSON_VALUE)
    public Flux<ShipmentResponse> listAllShipments() {
        return shipmentService.getAllShipments();
    }
    
    @GetMapping(value = "/order/{orderId}", produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<ShipmentResponse> getShipmentByOrderId(@PathVariable String orderId) {
        return shipmentService.getShipmentByOrderId(orderId);
    }
    
    @GetMapping(value = "/customer/{customerId}", produces = MediaType.APPLICATION_JSON_VALUE)
    public Flux<ShipmentResponse> getShipmentsByCustomerId(@PathVariable String customerId) {
        return shipmentService.getShipmentsByCustomerId(customerId);
    }
    
    @GetMapping(value = "/track/{trackingNumber}", produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<ShipmentResponse> trackShipment(@PathVariable String trackingNumber) {
        return shipmentService.trackShipment(trackingNumber);
    }
    
    @GetMapping("/health")
    public Mono<String> health() {
        return Mono.just("Shipping Service is running");
    }
}

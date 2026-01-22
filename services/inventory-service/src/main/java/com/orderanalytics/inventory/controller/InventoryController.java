package com.orderanalytics.inventory.controller;

import com.orderanalytics.inventory.dto.InventoryResponse;
import com.orderanalytics.inventory.dto.ReserveInventoryRequest;
import com.orderanalytics.inventory.service.InventoryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/inventory")
@RequiredArgsConstructor
public class InventoryController {

    private final InventoryService inventoryService;
    
    @PostMapping("/reserve")
    @ResponseStatus(HttpStatus.OK)
    public Mono<InventoryResponse> reserveInventory(@Valid @RequestBody ReserveInventoryRequest request) {
        return inventoryService.reserveInventory(request);
    }
    
    @PostMapping("/confirm/{orderId}/{productId}")
    public Mono<InventoryResponse> confirmReservation(
            @PathVariable String orderId, 
            @PathVariable String productId) {
        return inventoryService.confirmReservation(orderId, productId);
    }
    
    @PostMapping("/release/{orderId}/{productId}")
    public Mono<InventoryResponse> releaseReservation(
            @PathVariable String orderId, 
            @PathVariable String productId) {
        return inventoryService.releaseReservation(orderId, productId);
    }
    
    @GetMapping("/health")
    public Mono<String> health() {
        return Mono.just("Inventory Service is running");
    }
}

package com.orderanalytics.inventory.service;

import com.orderanalytics.inventory.dto.InventoryEvent;
import com.orderanalytics.inventory.dto.InventoryResponse;
import com.orderanalytics.inventory.dto.ReserveInventoryRequest;
import com.orderanalytics.inventory.model.InventoryReservation;
import com.orderanalytics.inventory.model.InventoryReservation.ReservationStatus;
import com.orderanalytics.inventory.repository.InventoryRepository;
import com.orderanalytics.inventory.repository.InventoryReservationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;

@Service
@Slf4j
@RequiredArgsConstructor
public class InventoryService {

    private final InventoryRepository inventoryRepository;
    private final InventoryReservationRepository reservationRepository;
    private final InventoryEventPublisher eventPublisher;
    
    public Mono<InventoryResponse> reserveInventory(ReserveInventoryRequest request) {
        return inventoryRepository.reserveInventory(request.getProductId(), request.getQuantity())
            .flatMap(rowsUpdated -> {
                if (rowsUpdated > 0) {
                    // Create reservation record
                    InventoryReservation reservation = InventoryReservation.builder()
                        .orderId(request.getOrderId())
                        .productId(request.getProductId())
                        .quantity(request.getQuantity())
                        .status(ReservationStatus.RESERVED)
                        .createdAt(LocalDateTime.now())
                        .expiresAt(LocalDateTime.now().plusMinutes(15)) // 15-minute hold
                        .build();
                    
                    return reservationRepository.save(reservation)
                        .flatMap(saved -> publishAndRespond(saved, "INVENTORY_RESERVED", true, "Inventory reserved successfully"));
                } else {
                    return Mono.just(InventoryResponse.builder()
                        .success(false)
                        .message("Insufficient inventory")
                        .orderId(request.getOrderId())
                        .productId(request.getProductId())
                        .build());
                }
            })
            .doOnSuccess(response -> log.info("Inventory reservation: {} for order: {}", 
                response.isSuccess(), request.getOrderId()))
            .onErrorResume(error -> {
                log.error("Inventory reservation failed for order: {}", request.getOrderId(), error);
                return Mono.just(InventoryResponse.builder()
                    .success(false)
                    .message("Reservation failed: " + error.getMessage())
                    .orderId(request.getOrderId())
                    .productId(request.getProductId())
                    .build());
            });
    }
    
    public Mono<InventoryResponse> confirmReservation(String orderId, String productId) {
        return reservationRepository.findByOrderIdAndProductId(orderId, productId)
            .flatMap(reservation -> {
                reservation.setStatus(ReservationStatus.CONFIRMED);
                return reservationRepository.save(reservation)
                    .flatMap(saved -> inventoryRepository.confirmReservation(productId, saved.getQuantity())
                        .flatMap(rows -> publishAndRespond(saved, "INVENTORY_CONFIRMED", true, "Inventory confirmed")));
            })
            .switchIfEmpty(Mono.just(InventoryResponse.builder()
                .success(false)
                .message("Reservation not found")
                .orderId(orderId)
                .productId(productId)
                .build()));
    }
    
    public Mono<InventoryResponse> releaseReservation(String orderId, String productId) {
        return reservationRepository.findByOrderIdAndProductId(orderId, productId)
            .flatMap(reservation -> {
                reservation.setStatus(ReservationStatus.RELEASED);
                return reservationRepository.save(reservation)
                    .flatMap(saved -> inventoryRepository.releaseReservation(productId, saved.getQuantity())
                        .flatMap(rows -> publishAndRespond(saved, "INVENTORY_RELEASED", true, "Inventory released")));
            })
            .switchIfEmpty(Mono.just(InventoryResponse.builder()
                .success(false)
                .message("Reservation not found")
                .orderId(orderId)
                .productId(productId)
                .build()));
    }
    
    private Mono<InventoryResponse> publishAndRespond(InventoryReservation reservation, 
                                                       String eventType, 
                                                       boolean success, 
                                                       String message) {
        InventoryEvent event = InventoryEvent.builder()
            .eventType(eventType)
            .orderId(reservation.getOrderId())
            .productId(reservation.getProductId())
            .quantity(reservation.getQuantity())
            .status(reservation.getStatus().name())
            .timestamp(LocalDateTime.now())
            .build();
        
        return eventPublisher.publishInventoryEvent(event)
            .thenReturn(InventoryResponse.builder()
                .success(success)
                .message(message)
                .orderId(reservation.getOrderId())
                .productId(reservation.getProductId())
                .quantity(reservation.getQuantity())
                .status(reservation.getStatus())
                .reservationId(reservation.getId())
                .build());
    }
}

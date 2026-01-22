package com.orderanalytics.inventory.repository;

import com.orderanalytics.inventory.model.InventoryReservation;
import com.orderanalytics.inventory.model.InventoryReservation.ReservationStatus;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface InventoryReservationRepository extends R2dbcRepository<InventoryReservation, Long> {
    
    Mono<InventoryReservation> findByOrderIdAndProductId(String orderId, String productId);
    
    Flux<InventoryReservation> findByStatus(ReservationStatus status);
}

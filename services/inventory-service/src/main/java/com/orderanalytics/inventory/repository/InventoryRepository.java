package com.orderanalytics.inventory.repository;

import com.orderanalytics.inventory.model.InventoryItem;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import reactor.core.publisher.Mono;

public interface InventoryRepository extends R2dbcRepository<InventoryItem, Long> {
    
    Mono<InventoryItem> findByProductId(String productId);
    
    @Modifying
    @Query("UPDATE inventory SET available_quantity = available_quantity - :quantity, " +
           "reserved_quantity = reserved_quantity + :quantity, " +
           "last_updated = CURRENT_TIMESTAMP " +
           "WHERE product_id = :productId AND available_quantity >= :quantity")
    Mono<Integer> reserveInventory(String productId, Integer quantity);
    
    @Modifying
    @Query("UPDATE inventory SET reserved_quantity = reserved_quantity - :quantity, " +
           "last_updated = CURRENT_TIMESTAMP " +
           "WHERE product_id = :productId")
    Mono<Integer> confirmReservation(String productId, Integer quantity);
    
    @Modifying
    @Query("UPDATE inventory SET available_quantity = available_quantity + :quantity, " +
           "reserved_quantity = reserved_quantity - :quantity, " +
           "last_updated = CURRENT_TIMESTAMP " +
           "WHERE product_id = :productId")
    Mono<Integer> releaseReservation(String productId, Integer quantity);
}

package com.orderanalytics.inventory.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table("inventory_reservations")
public class InventoryReservation {

    @Id
    private Long id;
    
    private String orderId;
    private String productId;
    private Integer quantity;
    private ReservationStatus status;
    private LocalDateTime createdAt;
    private LocalDateTime expiresAt;
    
    public enum ReservationStatus {
        RESERVED,
        CONFIRMED,
        RELEASED,
        EXPIRED
    }
}

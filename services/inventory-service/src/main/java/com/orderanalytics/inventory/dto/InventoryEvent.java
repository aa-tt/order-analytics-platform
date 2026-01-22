package com.orderanalytics.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InventoryEvent {

    private String eventId;
    private String eventType; // INVENTORY_RESERVED, INVENTORY_CONFIRMED, INVENTORY_RELEASED
    private String orderId;
    private String productId;
    private Integer quantity;
    private String status;
    private LocalDateTime timestamp;
}

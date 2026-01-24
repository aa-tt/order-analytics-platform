package com.orderanalytics.inventory.dto;

import com.orderanalytics.inventory.model.InventoryReservation.ReservationStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InventoryResponse {

    private boolean success;
    private String message;
    private String orderId;
    private String productId;
    private Integer quantity;
    private ReservationStatus status;
    private Long reservationId;
}

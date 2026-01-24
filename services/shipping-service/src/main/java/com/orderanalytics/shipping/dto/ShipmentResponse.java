package com.orderanalytics.shipping.dto;

import com.orderanalytics.shipping.model.Shipment;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ShipmentResponse {
    
    private Long id;
    private String orderId;
    private String customerId;
    private String trackingNumber;
    private String carrier;
    private String shippingMethod;
    private String status;
    private String shippingAddress;
    private LocalDateTime estimatedDelivery;
    private LocalDateTime actualDelivery;
    private LocalDateTime createdAt;
    
    public static ShipmentResponse fromShipment(Shipment shipment) {
        return ShipmentResponse.builder()
                .id(shipment.getId())
                .orderId(shipment.getOrderId())
                .customerId(shipment.getCustomerId())
                .trackingNumber(shipment.getTrackingNumber())
                .carrier(shipment.getCarrier())
                .shippingMethod(shipment.getShippingMethod())
                .status(shipment.getStatus().name())
                .shippingAddress(shipment.getShippingAddress())
                .estimatedDelivery(shipment.getEstimatedDelivery())
                .actualDelivery(shipment.getActualDelivery())
                .createdAt(shipment.getCreatedAt())
                .build();
    }
}

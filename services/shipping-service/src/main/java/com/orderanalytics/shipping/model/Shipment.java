package com.orderanalytics.shipping.model;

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
@Table("shipments")
public class Shipment {

    @Id
    private Long id;
    
    private String orderId;
    private String customerId;
    private String trackingNumber;
    private String carrier;
    private String shippingMethod;
    private ShipmentStatus status;
    private String shippingAddress;
    private LocalDateTime estimatedDelivery;
    private LocalDateTime actualDelivery;
    private String errorMessage;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    
    public enum ShipmentStatus {
        PENDING,
        PROCESSING,
        SHIPPED,
        IN_TRANSIT,
        OUT_FOR_DELIVERY,
        DELIVERED,
        FAILED,
        RETURNED
    }
}

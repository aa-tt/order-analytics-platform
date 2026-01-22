package com.orderanalytics.order.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table("orders")
public class Order {
    
    @Id
    private Long id;
    
    @Column("order_id")
    private String orderId;
    
    @Column("customer_id")
    private String customerId;
    
    @Column("customer_email")
    private String customerEmail;
    
    @Column("product_id")
    private String productId;
    
    @Column("product_name")
    private String productName;
    
    @Column("quantity")
    private Integer quantity;
    
    @Column("unit_price")
    private BigDecimal unitPrice;
    
    @Column("total_amount")
    private BigDecimal totalAmount;
    
    @Column("status")
    private OrderStatus status;
    
    @Column("shipping_address")
    private String shippingAddress;
    
    @Column("payment_id")
    private String paymentId;
    
    @Column("reservation_id")
    private String reservationId;
    
    @Column("shipment_id")
    private String shipmentId;
    
    @Column("created_at")
    private LocalDateTime createdAt;
    
    @Column("updated_at")
    private LocalDateTime updatedAt;
    
    @Column("correlation_id")
    private String correlationId;  // For saga coordination
    
    public enum OrderStatus {
        PENDING,              // Order created, waiting for inventory
        INVENTORY_RESERVED,   // Inventory reserved
        PAYMENT_PROCESSING,   // Payment in progress
        PAYMENT_COMPLETED,    // Payment successful
        CONFIRMED,            // Order confirmed, ready to ship
        SHIPPED,              // Shipment created
        DELIVERED,            // Delivered to customer
        CANCELLED,            // Order cancelled
        FAILED                // Order failed (compensation executed)
    }
}

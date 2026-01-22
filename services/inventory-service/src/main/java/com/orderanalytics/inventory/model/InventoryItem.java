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
@Table("inventory")
public class InventoryItem {

    @Id
    private Long id;
    
    private String productId;
    private String productName;
    private Integer availableQuantity;
    private Integer reservedQuantity;
    private String warehouseLocation;
    private LocalDateTime lastUpdated;
}

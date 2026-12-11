package com.ngo.impact.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InventoryMovementDTO {
    private Long id;
    private Long productId;
    private String productName;
    private String productSku;
    private Integer previousStock;
    private Integer changeAmount;
    private Integer newStock;
    private String reason;
    private String note;
    private String performedByEmail;
    private LocalDateTime createdAt;
}

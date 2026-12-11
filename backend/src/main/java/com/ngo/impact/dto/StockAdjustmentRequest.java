package com.ngo.impact.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class StockAdjustmentRequest {
    @NotNull(message = "New stock or delta is required")
    private Integer newStock;
    @NotBlank(message = "Reason is required")
    private String reason;
    private String note;
}

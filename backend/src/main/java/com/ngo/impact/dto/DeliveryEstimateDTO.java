package com.ngo.impact.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DeliveryEstimateDTO {
    private String zone;
    private String label;
    private int estimatedDays;
    private LocalDate estimatedDate;
}

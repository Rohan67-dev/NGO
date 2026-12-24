package com.ngo.impact.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LoyaltySummaryDTO {
    private int coinBalance;
    private long orderCount;
    private BigDecimal earnPerRupees;
    private BigDecimal coinValueRupees;
    private List<LedgerEntryDTO> ledger;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LedgerEntryDTO {
        private Long id;
        private Long orderId;
        private String orderNumber;
        private String entryType;
        private int coins;
        private int balanceAfter;
        private String description;
        private LocalDateTime createdAt;
    }
}

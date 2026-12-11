package com.ngo.impact.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminAnalyticsDTO {
    /** Sum of totals of PAID orders that were not cancelled. */
    private BigDecimal totalRevenue;
    private Long totalOrders;
    private Long paidOrders;
    private Long pendingPaymentOrders;
    /** Orders that were paid and then cancelled: a refund must be issued in the payment provider. */
    private Long refundsDueCount;
    private Map<String, Long> ordersByStatus;
    private Long totalCustomers;
    private Long totalProducts;
    private Long lowStockProductsCount;
    private Integer lowStockThreshold;
    private Long activeCampaignsCount;
    private Long newContactMessages;
    private List<ProductDTO> lowStockProducts;
    private List<OrderDTO> recentOrders;

    // Extended dashboard fields (all computed from database records)
    private Long totalAdministrators;
    private Long activeProducts;
    private Long outOfStockProducts;
    private BigDecimal monthlyRevenue;
    private Long totalCampaigns;
    private Long totalImpactProjects;
    private Long activeImpactProjects;
    private Long publishedStoriesCount;
    private Long totalContactMessages;
    private List<TrendPoint> revenueTrend;
    private List<ProductPerformance> topProducts;
    private List<CampaignDTO> campaignPerformance;
    private List<ImpactMetricDTO> impactMetrics;
    private List<AuditLogDTO> recentAuditLogs;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TrendPoint {
        private String label;
        private BigDecimal revenue;
        private Long orders;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProductPerformance {
        private Long productId;
        private String productName;
        private String sku;
        private Long unitsSold;
        private BigDecimal revenue;
    }
}

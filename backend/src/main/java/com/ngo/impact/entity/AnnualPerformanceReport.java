package com.ngo.impact.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Stores generated yearly performance & ROI snapshots alongside administrator recommendations.
 */
@Entity
@Table(name = "annual_performance_reports", uniqueConstraints = {
    @UniqueConstraint(name = "uk_annual_report_year", columnNames = "reportYear")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AnnualPerformanceReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Integer reportYear;

    @Column(nullable = false, precision = 14, scale = 2)
    @Builder.Default
    private BigDecimal totalRevenue = BigDecimal.ZERO;

    @Column(nullable = false)
    @Builder.Default
    private Long totalOrders = 0L;

    @Column(nullable = false)
    @Builder.Default
    private Long paidOrders = 0L;

    @Column(nullable = false)
    @Builder.Default
    private Long newCustomers = 0L;

    @Column(nullable = false)
    @Builder.Default
    private Long activeProducts = 0L;

    @Column(nullable = false)
    @Builder.Default
    private Long campaignsCount = 0L;

    @Column(nullable = false)
    @Builder.Default
    private Long maintenanceCompleted = 0L;

    @Column(nullable = false)
    @Builder.Default
    private Long maintenanceOpen = 0L;

    @Column(nullable = false)
    @Builder.Default
    private Integer seoReadinessPercent = 0;

    @Column(columnDefinition = "TEXT")
    private String trafficAnalyticsStatus;

    @Column(columnDefinition = "TEXT")
    private String roiSummary;

    @Column(columnDefinition = "TEXT")
    private String featureUpgrades;

    @Column(columnDefinition = "TEXT")
    private String technologyUpgrades;

    @Column(columnDefinition = "TEXT")
    private String platformImprovements;

    @Column(columnDefinition = "TEXT")
    private String performanceImprovements;

    @Column(columnDefinition = "TEXT")
    private String futureRequirements;

    private String generatedByEmail;

    @CreationTimestamp
    @Column(updatable = false, nullable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;
}

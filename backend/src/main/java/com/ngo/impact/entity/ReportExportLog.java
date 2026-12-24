package com.ngo.impact.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "report_export_logs", indexes = {
        @Index(name = "idx_exp_created", columnList = "created_at"),
        @Index(name = "idx_exp_admin", columnList = "admin_user_id"),
        @Index(name = "idx_exp_type", columnList = "report_type")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReportExportLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "export_code", nullable = false, unique = true, length = 80)
    private String exportCode;

    @Column(name = "admin_user_id")
    private Long adminUserId;

    @Column(name = "admin_name", nullable = false)
    private String adminName;

    @Column(name = "admin_email", nullable = false)
    private String adminEmail;

    @Column(name = "report_type", nullable = false, length = 60)
    private String reportType;

    @Column(name = "date_range_label", length = 120)
    private String dateRangeLabel;

    @Column(name = "from_date")
    private LocalDate fromDate;

    @Column(name = "to_date")
    private LocalDate toDate;

    @Column(name = "filter_summary", length = 500)
    private String filterSummary;

    @Column(name = "export_format", nullable = false, length = 20)
    private String exportFormat;

    @Column(name = "record_count", nullable = false)
    private Integer recordCount;

    @Column(nullable = false, length = 30)
    @Builder.Default
    private String status = "COMPLETED";

    @Column(name = "error_message", length = 1000)
    private String errorMessage;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}

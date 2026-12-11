package com.ngo.impact.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Unified tracker for website quality/security issues, content/product updates, and annual maintenance schedules.
 */
@Entity
@Table(name = "maintenance_tasks", indexes = {
    @Index(name = "idx_maint_status", columnList = "status"),
    @Index(name = "idx_maint_cat", columnList = "category")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MaintenanceTask {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private Category category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private Priority priority = Priority.MEDIUM;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private Status status = Status.OPEN;

    @Column(columnDefinition = "TEXT", nullable = false)
    private String description;

    @Column(columnDefinition = "TEXT")
    private String resolutionNotes;

    private String affectedArea;
    private String assignedTo;
    private String reportedByEmail;

    private LocalDate scheduledDate;
    private LocalDate completedDate;

    @Builder.Default
    @Column(nullable = false)
    private Boolean annualRecurring = false;

    @CreationTimestamp
    @Column(updatable = false, nullable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;

    public enum Category {
        BUG,
        SECURITY,
        PERFORMANCE,
        SPEED,
        TECHNICAL_ERROR,
        SEO_ISSUE,
        CONTENT_UPDATE,
        PRODUCT_UPDATE,
        ANNUAL_MAINTENANCE
    }

    public enum Priority {
        LOW, MEDIUM, HIGH, CRITICAL
    }

    public enum Status {
        OPEN, IN_PROGRESS, RESOLVED, CLOSED
    }
}

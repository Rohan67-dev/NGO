package com.ngo.impact.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * Persistent record of every executed bulk CSV import across supported entities.
 */
@Entity
@Table(name = "import_jobs", indexes = {
    @Index(name = "idx_import_entity", columnList = "entityType"),
    @Index(name = "idx_import_created", columnList = "createdAt")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ImportJob {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private EntityType entityType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ImportMode mode;

    @Column(nullable = false, length = 255)
    private String fileName;

    @Column(nullable = false)
    private Integer totalRows;

    @Column(nullable = false)
    private Integer createdCount;

    @Column(nullable = false)
    private Integer updatedCount;

    @Column(nullable = false)
    private Integer skippedCount;

    @Column(nullable = false)
    private Integer failedCount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status;

    @Column(columnDefinition = "TEXT")
    private String detailsJson;

    @Column(nullable = false)
    private String importedByEmail;

    @CreationTimestamp
    @Column(updatable = false, nullable = false)
    private LocalDateTime createdAt;

    public enum EntityType {
        PRODUCTS, CATEGORIES, INVENTORY, CAMPAIGNS, IMPACT_METRICS
    }

    public enum ImportMode {
        INSERT_ONLY, UPDATE_ONLY, UPSERT
    }

    public enum Status {
        COMPLETED, PARTIAL, FAILED
    }
}

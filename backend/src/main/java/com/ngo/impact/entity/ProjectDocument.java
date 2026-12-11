package com.ngo.impact.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

/**
 * Project requirements, domain/hosting records (non-secret metadata only), technical specs,
 * estimates/quotations, pricing agreements, and Warli art/organization reference documents.
 */
@Entity
@Table(name = "project_documents", indexes = {
    @Index(name = "idx_proj_doc_cat", columnList = "category")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProjectDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 60)
    private Category category;

    @Column(columnDefinition = "TEXT")
    private String summary;

    /** Non-sensitive reference metadata (e.g. registrar name, renewal date, hosting region, agreement ref). */
    @Column(length = 500)
    private String referenceInfo;

    private String externalUrl;

    /** Stored file path inside private admin-documents directory (never exposed publicly). */
    private String storedFileName;
    private String originalFileName;
    private String contentType;

    /** Confidential documents (quotations, agreements, domain/hosting details) require SUPER_ADMIN. */
    @Builder.Default
    @Column(nullable = false)
    private Boolean confidential = false;

    private String uploadedByEmail;

    @CreationTimestamp
    @Column(updatable = false, nullable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;

    public enum Category {
        REQUIREMENTS,
        DOMAIN_REGISTRATION,
        HOSTING_INFRASTRUCTURE,
        TECHNICAL_SPECIFICATION,
        ESTIMATE_QUOTATION,
        PRICING_AGREEMENT,
        WARLI_ART_ORGANIZATION,
        OTHER
    }
}

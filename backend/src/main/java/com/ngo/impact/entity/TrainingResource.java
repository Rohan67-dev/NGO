package com.ngo.impact.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * NGO representative & administrator training manuals, PDFs, video tutorials, SOPs, and completion tracking.
 */
@Entity
@Table(name = "training_resources", indexes = {
    @Index(name = "idx_train_topic", columnList = "topic")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TrainingResource {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private ResourceType resourceType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    private Topic topic;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(columnDefinition = "TEXT")
    private String instructions;

    private String externalUrl;
    private String storedFileName;
    private String originalFileName;
    private String contentType;

    private String targetAudience;
    private String traineeName;
    private Boolean completed;
    private LocalDate completedDate;

    private String uploadedByEmail;

    @CreationTimestamp
    @Column(updatable = false, nullable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;

    public enum ResourceType {
        PDF_MANUAL,
        VIDEO_TUTORIAL,
        SOP_GUIDE,
        TRAINING_RECORD
    }

    public enum Topic {
        PRODUCT_MANAGEMENT,
        CONTENT_UPDATES,
        ORDER_MANAGEMENT,
        CAMPAIGN_MANAGEMENT,
        ADMIN_ONBOARDING,
        NGO_REPRESENTATIVE_TRAINING
    }
}

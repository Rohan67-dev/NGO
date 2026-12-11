package com.ngo.impact.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Tracks formal design, UX, content, navigation, search, and checkout reviews of the storefront.
 */
@Entity
@Table(name = "website_reviews", indexes = {
    @Index(name = "idx_review_area", columnList = "reviewArea"),
    @Index(name = "idx_review_status", columnList = "status")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WebsiteReview {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 60)
    private ReviewArea reviewArea;

    @Column(nullable = false, length = 200)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    @Builder.Default
    private Status status = Status.PENDING;

    @Column(columnDefinition = "TEXT")
    private String findings;

    @Column(columnDefinition = "TEXT")
    private String actionItems;

    private String reviewerEmail;

    private LocalDate reviewedDate;
    private LocalDate nextReviewDate;

    @CreationTimestamp
    @Column(updatable = false, nullable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;

    public enum ReviewArea {
        TEMPLATE_SELECTION,
        DESIGN_REVIEW,
        WEBSITE_CONTENT,
        PRODUCT_NAVIGATION,
        PRODUCT_DETAIL,
        PRODUCT_TAGS_IMAGES,
        SHOPPING_EXPERIENCE,
        PRODUCT_SEARCH,
        CHECKOUT_TESTING
    }

    public enum Status {
        PENDING, IN_REVIEW, APPROVED, NEEDS_CHANGES
    }
}

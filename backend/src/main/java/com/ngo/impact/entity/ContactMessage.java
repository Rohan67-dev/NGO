package com.ngo.impact.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "contact_messages")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ContactMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String email;

    private String phone;

    @Column(nullable = false)
    private String subject;

    @Column(columnDefinition = "TEXT", nullable = false)
    private String message;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private Status status = Status.NEW;

    private String category;

    @Builder.Default
    private Boolean archived = false;

    @Column(name = "assigned_to_user_id")
    private Long assignedToUserId;

    @Column(name = "assigned_to_email")
    private String assignedToEmail;

    @Column(name = "assigned_to_name")
    private String assignedToName;

    @Enumerated(EnumType.STRING)
    @Column(name = "email_notification_status", nullable = false)
    @Builder.Default
    private EmailNotificationStatus emailNotificationStatus = EmailNotificationStatus.PENDING;

    @Column(name = "last_notified_at")
    private LocalDateTime lastNotifiedAt;

    @Column(name = "notification_error", length = 1000)
    private String notificationError;

    @CreationTimestamp
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;

    public enum Status {
        NEW, IN_PROGRESS, RESOLVED
    }

    public enum EmailNotificationStatus {
        PENDING, SENT, PARTIAL, FAILED
    }
}

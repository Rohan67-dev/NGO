package com.ngo.impact.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "announcements")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Announcement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String title;

    @Column(columnDefinition = "TEXT", nullable = false)
    private String content;

    private String linkUrl;

    @Builder.Default
    @Column(nullable = false)
    private Boolean active = true;

    /** Optional publication window; null means unrestricted. */
    private LocalDateTime startsAt;
    private LocalDateTime endsAt;

    @CreationTimestamp
    private LocalDateTime createdAt;
}

package com.ngo.impact.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ContactMessageDTO {
    private Long id;
    private String name;
    private String email;
    private String phone;
    private String subject;
    private String message;
    private String status;
    private String category;
    private Boolean archived;
    private Long assignedToUserId;
    private String assignedToEmail;
    private String assignedToName;
    private String emailNotificationStatus;
    private LocalDateTime lastNotifiedAt;
    private String notificationError;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}

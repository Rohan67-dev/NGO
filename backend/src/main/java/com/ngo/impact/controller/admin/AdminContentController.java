package com.ngo.impact.controller.admin;

import com.ngo.impact.dto.AnnouncementDTO;
import com.ngo.impact.dto.ApiResponse;
import com.ngo.impact.dto.ContactMessageDTO;
import com.ngo.impact.dto.StatusUpdateRequest;
import com.ngo.impact.service.AuditLogService;
import com.ngo.impact.service.EmailNotificationService;
import com.ngo.impact.service.ImpactService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Announcements (site banner) and the contact-form inbox. */
@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'STAFF')")
@RequiredArgsConstructor
public class AdminContentController {

    private final ImpactService impactService;
    private final AuditLogService auditLogService;
    private final EmailNotificationService emailNotificationService;

    @GetMapping("/announcements")
    public ResponseEntity<ApiResponse<List<AnnouncementDTO>>> listAnnouncements() {
        return ResponseEntity.ok(ApiResponse.success(impactService.getAllAnnouncements()));
    }

    @PostMapping("/announcements")
    public ResponseEntity<ApiResponse<AnnouncementDTO>> createAnnouncement(@Valid @RequestBody AnnouncementDTO request) {
        request.setId(null);
        AnnouncementDTO saved = impactService.saveAnnouncement(request);
        auditLogService.logCurrentActor("ANNOUNCEMENT_CREATED", "ANNOUNCEMENT", String.valueOf(saved.getId()),
                "Created announcement: " + saved.getTitle());
        return ResponseEntity.ok(ApiResponse.success("Announcement saved", saved));
    }

    @PutMapping("/announcements/{id}")
    public ResponseEntity<ApiResponse<AnnouncementDTO>> updateAnnouncement(@PathVariable Long id, @Valid @RequestBody AnnouncementDTO request) {
        request.setId(id);
        AnnouncementDTO saved = impactService.saveAnnouncement(request);
        auditLogService.logCurrentActor("ANNOUNCEMENT_UPDATED", "ANNOUNCEMENT", String.valueOf(saved.getId()),
                "Updated announcement: " + saved.getTitle() + " (active=" + saved.getActive() + ")");
        return ResponseEntity.ok(ApiResponse.success("Announcement updated", saved));
    }

    @DeleteMapping("/announcements/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteAnnouncement(@PathVariable Long id) {
        impactService.deleteAnnouncement(id);
        auditLogService.logCurrentActor("ANNOUNCEMENT_DELETED", "ANNOUNCEMENT", String.valueOf(id),
                "Deleted announcement #" + id);
        return ResponseEntity.ok(ApiResponse.success("Announcement deleted", null));
    }

    @GetMapping("/contact-messages")
    public ResponseEntity<ApiResponse<Page<ContactMessageDTO>>> listMessages(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Boolean archived,
            @RequestParam(required = false) String query,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.success(
                impactService.getContactMessages(status, category, archived, query, page, size)));
    }

    @PutMapping("/contact-messages/{id}/status")
    public ResponseEntity<ApiResponse<ContactMessageDTO>> updateMessageStatus(@PathVariable Long id,
                                                                             @Valid @RequestBody StatusUpdateRequest request) {
        ContactMessageDTO updated = impactService.updateContactStatus(id, request.getStatus());
        auditLogService.logCurrentActor("MESSAGE_STATUS_UPDATED", "CONTACT_MESSAGE", String.valueOf(id),
                "Updated message #" + id + " status to " + updated.getStatus());
        return ResponseEntity.ok(ApiResponse.success("Message updated", updated));
    }

    @PutMapping("/contact-messages/{id}")
    public ResponseEntity<ApiResponse<ContactMessageDTO>> updateMessage(@PathVariable Long id,
                                                                       @RequestBody Map<String, Object> body) {
        String status = body.get("status") != null ? body.get("status").toString() : null;
        String category = body.get("category") != null ? body.get("category").toString() : null;
        Boolean archived = body.get("archived") instanceof Boolean b ? b : null;
        Long assignedToUserId = body.get("assignedToUserId") instanceof Number n ? n.longValue() : null;
        ContactMessageDTO updated = impactService.updateContactMessage(id, status, category, archived, assignedToUserId);
        auditLogService.logCurrentActor("MESSAGE_UPDATED", "CONTACT_MESSAGE", String.valueOf(id),
                "Updated message #" + id + " (status=" + updated.getStatus() + ", category=" + updated.getCategory()
                        + ", archived=" + updated.getArchived()
                        + (updated.getAssignedToEmail() != null ? ", assignedTo=" + updated.getAssignedToEmail() : "") + ")");
        return ResponseEntity.ok(ApiResponse.success("Message updated", updated));
    }

    @GetMapping("/contact-messages/assignees")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listContactAssignees() {
        return ResponseEntity.ok(ApiResponse.success(impactService.getContactAssignees()));
    }

    @PostMapping("/contact-messages/{id}/resend-notification")
    public ResponseEntity<ApiResponse<Void>> resendContactNotification(@PathVariable Long id) {
        emailNotificationService.resendContactNotifications(id);
        auditLogService.logCurrentActor("MESSAGE_NOTIFICATION_RESENT", "CONTACT_MESSAGE", String.valueOf(id),
                "Resent notification emails for contact submission #" + id);
        return ResponseEntity.ok(ApiResponse.success("Contact notification queued for delivery", null));
    }
}

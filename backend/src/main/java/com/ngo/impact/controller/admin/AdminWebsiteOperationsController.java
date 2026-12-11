package com.ngo.impact.controller.admin;

import com.ngo.impact.dto.ApiResponse;
import com.ngo.impact.entity.AnnualPerformanceReport;
import com.ngo.impact.entity.MaintenanceTask;
import com.ngo.impact.entity.ProjectDocument;
import com.ngo.impact.entity.TrainingResource;
import com.ngo.impact.entity.User;
import com.ngo.impact.entity.WebsiteReview;
import com.ngo.impact.exception.BadRequestException;
import com.ngo.impact.security.UserPrincipal;
import com.ngo.impact.service.AuditLogService;
import com.ngo.impact.service.ReportExportService;
import com.ngo.impact.service.WebsiteOperationsService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/operations")
@PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'STAFF', 'INVENTORY_MANAGER', 'DISPATCHER')")
@RequiredArgsConstructor
public class AdminWebsiteOperationsController {

    private final WebsiteOperationsService operationsService;
    private final ReportExportService reportExportService;
    private final AuditLogService auditLogService;

    // --------------------------------------------------------- Project Profile
    @GetMapping("/project-profile")
    public ResponseEntity<ApiResponse<Map<String, String>>> getProjectProfile() {
        return ResponseEntity.ok(ApiResponse.success(operationsService.getProjectProfile()));
    }

    @PutMapping("/project-profile")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<Map<String, String>>> updateProjectProfile(
            @RequestBody Map<String, String> updates,
            @AuthenticationPrincipal UserPrincipal actor) {
        return ResponseEntity.ok(ApiResponse.success("Project profile saved",
                operationsService.updateProjectProfile(updates, actor.getEmail())));
    }

    // --------------------------------------------------------- Project Documents
    @GetMapping("/documents")
    public ResponseEntity<ApiResponse<List<ProjectDocument>>> listDocuments(@AuthenticationPrincipal UserPrincipal actor) {
        return ResponseEntity.ok(ApiResponse.success(operationsService.listDocuments(isSuperAdmin(actor))));
    }

    @PostMapping(value = "/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<ProjectDocument>> createDocument(
            @RequestParam String title,
            @RequestParam String category,
            @RequestParam(required = false) String summary,
            @RequestParam(required = false) String referenceInfo,
            @RequestParam(required = false) String externalUrl,
            @RequestParam(defaultValue = "false") boolean confidential,
            @RequestParam(value = "file", required = false) MultipartFile file,
            @AuthenticationPrincipal UserPrincipal actor) {
        return ResponseEntity.ok(ApiResponse.success("Document saved",
                operationsService.saveDocument(null, title, category, summary, referenceInfo, externalUrl,
                        confidential, file, actor.getEmail(), isSuperAdmin(actor))));
    }

    @PutMapping(value = "/documents/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<ProjectDocument>> updateDocument(
            @PathVariable Long id,
            @RequestParam String title,
            @RequestParam String category,
            @RequestParam(required = false) String summary,
            @RequestParam(required = false) String referenceInfo,
            @RequestParam(required = false) String externalUrl,
            @RequestParam(defaultValue = "false") boolean confidential,
            @RequestParam(value = "file", required = false) MultipartFile file,
            @AuthenticationPrincipal UserPrincipal actor) {
        return ResponseEntity.ok(ApiResponse.success("Document updated",
                operationsService.saveDocument(id, title, category, summary, referenceInfo, externalUrl,
                        confidential, file, actor.getEmail(), isSuperAdmin(actor))));
    }

    @GetMapping("/documents/{id}/download")
    public ResponseEntity<byte[]> downloadDocument(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal actor) {
        var dl = operationsService.getDocumentFile(id, isSuperAdmin(actor));
        MediaType mt = MediaType.APPLICATION_OCTET_STREAM;
        if (dl.contentType() != null) {
            try { mt = MediaType.parseMediaType(dl.contentType()); } catch (Exception ignored) {}
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + (dl.fileName() != null ? dl.fileName() : "document") + "\"")
                .contentType(mt)
                .body(dl.bytes());
    }

    @DeleteMapping("/documents/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<Void>> deleteDocument(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal actor) {
        operationsService.deleteDocument(id, isSuperAdmin(actor));
        return ResponseEntity.ok(ApiResponse.success("Document deleted", null));
    }

    // --------------------------------------------------------- SEO & Google Marketplace
    @GetMapping("/seo-audit")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getSeoAudit() {
        return ResponseEntity.ok(ApiResponse.success(operationsService.getSeoAndGoogleAudit()));
    }

    @PutMapping("/products/{productId}/seo")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateProductSeo(
            @PathVariable Long productId,
            @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.success("SEO metadata updated",
                operationsService.updateProductSeo(
                        productId,
                        body.get("seoTitle"),
                        body.get("seoDescription"),
                        body.get("seoKeywords"),
                        body.get("tags"),
                        body.get("listingStatus")
                )));
    }

    @GetMapping(value = "/google-feed.xml", produces = MediaType.APPLICATION_XML_VALUE)
    public ResponseEntity<byte[]> googleMerchantFeed() {
        byte[] xml = operationsService.generateGoogleMerchantFeedXml().getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"google-merchant-feed.xml\"")
                .contentType(MediaType.APPLICATION_XML)
                .body(xml);
    }

    // --------------------------------------------------------- Website Reviews
    @GetMapping("/reviews")
    public ResponseEntity<ApiResponse<List<WebsiteReview>>> listReviews() {
        return ResponseEntity.ok(ApiResponse.success(operationsService.listReviews()));
    }

    @PostMapping("/reviews")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<WebsiteReview>> createReview(
            @RequestBody Map<String, Object> body,
            @AuthenticationPrincipal UserPrincipal actor) {
        return ResponseEntity.ok(ApiResponse.success("Review saved", operationsService.saveReview(null, body, actor.getEmail())));
    }

    @PutMapping("/reviews/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<WebsiteReview>> updateReview(
            @PathVariable Long id,
            @RequestBody Map<String, Object> body,
            @AuthenticationPrincipal UserPrincipal actor) {
        return ResponseEntity.ok(ApiResponse.success("Review updated", operationsService.saveReview(id, body, actor.getEmail())));
    }

    @DeleteMapping("/reviews/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<Void>> deleteReview(@PathVariable Long id) {
        operationsService.deleteReview(id);
        return ResponseEntity.ok(ApiResponse.success("Review deleted", null));
    }

    // --------------------------------------------------------- Maintenance & Security Tracker
    @GetMapping("/maintenance")
    public ResponseEntity<ApiResponse<Page<MaintenanceTask>>> listMaintenance(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String priority,
            @RequestParam(defaultValue = "false") boolean annualOnly,
            @RequestParam(required = false) String query,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.success(
                operationsService.listMaintenanceTasks(status, category, priority, annualOnly, query, page, size)));
    }

    @PostMapping("/maintenance")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<MaintenanceTask>> createMaintenance(
            @RequestBody Map<String, Object> body,
            @AuthenticationPrincipal UserPrincipal actor) {
        return ResponseEntity.ok(ApiResponse.success("Maintenance item created",
                operationsService.saveMaintenanceTask(null, body, actor.getEmail())));
    }

    @PutMapping("/maintenance/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<MaintenanceTask>> updateMaintenance(
            @PathVariable Long id,
            @RequestBody Map<String, Object> body,
            @AuthenticationPrincipal UserPrincipal actor) {
        return ResponseEntity.ok(ApiResponse.success("Maintenance item updated",
                operationsService.saveMaintenanceTask(id, body, actor.getEmail())));
    }

    @DeleteMapping("/maintenance/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<Void>> deleteMaintenance(@PathVariable Long id) {
        operationsService.deleteMaintenanceTask(id);
        return ResponseEntity.ok(ApiResponse.success("Maintenance item deleted", null));
    }

    // --------------------------------------------------------- Training & Documentation
    @GetMapping("/training")
    public ResponseEntity<ApiResponse<List<TrainingResource>>> listTraining() {
        return ResponseEntity.ok(ApiResponse.success(operationsService.listTrainingResources()));
    }

    @PostMapping(value = "/training", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<TrainingResource>> createTraining(
            @RequestParam String title,
            @RequestParam String resourceType,
            @RequestParam String topic,
            @RequestParam(required = false) String description,
            @RequestParam(required = false) String instructions,
            @RequestParam(required = false) String externalUrl,
            @RequestParam(required = false) String targetAudience,
            @RequestParam(required = false) String traineeName,
            @RequestParam(defaultValue = "false") boolean completed,
            @RequestParam(required = false) String completedDate,
            @RequestParam(value = "file", required = false) MultipartFile file,
            @AuthenticationPrincipal UserPrincipal actor) {
        return ResponseEntity.ok(ApiResponse.success("Training resource saved",
                operationsService.saveTrainingResource(null, title, resourceType, topic, description,
                        instructions, externalUrl, targetAudience, traineeName, completed, completedDate,
                        file, actor.getEmail())));
    }

    @PutMapping(value = "/training/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<TrainingResource>> updateTraining(
            @PathVariable Long id,
            @RequestParam String title,
            @RequestParam String resourceType,
            @RequestParam String topic,
            @RequestParam(required = false) String description,
            @RequestParam(required = false) String instructions,
            @RequestParam(required = false) String externalUrl,
            @RequestParam(required = false) String targetAudience,
            @RequestParam(required = false) String traineeName,
            @RequestParam(defaultValue = "false") boolean completed,
            @RequestParam(required = false) String completedDate,
            @RequestParam(value = "file", required = false) MultipartFile file,
            @AuthenticationPrincipal UserPrincipal actor) {
        return ResponseEntity.ok(ApiResponse.success("Training resource updated",
                operationsService.saveTrainingResource(id, title, resourceType, topic, description,
                        instructions, externalUrl, targetAudience, traineeName, completed, completedDate,
                        file, actor.getEmail())));
    }

    @GetMapping("/training/{id}/download")
    public ResponseEntity<byte[]> downloadTraining(@PathVariable Long id) {
        var dl = operationsService.getTrainingFile(id);
        MediaType mt = MediaType.APPLICATION_OCTET_STREAM;
        if (dl.contentType() != null) {
            try { mt = MediaType.parseMediaType(dl.contentType()); } catch (Exception ignored) {}
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + (dl.fileName() != null ? dl.fileName() : "training-file") + "\"")
                .contentType(mt)
                .body(dl.bytes());
    }

    @DeleteMapping("/training/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<Void>> deleteTraining(@PathVariable Long id) {
        operationsService.deleteTrainingResource(id);
        return ResponseEntity.ok(ApiResponse.success("Training resource deleted", null));
    }

    // --------------------------------------------------------- Yearly Performance & ROI
    @GetMapping("/annual-reports")
    public ResponseEntity<ApiResponse<List<AnnualPerformanceReport>>> listAnnualReports() {
        return ResponseEntity.ok(ApiResponse.success(operationsService.listAnnualReports()));
    }

    @PostMapping("/annual-reports/generate")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<AnnualPerformanceReport>> generateAnnualReport(
            @RequestBody Map<String, Object> body,
            @AuthenticationPrincipal UserPrincipal actor) {
        return ResponseEntity.ok(ApiResponse.success("Annual performance report generated",
                operationsService.generateOrUpdateAnnualReport(body, actor.getEmail())));
    }

    @GetMapping("/annual-reports/{year}/export")
    public ResponseEntity<byte[]> exportAnnualReport(
            @PathVariable int year,
            @RequestParam(defaultValue = "pdf") String format) throws IOException {
        ReportExportService.ReportTable table = operationsService.buildAnnualExportTable(year);
        String fmt = format.trim().toLowerCase(Locale.ROOT);
        byte[] bytes;
        MediaType mt;
        String ext;
        if ("xlsx".equals(fmt) || "excel".equals(fmt)) {
            bytes = reportExportService.toXlsx(table);
            mt = MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            ext = "xlsx";
        } else if ("pdf".equals(fmt)) {
            bytes = reportExportService.toPdf(table);
            mt = MediaType.APPLICATION_PDF;
            ext = "pdf";
        } else {
            throw new BadRequestException("Annual reports support pdf or xlsx export");
        }
        auditLogService.logCurrentActor("ANNUAL_ROI_REPORT_EXPORTED", "ANNUAL_PERFORMANCE_REPORT",
                String.valueOf(year), "Exported " + year + " annual ROI report as " + ext.toUpperCase(Locale.ROOT));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"annual-roi-report-" + year + "." + ext + "\"")
                .contentType(mt)
                .body(bytes);
    }

    private static boolean isSuperAdmin(UserPrincipal actor) {
        return actor != null && actor.getAuthorities().stream()
                .anyMatch(a -> ("ROLE_" + User.Role.SUPER_ADMIN.name()).equals(a.getAuthority()));
    }
}

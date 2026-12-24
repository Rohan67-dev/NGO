package com.ngo.impact.controller.admin;

import com.ngo.impact.dto.ApiResponse;
import com.ngo.impact.entity.User;
import com.ngo.impact.exception.BadRequestException;
import com.ngo.impact.exception.ForbiddenException;
import com.ngo.impact.security.UserPrincipal;
import com.ngo.impact.service.AuditLogService;
import com.ngo.impact.service.PurchaseReportService;
import com.ngo.impact.service.ReportExportService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Set;

@RestController
@RequestMapping("/api/admin/reports")
@PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'INVENTORY_MANAGER')")
@RequiredArgsConstructor
public class AdminReportController {

    private static final Set<String> INVENTORY_MANAGER_REPORTS = Set.of("inventory", "products");

    private final ReportExportService reportExportService;
    private final PurchaseReportService purchaseReportService;
    private final AuditLogService auditLogService;

    @GetMapping("/{type}/preview")
    public ResponseEntity<ApiResponse<ReportExportService.ReportTable>> previewReport(
            @PathVariable String type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @AuthenticationPrincipal UserPrincipal actor) {
        enforceReportScope(type, actor);
        return ResponseEntity.ok(ApiResponse.success(reportExportService.generateReport(type, from, to)));
    }

    @GetMapping("/{type}/export")
    public ResponseEntity<byte[]> exportReport(
            @PathVariable String type,
            @RequestParam(defaultValue = "csv") String format,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @AuthenticationPrincipal UserPrincipal actor) throws IOException {
        enforceReportScope(type, actor);
        ReportExportService.ReportTable table = reportExportService.generateReport(type, from, to);

        String fmt = format.trim().toLowerCase(Locale.ROOT);
        String safeName = type.trim().toLowerCase(Locale.ROOT) + "-report";
        byte[] bytes;
        MediaType mediaType;
        String ext;

        switch (fmt) {
            case "csv" -> {
                bytes = reportExportService.toCsv(table);
                mediaType = new MediaType("text", "csv", StandardCharsets.UTF_8);
                ext = "csv";
            }
            case "xlsx", "excel" -> {
                bytes = reportExportService.toXlsx(table);
                mediaType = MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
                ext = "xlsx";
            }
            case "pdf" -> {
                bytes = reportExportService.toPdf(table);
                mediaType = MediaType.APPLICATION_PDF;
                ext = "pdf";
            }
            default -> throw new BadRequestException("Unsupported export format: " + format + ". Use csv, xlsx, or pdf.");
        }

        purchaseReportService.recordExportAndNotify(
                actor,
                type.trim().toLowerCase(Locale.ROOT),
                ext.toUpperCase(Locale.ROOT),
                purchaseReportService.resolveWindow(from != null || to != null ? "CUSTOM" : "ALL", from, to),
                "dataset=" + type.trim().toLowerCase(Locale.ROOT),
                table.rows().size(),
                "COMPLETED",
                null);

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + safeName + "." + ext + "\"")
                .contentType(mediaType)
                .body(bytes);
    }

    private static void enforceReportScope(String type, UserPrincipal actor) {
        String role = actor.getAuthorities().iterator().next().getAuthority().replace("ROLE_", "");
        if (User.Role.INVENTORY_MANAGER.name().equals(role)
                && !INVENTORY_MANAGER_REPORTS.contains(type.trim().toLowerCase(Locale.ROOT))) {
            throw new ForbiddenException("Inventory Managers can only access inventory and product reports");
        }
    }
}

package com.ngo.impact.controller.admin;

import com.ngo.impact.dto.ApiResponse;
import com.ngo.impact.entity.PurchaseExcelRecord;
import com.ngo.impact.entity.ReportExportLog;
import com.ngo.impact.security.UserPrincipal;
import com.ngo.impact.service.AuditLogService;
import com.ngo.impact.service.PurchaseExcelService;
import com.ngo.impact.service.PurchaseReportService;
import com.ngo.impact.service.ReportExportService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/purchases")
@PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
@RequiredArgsConstructor
public class AdminPurchaseController {

    private final PurchaseExcelService purchaseExcelService;
    private final PurchaseReportService purchaseReportService;
    private final AuditLogService auditLogService;

    @GetMapping("/dashboard")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getPurchaseDashboard(
            @RequestParam(defaultValue = "ALL") String preset,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long productId,
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String paymentStatus,
            @RequestParam(required = false) String orderStatus,
            @RequestParam(defaultValue = "PURCHASES") String groupBy) {
        return ResponseEntity.ok(ApiResponse.success(
                purchaseReportService.getDashboardAndPreview(preset, from, to, productId, query, paymentStatus, orderStatus, groupBy)));
    }

    @GetMapping("/excel/status")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getExcelStatus() {
        return ResponseEntity.ok(ApiResponse.success(purchaseExcelService.getWorkbookStatus()));
    }

    @GetMapping("/excel/records")
    public ResponseEntity<ApiResponse<Page<PurchaseExcelRecord>>> getExcelRecords(
            @RequestParam(defaultValue = "ALL") String preset,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long productId,
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String paymentStatus,
            @RequestParam(required = false) String orderStatus,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        PurchaseReportService.DateWindow win = purchaseReportService.resolveWindow(preset, from, to);
        return ResponseEntity.ok(ApiResponse.success(
                purchaseExcelService.getLiveRecords(win.fromDt(), win.toDt(), productId, query, paymentStatus, orderStatus, page, size)));
    }

    @PostMapping("/excel/sync")
    public ResponseEntity<ApiResponse<Map<String, Object>>> syncNow() {
        Map<String, Object> result = purchaseExcelService.retryAllFailedAndPending();
        auditLogService.logCurrentActor("EXCEL_SYNC_TRIGGERED", "PURCHASE_EXCEL", "WORKBOOK",
                "Triggered manual Excel workbook sync (" + result.get("overallStatus") + ")");
        return ResponseEntity.ok(ApiResponse.success("Excel synchronization completed", result));
    }

    @GetMapping("/excel/workbook.xlsx")
    public ResponseEntity<byte[]> downloadLiveWorkbook(
            @RequestParam(defaultValue = "ALL") String preset,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long productId,
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String paymentStatus,
            @RequestParam(required = false) String orderStatus,
            @AuthenticationPrincipal UserPrincipal actor) throws IOException {
        PurchaseReportService.DateWindow win = purchaseReportService.resolveWindow(preset, from, to);
        byte[] bytes = purchaseExcelService.exportLiveWorkbookXlsx(
                win.fromDt(), win.toDt(), productId, query, paymentStatus, orderStatus);
        ReportExportService.ReportTable table = purchaseReportService.buildFilteredTable(
                preset, from, to, productId, query, paymentStatus, orderStatus, "PURCHASES");
        purchaseReportService.recordExportAndNotify(actor, "purchase-workbook", "XLSX", win,
                buildFilterSummary(productId, query, paymentStatus, orderStatus, "PURCHASES"),
                table.rows().size(), "COMPLETED", null);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"purchase-workbook.xlsx\"")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(bytes);
    }

    @GetMapping("/reports/export")
    public ResponseEntity<byte[]> exportPurchaseReport(
            @RequestParam(defaultValue = "xlsx") String format,
            @RequestParam(defaultValue = "ALL") String preset,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long productId,
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String paymentStatus,
            @RequestParam(required = false) String orderStatus,
            @RequestParam(defaultValue = "PURCHASES") String groupBy,
            @AuthenticationPrincipal UserPrincipal actor) throws IOException {
        PurchaseReportService.DateWindow win = purchaseReportService.resolveWindow(preset, from, to);
        ReportExportService.ReportTable table = purchaseReportService.buildFilteredTable(
                preset, from, to, productId, query, paymentStatus, orderStatus, groupBy);
        byte[] bytes = purchaseReportService.renderExportBytes(table, format);

        String fmt = format.trim().toLowerCase(Locale.ROOT);
        String ext = "excel".equals(fmt) ? "xlsx" : fmt;
        MediaType mediaType = switch (ext) {
            case "csv" -> new MediaType("text", "csv", StandardCharsets.UTF_8);
            case "xlsx" -> MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            case "pdf" -> MediaType.APPLICATION_PDF;
            default -> MediaType.APPLICATION_OCTET_STREAM;
        };

        purchaseReportService.recordExportAndNotify(actor, "purchase-" + groupBy.toLowerCase(Locale.ROOT),
                ext.toUpperCase(Locale.ROOT), win,
                buildFilterSummary(productId, query, paymentStatus, orderStatus, groupBy),
                table.rows().size(), "COMPLETED", null);

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"purchase-report-" + groupBy.toLowerCase(Locale.ROOT) + "." + ext + "\"")
                .contentType(mediaType)
                .body(bytes);
    }

    @GetMapping("/export-logs")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'INVENTORY_MANAGER')")
    public ResponseEntity<ApiResponse<Page<ReportExportLog>>> getExportLogs(
            @AuthenticationPrincipal UserPrincipal actor,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.success(purchaseReportService.getExportLogs(actor, page, size)));
    }

    private static String buildFilterSummary(Long productId, String query, String paymentStatus, String orderStatus, String groupBy) {
        StringBuilder sb = new StringBuilder("view=").append(groupBy);
        if (productId != null) sb.append(", productId=").append(productId);
        if (StringUtils.hasText(query)) sb.append(", query=").append(query.trim());
        if (StringUtils.hasText(paymentStatus)) sb.append(", payment=").append(paymentStatus.trim());
        if (StringUtils.hasText(orderStatus)) sb.append(", order=").append(orderStatus.trim());
        return sb.toString();
    }
}

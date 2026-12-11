package com.ngo.impact.controller.admin;

import com.ngo.impact.dto.ApiResponse;
import com.ngo.impact.entity.ImportJob;
import com.ngo.impact.entity.User;
import com.ngo.impact.exception.BadRequestException;
import com.ngo.impact.exception.ForbiddenException;
import com.ngo.impact.security.UserPrincipal;
import com.ngo.impact.service.AuditLogService;
import com.ngo.impact.service.BulkDataService;
import com.ngo.impact.service.ReportExportService;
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
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/admin/bulk")
@PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'STAFF', 'INVENTORY_MANAGER')")
@RequiredArgsConstructor
public class AdminBulkDataController {

    private static final Set<ImportJob.EntityType> CATALOG_ENTITIES = Set.of(
            ImportJob.EntityType.PRODUCTS,
            ImportJob.EntityType.CATEGORIES,
            ImportJob.EntityType.INVENTORY
    );
    private static final Set<ImportJob.EntityType> IMPACT_ENTITIES = Set.of(
            ImportJob.EntityType.CAMPAIGNS,
            ImportJob.EntityType.IMPACT_METRICS
    );

    private final BulkDataService bulkDataService;
    private final ReportExportService reportExportService;
    private final AuditLogService auditLogService;

    @GetMapping("/templates/{entity}")
    public ResponseEntity<byte[]> downloadTemplate(
            @PathVariable String entity,
            @AuthenticationPrincipal UserPrincipal actor) {
        ImportJob.EntityType et = parseEntity(entity);
        enforceEntityScope(et, actor);
        byte[] csv = bulkDataService.getTemplateCsv(et).getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + et.name().toLowerCase(Locale.ROOT) + "-template.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(csv);
    }

    @PostMapping(value = "/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<Map<String, Object>>> previewImport(
            @RequestParam("file") MultipartFile file,
            @RequestParam String entityType,
            @RequestParam(defaultValue = "UPSERT") String mode,
            @RequestParam(required = false) String columnMapping,
            @RequestParam(defaultValue = "false") boolean autoGenerateSkuFromSerial,
            @RequestParam(required = false) String defaultCategory,
            @RequestParam(required = false) Integer defaultStock,
            @AuthenticationPrincipal UserPrincipal actor) throws IOException {
        ImportJob.EntityType et = parseEntity(entityType);
        enforceEntityScope(et, actor);
        byte[] bytes = validateSpreadsheetFile(file);
        boolean isXlsx = isXlsxFile(file);
        var opts = new BulkDataService.ImportOptions(
                et,
                parseMode(mode),
                file.getOriginalFilename(),
                bulkDataService.parseMappingJson(columnMapping),
                autoGenerateSkuFromSerial,
                defaultCategory,
                defaultStock,
                true,
                actor.getEmail()
        );
        return ResponseEntity.ok(ApiResponse.success("Preview ready (no database changes made)", bulkDataService.processImportWorkbook(bytes, isXlsx, opts)));
    }

    @PostMapping(value = "/execute", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<Map<String, Object>>> executeImport(
            @RequestParam("file") MultipartFile file,
            @RequestParam String entityType,
            @RequestParam(defaultValue = "UPSERT") String mode,
            @RequestParam(required = false) String columnMapping,
            @RequestParam(defaultValue = "false") boolean autoGenerateSkuFromSerial,
            @RequestParam(required = false) String defaultCategory,
            @RequestParam(required = false) Integer defaultStock,
            @AuthenticationPrincipal UserPrincipal actor) throws IOException {
        ImportJob.EntityType et = parseEntity(entityType);
        enforceEntityScope(et, actor);
        byte[] bytes = validateSpreadsheetFile(file);
        boolean isXlsx = isXlsxFile(file);
        var opts = new BulkDataService.ImportOptions(
                et,
                parseMode(mode),
                file.getOriginalFilename(),
                bulkDataService.parseMappingJson(columnMapping),
                autoGenerateSkuFromSerial,
                defaultCategory,
                defaultStock,
                false,
                actor.getEmail()
        );
        return ResponseEntity.ok(ApiResponse.success("Database import committed", bulkDataService.processImportWorkbook(bytes, isXlsx, opts)));
    }

    @GetMapping("/history")
    public ResponseEntity<ApiResponse<Page<ImportJob>>> getHistory(
            @RequestParam(required = false) String entityType,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal UserPrincipal actor) {
        if (entityType != null && !entityType.isBlank()) {
            enforceEntityScope(parseEntity(entityType), actor);
        }
        return ResponseEntity.ok(ApiResponse.success(bulkDataService.getImportHistory(entityType, page, size)));
    }

    @GetMapping("/export/{entity}")
    public ResponseEntity<byte[]> exportEntity(
            @PathVariable String entity,
            @RequestParam(defaultValue = "csv") String format,
            @AuthenticationPrincipal UserPrincipal actor) throws IOException {
        ImportJob.EntityType et = parseEntity(entity);
        enforceEntityScope(et, actor);

        ReportExportService.ReportTable table = bulkDataService.buildExportTable(et);
        String fmt = format.trim().toLowerCase(Locale.ROOT);
        String name = et.name().toLowerCase(Locale.ROOT) + "-export";
        byte[] bytes;
        MediaType mt;
        String ext;
        if ("xlsx".equals(fmt) || "excel".equals(fmt)) {
            bytes = reportExportService.toXlsx(table);
            mt = MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            ext = "xlsx";
        } else if ("csv".equals(fmt)) {
            bytes = reportExportService.toCsv(table);
            mt = new MediaType("text", "csv", StandardCharsets.UTF_8);
            ext = "csv";
        } else {
            throw new BadRequestException("Bulk export supports csv or xlsx");
        }
        auditLogService.logCurrentActor("BULK_EXPORT_" + et.name(), et.name(), null,
                "Exported " + et + " (" + table.rows().size() + " rows) as " + ext.toUpperCase(Locale.ROOT));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + name + "." + ext + "\"")
                .contentType(mt)
                .body(bytes);
    }

    private static byte[] validateSpreadsheetFile(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Uploaded spreadsheet file is empty");
        }
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
        if (!name.endsWith(".csv") && !name.endsWith(".xlsx")) {
            throw new BadRequestException("Only .csv and .xlsx files are supported");
        }
        return file.getBytes();
    }

    private static boolean isXlsxFile(MultipartFile file) {
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
        return name.endsWith(".xlsx");
    }

    private static ImportJob.EntityType parseEntity(String raw) {
        try {
            return ImportJob.EntityType.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new BadRequestException("Unsupported bulk entity type: " + raw);
        }
    }

    private static ImportJob.ImportMode parseMode(String raw) {
        try {
            return ImportJob.ImportMode.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new BadRequestException("Invalid import mode: " + raw + ". Use INSERT_ONLY, UPDATE_ONLY, or UPSERT.");
        }
    }

    private static void enforceEntityScope(ImportJob.EntityType et, UserPrincipal actor) {
        String role = actor.getAuthorities().iterator().next().getAuthority().replace("ROLE_", "");
        if (User.Role.INVENTORY_MANAGER.name().equals(role) && !CATALOG_ENTITIES.contains(et)) {
            throw new ForbiddenException("Inventory Manager can only import/export Products, Categories, and Inventory");
        }
        if (User.Role.STAFF.name().equals(role) && !IMPACT_ENTITIES.contains(et)) {
            throw new ForbiddenException("Staff can only import/export Campaigns and Impact Metrics");
        }
    }
}

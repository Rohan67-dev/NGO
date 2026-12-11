package com.ngo.impact.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ngo.impact.dto.CatalogueImportResult;
import com.ngo.impact.dto.CatalogueImportResult.RowMessage;
import com.ngo.impact.entity.*;
import com.ngo.impact.exception.BadRequestException;
import com.ngo.impact.repository.*;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

import static com.ngo.impact.service.CatalogueImportService.*;

/**
 * Unified CSV/Excel bulk import, preview, column mapping, template, export, and import-history service
 * across Products, Categories, Inventory, Campaigns, and Impact Metrics.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class BulkDataService {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final CampaignRepository campaignRepository;
    private final ImpactMetricRepository impactMetricRepository;
    private final ImportJobRepository importJobRepository;
    private final InventoryService inventoryService;
    private final CatalogueImportService catalogueImportService;
    private final ReportExportService reportExportService;
    private final AuditLogService auditLogService;
    private final ObjectMapper objectMapper;
    private final EntityManager entityManager;

    public record ImportOptions(
            ImportJob.EntityType entityType,
            ImportJob.ImportMode mode,
            String fileName,
            Map<String, String> columnMapping,
            boolean autoGenerateSkuFromSerial,
            String defaultCategory,
            Integer defaultStock,
            boolean dryRun,
            String actorEmail
    ) {}

    public String getTemplateCsv(ImportJob.EntityType entityType) {
        return switch (entityType) {
            case PRODUCTS -> CsvParser.toLine(List.of(
                    "SKU", "Product Title", "Category", "Selling Price", "Discount Price", "Stock",
                    "Brand", "Manufacturer", "HSN Code", "GST", "Description", "Size", "Material", "Colour",
                    "Images", "Listing Status", "SEO Title", "SEO Description", "Tags"))
                    + CsvParser.toLine(List.of(
                    "AWP-001", "Warli Painted Bamboo Tray", "Warli Handicrafts", "999", "849", "25",
                    "Warli Painting", "Adivasi Yuva Seva Sangh", "9701", "12%", "Hand painted by tribal artisans",
                    "11x8x1.5", "Bamboo", "Original Color", "", "Uploaded", "Warli Bamboo Tray", "Handcrafted Warli art tray", "warli,bamboo,tray"));
            case CATEGORIES -> CsvParser.toLine(List.of("Name", "Slug", "Description", "Image URL", "Active"))
                    + CsvParser.toLine(List.of("Warli Bamboo Craft", "warli-bamboo-craft", "Handcrafted bamboo products", "", "true"));
            case INVENTORY -> CsvParser.toLine(List.of("SKU", "Stock", "Reason", "Note"))
                    + CsvParser.toLine(List.of("NGO-BAG-001", "50", "RESTOCK", "Monthly artisan batch"));
            case CAMPAIGNS -> CsvParser.toLine(List.of("Title", "Slug", "Target Amount", "Current Amount", "Status", "Start Date", "End Date", "Featured", "Description"))
                    + CsvParser.toLine(List.of("Monsoon Artisan Relief 2026", "monsoon-artisan-relief-2026", "250000", "50000", "ACTIVE", "2026-06-01", "2026-09-30", "true", "Support artisan workshops"));
            case IMPACT_METRICS -> CsvParser.toLine(List.of("Title", "Value", "Unit", "Display Order", "Active", "Icon", "Description"))
                    + CsvParser.toLine(List.of("Artisan Families Supported", "420", "Families", "1", "true", "Users", "Verified annual livelihood reach"));
        };
    }

    public List<Map<String, Object>> getAvailableFields(ImportJob.EntityType entityType) {
        return switch (entityType) {
            case PRODUCTS -> List.of(
                    fieldDef("sku", "SKU (Identifier)", true),
                    fieldDef("name", "Product Title", true),
                    fieldDef("price", "Selling Price", true),
                    fieldDef("category", "Category", false),
                    fieldDef("stockQuantity", "Stock Quantity", false),
                    fieldDef("discountPrice", "Discount Price", false),
                    fieldDef("sourceSerialNo", "Sl / Sr No.", false),
                    fieldDef("brand", "Brand", false),
                    fieldDef("manufacturer", "Manufacturer", false),
                    fieldDef("hsnCode", "HSN Code", false),
                    fieldDef("gstRate", "GST %", false),
                    fieldDef("description", "Description", false),
                    fieldDef("shortDescription", "Short Description", false),
                    fieldDef("dimensions", "Size / Dimensions", false),
                    fieldDef("material", "Material", false),
                    fieldDef("colour", "Colour", false),
                    fieldDef("images", "Image URLs", false),
                    fieldDef("listingStatus", "Listing Status", false),
                    fieldDef("impactDescription", "Impact Description", false),
                    fieldDef("seoTitle", "SEO Title", false),
                    fieldDef("seoDescription", "SEO Description", false),
                    fieldDef("seoKeywords", "SEO Keywords", false),
                    fieldDef("tags", "Tags", false)
            );
            case CATEGORIES -> List.of(
                    fieldDef("name", "Category Name (Identifier)", true),
                    fieldDef("slug", "Slug", false),
                    fieldDef("description", "Description", false),
                    fieldDef("imageUrl", "Image URL", false),
                    fieldDef("active", "Active (true/false)", false)
            );
            case INVENTORY -> List.of(
                    fieldDef("sku", "Product SKU (Identifier)", true),
                    fieldDef("stockQuantity", "New Stock Quantity", true),
                    fieldDef("reason", "Reason (RESTOCK/CORRECTION/RETURN/DAMAGE)", false),
                    fieldDef("note", "Adjustment Note", false)
            );
            case CAMPAIGNS -> List.of(
                    fieldDef("title", "Campaign Title (Identifier)", true),
                    fieldDef("slug", "Slug", false),
                    fieldDef("targetAmount", "Target Amount", true),
                    fieldDef("currentAmount", "Current Raised Amount", false),
                    fieldDef("status", "Status (UPCOMING/ACTIVE/COMPLETED/CANCELLED)", false),
                    fieldDef("startDate", "Start Date (YYYY-MM-DD)", false),
                    fieldDef("endDate", "End Date (YYYY-MM-DD)", false),
                    fieldDef("featured", "Featured (true/false)", false),
                    fieldDef("description", "Description", true)
            );
            case IMPACT_METRICS -> List.of(
                    fieldDef("title", "Metric Title (Identifier)", true),
                    fieldDef("value", "Metric Value", true),
                    fieldDef("unit", "Unit", false),
                    fieldDef("displayOrder", "Display Order", false),
                    fieldDef("active", "Active (true/false)", false),
                    fieldDef("icon", "Icon Name", false),
                    fieldDef("description", "Description / Source", false)
            );
        };
    }

    @Transactional
    public Map<String, Object> processImportWorkbook(byte[] bytes, boolean isXlsx, ImportOptions opts) {
        List<List<String>> rows = isXlsx
                ? XlsxSheetReader.parse(bytes)
                : CsvParser.parse(stripBom(new String(bytes, java.nio.charset.StandardCharsets.UTF_8)));
        return processImportRows(rows, opts);
    }

    @Transactional
    public Map<String, Object> processImport(String csvText, ImportOptions opts) {
        List<List<String>> rows = CsvParser.parse(stripBom(csvText));
        return processImportRows(rows, opts);
    }

    @Transactional
    public Map<String, Object> processImportRows(List<List<String>> rows, ImportOptions opts) {
        if (rows == null || rows.isEmpty()) {
            throw new BadRequestException("Uploaded spreadsheet file is empty");
        }

        int headerIdx = opts.entityType() == ImportJob.EntityType.PRODUCTS ? findHeaderRowIndex(rows) : 0;
        List<String> rawHeaders = rows.get(headerIdx);
        List<String> headers = new ArrayList<>();
        for (String h : rawHeaders) {
            headers.add(cleanHeader(h));
        }

        Map<String, Integer> fieldIndex = new LinkedHashMap<>();
        Map<Integer, String> extraIndex = new LinkedHashMap<>();
        Map<String, String> resolvedMapping = new LinkedHashMap<>();

        for (int i = 0; i < headers.size(); i++) {
            String header = headers.get(i);
            if (header.isEmpty()) continue;

            String mappedField = null;
            if (opts.columnMapping() != null) {
                if (opts.columnMapping().containsKey(header)) {
                    mappedField = opts.columnMapping().get(header);
                } else if (opts.columnMapping().containsKey(String.valueOf(i))) {
                    mappedField = opts.columnMapping().get(String.valueOf(i));
                }
            }
            if (mappedField == null) {
                mappedField = autoDetectField(opts.entityType(), header);
            } else if ("__IGNORE__".equals(mappedField) || mappedField.isBlank()) {
                mappedField = null;
            }

            if (mappedField != null && !fieldIndex.containsKey(mappedField)) {
                fieldIndex.put(mappedField, i);
                resolvedMapping.put(header, mappedField);
            } else if (opts.entityType() == ImportJob.EntityType.PRODUCTS) {
                extraIndex.put(i, header);
            }
        }

        int skuSpanStart = -1;
        int skuSpanEnd = -1;
        String skuPrefix = "AWP_";
        String skuSpanLabel = null;
        boolean horizontalAmazonSection = false;
        if (opts.entityType() == ImportJob.EntityType.PRODUCTS && fieldIndex.containsKey("sku")) {
            skuSpanStart = fieldIndex.get("sku");
            String skuHeader = skuSpanStart < headers.size() ? headers.get(skuSpanStart) : "";
            skuPrefix = detectSkuPrefix(skuHeader);
            boolean allTrailingEmpty = true;
            int end = skuSpanStart + 1;
            while (end < headers.size()) {
                if (!headers.get(end).isEmpty()) {
                    allTrailingEmpty = false;
                    break;
                }
                end++;
            }
            skuSpanEnd = allTrailingEmpty ? Integer.MAX_VALUE : end;
            horizontalAmazonSection = skuSpanEnd > skuSpanStart + 1 || skuHeader.toLowerCase(Locale.ROOT).contains("awp");
            skuSpanLabel = allTrailingEmpty && skuSpanStart < headers.size() - 1
                    ? "Cols " + (skuSpanStart + 1) + "+ under \"" + skuHeader + "\""
                    : (skuSpanStart + 1 == skuSpanEnd
                    ? "Col " + (skuSpanStart + 1) + " (\"" + skuHeader + "\")"
                    : "Cols " + (skuSpanStart + 1) + "-" + skuSpanEnd + " (\"" + skuHeader + "\")");
        }

        // Sheet-wide pre-scan for horizontal Amazon SKU occurrences & serial uniqueness
        Map<Integer, List<String>> rowAmazonSkusMap = new HashMap<>();
        Map<String, List<Integer>> amazonSkuOccurrences = new LinkedHashMap<>();
        Map<String, List<Integer>> serialOccurrences = new LinkedHashMap<>();
        int totalAmazonSkuRefs = 0;

        if (opts.entityType() == ImportJob.EntityType.PRODUCTS && skuSpanStart >= 0) {
            for (int r = headerIdx + 1; r < rows.size(); r++) {
                List<String> row = rows.get(r);
                int rowNumber = r + 1;
                if (row.stream().allMatch(c -> c == null || c.isBlank())) continue;
                if (isTrailingSummaryRow(row, fieldIndex)) continue;

                List<String> extracted = extractHorizontalSkus(row, skuSpanStart, skuSpanEnd, skuPrefix);
                rowAmazonSkusMap.put(r, extracted);
                totalAmazonSkuRefs += extracted.size();
                for (String code : extracted) {
                    amazonSkuOccurrences.computeIfAbsent(code.toLowerCase(Locale.ROOT), k -> new ArrayList<>()).add(rowNumber);
                }
                String serial = cell(row, fieldIndex, "sourceSerialNo");
                if (serial != null) {
                    serialOccurrences.computeIfAbsent(serial.toLowerCase(Locale.ROOT), k -> new ArrayList<>()).add(rowNumber);
                }
            }
        }

        List<Map<String, Object>> previewRows = new ArrayList<>();
        List<RowMessage> errors = new ArrayList<>();
        List<RowMessage> warnings = new ArrayList<>();
        List<Map<String, Object>> ambiguousRecords = new ArrayList<>();
        List<Map<String, Object>> unmatchedRecords = new ArrayList<>();
        List<String> createdCategories = new ArrayList<>();
        List<String> duplicateIdentifiers = new ArrayList<>();

        int totalRows = 0;
        int created = 0;
        int updated = 0;
        int skipped = 0;
        int failed = 0;

        Set<String> seenKeys = new HashSet<>();
        Set<String> usedSlugs = new HashSet<>();
        Map<String, Category> newCategoryCache = new HashMap<>();

        for (int r = headerIdx + 1; r < rows.size(); r++) {
            List<String> row = rows.get(r);
            int rowNumber = r + 1;
            if (row.stream().allMatch(c -> c == null || c.isBlank())) continue;
            if (opts.entityType() == ImportJob.EntityType.PRODUCTS && isTrailingSummaryRow(row, fieldIndex)) continue;

            totalRows++;
            String identifier = "";
            String action = "ERROR";
            String rowMessage = "";
            Map<String, Object> extraPreviewMeta = Map.of();

            try {
                RowOutcome outcome = switch (opts.entityType()) {
                    case PRODUCTS -> handleProductRow(row, rowNumber, fieldIndex, extraIndex, opts,
                            horizontalAmazonSection, rowAmazonSkusMap.getOrDefault(r, List.of()), amazonSkuOccurrences, serialOccurrences,
                            seenKeys, usedSlugs, newCategoryCache, warnings, ambiguousRecords, unmatchedRecords, createdCategories);
                    case CATEGORIES -> handleCategoryRow(row, fieldIndex, opts, seenKeys);
                    case INVENTORY -> handleInventoryRow(row, fieldIndex, opts, seenKeys);
                    case CAMPAIGNS -> handleCampaignRow(row, fieldIndex, opts, seenKeys, usedSlugs);
                    case IMPACT_METRICS -> handleImpactMetricRow(row, fieldIndex, opts, seenKeys);
                };

                identifier = outcome.identifier();
                action = outcome.action();
                rowMessage = outcome.message();
                if (outcome.meta() != null) extraPreviewMeta = outcome.meta();

                switch (action) {
                    case "CREATE" -> created++;
                    case "UPDATE" -> updated++;
                    case "SKIP" -> skipped++;
                }
            } catch (UnmatchedRowException ure) {
                failed++;
                identifier = ure.identifier != null ? ure.identifier : "";
                action = "UNMATCHED";
                rowMessage = ure.getMessage();
                errors.add(new RowMessage(rowNumber, identifier, rowMessage));
                unmatchedRecords.add(conflictEntry(rowNumber, identifier, ure.title, rowMessage));
            } catch (AmbiguousRowException are) {
                failed++;
                identifier = are.identifier != null ? are.identifier : "";
                action = "AMBIGUOUS";
                rowMessage = are.getMessage();
                errors.add(new RowMessage(rowNumber, identifier, rowMessage));
                ambiguousRecords.add(conflictEntry(rowNumber, identifier, are.title, rowMessage));
            } catch (DuplicateRowException dre) {
                failed++;
                identifier = dre.identifier;
                duplicateIdentifiers.add(dre.identifier);
                rowMessage = dre.getMessage();
                errors.add(new RowMessage(rowNumber, identifier, rowMessage));
                ambiguousRecords.add(conflictEntry(rowNumber, identifier, cell(row, fieldIndex, "name"), rowMessage));
            } catch (Exception ex) {
                failed++;
                rowMessage = ex.getMessage();
                errors.add(new RowMessage(rowNumber, identifier, rowMessage));
            }

            if (previewRows.size() < 250) {
                Map<String, Object> pv = new LinkedHashMap<>();
                pv.put("rowNumber", rowNumber);
                pv.put("identifier", identifier);
                pv.put("action", action);
                pv.put("message", rowMessage);
                Map<String, String> values = new LinkedHashMap<>();
                for (Map.Entry<String, Integer> entry : fieldIndex.entrySet()) {
                    String val = cell(row, fieldIndex, entry.getKey());
                    if (val != null) values.put(entry.getKey(), val);
                }
                pv.put("values", values);
                if (!extraPreviewMeta.isEmpty()) {
                    pv.putAll(extraPreviewMeta);
                } else {
                    pv.put("name", cell(row, fieldIndex, "name"));
                    pv.put("category", cell(row, fieldIndex, "category"));
                    pv.put("price", cell(row, fieldIndex, "price"));
                }
                previewRows.add(pv);
            }
        }

        if (opts.dryRun()) {
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
        } else {
            ImportJob.Status jobStatus = failed == 0 ? ImportJob.Status.COMPLETED
                    : (created + updated > 0 ? ImportJob.Status.PARTIAL : ImportJob.Status.FAILED);
            String summaryJson = safeJson(Map.of(
                    "createdCategories", createdCategories,
                    "duplicateIdentifiers", duplicateIdentifiers,
                    "ambiguousCount", ambiguousRecords.size(),
                    "unmatchedCount", unmatchedRecords.size(),
                    "errors", errors.stream().limit(50).toList()
            ));
            importJobRepository.save(ImportJob.builder()
                    .entityType(opts.entityType())
                    .mode(opts.mode())
                    .fileName(StringUtils.hasText(opts.fileName()) ? opts.fileName() : "upload.csv")
                    .totalRows(totalRows)
                    .createdCount(created)
                    .updatedCount(updated)
                    .skippedCount(skipped)
                    .failedCount(failed)
                    .status(jobStatus)
                    .detailsJson(summaryJson)
                    .importedByEmail(opts.actorEmail())
                    .build());

            auditLogService.logCurrentActor("BULK_IMPORT_" + opts.entityType().name(),
                    opts.entityType().name(), null,
                    String.format("Bulk %s import (%s) from %s: total=%d, created=%d, updated=%d, skipped=%d, failed=%d",
                            opts.entityType(), opts.mode(), opts.fileName(), totalRows, created, updated, skipped, failed));
        }

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("dryRun", opts.dryRun());
        response.put("entityType", opts.entityType().name());
        response.put("mode", opts.mode().name());
        response.put("headerRowNumber", headerIdx + 1);
        response.put("headers", headers.stream().filter(h -> !h.isEmpty()).toList());
        response.put("suggestedMapping", resolvedMapping);
        response.put("availableFields", getAvailableFields(opts.entityType()));
        response.put("skuSpanColumns", skuSpanLabel);
        response.put("amazonSkuCount", totalAmazonSkuRefs);
        response.put("totalRows", totalRows);
        response.put("createdCount", created);
        response.put("updatedCount", updated);
        response.put("skippedCount", skipped);
        response.put("failedCount", failed);
        response.put("duplicateIdentifiers", duplicateIdentifiers);
        response.put("ambiguousRecords", ambiguousRecords);
        response.put("unmatchedRecords", unmatchedRecords);
        response.put("createdCategories", createdCategories);
        response.put("previewRows", previewRows);
        response.put("errors", errors);
        response.put("warnings", warnings);
        return response;
    }

    @Transactional(readOnly = true)
    public Page<ImportJob> getImportHistory(String entityTypeStr, int page, int size) {
        PageRequest pageable = PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 100)),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        if (StringUtils.hasText(entityTypeStr)) {
            ImportJob.EntityType et = ImportJob.EntityType.valueOf(entityTypeStr.trim().toUpperCase(Locale.ROOT));
            return importJobRepository.findByEntityTypeOrderByCreatedAtDesc(et, pageable);
        }
        return importJobRepository.findAllByOrderByCreatedAtDesc(pageable);
    }

    @Transactional(readOnly = true)
    public ReportExportService.ReportTable buildExportTable(ImportJob.EntityType entityType) {
        return switch (entityType) {
            case PRODUCTS -> reportExportService.generateReport("products", null, null);
            case INVENTORY -> reportExportService.generateReport("inventory", null, null);
            case CAMPAIGNS -> reportExportService.generateReport("campaigns", null, null);
            case CATEGORIES -> {
                List<Category> cats = categoryRepository.findAllByOrderByNameAsc();
                List<List<String>> rows = cats.stream().map(c -> List.of(
                        String.valueOf(c.getId()),
                        c.getName(),
                        c.getSlug(),
                        c.getDescription() != null ? c.getDescription() : "",
                        String.valueOf(Boolean.TRUE.equals(c.getActive())),
                        String.valueOf(productRepository.countByCategoryId(c.getId()))
                )).toList();
                yield new ReportExportService.ReportTable("Categories Export",
                        List.of("ID", "Name", "Slug", "Description", "Active", "Product Count"), rows,
                        Map.of("count", rows.size()));
            }
            case IMPACT_METRICS -> {
                List<ImpactMetric> metrics = impactMetricRepository.findAll(Sort.by("displayOrder", "id"));
                List<List<String>> rows = metrics.stream().map(m -> List.of(
                        String.valueOf(m.getId()),
                        m.getTitle(),
                        String.valueOf(m.getValue()),
                        m.getUnit() != null ? m.getUnit() : "",
                        String.valueOf(m.getDisplayOrder()),
                        String.valueOf(Boolean.TRUE.equals(m.getActive())),
                        m.getIcon() != null ? m.getIcon() : "",
                        m.getDescription() != null ? m.getDescription() : ""
                )).toList();
                yield new ReportExportService.ReportTable("Impact Metrics Export",
                        List.of("ID", "Title", "Value", "Unit", "Display Order", "Active", "Icon", "Description"), rows,
                        Map.of("count", rows.size()));
            }
        };
    }

    // --------------------------------------------------------- Row handlers

    private record RowOutcome(String identifier, String action, String message, Map<String, Object> meta) {
        RowOutcome(String identifier, String action, String message) {
            this(identifier, action, message, null);
        }
    }

    private static Map<String, Object> conflictEntry(int rowNumber, String identifier, String title, String reason) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("row", rowNumber);
        m.put("sku", identifier != null ? identifier : "");
        m.put("title", title != null ? title : "");
        m.put("reason", reason != null ? reason : "");
        return m;
    }

    private static final class DuplicateRowException extends RuntimeException {
        final String identifier;
        DuplicateRowException(String identifier, String message) {
            super(message);
            this.identifier = identifier;
        }
    }

    private static final class UnmatchedRowException extends RuntimeException {
        final String identifier;
        final String title;
        UnmatchedRowException(String identifier, String title, String message) {
            super(message);
            this.identifier = identifier;
            this.title = title;
        }
    }

    private static final class AmbiguousRowException extends RuntimeException {
        final String identifier;
        final String title;
        AmbiguousRowException(String identifier, String title, String message) {
            super(message);
            this.identifier = identifier;
            this.title = title;
        }
    }

    private RowOutcome handleProductRow(
            List<String> row, int rowNumber, Map<String, Integer> fieldIndex, Map<Integer, String> extraIndex,
            ImportOptions opts, boolean horizontalAmazonSection, List<String> rowAmazonSkus,
            Map<String, List<Integer>> amazonSkuOccurrences, Map<String, List<Integer>> serialOccurrences,
            Set<String> seenKeys, Set<String> usedSlugs, Map<String, Category> newCategoryCache,
            List<RowMessage> warnings, List<Map<String, Object>> ambiguousRecords,
            List<Map<String, Object>> unmatchedRecords, List<String> createdCategories) throws Exception {

        String serial = cell(row, fieldIndex, "sourceSerialNo");
        String name = cell(row, fieldIndex, "name");
        String brand = cell(row, fieldIndex, "brand");
        String listingStatus = cell(row, fieldIndex, "listingStatus");

        // Check consistency between numeric Amazon upload count column and right-hand AWP_XX SKU suffixes
        if (listingStatus != null && listingStatus.matches("^\\d+$")) {
            int expectedCount = Integer.parseInt(listingStatus);
            if (expectedCount > 0 && rowAmazonSkus.size() != expectedCount) {
                String msg = "Upload Status count (" + expectedCount + ") does not match found Amazon SKU suffixes (" + rowAmazonSkus.size() + ")";
                warnings.add(new RowMessage(rowNumber, rowAmazonSkus.isEmpty() ? serial : rowAmazonSkus.get(0), msg));
                ambiguousRecords.add(conflictEntry(rowNumber, String.join(", ", rowAmazonSkus), name, msg));
            }
        }

        // Flag Amazon SKU references that appear on multiple rows across the master sheet
        for (String code : rowAmazonSkus) {
            List<Integer> occ = amazonSkuOccurrences.getOrDefault(code.toLowerCase(Locale.ROOT), List.of());
            if (occ.size() > 1) {
                String msg = "Amazon SKU reference " + code + " appears in multiple rows " + occ;
                warnings.add(new RowMessage(rowNumber, code, msg));
                ambiguousRecords.add(conflictEntry(rowNumber, code, name, msg));
            }
        }

        // 1. Match existing DB product without ever overwriting or conflating identifiers
        Optional<Product> existingOpt = Optional.empty();
        if (!rowAmazonSkus.isEmpty()) {
            Map<Long, Product> matchedById = new LinkedHashMap<>();
            for (String code : rowAmazonSkus) {
                productRepository.findBySku(code).ifPresent(p -> matchedById.put(p.getId(), p));
            }
            if (matchedById.size() > 1) {
                throw new AmbiguousRowException(String.join(", ", rowAmazonSkus), name,
                        "Amazon SKUs in this row match " + matchedById.size() + " distinct existing database products");
            }
            if (matchedById.size() == 1) {
                existingOpt = Optional.of(matchedById.values().iterator().next());
            }
        }

        String serialCandidateSku = serial != null ? deriveSerialSku(serial) : null;
        if (existingOpt.isEmpty() && serialCandidateSku != null) {
            Optional<Product> bySerialSku = productRepository.findBySku(serialCandidateSku);
            if (bySerialSku.isPresent()) {
                Product p = bySerialSku.get();
                boolean compatible = (name != null && p.getName() != null && p.getName().equalsIgnoreCase(name))
                        || (serial.equalsIgnoreCase(p.getSourceSerialNo())
                        && (brand == null || p.getBrand() == null || brand.equalsIgnoreCase(p.getBrand())));
                if (!compatible) {
                    throw new AmbiguousRowException(serialCandidateSku, name,
                            "Serial SKU " + serialCandidateSku + " already belongs to a different product (" + p.getName() + ")");
                }
                existingOpt = Optional.of(p);
            }
        }

        if (existingOpt.isEmpty() && serial != null) {
            List<Product> serialMatches = productRepository.findBySourceSerialNoIgnoreCase(serial).stream()
                    .filter(p -> (name != null && p.getName() != null && p.getName().equalsIgnoreCase(name))
                            || (brand != null && p.getBrand() != null && brand.equalsIgnoreCase(p.getBrand())))
                    .toList();
            if (serialMatches.size() > 1) {
                throw new AmbiguousRowException(serial, name,
                        "Multiple existing products in database match Sl No. " + serial);
            }
            if (serialMatches.size() == 1) {
                existingOpt = Optional.of(serialMatches.get(0));
            }
        }

        existingOpt.ifPresent(entityManager::detach);
        boolean isNew = existingOpt.isEmpty();

        // 2. Determine immutable primary SKU
        String sku;
        if (!isNew) {
            sku = existingOpt.get().getSku(); // Preserve existing DB identifier always
        } else if (!rowAmazonSkus.isEmpty()) {
            if (!horizontalAmazonSection && rowAmazonSkus.size() == 1) {
                sku = rowAmazonSkus.get(0);
            } else {
                sku = pickUniquePrimarySku(rowAmazonSkus, amazonSkuOccurrences, seenKeys);
                if (sku == null) {
                    throw new AmbiguousRowException(String.join(", ", rowAmazonSkus), name,
                            "All Amazon SKU references (" + String.join(", ", rowAmazonSkus) + ") conflict with other rows or existing SKUs");
                }
            }
        } else {
            if (!opts.autoGenerateSkuFromSerial()) {
                throw new UnmatchedRowException(serial != null ? "Sl No. " + serial : null, name,
                        "No Amazon SKU (AWP_XX) in sheet; enable serial SKU fallback or add SKU to import");
            }
            if (serial == null) {
                throw new UnmatchedRowException(null, name, "Missing both Amazon SKU (AWP_XX) and Sl No.");
            }
            List<Integer> sOcc = serialOccurrences.getOrDefault(serial.toLowerCase(Locale.ROOT), List.of());
            if (sOcc.size() > 1) {
                throw new AmbiguousRowException("Sl No. " + serial, name,
                        "Duplicate Sl No. '" + serial + "' across rows " + sOcc + " with no unique Amazon SKU");
            }
            sku = serialCandidateSku;
            String msg = "No Amazon SKU (AWP_XX) in sheet — assigned serial catalog SKU " + sku;
            warnings.add(new RowMessage(rowNumber, sku, msg));
            unmatchedRecords.add(conflictEntry(rowNumber, sku, name, msg));
        }

        if (!seenKeys.add(sku.toLowerCase(Locale.ROOT))) {
            throw new DuplicateRowException(sku, "Duplicate primary SKU in spreadsheet: " + sku);
        }

        if (isNew && opts.mode() == ImportJob.ImportMode.UPDATE_ONLY) {
            return new RowOutcome(sku, "SKIP", "Skipped (UPDATE_ONLY mode: SKU not found)");
        }
        if (!isNew && opts.mode() == ImportJob.ImportMode.INSERT_ONLY) {
            return new RowOutcome(sku, "SKIP", "Skipped (INSERT_ONLY mode: SKU already exists)");
        }

        BigDecimal price = parseMoney(cell(row, fieldIndex, "price"), "price");
        BigDecimal discountPrice = parseMoney(cell(row, fieldIndex, "discountPrice"), "discount price");
        BigDecimal gst = parsePercent(cell(row, fieldIndex, "gstRate"));
        Integer stock = parseInteger(cell(row, fieldIndex, "stockQuantity"));

        String categoryName = cell(row, fieldIndex, "category");
        if (categoryName == null && isNew) {
            if (StringUtils.hasText(opts.defaultCategory())) {
                categoryName = opts.defaultCategory().trim();
            } else if (brand != null) {
                categoryName = brand;
            }
        }

        if (isNew) {
            if (name == null) throw new RowException("Missing product title for new product " + sku);
            if (price == null) throw new RowException("Missing selling price for new product " + sku);
            if (categoryName == null) throw new RowException("Missing category (and no defaultCategory provided) for " + sku);
        }

        Product product = isNew
                ? Product.builder()
                        .sku(sku)
                        .status(Product.Status.ACTIVE)
                        .featured(false)
                        .images(new ArrayList<>())
                        .build()
                : existingOpt.get();

        if (name != null) product.setName(name);
        if (price != null) product.setPrice(price);
        if (discountPrice != null) product.setDiscountPrice(discountPrice);
        if (product.getDiscountPrice() != null && product.getPrice() != null
                && product.getDiscountPrice().compareTo(product.getPrice()) > 0) {
            throw new RowException("Discount price cannot exceed selling price");
        }
        if (gst != null) product.setGstRate(gst);

        setCell(row, fieldIndex, "sourceSerialNo", product::setSourceSerialNo);
        setCell(row, fieldIndex, "brand", product::setBrand);
        setCell(row, fieldIndex, "manufacturer", product::setManufacturer);
        setCell(row, fieldIndex, "hsnCode", product::setHsnCode);
        setCell(row, fieldIndex, "description", product::setDescription);
        setCell(row, fieldIndex, "shortDescription", product::setShortDescription);
        setCell(row, fieldIndex, "dimensions", product::setDimensions);
        setCell(row, fieldIndex, "material", product::setMaterial);
        setCell(row, fieldIndex, "colour", product::setColour);
        setCell(row, fieldIndex, "listingStatus", product::setListingStatus);
        setCell(row, fieldIndex, "impactDescription", product::setImpactDescription);
        setCell(row, fieldIndex, "seoTitle", product::setSeoTitle);
        setCell(row, fieldIndex, "seoDescription", product::setSeoDescription);
        setCell(row, fieldIndex, "seoKeywords", product::setSeoKeywords);
        setCell(row, fieldIndex, "tags", product::setTags);

        // Preserve all horizontal AWP_XX SKU references on the single product record
        if (!rowAmazonSkus.isEmpty()) {
            LinkedHashSet<String> mergedAmazon = new LinkedHashSet<>();
            if (StringUtils.hasText(product.getAmazonSkus())) {
                for (String existingCode : product.getAmazonSkus().split(",")) {
                    String trimmedCode = existingCode.trim();
                    if (!trimmedCode.isEmpty()) mergedAmazon.add(trimmedCode);
                }
            }
            mergedAmazon.addAll(rowAmazonSkus);
            product.setAmazonSkus(String.join(", ", mergedAmazon));
        }

        if (stock != null) {
            if (stock < 0) throw new RowException("Stock quantity cannot be negative");
            product.setStockQuantity(stock);
        } else if (isNew) {
            int fallbackStock = opts.defaultStock() != null && opts.defaultStock() >= 0 ? opts.defaultStock() : 0;
            product.setStockQuantity(fallbackStock);
            if (fallbackStock == 0) {
                warnings.add(new RowMessage(rowNumber, sku, "No stock provided — imported with stock 0 (out of stock)"));
            }
        }

        if (categoryName != null) {
            CatalogueImportResult catTracker = new CatalogueImportResult();
            product.setCategory(catalogueImportService.resolveCategory(categoryName, opts.dryRun(), newCategoryCache, catTracker));
            for (String cc : catTracker.getCreatedCategories()) {
                if (!createdCategories.contains(cc)) createdCategories.add(cc);
            }
        }

        List<String> rawImages = splitImages(cell(row, fieldIndex, "images"));
        List<String> validImages = rawImages.stream().filter(CatalogueImportService::looksLikeImageReference).toList();
        List<String> invalidImages = rawImages.stream().filter(u -> !CatalogueImportService.looksLikeImageReference(u)).toList();
        if (!invalidImages.isEmpty()) {
            warnings.add(new RowMessage(rowNumber, sku, "Non-URL image note ignored for storefront safety: " + invalidImages));
        }
        if (!validImages.isEmpty()) {
            product.getImages().clear();
            int order = 0;
            for (String url : validImages) {
                product.getImages().add(ProductImage.builder().product(product).imageUrl(url)
                        .altText(product.getName()).sortOrder(order++).build());
            }
        }

        Map<String, String> extras = catalogueImportService.readExtras(product.getExtraAttributes());
        if (!extraIndex.isEmpty()) {
            for (Map.Entry<Integer, String> e : extraIndex.entrySet()) {
                String value = e.getKey() < row.size() ? row.get(e.getKey()).trim() : "";
                if (!value.isEmpty()) extras.put(e.getValue(), value);
            }
        }
        if (StringUtils.hasText(product.getAmazonSkus())) {
            extras.put("Amazon SKUs", product.getAmazonSkus());
            extras.put("Amazon SKU Count", String.valueOf(product.getAmazonSkus().split(",").length));
        }
        product.setExtraAttributes(extras.isEmpty() ? null : objectMapper.writeValueAsString(extras));

        if (isNew) {
            product.setSlug(catalogueImportService.uniqueBatchSlug(product.getName(), usedSlugs));
        }
        ProductService.syncStockStatus(product);

        if (!opts.dryRun()) {
            productRepository.save(product);
        }

        String imageStatus = !validImages.isEmpty()
                ? String.join(", ", validImages)
                : (!invalidImages.isEmpty()
                ? "Placeholder (" + invalidImages.get(0) + ")"
                : "Storefront default placeholder");

        Map<String, Object> previewMeta = new LinkedHashMap<>();
        previewMeta.put("name", product.getName());
        previewMeta.put("category", categoryName != null ? categoryName : (product.getCategory() != null ? product.getCategory().getName() : ""));
        previewMeta.put("price", product.getPrice() != null ? product.getPrice().toPlainString() : "");
        previewMeta.put("amazonSkus", rowAmazonSkus);
        previewMeta.put("imageStatus", imageStatus);

        String multiNote = rowAmazonSkus.size() > 1 ? " [" + rowAmazonSkus.size() + " Amazon SKUs grouped on 1 product]" : "";
        return new RowOutcome(sku, isNew ? "CREATE" : "UPDATE",
                (isNew ? "Insert " : "Update ") + product.getName() + multiNote, previewMeta);
    }

    private String pickUniquePrimarySku(List<String> rowSkus, Map<String, List<Integer>> occurrences, Set<String> seenKeys) {
        for (String candidate : rowSkus) {
            String low = candidate.toLowerCase(Locale.ROOT);
            if (occurrences.getOrDefault(low, List.of()).size() == 1
                    && !seenKeys.contains(low)
                    && productRepository.findBySku(candidate).isEmpty()) {
                return candidate;
            }
        }
        return null;
    }

    private static String deriveSerialSku(String serial) {
        String digits = serial.replaceAll("[^0-9]", "");
        if (!digits.isEmpty() && serial.trim().matches("\\d+")) {
            return String.format(Locale.ROOT, "WH-SL-%03d", Integer.parseInt(digits));
        }
        return "WH-SL-" + serial.trim().replaceAll("\\s+", "-").toUpperCase(Locale.ROOT);
    }

    private RowOutcome handleCategoryRow(List<String> row, Map<String, Integer> fieldIndex,
                                         ImportOptions opts, Set<String> seenKeys) {
        String name = cell(row, fieldIndex, "name");
        if (name == null) throw new RowException("Category name is required");
        String slug = cell(row, fieldIndex, "slug");
        if (slug == null) slug = SlugUtil.slugify(name);
        if (slug.isEmpty()) throw new RowException("Category name/slug must contain letters or numbers");
        if (!seenKeys.add(slug.toLowerCase(Locale.ROOT))) {
            throw new DuplicateRowException(slug, "Duplicate category in CSV: " + name);
        }

        Optional<Category> existing = categoryRepository.findBySlug(slug)
                .or(() -> categoryRepository.findByNameIgnoreCase(name));
        existing.ifPresent(entityManager::detach);
        boolean isNew = existing.isEmpty();

        if (isNew && opts.mode() == ImportJob.ImportMode.UPDATE_ONLY) {
            return new RowOutcome(name, "SKIP", "Skipped (UPDATE_ONLY: category does not exist)");
        }
        if (!isNew && opts.mode() == ImportJob.ImportMode.INSERT_ONLY) {
            return new RowOutcome(name, "SKIP", "Skipped (INSERT_ONLY: category already exists)");
        }

        Category c = isNew ? Category.builder().slug(slug).active(true).build() : existing.get();
        c.setName(name);
        setCell(row, fieldIndex, "description", c::setDescription);
        setCell(row, fieldIndex, "imageUrl", c::setImageUrl);
        String activeStr = cell(row, fieldIndex, "active");
        if (activeStr != null) c.setActive(Boolean.parseBoolean(activeStr));

        if (!opts.dryRun()) categoryRepository.save(c);
        return new RowOutcome(name, isNew ? "CREATE" : "UPDATE", isNew ? "Create category" : "Update category");
    }

    private RowOutcome handleInventoryRow(List<String> row, Map<String, Integer> fieldIndex,
                                          ImportOptions opts, Set<String> seenKeys) {
        String sku = cell(row, fieldIndex, "sku");
        if (sku == null) throw new RowException("Product SKU is required");
        if (!seenKeys.add(sku.toLowerCase(Locale.ROOT))) {
            throw new DuplicateRowException(sku, "Duplicate SKU in inventory CSV: " + sku);
        }
        Integer stock = parseInteger(cell(row, fieldIndex, "stockQuantity"));
        if (stock == null || stock < 0) throw new RowException("Valid non-negative Stock Quantity is required");

        Product product = productRepository.findBySku(sku).orElse(null);
        if (product == null) {
            if (opts.mode() == ImportJob.ImportMode.UPDATE_ONLY) {
                return new RowOutcome(sku, "SKIP", "Skipped (SKU not found)");
            }
            throw new RowException("Product not found for SKU: " + sku);
        }
        if (opts.mode() == ImportJob.ImportMode.INSERT_ONLY) {
            return new RowOutcome(sku, "SKIP", "Skipped (INSERT_ONLY does not update existing inventory)");
        }

        String reasonStr = cell(row, fieldIndex, "reason");
        InventoryMovement.Reason reason = InventoryMovement.Reason.CSV_IMPORT;
        if (reasonStr != null) {
            try {
                reason = InventoryMovement.Reason.valueOf(reasonStr.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw new RowException("Invalid inventory reason: " + reasonStr);
            }
        }
        String note = cell(row, fieldIndex, "note");

        if (!opts.dryRun()) {
            int previous = product.getStockQuantity() != null ? product.getStockQuantity() : 0;
            product.setStockQuantity(stock);
            ProductService.syncStockStatus(product);
            Product saved = productRepository.save(product);
            inventoryService.recordMovement(saved, previous, stock - previous, stock, reason,
                    note != null ? note : "Bulk CSV inventory update", opts.actorEmail());
        }
        return new RowOutcome(sku, "UPDATE", "Update stock to " + stock);
    }

    private RowOutcome handleCampaignRow(List<String> row, Map<String, Integer> fieldIndex,
                                         ImportOptions opts, Set<String> seenKeys, Set<String> usedSlugs) {
        String title = cell(row, fieldIndex, "title");
        if (title == null) throw new RowException("Campaign title is required");
        String slug = cell(row, fieldIndex, "slug");
        String key = (slug != null ? slug : title).toLowerCase(Locale.ROOT);
        if (!seenKeys.add(key)) {
            throw new DuplicateRowException(title, "Duplicate campaign in CSV: " + title);
        }

        Optional<Campaign> existing = (slug != null ? campaignRepository.findBySlug(slug) : Optional.<Campaign>empty())
                .or(() -> campaignRepository.findByTitleIgnoreCase(title));
        existing.ifPresent(entityManager::detach);
        boolean isNew = existing.isEmpty();

        if (isNew && opts.mode() == ImportJob.ImportMode.UPDATE_ONLY) {
            return new RowOutcome(title, "SKIP", "Skipped (UPDATE_ONLY: campaign not found)");
        }
        if (!isNew && opts.mode() == ImportJob.ImportMode.INSERT_ONLY) {
            return new RowOutcome(title, "SKIP", "Skipped (INSERT_ONLY: campaign exists)");
        }

        BigDecimal target = parseMoney(cell(row, fieldIndex, "targetAmount"), "target amount");
        BigDecimal current = parseMoney(cell(row, fieldIndex, "currentAmount"), "current amount");
        String desc = cell(row, fieldIndex, "description");
        if (isNew) {
            if (target == null || target.signum() <= 0) throw new RowException("Positive target amount required");
            if (desc == null) throw new RowException("Description required for new campaign");
        }

        Campaign c = existing.orElseGet(() -> Campaign.builder()
                .status(Campaign.Status.ACTIVE)
                .currentAmount(BigDecimal.ZERO)
                .featured(false)
                .build());
        c.setTitle(title);
        if (desc != null) c.setDescription(desc);
        if (target != null) c.setTargetAmount(target);
        if (current != null) c.setCurrentAmount(current);
        String st = cell(row, fieldIndex, "status");
        if (st != null) {
            try {
                c.setStatus(Campaign.Status.valueOf(st.toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                throw new RowException("Invalid campaign status: " + st);
            }
        }
        String sd = cell(row, fieldIndex, "startDate");
        if (sd != null) c.setStartDate(LocalDate.parse(sd));
        String ed = cell(row, fieldIndex, "endDate");
        if (ed != null) c.setEndDate(LocalDate.parse(ed));
        String feat = cell(row, fieldIndex, "featured");
        if (feat != null) c.setFeatured(Boolean.parseBoolean(feat));

        if (isNew) {
            String base = SlugUtil.slugify(slug != null ? slug : title);
            if (base.isEmpty()) base = "campaign";
            String candidate = base;
            int idx = 2;
            while (campaignRepository.findBySlug(candidate).isPresent() || !usedSlugs.add(candidate)) {
                candidate = base + "-" + idx++;
            }
            c.setSlug(candidate);
        }

        if (!opts.dryRun()) campaignRepository.save(c);
        return new RowOutcome(title, isNew ? "CREATE" : "UPDATE", isNew ? "Create campaign" : "Update campaign");
    }

    private RowOutcome handleImpactMetricRow(List<String> row, Map<String, Integer> fieldIndex,
                                             ImportOptions opts, Set<String> seenKeys) {
        String title = cell(row, fieldIndex, "title");
        if (title == null) throw new RowException("Metric title is required");
        if (!seenKeys.add(title.toLowerCase(Locale.ROOT))) {
            throw new DuplicateRowException(title, "Duplicate metric in CSV: " + title);
        }

        Optional<ImpactMetric> existing = impactMetricRepository.findByTitleIgnoreCase(title);
        existing.ifPresent(entityManager::detach);
        boolean isNew = existing.isEmpty();

        if (isNew && opts.mode() == ImportJob.ImportMode.UPDATE_ONLY) {
            return new RowOutcome(title, "SKIP", "Skipped (UPDATE_ONLY: metric not found)");
        }
        if (!isNew && opts.mode() == ImportJob.ImportMode.INSERT_ONLY) {
            return new RowOutcome(title, "SKIP", "Skipped (INSERT_ONLY: metric exists)");
        }

        Integer value = parseInteger(cell(row, fieldIndex, "value"));
        if (isNew && (value == null || value < 0)) throw new RowException("Valid non-negative metric value is required");

        ImpactMetric m = existing.orElseGet(() -> ImpactMetric.builder().displayOrder(0).active(true).build());
        m.setTitle(title);
        if (value != null) m.setValue(value.longValue());
        setCell(row, fieldIndex, "unit", m::setUnit);
        setCell(row, fieldIndex, "icon", m::setIcon);
        setCell(row, fieldIndex, "description", m::setDescription);
        Integer order = parseInteger(cell(row, fieldIndex, "displayOrder"));
        if (order != null) m.setDisplayOrder(order);
        String activeStr = cell(row, fieldIndex, "active");
        if (activeStr != null) m.setActive(Boolean.parseBoolean(activeStr));

        if (!opts.dryRun()) impactMetricRepository.save(m);
        return new RowOutcome(title, isNew ? "CREATE" : "UPDATE", isNew ? "Create impact metric" : "Update impact metric");
    }

    private static String autoDetectField(ImportJob.EntityType entityType, String header) {
        String norm = cleanHeader(header).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        return switch (entityType) {
            case PRODUCTS -> canonicalField(header);
            case CATEGORIES -> switch (norm) {
                case "name", "category", "categoryname" -> "name";
                case "slug" -> "slug";
                case "description", "details" -> "description";
                case "imageurl", "image" -> "imageUrl";
                case "active" -> "active";
                default -> null;
            };
            case INVENTORY -> switch (norm) {
                case "sku", "skucode", "sellersku" -> "sku";
                case "stock", "stockquantity", "newstock", "qty", "quantity" -> "stockQuantity";
                case "reason" -> "reason";
                case "note", "notes" -> "note";
                default -> null;
            };
            case CAMPAIGNS -> switch (norm) {
                case "title", "campaigntitle", "name" -> "title";
                case "slug" -> "slug";
                case "targetamount", "target", "goal" -> "targetAmount";
                case "currentamount", "raised", "raisedamount" -> "currentAmount";
                case "status" -> "status";
                case "startdate" -> "startDate";
                case "enddate" -> "endDate";
                case "featured" -> "featured";
                case "description" -> "description";
                default -> null;
            };
            case IMPACT_METRICS -> switch (norm) {
                case "title", "metrictitle", "name" -> "title";
                case "value", "count", "metricvalue" -> "value";
                case "unit" -> "unit";
                case "displayorder", "order" -> "displayOrder";
                case "active" -> "active";
                case "icon" -> "icon";
                case "description", "source" -> "description";
                default -> null;
            };
        };
    }

    private static void setCell(List<String> row, Map<String, Integer> idx, String field, java.util.function.Consumer<String> setter) {
        String v = cell(row, idx, field);
        if (v != null) setter.accept(v);
    }

    private static Map<String, Object> fieldDef(String field, String label, boolean required) {
        return Map.of("field", field, "label", label, "required", required);
    }

    public Map<String, String> parseMappingJson(String json) {
        if (!StringUtils.hasText(json)) return Map.of();
        try {
            return objectMapper.readValue(json, new TypeReference<LinkedHashMap<String, String>>() {});
        } catch (Exception e) {
            throw new BadRequestException("Invalid column mapping format");
        }
    }

    private String safeJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            return "{}";
        }
    }
}

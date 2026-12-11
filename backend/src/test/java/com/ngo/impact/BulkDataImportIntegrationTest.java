package com.ngo.impact;

import com.fasterxml.jackson.databind.JsonNode;
import com.ngo.impact.support.ApiTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:bulkimporttest;DB_CLOSE_DELAY=-1")
class BulkDataImportIntegrationTest extends ApiTestSupport {

    private static final Path AYUSH_CSV_PATH = Path.of(
            "C:/Users/Rohan/.gemini/antigravity/brain/ae4932f9-0562-43c6-90e7-3fdc09008d99/.user_uploaded/media_1796831716843_839ed27c.csv"
    );

    private Resp bulkUpload(String endpoint, String filename, byte[] bytes, String entityType, String mode,
                            String columnMappingJson, boolean autoSku, String defaultCategory, Integer defaultStock,
                            String token) throws Exception {
        String contentType = filename.toLowerCase().endsWith(".xlsx")
                ? "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                : "text/csv";
        MockMultipartFile file = new MockMultipartFile("file", filename, contentType, bytes);
        MockHttpServletRequestBuilder req = MockMvcRequestBuilders.multipart(endpoint)
                .file(file)
                .param("entityType", entityType)
                .param("mode", mode)
                .param("autoGenerateSkuFromSerial", String.valueOf(autoSku));
        if (columnMappingJson != null) req.param("columnMapping", columnMappingJson);
        if (defaultCategory != null) req.param("defaultCategory", defaultCategory);
        if (defaultStock != null) req.param("defaultStock", String.valueOf(defaultStock));
        return call(req, token, null);
    }

    @Test
    void importsFullAyushWarliMasterSheetMapsHorizontalAmazonSkusDetectsConflictsAndPreservesIds() throws Exception {
        assertThat(Files.exists(AYUSH_CSV_PATH))
                .as("Expected user AYUSH Warli CSV at %s", AYUSH_CSV_PATH)
                .isTrue();
        byte[] csvBytes = Files.readAllBytes(AYUSH_CSV_PATH);
        String admin = adminToken();

        // 1A. Strict Amazon-SKU-only preview (autoGenerateSkuFromSerial=false):
        // Detects 23 products carrying Amazon AWP_XX SKUs (82 total AWP references across right-hand columns)
        // and reports all 178 rows missing Amazon SKUs as UNMATCHED + shared AWP_73 as AMBIGUOUS, with zero DB writes
        Resp strictPreview = bulkUpload("/api/admin/bulk/preview", "ayush.csv", csvBytes,
                "PRODUCTS", "UPSERT", null, false, "Warli Painting", 12, admin);
        assertThat(strictPreview.status()).isEqualTo(200);
        JsonNode strictData = strictPreview.data();
        assertThat(strictData.path("dryRun").asBoolean()).isTrue();
        assertThat(strictData.path("headerRowNumber").asInt()).isEqualTo(3);
        assertThat(strictData.path("totalRows").asInt()).isEqualTo(201);
        assertThat(strictData.path("amazonSkuCount").asInt()).isEqualTo(82);
        assertThat(strictData.path("createdCount").asInt()).isEqualTo(23);
        assertThat(strictData.path("failedCount").asInt()).isEqualTo(178);
        assertThat(strictData.path("unmatchedRecords").size()).isEqualTo(178);
        assertThat(strictData.path("ambiguousRecords").toString()).contains("AWP_73");
        assertThat(get("/api/products?query=AWP_14", null).data().path("totalElements").asInt()).isZero();

        // 1B. Full preview with serial SKU fallback (WH-SL-XXX) for non-Amazon rows
        Resp preview = bulkUpload("/api/admin/bulk/preview", "ayush.csv", csvBytes,
                "PRODUCTS", "UPSERT", null, true, "Warli Painting", 12, admin);
        assertThat(preview.status()).isEqualTo(200);
        JsonNode pData = preview.data();
        assertThat(pData.path("dryRun").asBoolean()).isTrue();
        assertThat(pData.path("totalRows").asInt()).isEqualTo(201);
        assertThat(pData.path("createdCount").asInt()).isEqualTo(201);
        assertThat(pData.path("failedCount").asInt()).isZero();
        assertThat(pData.path("previewRows").size()).isEqualTo(201);
        // Verify preview row #4 (Ear Ring - Bamboo - Prk) shows grouped AWP_XX SKUs + image placeholder status
        JsonNode row4Preview = pData.path("previewRows").get(3);
        assertThat(row4Preview.path("identifier").asText()).isEqualTo("AWP_14");
        assertThat(row4Preview.path("name").asText()).isEqualTo("Ear Ring - Bamboo - Prk");
        assertThat(row4Preview.path("category").asText()).isEqualTo("Warli Painting");
        assertThat(row4Preview.path("amazonSkus").toString()).contains("AWP_14", "AWP_13", "AWP_11", "AWP_10", "AWP_8", "AWP_12");
        assertThat(row4Preview.path("imageStatus").asText()).contains("Placeholder");

        // 2. Commit full master sheet import to database
        Resp exec = bulkUpload("/api/admin/bulk/execute", "ayush.csv", csvBytes,
                "PRODUCTS", "UPSERT", null, true, "Warli Painting", 12, admin);
        assertThat(exec.status()).isEqualTo(200);
        JsonNode eData = exec.data();
        assertThat(eData.path("dryRun").asBoolean()).isFalse();
        assertThat(eData.path("totalRows").asInt()).isEqualTo(201);
        assertThat(eData.path("createdCount").asInt()).isEqualTo(201);
        assertThat(eData.path("failedCount").asInt()).isZero();

        // 3. ImportHistory persisted + AuditLog recorded
        JsonNode history = get("/api/admin/bulk/history?entityType=PRODUCTS", admin).data();
        assertThat(history.path("totalElements").asInt()).isGreaterThanOrEqualTo(1);
        JsonNode job = history.path("content").get(0);
        assertThat(job.path("entityType").asText()).isEqualTo("PRODUCTS");
        assertThat(job.path("createdCount").asInt()).isEqualTo(201);
        assertThat(job.path("status").asText()).isEqualTo("COMPLETED");
        String superAdmin = login("superadmin@ngo.org", "superadmin123");
        assertThat(get("/api/admin/audit-logs?action=BULK_IMPORT_PRODUCTS", superAdmin).data().path("totalElements").asInt())
                .isGreaterThanOrEqualTo(1);

        // 4. Verify horizontal Amazon SKU grouping & AWP_XX preservation:
        // Row 4: 6 numeric suffixes -> ONE product record with primary SKU AWP_14 & all 6 in amazonSkus
        JsonNode earRingPage = get("/api/products?query=AWP_13", null).data();
        assertThat(earRingPage.path("totalElements").asInt()).isEqualTo(1);
        JsonNode earRing = earRingPage.path("content").get(0);
        assertThat(earRing.path("sku").asText()).isEqualTo("AWP_14");
        assertThat(earRing.path("name").asText()).isEqualTo("Ear Ring - Bamboo - Prk");
        assertThat(earRing.path("amazonSkus").asText()).isEqualTo("AWP_14, AWP_13, AWP_11, AWP_10, AWP_8, AWP_12");
        assertThat(earRing.path("extraAttributes").path("Amazon SKU Count").asText()).isEqualTo("6");

        // Row 132: Terracotta Pot -> 1 product record grouping all 22 Amazon SKUs
        JsonNode terracotta = get("/api/products?query=AWP_49", null).data();
        assertThat(terracotta.path("totalElements").asInt()).isEqualTo(1);
        assertThat(terracotta.path("content").get(0).path("sku").asText()).isEqualTo("AWP_33");
        assertThat(terracotta.path("content").get(0).path("extraAttributes").path("Amazon SKU Count").asText()).isEqualTo("22");

        // Row 15: single Amazon SKU 74 -> AWP_74
        assertThat(get("/api/products?query=AWP_74", null).data().path("content").get(0).path("name").asText())
                .isEqualTo("Tray - Bamboo - Tribal Handicraft");

        // Row 1: no Amazon SKU -> non-colliding serial fallback WH-SL-001 + empty imageUrls for placeholder fallback
        JsonNode boatPage = get("/api/products?query=WH-SL-001", null).data();
        assertThat(boatPage.path("totalElements").asInt()).isEqualTo(1);
        JsonNode boat = boatPage.path("content").get(0);
        assertThat(boat.path("name").asText()).isEqualTo("Boat Model - Bamboo - Tribal Handicraft");
        assertThat(boat.path("price").decimalValue()).isEqualByComparingTo("2099");
        assertThat(boat.path("stockQuantity").asInt()).isEqualTo(12);
        assertThat(boat.path("status").asText()).isEqualTo("ACTIVE");
        assertThat(boat.path("dimensions").asText()).isEqualTo("18x14x3");
        assertThat(boat.path("material").asText()).isEqualTo("Bamboo");
        assertThat(boat.path("hsnCode").asText()).isEqualTo("9701");
        assertThat(boat.path("gstRate").decimalValue()).isEqualByComparingTo("12");
        assertThat(boat.path("categoryName").asText()).isEqualTo("Warli Painting");
        assertThat(boat.path("imageUrls")).isEmpty();

        // Verify escaped quote dimension row 192 & final row 201
        JsonNode keyHolder = get("/api/products?query=WH-SL-192", null).data().path("content").get(0);
        assertThat(keyHolder.path("dimensions").asText()).isEqualTo("8X4X4\"");
        JsonNode boru = get("/api/products?query=WH-SL-201", null).data().path("content").get(0);
        assertThat(boru.path("name").asText()).isEqualTo("Boru Painting - Tribal handicrafts");

        // 5. Idempotent re-import updates all 201 records cleanly with 0 duplicates and 0 identifier overwrites
        Resp reimport = bulkUpload("/api/admin/bulk/execute", "ayush.csv", csvBytes,
                "PRODUCTS", "UPSERT", null, true, "Warli Painting", 12, admin);
        assertThat(reimport.status()).isEqualTo(200);
        assertThat(reimport.data().path("createdCount").asInt()).isZero();
        assertThat(reimport.data().path("updatedCount").asInt()).isEqualTo(201);
        assertThat(reimport.data().path("failedCount").asInt()).isZero();
    }

    @Test
    void supportsNativeXlsxUploadAndFlagsConflictingAmazonSkusAsAmbiguous() throws Exception {
        String admin = adminToken();

        byte[] xlsxBytes = buildMinimalXlsx(List.of(
                List.of("AYUSH Warli Painting Master Sheet"),
                List.of("Sl No.", "Brand Name", "Product Title", "Selling Price", "Product Discription",
                        "Amazone Upload\nStatus #1", "SKU Marked at Amazone (AWP_XX)", "", "", ""),
                List.of("501", "Warli Painting", "Bamboo Studio Earring", "249", "Handmade bamboo", "4", "801", "802", "803", "804"),
                List.of("502", "Warli Painting", "Conflict Item One", "399", "First owner of 999", "1", "999"),
                List.of("503", "Warli Painting", "Conflict Item Two", "499", "Second owner of 999", "1", "999")
        ));

        Resp xlsxRes = bulkUpload("/api/admin/bulk/execute", "warli-master.xlsx", xlsxBytes,
                "PRODUCTS", "UPSERT", null, false, "Warli Painting", 10, admin);
        assertThat(xlsxRes.status()).isEqualTo(200);
        JsonNode d = xlsxRes.data();
        assertThat(d.path("headerRowNumber").asInt()).isEqualTo(2);
        assertThat(d.path("createdCount").asInt()).isEqualTo(1);
        // Both conflicting sole-999 rows are rejected as AMBIGUOUS instead of creating duplicates or guessing
        assertThat(d.path("failedCount").asInt()).isEqualTo(2);
        assertThat(d.path("ambiguousRecords").toString()).contains("AWP_999");

        JsonNode earringPage = get("/api/products?query=AWP_803", null).data();
        assertThat(earringPage.path("totalElements").asInt()).isEqualTo(1);
        JsonNode earring = earringPage.path("content").get(0);
        assertThat(earring.path("sku").asText()).isEqualTo("AWP_801");
        assertThat(earring.path("amazonSkus").asText()).isEqualTo("AWP_801, AWP_802, AWP_803, AWP_804");
        assertThat(get("/api/products?query=AWP_999", null).data().path("totalElements").asInt()).isZero();
    }

    private static byte[] buildMinimalXlsx(List<List<String>> rows) throws Exception {
        StringBuilder sheet = new StringBuilder();
        sheet.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>")
                .append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>");
        for (int r = 0; r < rows.size(); r++) {
            int rowNum = r + 1;
            sheet.append("<row r=\"").append(rowNum).append("\">");
            List<String> cols = rows.get(r);
            for (int c = 0; c < cols.size(); c++) {
                String val = cols.get(c);
                if (val == null || val.isEmpty()) continue;
                String ref = colLetters(c) + rowNum;
                if (val.matches("^\\d+$")) {
                    sheet.append("<c r=\"").append(ref).append("\"><v>").append(val).append("</v></c>");
                } else {
                    String escaped = val.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
                    sheet.append("<c r=\"").append(ref).append("\" t=\"inlineStr\"><is><t>")
                            .append(escaped).append("</t></is></c>");
                }
            }
            sheet.append("</row>");
        }
        sheet.append("</sheetData></worksheet>");

        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(bos)) {
            writeZip(zos, "[Content_Types].xml",
                    "<?xml version=\"1.0\" encoding=\"UTF-8\"?><Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                            + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                            + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                            + "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"
                            + "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
                            + "</Types>");
            writeZip(zos, "_rels/.rels",
                    "<?xml version=\"1.0\" encoding=\"UTF-8\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                            + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>");
            writeZip(zos, "xl/workbook.xml",
                    "<?xml version=\"1.0\" encoding=\"UTF-8\"?><workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
                            + "<sheets><sheet name=\"Products\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>");
            writeZip(zos, "xl/_rels/workbook.xml.rels",
                    "<?xml version=\"1.0\" encoding=\"UTF-8\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                            + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/></Relationships>");
            writeZip(zos, "xl/worksheets/sheet1.xml", sheet.toString());
        }
        return bos.toByteArray();
    }

    private static void writeZip(ZipOutputStream zos, String name, String content) throws Exception {
        zos.putNextEntry(new ZipEntry(name));
        zos.write(content.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }

    private static String colLetters(int idx) {
        StringBuilder sb = new StringBuilder();
        int n = idx;
        while (n >= 0) {
            sb.insert(0, (char) ('A' + (n % 26)));
            n = (n / 26) - 1;
        }
        return sb.toString();
    }

    @Test
    void supportsInsertOnlyUpdateOnlyUpsertDuplicateDetectionAndStrictValidation() throws Exception {
        String admin = adminToken();

        String initialCsv = "SKU,Product Title,Category,Selling Price,Stock,Material\n"
                + "BLK-101,Warli Cotton Pouch,Warli Craft,350,15,Cotton\n"
                + "BLK-102,Bad Price Item,Warli Craft,-10,5,Wood\n"
                + "BLK-101,Duplicate Row In Csv,Warli Craft,400,5,Wood\n";

        Resp first = bulkUpload("/api/admin/bulk/execute", "init.csv", initialCsv.getBytes(StandardCharsets.UTF_8),
                "PRODUCTS", "INSERT_ONLY", null, false, null, null, admin);
        assertThat(first.status()).isEqualTo(200);
        assertThat(first.data().path("createdCount").asInt()).isEqualTo(1);
        assertThat(first.data().path("failedCount").asInt()).isEqualTo(2);
        assertThat(first.data().path("duplicateIdentifiers").toString()).contains("BLK-101");

        // INSERT_ONLY skips existing SKU without altering price
        String insertOnlyCsv = "SKU,Product Title,Category,Selling Price,Stock,Material\n"
                + "BLK-101,Warli Cotton Pouch,Warli Craft,999,99,Silk\n"
                + "BLK-103,Warli Keychain,Warli Craft,120,25,Wood\n";
        Resp ins = bulkUpload("/api/admin/bulk/execute", "ins.csv", insertOnlyCsv.getBytes(StandardCharsets.UTF_8),
                "PRODUCTS", "INSERT_ONLY", null, false, null, null, admin);
        assertThat(ins.data().path("createdCount").asInt()).isEqualTo(1);
        assertThat(ins.data().path("skippedCount").asInt()).isEqualTo(1);
        JsonNode p101 = get("/api/admin/products?query=BLK-101", admin).data().path("content").get(0);
        assertThat(p101.path("price").decimalValue()).isEqualByComparingTo("350");

        // UPDATE_ONLY updates existing & skips unknown, and UPSERT blank cells do not wipe existing fields
        String updateOnlyCsv = "SKU,Product Title,Category,Selling Price,Stock,Material\n"
                + "BLK-101,,,420,,\n"
                + "BLK-999,Unknown Skip Item,Warli Craft,500,5,Wood\n";
        Resp upd = bulkUpload("/api/admin/bulk/execute", "upd.csv", updateOnlyCsv.getBytes(StandardCharsets.UTF_8),
                "PRODUCTS", "UPDATE_ONLY", null, false, null, null, admin);
        assertThat(upd.data().path("updatedCount").asInt()).isEqualTo(1);
        assertThat(upd.data().path("skippedCount").asInt()).isEqualTo(1);
        JsonNode updatedP101 = get("/api/admin/products?query=BLK-101", admin).data().path("content").get(0);
        assertThat(updatedP101.path("price").decimalValue()).isEqualByComparingTo("420");
        assertThat(updatedP101.path("material").asText()).isEqualTo("Cotton");
        assertThat(updatedP101.path("stockQuantity").asInt()).isEqualTo(15);
    }

    @Test
    void importsCategoriesInventoryCampaignsImpactMetricsExportsCsvXlsxAndEnforcesRbac() throws Exception {
        String admin = adminToken();

        // Categories import
        String catCsv = "Name,Slug,Description,Active\n"
                + "Tribal Terracotta,tribal-terracotta,Earthenware pottery,true\n";
        Resp catRes = bulkUpload("/api/admin/bulk/execute", "cats.csv", catCsv.getBytes(StandardCharsets.UTF_8),
                "CATEGORIES", "UPSERT", null, false, null, null, admin);
        assertThat(catRes.status()).isEqualTo(200);
        assertThat(catRes.data().path("createdCount").asInt()).isEqualTo(1);

        // Seed product then update inventory via bulk INVENTORY import
        String prodCsv = "SKU,Product Title,Category,Selling Price,Stock\nINV-CSV-1,Terracotta Lamp,Tribal Terracotta,499,5\n";
        bulkUpload("/api/admin/bulk/execute", "p.csv", prodCsv.getBytes(StandardCharsets.UTF_8),
                "PRODUCTS", "UPSERT", null, false, null, null, admin);

        String invCsv = "SKU,Stock,Reason,Note\nINV-CSV-1,40,RESTOCK,Batch restock via CSV\n";
        Resp invRes = bulkUpload("/api/admin/bulk/execute", "inv.csv", invCsv.getBytes(StandardCharsets.UTF_8),
                "INVENTORY", "UPDATE_ONLY", null, false, null, null, admin);
        assertThat(invRes.status()).isEqualTo(200);
        assertThat(invRes.data().path("updatedCount").asInt()).isEqualTo(1);
        JsonNode lamp = get("/api/admin/products?query=INV-CSV-1", admin).data().path("content").get(0);
        assertThat(lamp.path("stockQuantity").asInt()).isEqualTo(40);

        // Campaigns import
        String campCsv = "Title,Target Amount,Current Amount,Status,Description\n"
                + "Winter Kiln Support,150000,25000,ACTIVE,Solar kiln upgrades\n";
        Resp campRes = bulkUpload("/api/admin/bulk/execute", "camp.csv", campCsv.getBytes(StandardCharsets.UTF_8),
                "CAMPAIGNS", "UPSERT", null, false, null, null, admin);
        assertThat(campRes.status()).isEqualTo(200);
        assertThat(campRes.data().path("createdCount").asInt()).isEqualTo(1);

        // Impact Metrics import using custom column mapping JSON
        String metricCsv = "Metric Label,Total Count,Measurement,Order No,Visible\n"
                + "Pottery Kilns Built,28,Kilns,5,true\n";
        String customMapping = "{\"Metric Label\":\"title\",\"Total Count\":\"value\",\"Measurement\":\"unit\",\"Order No\":\"displayOrder\",\"Visible\":\"active\"}";
        Resp metRes = bulkUpload("/api/admin/bulk/execute", "metrics.csv", metricCsv.getBytes(StandardCharsets.UTF_8),
                "IMPACT_METRICS", "UPSERT", customMapping, false, null, null, admin);
        assertThat(metRes.status()).isEqualTo(200);
        assertThat(metRes.data().path("createdCount").asInt()).isEqualTo(1);

        // Template & Export CSV + Excel XLSX
        MvcResult tplRes = mvc.perform(MockMvcRequestBuilders.get("/api/admin/bulk/templates/PRODUCTS")
                .header("Authorization", "Bearer " + admin)).andReturn();
        assertThat(tplRes.getResponse().getStatus()).isEqualTo(200);
        assertThat(tplRes.getResponse().getContentAsString()).contains("SKU,Product Title");

        MvcResult csvExport = mvc.perform(MockMvcRequestBuilders.get("/api/admin/bulk/export/PRODUCTS?format=csv")
                .header("Authorization", "Bearer " + admin)).andReturn();
        assertThat(csvExport.getResponse().getStatus()).isEqualTo(200);
        assertThat(csvExport.getResponse().getContentAsString()).contains("INV-CSV-1");

        MvcResult xlsxExport = mvc.perform(MockMvcRequestBuilders.get("/api/admin/bulk/export/PRODUCTS?format=xlsx")
                .header("Authorization", "Bearer " + admin)).andReturn();
        assertThat(xlsxExport.getResponse().getStatus()).isEqualTo(200);
        byte[] xlsxBytes = xlsxExport.getResponse().getContentAsByteArray();
        assertThat(xlsxBytes.length).isGreaterThan(100);
        assertThat(xlsxBytes[0]).isEqualTo((byte) 'P');
        assertThat(xlsxBytes[1]).isEqualTo((byte) 'K');

        // RBAC enforcement: Customer & Dispatcher blocked; Inventory Manager allowed catalog but blocked from Campaigns
        String cust = newCustomer();
        String invMgr = login("inventory@ngo.org", "inventory123");
        String dispatcher = login("dispatcher@ngo.org", "dispatcher123");

        assertThat(bulkUpload("/api/admin/bulk/preview", "p.csv", prodCsv.getBytes(StandardCharsets.UTF_8),
                "PRODUCTS", "UPSERT", null, false, null, null, cust).status()).isEqualTo(403);
        assertThat(bulkUpload("/api/admin/bulk/preview", "camp.csv", campCsv.getBytes(StandardCharsets.UTF_8),
                "CAMPAIGNS", "UPSERT", null, false, null, null, invMgr).status()).isEqualTo(403);
        assertThat(bulkUpload("/api/admin/bulk/preview", "p.csv", prodCsv.getBytes(StandardCharsets.UTF_8),
                "PRODUCTS", "UPSERT", null, false, null, null, invMgr).status()).isEqualTo(200);
        assertThat(bulkUpload("/api/admin/bulk/preview", "p.csv", prodCsv.getBytes(StandardCharsets.UTF_8),
                "PRODUCTS", "UPSERT", null, false, null, null, dispatcher).status()).isEqualTo(403);
    }
}

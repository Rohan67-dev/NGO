package com.ngo.impact.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ngo.impact.dto.CatalogueImportResult;
import com.ngo.impact.dto.CatalogueImportResult.RowMessage;
import com.ngo.impact.entity.Category;
import com.ngo.impact.entity.Product;
import com.ngo.impact.entity.ProductImage;
import com.ngo.impact.exception.BadRequestException;
import com.ngo.impact.repository.CategoryRepository;
import com.ngo.impact.repository.ProductRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.*;

/**
 * Repeatable, non-destructive catalogue import.
 * <ul>
 *   <li>Automatically locates the spreadsheet header row (skipping leading title/summary rows).</li>
 *   <li>Rows are matched on SKU. Existing products are updated; blank cells never overwrite stored values.</li>
 *   <li>Only valid image URLs/paths are stored as ProductImages so placeholder text never breaks storefront images.</li>
 *   <li>Columns without a dedicated field are preserved verbatim in {@code extraAttributes}.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CatalogueImportService {

    /** Canonical field -> accepted header spellings (compared after lower-casing and stripping non-alphanumerics). */
    static final Map<String, List<String>> HEADER_ALIASES = new LinkedHashMap<>();

    static {
        HEADER_ALIASES.put("sku", List.of("sku", "skucode", "skuid", "sellersku", "skumarkedatamazoneawpxx", "skumarkedatamazonawpxx", "amazonsku", "amazonesku", "amazonskuref"));
        HEADER_ALIASES.put("name", List.of("producttitle", "title", "productname", "name", "itemname"));
        HEADER_ALIASES.put("sourceSerialNo", List.of("srno", "sno", "serialno", "serialnumber", "slno", "sr", "srnumber"));
        HEADER_ALIASES.put("brand", List.of("brand", "brandname"));
        HEADER_ALIASES.put("manufacturer", List.of("manufacturer", "manufacturername", "manufacturedby"));
        HEADER_ALIASES.put("hsnCode", List.of("hsn", "hsncode", "hsnsac"));
        HEADER_ALIASES.put("gstRate", List.of("gst", "gstrate", "gstpercent", "gstpercentage", "taxrate"));
        HEADER_ALIASES.put("price", List.of("sellingprice", "price", "mrp", "sp", "saleprice"));
        HEADER_ALIASES.put("discountPrice", List.of("discountprice", "offerprice", "discountedprice"));
        HEADER_ALIASES.put("description", List.of("description", "productdescription", "productdiscription", "details"));
        HEADER_ALIASES.put("shortDescription", List.of("shortdescription", "summary"));
        HEADER_ALIASES.put("dimensions", List.of("size", "dimensions", "dimension", "sizedimensions", "lengthinches", "length"));
        HEADER_ALIASES.put("material", List.of("material", "materials", "materialspecificationmaterials"));
        HEADER_ALIASES.put("colour", List.of("colour", "color", "colouroption", "coloroption", "colours", "colors", "homecoloroptionmulticolor"));
        HEADER_ALIASES.put("images", List.of("image", "images", "imageurl", "imageurls", "imagelink", "imagelinks", "productimage", "photo", "attacheproductoneimagetoidetify", "productpagetoidentify"));
        HEADER_ALIASES.put("listingStatus", List.of("listingstatus", "uploadstatus", "marketplacestatus", "uploaded", "listed", "amazoneuploadstatus1", "amazonuploadstatus1", "amazoneuploadstatus", "amazonuploadstatus"));
        HEADER_ALIASES.put("category", List.of("category", "categoryname", "producttype"));
        HEADER_ALIASES.put("stockQuantity", List.of("stock", "stockquantity", "quantity", "qty", "inventory", "availablequantity"));
        HEADER_ALIASES.put("impactDescription", List.of("impactdescription", "impact"));
        HEADER_ALIASES.put("seoTitle", List.of("seotitle", "metatitle"));
        HEADER_ALIASES.put("seoDescription", List.of("seodescription", "metadescription"));
        HEADER_ALIASES.put("seoKeywords", List.of("seokeywords", "keywords"));
        HEADER_ALIASES.put("tags", List.of("tags", "producttags"));
    }

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final ProductService productService;
    private final ObjectMapper objectMapper;
    private final EntityManager entityManager;

    @Transactional
    public CatalogueImportResult importCsv(String csv, boolean dryRun) {
        return importCsv(csv, dryRun, false, null);
    }

    @Transactional
    public CatalogueImportResult importCsv(String csv, boolean dryRun, boolean autoGenerateSkuFromSerial, String defaultCategory) {
        List<List<String>> rows = CsvParser.parse(stripBom(csv));
        if (rows.isEmpty()) {
            throw new BadRequestException("The CSV file has no header row");
        }

        int headerIdx = findHeaderRowIndex(rows);
        List<String> headers = rows.get(headerIdx);
        Map<String, Integer> fieldIndex = new HashMap<>();
        Map<Integer, String> extraIndex = new LinkedHashMap<>();
        CatalogueImportResult result = CatalogueImportResult.builder().dryRun(dryRun).build();

        for (int i = 0; i < headers.size(); i++) {
            String header = cleanHeader(headers.get(i));
            if (header.isEmpty()) continue;
            String field = canonicalField(header);
            if (field != null && !fieldIndex.containsKey(field)) {
                fieldIndex.put(field, i);
                result.getMappedColumns().add(header + " -> " + field);
            } else {
                extraIndex.put(i, header);
                result.getExtraColumns().add(header);
            }
        }
        if (!fieldIndex.containsKey("sku")) {
            throw new BadRequestException("The CSV must have a SKU column (accepted headers: SKU, SKU Code, Seller SKU)");
        }

        int skuCol = fieldIndex.get("sku");
        String skuHeader = cleanHeader(headers.get(skuCol));
        String skuPrefix = detectSkuPrefix(skuHeader);
        boolean allTrailingEmpty = true;
        int skuSpanEnd = skuCol + 1;
        while (skuSpanEnd < headers.size()) {
            if (!cleanHeader(headers.get(skuSpanEnd)).isEmpty()) {
                allTrailingEmpty = false;
                break;
            }
            skuSpanEnd++;
        }
        if (allTrailingEmpty) skuSpanEnd = Integer.MAX_VALUE;

        Set<String> seenSkus = new HashSet<>();
        Set<String> usedSlugs = new HashSet<>();
        Map<String, Category> newCategories = new HashMap<>();

        for (int r = headerIdx + 1; r < rows.size(); r++) {
            List<String> row = rows.get(r);
            int rowNumber = r + 1;
            if (row.stream().allMatch(c -> c == null || c.isBlank())) continue;
            if (isTrailingSummaryRow(row, fieldIndex)) continue;

            result.setTotalRows(result.getTotalRows() + 1);
            List<String> horizontalSkus = extractHorizontalSkus(row, skuCol, skuSpanEnd, skuPrefix);
            String sku = horizontalSkus.isEmpty() ? null : horizontalSkus.get(0);
            String serial = cell(row, fieldIndex, "sourceSerialNo");
            if (sku == null && autoGenerateSkuFromSerial && serial != null) {
                String digits = serial.replaceAll("[^0-9]", "");
                sku = digits.isEmpty() && serial.trim().matches("\\d+")
                        ? "WH-SL-" + serial.trim()
                        : (!digits.isEmpty() && serial.trim().matches("\\d+")
                        ? String.format(Locale.ROOT, "WH-SL-%03d", Integer.parseInt(digits))
                        : "WH-SL-" + serial.trim().replaceAll("\\s+", "-").toUpperCase(Locale.ROOT));
            }
            try {
                if (sku == null) {
                    throw new RowException("Missing SKU");
                }
                if (!seenSkus.add(sku.toLowerCase(Locale.ROOT))) {
                    throw new RowException("Duplicate SKU in this file (first occurrence was imported)");
                }

                Optional<Product> existingOpt = productRepository.findBySku(sku);
                existingOpt.ifPresent(entityManager::detach);
                boolean isNew = existingOpt.isEmpty();
                final String resolvedSku = sku;
                Product product = isNew
                        ? Product.builder()
                                .sku(resolvedSku)
                                .status(Product.Status.ACTIVE)
                                .featured(false)
                                .images(new ArrayList<>())
                                .build()
                        : existingOpt.get();

                String name = cell(row, fieldIndex, "name");
                BigDecimal price = parseMoney(cell(row, fieldIndex, "price"), "price");
                BigDecimal discountPrice = parseMoney(cell(row, fieldIndex, "discountPrice"), "discount price");
                BigDecimal gst = parsePercent(cell(row, fieldIndex, "gstRate"));
                Integer stock = parseInteger(cell(row, fieldIndex, "stockQuantity"));
                String categoryName = cell(row, fieldIndex, "category");
                if (categoryName == null && isNew) {
                    if (StringUtils.hasText(defaultCategory)) categoryName = defaultCategory.trim();
                    else if (cell(row, fieldIndex, "brand") != null) categoryName = cell(row, fieldIndex, "brand");
                }

                if (isNew) {
                    if (name == null) throw new RowException("Missing product title for a new product");
                    if (price == null) throw new RowException("Missing selling price for a new product");
                    if (categoryName == null) throw new RowException("Missing category for a new product");
                }

                if (name != null) product.setName(name);
                if (price != null) product.setPrice(price);
                if (discountPrice != null) product.setDiscountPrice(discountPrice);
                if (product.getDiscountPrice() != null && product.getPrice() != null
                        && product.getDiscountPrice().compareTo(product.getPrice()) > 0) {
                    throw new RowException("Discount price is higher than the selling price");
                }
                if (gst != null) product.setGstRate(gst);
                setIfPresent(row, fieldIndex, "sourceSerialNo", product::setSourceSerialNo);
                setIfPresent(row, fieldIndex, "brand", product::setBrand);
                setIfPresent(row, fieldIndex, "manufacturer", product::setManufacturer);
                setIfPresent(row, fieldIndex, "hsnCode", product::setHsnCode);
                setIfPresent(row, fieldIndex, "description", product::setDescription);
                setIfPresent(row, fieldIndex, "shortDescription", product::setShortDescription);
                setIfPresent(row, fieldIndex, "dimensions", product::setDimensions);
                setIfPresent(row, fieldIndex, "material", product::setMaterial);
                setIfPresent(row, fieldIndex, "colour", product::setColour);
                setIfPresent(row, fieldIndex, "listingStatus", product::setListingStatus);
                setIfPresent(row, fieldIndex, "impactDescription", product::setImpactDescription);
                setIfPresent(row, fieldIndex, "seoTitle", product::setSeoTitle);
                setIfPresent(row, fieldIndex, "seoDescription", product::setSeoDescription);
                setIfPresent(row, fieldIndex, "seoKeywords", product::setSeoKeywords);
                setIfPresent(row, fieldIndex, "tags", product::setTags);
                if (!horizontalSkus.isEmpty()) {
                    product.setAmazonSkus(String.join(", ", horizontalSkus));
                }

                if (stock != null) {
                    if (stock < 0) throw new RowException("Stock cannot be negative");
                    product.setStockQuantity(stock);
                } else if (isNew) {
                    product.setStockQuantity(0);
                    result.getWarnings().add(new RowMessage(rowNumber, sku,
                            "No stock quantity in the file - imported with stock 0 (shown as out of stock) until inventory is entered"));
                }

                if (categoryName != null) {
                    product.setCategory(resolveCategory(categoryName, dryRun, newCategories, result));
                }

                List<String> rawImages = splitImages(cell(row, fieldIndex, "images"));
                List<String> validImages = rawImages.stream().filter(CatalogueImportService::looksLikeImageReference).toList();
                List<String> invalidImages = rawImages.stream().filter(u -> !looksLikeImageReference(u)).toList();
                if (!invalidImages.isEmpty()) {
                    result.getWarnings().add(new RowMessage(rowNumber, sku,
                            "Non-URL image reference ignored for storefront safety: " + invalidImages));
                }
                if (!validImages.isEmpty()) {
                    product.getImages().clear();
                    int order = 0;
                    for (String url : validImages) {
                        product.getImages().add(ProductImage.builder().product(product).imageUrl(url)
                                .altText(product.getName()).sortOrder(order++).build());
                    }
                } else if (isNew) {
                    result.getWarnings().add(new RowMessage(rowNumber, sku, "No valid product image URL in the file (storefront uses placeholder)"));
                }

                if (!extraIndex.isEmpty()) {
                    Map<String, String> extras = readExtras(product.getExtraAttributes());
                    for (Map.Entry<Integer, String> e : extraIndex.entrySet()) {
                        String value = e.getKey() < row.size() ? row.get(e.getKey()).trim() : "";
                        if (!value.isEmpty()) extras.put(e.getValue(), value);
                    }
                    product.setExtraAttributes(extras.isEmpty() ? null : objectMapper.writeValueAsString(extras));
                }

                if (isNew) {
                    product.setSlug(uniqueBatchSlug(product.getName(), usedSlugs));
                }
                ProductService.syncStockStatus(product);

                if (!dryRun) {
                    productRepository.save(product);
                }
                if (isNew) result.setCreated(result.getCreated() + 1);
                else result.setUpdated(result.getUpdated() + 1);
            } catch (RowException | JsonProcessingException e) {
                result.setFailed(result.getFailed() + 1);
                result.getErrors().add(new RowMessage(rowNumber, sku, e.getMessage()));
            }
        }

        if (dryRun) {
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
        }
        log.info("Catalogue import (dryRun={}): {} rows, {} created, {} updated, {} failed",
                dryRun, result.getTotalRows(), result.getCreated(), result.getUpdated(), result.getFailed());
        return result;
    }

    public String exportCsv() {
        List<String> header = List.of("Sr No", "SKU", "Product Title", "Category", "Brand", "Manufacturer", "HSN Code",
                "GST", "Selling Price", "Discount Price", "Stock", "Status", "Description", "Size", "Material",
                "Colour", "Images", "Listing Status", "Impact Description");
        StringBuilder sb = new StringBuilder();
        sb.append(CsvParser.toLine(header));
        for (Product p : productRepository.findAll()) {
            sb.append(CsvParser.toLine(Arrays.asList(
                    p.getSourceSerialNo(), p.getSku(), p.getName(), p.getCategory().getName(), p.getBrand(),
                    p.getManufacturer(), p.getHsnCode(), str(p.getGstRate()), str(p.getPrice()), str(p.getDiscountPrice()),
                    String.valueOf(p.getStockQuantity()), p.getStatus().name(), p.getDescription(), p.getDimensions(),
                    p.getMaterial(), p.getColour(),
                    String.join(" | ", p.getImages().stream().map(ProductImage::getImageUrl).toList()),
                    p.getListingStatus(), p.getImpactDescription())));
        }
        return sb.toString();
    }

    String uniqueBatchSlug(String name, Set<String> usedSlugs) {
        String base = SlugUtil.slugify(name);
        if (base.isEmpty()) base = "product";
        String candidate = productService.uniqueSlug(base, null);
        int counter = 2;
        while (!usedSlugs.add(candidate)) {
            candidate = productService.uniqueSlug(base + "-" + counter++, null);
        }
        return candidate;
    }

    /** Detects the spreadsheet header row even when leading title or count rows appear above it. */
    static int findHeaderRowIndex(List<List<String>> rows) {
        int limit = Math.min(rows.size(), 10);
        int bestIdx = 0;
        int bestMatches = -1;
        for (int i = 0; i < limit; i++) {
            List<String> candidate = rows.get(i);
            int matches = 0;
            for (String cell : candidate) {
                if (canonicalField(cleanHeader(cell)) != null) matches++;
            }
            if (matches > bestMatches) {
                bestMatches = matches;
                bestIdx = i;
            }
        }
        return bestMatches >= 2 ? bestIdx : 0;
    }

    /** Skips spreadsheet footer summary lines (e.g. Done/Pending counts) that lack product identity. */
    static boolean isTrailingSummaryRow(List<String> row, Map<String, Integer> fieldIndex) {
        String name = cell(row, fieldIndex, "name");
        String serial = cell(row, fieldIndex, "sourceSerialNo");
        String sku = cell(row, fieldIndex, "sku");
        return name == null && serial == null && sku == null;
    }

    static String cleanHeader(String raw) {
        return raw == null ? "" : raw.replaceAll("[\\r\\n]+", " ").replaceAll("\\s+", " ").trim();
    }

    Category resolveCategory(String name, boolean dryRun, Map<String, Category> newCategories, CatalogueImportResult result) {
        String key = name.trim().toLowerCase(Locale.ROOT);
        if (newCategories.containsKey(key)) return newCategories.get(key);
        Optional<Category> existing = categoryRepository.findByNameIgnoreCase(name.trim());
        if (existing.isPresent()) return existing.get();

        String slug = SlugUtil.slugify(name);
        Category category = categoryRepository.findBySlug(slug).orElse(null);
        if (category == null) {
            category = Category.builder().name(name.trim()).slug(slug).active(true).build();
            if (!dryRun) category = categoryRepository.save(category);
            if (result != null) result.getCreatedCategories().add(name.trim());
        }
        newCategories.put(key, category);
        return category;
    }

    static String canonicalField(String header) {
        String key = cleanHeader(header).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        for (Map.Entry<String, List<String>> e : HEADER_ALIASES.entrySet()) {
            if (e.getValue().contains(key)) return e.getKey();
        }
        return null;
    }

    static String cell(List<String> row, Map<String, Integer> index, String field) {
        Integer i = index.get(field);
        if (i == null || i >= row.size()) return null;
        String v = row.get(i).trim();
        return v.isEmpty() ? null : v;
    }

    private static void setIfPresent(List<String> row, Map<String, Integer> index, String field, java.util.function.Consumer<String> setter) {
        String v = cell(row, index, field);
        if (v != null) setter.accept(v);
    }

    static BigDecimal parseMoney(String raw, String label) {
        if (raw == null) return null;
        String cleaned = raw.replaceAll("(?i)rs\\.?|inr|₹|,|\\s", "");
        try {
            BigDecimal v = new BigDecimal(cleaned);
            if (v.signum() < 0) throw new RowException("Negative " + label + ": " + raw);
            return v;
        } catch (NumberFormatException e) {
            throw new RowException("Could not read " + label + " '" + raw + "' as a number");
        }
    }

    static BigDecimal parsePercent(String raw) {
        if (raw == null) return null;
        String cleaned = raw.replace("%", "").trim();
        try {
            BigDecimal v = new BigDecimal(cleaned);
            if (v.compareTo(BigDecimal.ONE) < 0 && v.signum() > 0) v = v.movePointRight(2);
            if (v.signum() < 0 || v.compareTo(new BigDecimal("100")) > 0) throw new RowException("GST rate out of range: " + raw);
            return v;
        } catch (NumberFormatException e) {
            throw new RowException("Could not read GST rate '" + raw + "'");
        }
    }

    static Integer parseInteger(String raw) {
        if (raw == null) return null;
        try {
            return new BigDecimal(raw.replace(",", "").trim()).intValueExact();
        } catch (NumberFormatException | ArithmeticException e) {
            throw new RowException("Could not read stock quantity '" + raw + "' as a whole number");
        }
    }

    static List<String> splitImages(String raw) {
        if (raw == null) return List.of();
        List<String> out = new ArrayList<>();
        for (String part : raw.split("[|;\\n]|,(?=\\s*(https?://|/))")) {
            String t = part.trim();
            if (!t.isEmpty()) out.add(t);
        }
        return out;
    }

    static boolean looksLikeImageReference(String s) {
        return s.startsWith("http://") || s.startsWith("https://") || s.startsWith("/");
    }

    /** Detects a SKU prefix pattern such as "(AWP_XX)" from a column header, defaulting to "AWP_". */
    static String detectSkuPrefix(String header) {
        if (header == null) return "AWP_";
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\(([A-Za-z]+[-_])XX\\)", java.util.regex.Pattern.CASE_INSENSITIVE)
                .matcher(header);
        if (m.find()) {
            return m.group(1).toUpperCase(Locale.ROOT);
        }
        return "AWP_";
    }

    /**
     * Converts numeric spreadsheet SKU suffixes (e.g. "14", "14.0", "awp_14") to canonical Amazon SKU strings
     * (e.g. "AWP_14"), while preserving explicit non-numeric SKUs such as "NGO-BAG-001".
     */
    static String normalizeAmazonSkuToken(String raw, String prefix) {
        if (raw == null) return null;
        String t = raw.trim();
        if (t.isEmpty()) return null;
        if (t.matches("^\\d+(?:\\.0+)?$")) {
            int dot = t.indexOf('.');
            String digits = dot >= 0 ? t.substring(0, dot) : t;
            return (prefix != null ? prefix : "AWP_") + digits;
        }
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(awp)[_\\-\\s]*(\\d+)$", java.util.regex.Pattern.CASE_INSENSITIVE)
                .matcher(t);
        if (m.matches()) {
            return "AWP_" + m.group(2);
        }
        return t;
    }

    /** Extracts and normalizes all unique SKU values from [skuStartCol, skuEndCol) across a single spreadsheet row. */
    static List<String> extractHorizontalSkus(List<String> row, int skuStartCol, int skuEndCol, String prefix) {
        if (skuStartCol < 0 || skuStartCol >= row.size()) return List.of();
        int end = Math.min(row.size(), Math.max(skuStartCol + 1, skuEndCol));
        LinkedHashSet<String> out = new LinkedHashSet<>();
        for (int c = skuStartCol; c < end; c++) {
            String cellVal = row.get(c);
            if (cellVal == null || cellVal.isBlank()) continue;
            for (String part : cellVal.split("[,;|\\n]")) {
                String norm = normalizeAmazonSkuToken(part, prefix);
                if (norm != null) out.add(norm);
            }
        }
        return new ArrayList<>(out);
    }

    Map<String, String> readExtras(String json) {
        if (!StringUtils.hasText(json)) return new LinkedHashMap<>();
        try {
            return objectMapper.readValue(json, new TypeReference<LinkedHashMap<String, String>>() {});
        } catch (JsonProcessingException e) {
            return new LinkedHashMap<>();
        }
    }

    static String stripBom(String s) {
        return s != null && s.startsWith("\uFEFF") ? s.substring(1) : s;
    }

    private static String str(Object o) {
        return o == null ? "" : o.toString();
    }

    static class RowException extends RuntimeException {
        RowException(String message) {
            super(message);
        }
    }

    /** Minimal RFC 4180 CSV reader/writer (quoted fields, escaped quotes, embedded newlines). */
    static final class CsvParser {
        private CsvParser() {
        }

        static List<List<String>> parse(String text) {
            List<List<String>> rows = new ArrayList<>();
            if (text == null || text.isEmpty()) return rows;
            List<String> row = new ArrayList<>();
            StringBuilder field = new StringBuilder();
            boolean inQuotes = false;
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                if (inQuotes) {
                    if (c == '"') {
                        if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                            field.append('"');
                            i++;
                        } else {
                            inQuotes = false;
                        }
                    } else {
                        field.append(c);
                    }
                } else if (c == '"') {
                    inQuotes = true;
                } else if (c == ',') {
                    row.add(field.toString());
                    field.setLength(0);
                } else if (c == '\n' || c == '\r') {
                    if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') i++;
                    row.add(field.toString());
                    field.setLength(0);
                    rows.add(row);
                    row = new ArrayList<>();
                } else {
                    field.append(c);
                }
            }
            if (field.length() > 0 || !row.isEmpty()) {
                row.add(field.toString());
                rows.add(row);
            }
            return rows;
        }

        static String toLine(List<String> values) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < values.size(); i++) {
                if (i > 0) sb.append(',');
                String v = values.get(i) == null ? "" : values.get(i);
                if (v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
                    sb.append('"').append(v.replace("\"", "\"\"")).append('"');
                } else {
                    sb.append(v);
                }
            }
            return sb.append("\r\n").toString();
        }
    }
}

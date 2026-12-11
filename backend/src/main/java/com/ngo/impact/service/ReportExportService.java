package com.ngo.impact.service;

import com.ngo.impact.entity.*;
import com.ngo.impact.exception.BadRequestException;
import com.ngo.impact.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@Service
@RequiredArgsConstructor
public class ReportExportService {

    public record ReportTable(String title, List<String> headers, List<List<String>> rows, Map<String, Object> summary) {}

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final CampaignRepository campaignRepository;
    private final ImpactMetricRepository impactMetricRepository;
    private final ImpactProjectRepository impactProjectRepository;
    private final PaymentRepository paymentRepository;

    @Transactional(readOnly = true)
    public ReportTable generateReport(String type, LocalDate from, LocalDate to) {
        String key = type == null ? "" : type.trim().toLowerCase(Locale.ROOT);
        LocalDateTime fromDt = from != null ? from.atStartOfDay() : null;
        LocalDateTime toDt = to != null ? to.atTime(23, 59, 59) : null;

        return switch (key) {
            case "sales" -> salesReport(fromDt, toDt);
            case "revenue" -> revenueReport(fromDt, toDt);
            case "orders" -> ordersReport(fromDt, toDt);
            case "products" -> productsReport();
            case "inventory" -> inventoryReport();
            case "customers" -> customersReport();
            case "campaigns" -> campaignsReport();
            case "impact" -> impactReport();
            case "payments" -> paymentsReport(fromDt, toDt);
            default -> throw new BadRequestException("Unsupported report type: " + type);
        };
    }

    private ReportTable salesReport(LocalDateTime from, LocalDateTime to) {
        List<Order> paid = orderRepository.findBetween(from, to).stream()
                .filter(o -> o.getPaymentStatus() == Order.PaymentStatus.PAID && o.getOrderStatus() != Order.OrderStatus.CANCELLED)
                .toList();
        BigDecimal total = paid.stream().map(Order::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<List<String>> rows = paid.stream().map(o -> List.of(
                o.getOrderNumber(),
                o.getCreatedAt() != null ? o.getCreatedAt().format(DT_FMT) : "",
                o.getUser().getFirstName() + " " + o.getUser().getLastName(),
                String.valueOf(o.getItems() != null ? o.getItems().size() : 0),
                o.getSubtotal().toPlainString(),
                o.getTaxAmount().toPlainString(),
                o.getShippingAmount().toPlainString(),
                o.getTotalAmount().toPlainString(),
                o.getOrderStatus().name()
        )).toList();
        return new ReportTable("Sales Report",
                List.of("Order #", "Date", "Customer", "Line Items", "Subtotal", "Tax", "Shipping", "Total (INR)", "Status"),
                rows,
                Map.of("paidOrders", paid.size(), "totalSales", total));
    }

    private ReportTable revenueReport(LocalDateTime from, LocalDateTime to) {
        List<Order> orders = orderRepository.findBetween(from, to);
        Map<YearMonth, List<Order>> grouped = new TreeMap<>();
        for (Order o : orders) {
            if (o.getCreatedAt() == null) continue;
            grouped.computeIfAbsent(YearMonth.from(o.getCreatedAt()), k -> new ArrayList<>()).add(o);
        }
        List<List<String>> rows = new ArrayList<>();
        BigDecimal grandTotal = BigDecimal.ZERO;
        for (var entry : grouped.entrySet()) {
            long totalOrders = entry.getValue().size();
            long paidOrders = entry.getValue().stream()
                    .filter(o -> o.getPaymentStatus() == Order.PaymentStatus.PAID && o.getOrderStatus() != Order.OrderStatus.CANCELLED)
                    .count();
            BigDecimal monthRev = entry.getValue().stream()
                    .filter(o -> o.getPaymentStatus() == Order.PaymentStatus.PAID && o.getOrderStatus() != Order.OrderStatus.CANCELLED)
                    .map(Order::getTotalAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            grandTotal = grandTotal.add(monthRev);
            rows.add(List.of(entry.getKey().toString(), String.valueOf(totalOrders), String.valueOf(paidOrders), monthRev.toPlainString()));
        }
        return new ReportTable("Monthly Revenue Report",
                List.of("Month", "Total Orders", "Paid Orders", "Net Revenue (INR)"),
                rows,
                Map.of("months", rows.size(), "totalRevenue", grandTotal));
    }

    private ReportTable ordersReport(LocalDateTime from, LocalDateTime to) {
        List<Order> orders = orderRepository.findBetween(from, to);
        List<List<String>> rows = orders.stream().map(o -> List.of(
                o.getOrderNumber(),
                o.getCreatedAt() != null ? o.getCreatedAt().format(DT_FMT) : "",
                o.getUser().getEmail(),
                o.getPaymentStatus().name(),
                o.getOrderStatus().name(),
                o.getTotalAmount().toPlainString(),
                o.getTrackingNumber() != null ? o.getTrackingNumber() : ""
        )).toList();
        return new ReportTable("Orders Report",
                List.of("Order #", "Date", "Customer Email", "Payment Status", "Order Status", "Total (INR)", "Tracking #"),
                rows,
                Map.of("totalOrders", orders.size()));
    }

    private ReportTable productsReport() {
        Map<Long, long[]> salesByProd = new HashMap<>();
        for (OrderItem oi : orderItemRepository.findAll()) {
            if (oi.getOrder() != null && oi.getOrder().getPaymentStatus() == Order.PaymentStatus.PAID
                    && oi.getOrder().getOrderStatus() != Order.OrderStatus.CANCELLED) {
                long pid = oi.getProduct().getId();
                long[] acc = salesByProd.computeIfAbsent(pid, k -> new long[2]);
                acc[0] += oi.getQuantity();
                acc[1] += oi.getTotalPrice().movePointRight(2).longValue();
            }
        }
        List<Product> products = productRepository.findAll(Sort.by("name").ascending());
        List<List<String>> rows = products.stream().map(p -> {
            long[] acc = salesByProd.getOrDefault(p.getId(), new long[2]);
            BigDecimal rev = BigDecimal.valueOf(acc[1]).movePointLeft(2);
            return List.of(
                    p.getSku(),
                    p.getName(),
                    p.getCategory() != null ? p.getCategory().getName() : "",
                    p.getPrice().toPlainString(),
                    p.getDiscountPrice() != null ? p.getDiscountPrice().toPlainString() : "",
                    String.valueOf(p.getStockQuantity()),
                    p.getStatus().name(),
                    String.valueOf(acc[0]),
                    rev.toPlainString()
            );
        }).toList();
        return new ReportTable("Product Performance Report",
                List.of("SKU", "Product", "Category", "Price (INR)", "Sale Price", "Stock", "Status", "Units Sold", "Revenue (INR)"),
                rows,
                Map.of("totalProducts", products.size()));
    }

    private ReportTable inventoryReport() {
        List<Product> products = productRepository.findAll(Sort.by("stockQuantity").ascending());
        long totalUnits = 0;
        long lowOrOut = 0;
        List<List<String>> rows = new ArrayList<>();
        for (Product p : products) {
            int qty = p.getStockQuantity() != null ? p.getStockQuantity() : 0;
            totalUnits += qty;
            if (qty < InventoryService.DEFAULT_LOW_STOCK_THRESHOLD && p.getStatus() != Product.Status.INACTIVE) {
                lowOrOut++;
            }
            BigDecimal unit = p.getDiscountPrice() != null ? p.getDiscountPrice() : p.getPrice();
            BigDecimal stockVal = unit != null ? unit.multiply(BigDecimal.valueOf(qty)) : BigDecimal.ZERO;
            rows.add(List.of(
                    p.getSku(),
                    p.getName(),
                    p.getCategory() != null ? p.getCategory().getName() : "",
                    String.valueOf(qty),
                    p.getStatus().name(),
                    unit != null ? unit.toPlainString() : "0.00",
                    stockVal.toPlainString()
            ));
        }
        return new ReportTable("Inventory Report",
                List.of("SKU", "Product", "Category", "Stock Qty", "Status", "Unit Price", "Stock Value (INR)"),
                rows,
                Map.of("totalSkus", products.size(), "totalUnits", totalUnits, "alertsCount", lowOrOut));
    }

    private ReportTable customersReport() {
        List<User> customers = userRepository.findAll(Sort.by(Sort.Direction.DESC, "createdAt")).stream()
                .filter(u -> u.getRole() == User.Role.CUSTOMER)
                .toList();
        List<List<String>> rows = new ArrayList<>();
        for (User u : customers) {
            List<Order> orders = orderRepository.findByUserIdOrderByCreatedAtDesc(u.getId());
            BigDecimal spent = orders.stream()
                    .filter(o -> o.getPaymentStatus() == Order.PaymentStatus.PAID && o.getOrderStatus() != Order.OrderStatus.CANCELLED)
                    .map(Order::getTotalAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            rows.add(List.of(
                    u.getFirstName() + " " + u.getLastName(),
                    u.getEmail(),
                    u.getPhone() != null ? u.getPhone() : "",
                    Boolean.TRUE.equals(u.getActive()) ? "ACTIVE" : "INACTIVE",
                    String.valueOf(orders.size()),
                    spent.toPlainString(),
                    u.getCreatedAt() != null ? u.getCreatedAt().format(DT_FMT) : ""
            ));
        }
        return new ReportTable("Customer Report",
                List.of("Name", "Email", "Phone", "Status", "Orders", "Lifetime Spend (INR)", "Joined"),
                rows,
                Map.of("totalCustomers", customers.size()));
    }

    private ReportTable campaignsReport() {
        List<Campaign> campaigns = campaignRepository.findAll(Sort.by(Sort.Direction.DESC, "id"));
        List<List<String>> rows = campaigns.stream().map(c -> {
            String pct = c.getTargetAmount() != null && c.getTargetAmount().signum() > 0
                    ? c.getCurrentAmount().multiply(BigDecimal.valueOf(100))
                        .divide(c.getTargetAmount(), 1, java.math.RoundingMode.HALF_UP).toPlainString() + "%"
                    : "0%";
            return List.of(
                    c.getTitle(),
                    c.getStatus().name(),
                    c.getTargetAmount().toPlainString(),
                    c.getCurrentAmount().toPlainString(),
                    pct,
                    c.getStartDate() != null ? c.getStartDate().toString() : "",
                    c.getEndDate() != null ? c.getEndDate().toString() : ""
            );
        }).toList();
        return new ReportTable("Campaign Performance Report",
                List.of("Title", "Status", "Target (INR)", "Raised (INR)", "Progress", "Start Date", "End Date"),
                rows,
                Map.of("totalCampaigns", campaigns.size()));
    }

    private ReportTable impactReport() {
        List<List<String>> rows = new ArrayList<>();
        for (ImpactMetric m : impactMetricRepository.findAll(Sort.by("displayOrder", "id"))) {
            rows.add(List.of("METRIC", m.getTitle(), String.valueOf(m.getValue()), m.getUnit() != null ? m.getUnit() : "",
                    Boolean.TRUE.equals(m.getActive()) ? "ACTIVE" : "HIDDEN", m.getDescription() != null ? m.getDescription() : ""));
        }
        for (ImpactProject p : impactProjectRepository.findAll(Sort.by(Sort.Direction.DESC, "id"))) {
            rows.add(List.of("PROJECT", p.getTitle(), p.getBeneficiariesCount() != null ? String.valueOf(p.getBeneficiariesCount()) : "0",
                    p.getLocation(), p.getStatus().name(), p.getDescription()));
        }
        return new ReportTable("NGO Impact Report",
                List.of("Type", "Title", "Value / Beneficiaries", "Unit / Location", "Status", "Details"),
                rows,
                Map.of("totalEntries", rows.size()));
    }

    private ReportTable paymentsReport(LocalDateTime from, LocalDateTime to) {
        List<Payment> payments = paymentRepository.searchAdmin(
                null, null, from, to, org.springframework.data.domain.Pageable.unpaged()).getContent();
        List<List<String>> rows = payments.stream().map(p -> List.of(
                p.getOrder().getOrderNumber(),
                p.getOrder().getUser().getEmail(),
                p.getRazorpayOrderId() != null ? p.getRazorpayOrderId() : "",
                p.getRazorpayPaymentId() != null ? p.getRazorpayPaymentId() : "",
                p.getAmount().toPlainString(),
                p.getCurrency(),
                p.getStatus().name(),
                p.getPaymentMethod() != null ? p.getPaymentMethod() : "",
                p.getCreatedAt() != null ? p.getCreatedAt().format(DT_FMT) : ""
        )).toList();
        return new ReportTable("Payment Transactions Report",
                List.of("Order #", "Customer", "Razorpay Order ID", "Razorpay Payment ID", "Amount", "Currency", "Status", "Method", "Created"),
                rows,
                Map.of("totalPayments", payments.size()));
    }

    public byte[] toCsv(ReportTable table) {
        StringBuilder sb = new StringBuilder();
        sb.append(csvRow(table.headers())).append('\n');
        for (List<String> row : table.rows()) {
            sb.append(csvRow(row)).append('\n');
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    /** Generates a minimal, standards-compliant OOXML .xlsx spreadsheet without external dependencies. */
    public byte[] toXlsx(ReportTable table) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(baos, StandardCharsets.UTF_8)) {
            writeZipEntry(zos, "[Content_Types].xml",
                    "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                    + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                    + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                    + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                    + "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"
                    + "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
                    + "</Types>");

            writeZipEntry(zos, "_rels/.rels",
                    "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                    + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                    + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>"
                    + "</Relationships>");

            writeZipEntry(zos, "xl/workbook.xml",
                    "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                    + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" "
                    + "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
                    + "<sheets><sheet name=\"Report\" sheetId=\"1\" r:id=\"rId1\"/></sheets>"
                    + "</workbook>");

            writeZipEntry(zos, "xl/_rels/workbook.xml.rels",
                    "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                    + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                    + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>"
                    + "</Relationships>");

            StringBuilder sheet = new StringBuilder();
            sheet.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
                 .append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>");
            int rowIdx = 1;
            sheet.append(xlsxRow(rowIdx++, table.headers()));
            for (List<String> row : table.rows()) {
                sheet.append(xlsxRow(rowIdx++, row));
            }
            sheet.append("</sheetData></worksheet>");
            writeZipEntry(zos, "xl/worksheets/sheet1.xml", sheet.toString());
        }
        return baos.toByteArray();
    }

    /** Generates a clean, valid multi-page PDF 1.4 document using Courier monospace layout. */
    public byte[] toPdf(ReportTable table) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add("WARLI HERITAGE / AASHA FOUNDATION - " + table.title().toUpperCase(Locale.ROOT));
        lines.add("Generated: " + LocalDateTime.now().format(DT_FMT) + "  |  Rows: " + table.rows().size());
        lines.add("--------------------------------------------------------------------------------");
        lines.add(formatPdfRow(table.headers()));
        lines.add("--------------------------------------------------------------------------------");
        for (List<String> r : table.rows()) {
            lines.add(formatPdfRow(r));
        }

        int linesPerPage = 44;
        List<List<String>> pages = new ArrayList<>();
        for (int i = 0; i < lines.size(); i += linesPerPage) {
            pages.add(lines.subList(i, Math.min(i + linesPerPage, lines.size())));
        }
        if (pages.isEmpty()) pages.add(List.of(table.title()));

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        List<Integer> offsets = new ArrayList<>();
        writeAscii(out, "%PDF-1.4\n");

        // 1 = Catalog, 2 = Pages, 3 = Font, then pairs (Page, Content)
        int totalObjects = 3 + pages.size() * 2;
        StringBuilder kids = new StringBuilder();
        for (int p = 0; p < pages.size(); p++) {
            kids.append(4 + p * 2).append(" 0 R ");
        }

        offsets.add(out.size());
        writeAscii(out, "1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj\n");

        offsets.add(out.size());
        writeAscii(out, "2 0 obj << /Type /Pages /Kids [" + kids + "] /Count " + pages.size() + " >> endobj\n");

        offsets.add(out.size());
        writeAscii(out, "3 0 obj << /Type /Font /Subtype /Type1 /BaseFont /Courier >> endobj\n");

        for (int p = 0; p < pages.size(); p++) {
            int pageObjId = 4 + p * 2;
            int contentObjId = pageObjId + 1;

            StringBuilder stream = new StringBuilder();
            stream.append("BT\n/F1 8 Tf\n36 560 Td\n11 TL\n");
            for (String line : pages.get(p)) {
                stream.append("(").append(escapePdf(line)).append(") Tj T*\n");
            }
            stream.append("ET\n");
            byte[] streamBytes = stream.toString().getBytes(StandardCharsets.ISO_8859_1);

            offsets.add(out.size());
            writeAscii(out, pageObjId + " 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 842 595] "
                    + "/Resources << /Font << /F1 3 0 R >> >> /Contents " + contentObjId + " 0 R >> endobj\n");

            offsets.add(out.size());
            writeAscii(out, contentObjId + " 0 obj << /Length " + streamBytes.length + " >> stream\n");
            out.write(streamBytes);
            writeAscii(out, "endstream endobj\n");
        }

        int xrefOffset = out.size();
        writeAscii(out, "xref\n0 " + (totalObjects + 1) + "\n");
        writeAscii(out, "0000000000 65535 f \n");
        for (int off : offsets) {
            writeAscii(out, String.format(Locale.ROOT, "%010d 00000 n \n", off));
        }
        writeAscii(out, "trailer << /Size " + (totalObjects + 1) + " /Root 1 0 R >>\nstartxref\n" + xrefOffset + "\n%%EOF\n");
        return out.toByteArray();
    }

    private static String csvRow(List<String> cells) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) sb.append(',');
            String val = cells.get(i) != null ? cells.get(i) : "";
            boolean quote = val.contains(",") || val.contains("\"") || val.contains("\n") || val.contains("\r");
            if (quote) {
                sb.append('"').append(val.replace("\"", "\"\"")).append('"');
            } else {
                sb.append(val);
            }
        }
        return sb.toString();
    }

    private static String xlsxRow(int rowNum, List<String> cells) {
        StringBuilder sb = new StringBuilder();
        sb.append("<row r=\"").append(rowNum).append("\">");
        for (int i = 0; i < cells.size(); i++) {
            String ref = colName(i) + rowNum;
            String val = cells.get(i) != null ? cells.get(i) : "";
            sb.append("<c r=\"").append(ref).append("\" t=\"inlineStr\"><is><t>")
              .append(escapeXml(val))
              .append("</t></is></c>");
        }
        sb.append("</row>");
        return sb.toString();
    }

    private static String colName(int idx) {
        StringBuilder sb = new StringBuilder();
        int n = idx;
        while (n >= 0) {
            sb.insert(0, (char) ('A' + (n % 26)));
            n = (n / 26) - 1;
        }
        return sb.toString();
    }

    private static void writeZipEntry(ZipOutputStream zos, String name, String content) throws IOException {
        zos.putNextEntry(new ZipEntry(name));
        zos.write(content.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }

    private static String escapeXml(String s) {
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }

    private static String formatPdfRow(List<String> cols) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < cols.size(); i++) {
            if (i > 0) sb.append(" | ");
            String s = cols.get(i) == null ? "" : cols.get(i).replaceAll("[\\r\\n]+", " ");
            if (s.length() > 22) s = s.substring(0, 19) + "...";
            sb.append(s);
        }
        String line = sb.toString();
        return line.length() > 148 ? line.substring(0, 145) + "..." : line;
    }

    private static String escapePdf(String s) {
        String ascii = s.replace('\u20B9', 'R').replaceAll("[^\\x20-\\x7E]", " ");
        return ascii.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)");
    }

    private static void writeAscii(ByteArrayOutputStream out, String text) throws IOException {
        out.write(text.getBytes(StandardCharsets.ISO_8859_1));
    }
}

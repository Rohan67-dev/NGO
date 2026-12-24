package com.ngo.impact.service;

import com.ngo.impact.entity.Order;
import com.ngo.impact.entity.PurchaseExcelRecord;
import com.ngo.impact.entity.ReportExportLog;
import com.ngo.impact.entity.User;
import com.ngo.impact.exception.BadRequestException;
import com.ngo.impact.repository.PurchaseExcelRecordRepository;
import com.ngo.impact.repository.ReportExportLogRepository;
import com.ngo.impact.repository.UserRepository;
import com.ngo.impact.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
@RequiredArgsConstructor
public class PurchaseReportService {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final PurchaseExcelRecordRepository recordRepository;
    private final ReportExportLogRepository exportLogRepository;
    private final UserRepository userRepository;
    private final ReportExportService reportExportService;
    private final EmailNotificationService emailNotificationService;
    private final AuditLogService auditLogService;

    public record DateWindow(String preset, LocalDate fromDate, LocalDate toDate, LocalDateTime fromDt, LocalDateTime toDt) {}

    public DateWindow resolveWindow(String preset, LocalDate from, LocalDate to) {
        LocalDate today = LocalDate.now();
        String key = StringUtils.hasText(preset) ? preset.trim().toUpperCase(Locale.ROOT) : "ALL";
        LocalDate start = from;
        LocalDate end = to;
        switch (key) {
            case "TODAY" -> { start = today; end = today; }
            case "YESTERDAY" -> { start = today.minusDays(1); end = today.minusDays(1); }
            case "LAST_7_DAYS" -> { start = today.minusDays(6); end = today; }
            case "LAST_30_DAYS" -> { start = today.minusDays(29); end = today; }
            case "THIS_MONTH" -> { start = YearMonth.from(today).atDay(1); end = today; }
            case "CUSTOM" -> { /* keep explicit from / to */ }
            case "ALL" -> {
                if (from == null && to == null) {
                    return new DateWindow("ALL", null, null, null, null);
                }
                key = "CUSTOM";
            }
            default -> throw new BadRequestException("Unsupported date preset: " + preset);
        }
        LocalDateTime fromDt = start != null ? start.atStartOfDay() : null;
        LocalDateTime toDt = end != null ? end.atTime(23, 59, 59) : null;
        return new DateWindow(key, start, end, fromDt, toDt);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getDashboardAndPreview(String preset,
                                                      LocalDate from,
                                                      LocalDate to,
                                                      Long productId,
                                                      String customerQuery,
                                                      String paymentStatus,
                                                      String orderStatus,
                                                      String groupBy) {
        DateWindow window = resolveWindow(preset, from, to);
        List<PurchaseExcelRecord> records = recordRepository.searchFiltered(
                window.fromDt(), window.toDt(), productId, customerQuery, paymentStatus, orderStatus);

        Map<Long, PurchaseExcelRecord> distinctOrders = new LinkedHashMap<>();
        long totalProductsSold = 0;
        for (PurchaseExcelRecord r : records) {
            distinctOrders.putIfAbsent(r.getOrderId(), r);
            if (Boolean.TRUE.equals(r.getCountedAsSuccessful())) {
                totalProductsSold += r.getQuantity() != null ? r.getQuantity() : 0;
            }
        }

        long totalPurchases = distinctOrders.size();
        long successfulPurchases = 0;
        long pendingPayments = 0;
        long failedPurchases = 0;
        long cancelledOrders = 0;
        long refundedOrders = 0;
        BigDecimal totalRevenue = BigDecimal.ZERO;

        for (PurchaseExcelRecord ord : distinctOrders.values()) {
            boolean cancelled = Order.OrderStatus.CANCELLED.name().equals(ord.getOrderStatus());
            boolean refunded = Order.OrderStatus.REFUNDED.name().equals(ord.getOrderStatus())
                    || Order.PaymentStatus.REFUNDED.name().equals(ord.getPaymentStatus());
            boolean paid = Order.PaymentStatus.PAID.name().equals(ord.getPaymentStatus());
            boolean failed = Order.PaymentStatus.FAILED.name().equals(ord.getPaymentStatus());
            boolean pending = Order.PaymentStatus.PENDING.name().equals(ord.getPaymentStatus());

            if (paid && !cancelled && !refunded) {
                successfulPurchases++;
                totalRevenue = totalRevenue.add(ord.getOrderTotal());
            }
            if (pending && !cancelled) pendingPayments++;
            if (failed) failedPurchases++;
            if (cancelled) cancelledOrders++;
            if (refunded) refundedOrders++;
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalPurchases", totalPurchases);
        summary.put("totalPurchaseRevenue", totalRevenue);
        summary.put("successfulPurchases", successfulPurchases);
        summary.put("pendingPayments", pendingPayments);
        summary.put("failedPurchases", failedPurchases);
        summary.put("cancelledOrders", cancelledOrders);
        summary.put("refundedOrders", refundedOrders);
        summary.put("totalProductsSold", totalProductsSold);

        ReportExportService.ReportTable table = buildTable(records, groupBy, summary);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("summary", summary);
        response.put("table", table);
        response.put("datePreset", window.preset());
        response.put("fromDate", window.fromDate());
        response.put("toDate", window.toDate());
        return response;
    }

    public ReportExportService.ReportTable buildFilteredTable(String preset,
                                                              LocalDate from,
                                                              LocalDate to,
                                                              Long productId,
                                                              String customerQuery,
                                                              String paymentStatus,
                                                              String orderStatus,
                                                              String groupBy) {
        DateWindow window = resolveWindow(preset, from, to);
        List<PurchaseExcelRecord> records = recordRepository.searchFiltered(
                window.fromDt(), window.toDt(), productId, customerQuery, paymentStatus, orderStatus);
        return buildTable(records, groupBy, Map.of("records", records.size()));
    }

    @Transactional
    public ReportExportLog recordExportAndNotify(UserPrincipal actor,
                                                 String reportType,
                                                 String format,
                                                 DateWindow window,
                                                 String filterSummary,
                                                 int recordCount,
                                                 String status,
                                                 String errorMessage) {
        User user = actor != null ? userRepository.findById(actor.getId()).orElse(null) : null;
        String adminName = user != null
                ? (user.getFirstName() + " " + user.getLastName()).trim()
                : (actor != null ? actor.getEmail() : "Administrator");
        String adminEmail = actor != null ? actor.getEmail() : "unknown";

        String rangeLabel;
        if (window != null && (window.fromDate() != null || window.toDate() != null)) {
            rangeLabel = window.preset() + " (" + (window.fromDate() != null ? window.fromDate() : "...")
                    + " to " + (window.toDate() != null ? window.toDate() : "...") + ")";
        } else {
            rangeLabel = window != null ? window.preset() : "ALL";
        }

        ReportExportLog logEntry = exportLogRepository.save(ReportExportLog.builder()
                .exportCode("EXP-" + System.currentTimeMillis() + "-" + UUID.randomUUID().toString().substring(0, 4).toUpperCase(Locale.ROOT))
                .adminUserId(actor != null ? actor.getId() : null)
                .adminName(adminName)
                .adminEmail(adminEmail)
                .reportType(reportType)
                .dateRangeLabel(rangeLabel)
                .fromDate(window != null ? window.fromDate() : null)
                .toDate(window != null ? window.toDate() : null)
                .filterSummary(filterSummary)
                .exportFormat(format.toUpperCase(Locale.ROOT))
                .recordCount(recordCount)
                .status(status)
                .errorMessage(errorMessage)
                .build());

        auditLogService.logCurrentActor("REPORT_EXPORTED", "REPORT_EXPORT", logEntry.getExportCode(),
                "Exported " + reportType + " as " + logEntry.getExportFormat() + " (" + recordCount + " rows, " + rangeLabel + ")");

        emailNotificationService.enqueueExportNotification(logEntry);
        return logEntry;
    }

    public Page<ReportExportLog> getExportLogs(UserPrincipal actor, int page, int size) {
        PageRequest pageable = PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 100)));
        boolean isSuperAdmin = actor != null && actor.getAuthorities().stream()
                .anyMatch(a -> "ROLE_SUPER_ADMIN".equals(a.getAuthority()));
        if (isSuperAdmin) {
            return exportLogRepository.findAllByOrderByCreatedAtDesc(pageable);
        }
        return exportLogRepository.findByAdminUserIdOrderByCreatedAtDesc(actor != null ? actor.getId() : -1L, pageable);
    }

    public byte[] renderExportBytes(ReportExportService.ReportTable table, String format) throws java.io.IOException {
        String fmt = format == null ? "csv" : format.trim().toLowerCase(Locale.ROOT);
        return switch (fmt) {
            case "csv" -> reportExportService.toCsv(table);
            case "xlsx", "excel" -> reportExportService.toXlsx(table);
            case "pdf" -> reportExportService.toPdf(table);
            default -> throw new BadRequestException("Unsupported export format: " + format + ". Use csv, xlsx, or pdf.");
        };
    }

    private ReportExportService.ReportTable buildTable(List<PurchaseExcelRecord> records,
                                                       String groupBy,
                                                       Map<String, Object> summary) {
        String mode = StringUtils.hasText(groupBy) ? groupBy.trim().toUpperCase(Locale.ROOT) : "PURCHASES";
        return switch (mode) {
            case "PRODUCT", "PRODUCTS" -> buildProductWiseTable(records, summary);
            case "CUSTOMER", "CUSTOMERS" -> buildCustomerWiseTable(records, summary);
            case "PAYMENT_STATUS" -> buildStatusTable(records, true, summary);
            case "ORDER_STATUS" -> buildStatusTable(records, false, summary);
            default -> buildLineItemTable(records, summary);
        };
    }

    private ReportExportService.ReportTable buildLineItemTable(List<PurchaseExcelRecord> records, Map<String, Object> summary) {
        List<List<String>> rows = records.stream().map(r -> List.of(
                r.getOrderNumber(),
                safe(r.getCustomerName()),
                safe(r.getCustomerEmail()),
                safe(r.getCustomerPhone()),
                safe(r.getProductName()),
                String.valueOf(r.getProductId()),
                String.valueOf(r.getQuantity()),
                r.getUnitPrice().toPlainString(),
                r.getLineTotal().toPlainString(),
                r.getOrderTotal().toPlainString(),
                r.getPaymentStatus(),
                safe(r.getPaymentMethod()),
                safe(r.getTransactionId()),
                r.getOrderDate() != null ? r.getOrderDate().format(DT_FMT) : "",
                safe(r.getDeliveryAddress()),
                r.getOrderStatus()
        )).toList();

        return new ReportExportService.ReportTable(
                "Purchase Report (Line Items)",
                List.of("Order ID", "Customer Name", "Customer Email", "Contact", "Product", "Product ID",
                        "Qty", "Unit Price", "Line Total", "Order Total", "Payment Status", "Payment Method",
                        "Transaction ID", "Order Date", "Delivery Address", "Order Status"),
                rows, summary);
    }

    private ReportExportService.ReportTable buildProductWiseTable(List<PurchaseExcelRecord> records, Map<String, Object> summary) {
        record ProdAgg(String name, long successfulQty, BigDecimal successfulRev, long allQty) {}
        Map<Long, ProdAgg> agg = new LinkedHashMap<>();
        for (PurchaseExcelRecord r : records) {
            ProdAgg cur = agg.getOrDefault(r.getProductId(), new ProdAgg(r.getProductName(), 0, BigDecimal.ZERO, 0));
            long qty = r.getQuantity() != null ? r.getQuantity() : 0;
            boolean ok = Boolean.TRUE.equals(r.getCountedAsSuccessful());
            agg.put(r.getProductId(), new ProdAgg(
                    r.getProductName(),
                    cur.successfulQty() + (ok ? qty : 0),
                    cur.successfulRev().add(ok ? r.getLineTotal() : BigDecimal.ZERO),
                    cur.allQty() + qty
            ));
        }
        List<List<String>> rows = agg.entrySet().stream().map(e -> List.of(
                String.valueOf(e.getKey()),
                e.getValue().name(),
                String.valueOf(e.getValue().successfulQty()),
                e.getValue().successfulRev().toPlainString(),
                String.valueOf(e.getValue().allQty())
        )).toList();
        return new ReportExportService.ReportTable(
                "Product-Wise Purchase Report",
                List.of("Product ID", "Product Name", "Successful Units Sold", "Successful Revenue (INR)", "Total Ordered Units"),
                rows, summary);
    }

    private ReportExportService.ReportTable buildCustomerWiseTable(List<PurchaseExcelRecord> records, Map<String, Object> summary) {
        record CustAgg(String name, Set<Long> orders, Set<Long> paidOrders, BigDecimal spend) {}
        Map<String, CustAgg> agg = new LinkedHashMap<>();
        Map<Long, PurchaseExcelRecord> seenOrder = new HashMap<>();
        for (PurchaseExcelRecord r : records) {
            String key = r.getCustomerEmail();
            CustAgg cur = agg.computeIfAbsent(key, k -> new CustAgg(r.getCustomerName(), new LinkedHashSet<>(), new LinkedHashSet<>(), BigDecimal.ZERO));
            cur.orders().add(r.getOrderId());
            if (Boolean.TRUE.equals(r.getCountedAsSuccessful()) && seenOrder.putIfAbsent(r.getOrderId(), r) == null) {
                cur.paidOrders().add(r.getOrderId());
                agg.put(key, new CustAgg(cur.name(), cur.orders(), cur.paidOrders(), cur.spend().add(r.getOrderTotal())));
            }
        }
        List<List<String>> rows = agg.entrySet().stream().map(e -> List.of(
                e.getValue().name(),
                e.getKey(),
                String.valueOf(e.getValue().orders().size()),
                String.valueOf(e.getValue().paidOrders().size()),
                e.getValue().spend().toPlainString()
        )).toList();
        return new ReportExportService.ReportTable(
                "Customer-Wise Purchase Report",
                List.of("Customer Name", "Customer Email", "Total Orders", "Successful Purchases", "Successful Spend (INR)"),
                rows, summary);
    }

    private ReportExportService.ReportTable buildStatusTable(List<PurchaseExcelRecord> records,
                                                             boolean byPaymentStatus,
                                                             Map<String, Object> summary) {
        Map<Long, PurchaseExcelRecord> distinctOrders = new LinkedHashMap<>();
        for (PurchaseExcelRecord r : records) distinctOrders.putIfAbsent(r.getOrderId(), r);

        Map<String, List<PurchaseExcelRecord>> grouped = new LinkedHashMap<>();
        for (PurchaseExcelRecord ord : distinctOrders.values()) {
            String key = byPaymentStatus ? ord.getPaymentStatus() : ord.getOrderStatus();
            grouped.computeIfAbsent(key, k -> new ArrayList<>()).add(ord);
        }

        List<List<String>> rows = grouped.entrySet().stream().map(e -> {
            BigDecimal sum = e.getValue().stream().map(PurchaseExcelRecord::getOrderTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
            long counted = e.getValue().stream().filter(o -> Boolean.TRUE.equals(o.getCountedAsSuccessful())).count();
            return List.of(e.getKey(), String.valueOf(e.getValue().size()), String.valueOf(counted), sum.toPlainString());
        }).toList();

        return new ReportExportService.ReportTable(
                byPaymentStatus ? "Payment-Status-Wise Purchase Report" : "Order-Status-Wise Purchase Report",
                List.of(byPaymentStatus ? "Payment Status" : "Order Status", "Orders", "Successful Purchases", "Total Amount (INR)"),
                rows, summary);
    }

    private static String safe(String s) {
        return s != null ? s : "";
    }
}

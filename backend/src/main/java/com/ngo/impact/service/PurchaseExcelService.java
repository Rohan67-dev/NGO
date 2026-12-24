package com.ngo.impact.service;

import com.ngo.impact.entity.Order;
import com.ngo.impact.entity.OrderItem;
import com.ngo.impact.entity.Payment;
import com.ngo.impact.entity.PurchaseExcelRecord;
import com.ngo.impact.entity.PurchaseExcelSyncJob;
import com.ngo.impact.repository.OrderRepository;
import com.ngo.impact.repository.PaymentRepository;
import com.ngo.impact.repository.PurchaseExcelRecordRepository;
import com.ngo.impact.repository.PurchaseExcelSyncJobRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Maintains the centralized, permanent purchase workbook in PostgreSQL and synchronizes updates to
 * Microsoft Excel Online via {@link MicrosoftGraphExcelClient} when configured, with automatic retries.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PurchaseExcelService {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final List<String> WORKBOOK_HEADERS = List.of(
            "Order ID", "Customer Name", "Customer Email", "Customer Contact",
            "Product Name", "Product ID", "Quantity", "Individual Price (INR)",
            "Line Total (INR)", "Total Purchase Amount (INR)", "Payment Status",
            "Payment Method", "Transaction ID", "Order Date & Time",
            "Delivery Address", "Order Status", "Counted As Successful"
    );

    private final PurchaseExcelRecordRepository recordRepository;
    private final PurchaseExcelSyncJobRepository syncJobRepository;
    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final MicrosoftGraphExcelClient graphClient;
    private final ReportExportService reportExportService;
    private final ApplicationEventPublisher eventPublisher;
    private final ObjectProvider<PurchaseExcelService> selfProvider;

    @Value("${app.excel.auto-backfill:true}")
    private boolean autoBackfill;

    @EventListener(ApplicationReadyEvent.class)
    public void onStartupBackfill() {
        if (!autoBackfill) return;
        try {
            int synced = backfillAllOrders();
            if (synced > 0) {
                log.info("Purchase Excel workbook backfilled {} existing order(s).", synced);
            }
        } catch (Exception e) {
            log.warn("Purchase Excel startup backfill deferred: {}", e.getMessage());
        }
    }

    /**
     * Upserts the purchase workbook rows for an order inside the current DB transaction and
     * triggers external workbook sync after commit so purchase saving never fails due to Excel errors.
     */
    @Transactional
    public void enqueueOrderSync(Order order) {
        if (order == null || order.getId() == null) return;
        upsertOrderRecordsInternal(order);
        eventPublisher.publishEvent(new AutomationEventListener.OrderSyncRequestedEvent(order.getId()));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void syncOrderExternal(Long orderId) {
        PurchaseExcelSyncJob job = syncJobRepository.findByOrderId(orderId).orElse(null);
        if (job == null) return;
        List<PurchaseExcelRecord> records = recordRepository.findByOrderIdOrderByIdAsc(orderId);
        if (records.isEmpty()) return;

        LocalDateTime now = LocalDateTime.now();
        if (!graphClient.isConfigured()) {
            for (PurchaseExcelRecord rec : records) {
                rec.setGraphSyncStatus(PurchaseExcelRecord.SyncStatus.LOCAL_ONLY);
                rec.setLastSyncedAt(now);
                rec.setLastError(null);
                recordRepository.save(rec);
            }
            job.setStatus(PurchaseExcelSyncJob.Status.SYNCED);
            job.setLastSyncedAt(now);
            job.setNextRetryAt(null);
            job.setLastError(null);
            syncJobRepository.save(job);
            return;
        }

        job.setAttempts(job.getAttempts() + 1);
        try {
            for (PurchaseExcelRecord rec : records) {
                int rowIdx = graphClient.upsertRow(rec);
                rec.setGraphRowIndex(rowIdx);
                rec.setGraphSyncStatus(PurchaseExcelRecord.SyncStatus.SYNCED);
                rec.setLastSyncedAt(now);
                rec.setSyncAttempts(rec.getSyncAttempts() + 1);
                rec.setLastError(null);
                recordRepository.save(rec);
            }
            job.setStatus(PurchaseExcelSyncJob.Status.SYNCED);
            job.setLastSyncedAt(now);
            job.setNextRetryAt(null);
            job.setLastError(null);
            syncJobRepository.save(job);
        } catch (Exception ex) {
            String err = truncateError(ex.getMessage());
            for (PurchaseExcelRecord rec : records) {
                rec.setGraphSyncStatus(PurchaseExcelRecord.SyncStatus.FAILED);
                rec.setSyncAttempts(rec.getSyncAttempts() + 1);
                rec.setLastError(err);
                recordRepository.save(rec);
            }
            job.setStatus(PurchaseExcelSyncJob.Status.FAILED);
            job.setLastError(err);
            job.setNextRetryAt(now.plusMinutes(backoffMinutes(job.getAttempts())));
            syncJobRepository.save(job);
            log.warn("Excel sync failed for order {} (attempt {}): {}", job.getOrderNumber(), job.getAttempts(), err);
        }
    }

    @Scheduled(fixedDelay = 30000)
    public void retryPendingSyncJobs() {
        List<PurchaseExcelSyncJob> due = syncJobRepository
                .findByStatusInAndNextRetryAtLessThanEqualOrderByUpdatedAtAsc(
                        List.of(PurchaseExcelSyncJob.Status.PENDING, PurchaseExcelSyncJob.Status.FAILED, PurchaseExcelSyncJob.Status.RETRYING),
                        LocalDateTime.now());
        for (PurchaseExcelSyncJob job : due) {
            if (job.getAttempts() >= job.getMaxAttempts()) continue;
            selfProvider.getObject().syncOrderExternal(job.getOrderId());
        }
    }

    public int backfillAllOrders() {
        List<Long> pendingOrderIds = selfProvider.getObject().prepareBackfillOrders();
        for (Long orderId : pendingOrderIds) {
            selfProvider.getObject().syncOrderExternal(orderId);
        }
        return pendingOrderIds.size();
    }

    @Transactional
    public List<Long> prepareBackfillOrders() {
        List<Order> orders = orderRepository.findAll(Sort.by(Sort.Direction.ASC, "createdAt"));
        for (Order order : orders) {
            upsertOrderRecordsInternal(order);
        }
        return syncJobRepository.findByStatusInOrderByUpdatedAtAsc(List.of(PurchaseExcelSyncJob.Status.PENDING))
                .stream()
                .map(PurchaseExcelSyncJob::getOrderId)
                .toList();
    }

    public Map<String, Object> retryAllFailedAndPending() {
        List<Long> orderIds = selfProvider.getObject().prepareRetryOrders();
        for (Long orderId : orderIds) {
            selfProvider.getObject().syncOrderExternal(orderId);
        }
        Map<String, Object> res = new LinkedHashMap<>(getWorkbookStatus());
        res.put("retriedOrders", orderIds.size());
        return res;
    }

    @Transactional
    public List<Long> prepareRetryOrders() {
        prepareBackfillOrders();
        List<PurchaseExcelSyncJob> jobs = syncJobRepository.findByStatusInOrderByUpdatedAtAsc(
                List.of(PurchaseExcelSyncJob.Status.PENDING, PurchaseExcelSyncJob.Status.FAILED, PurchaseExcelSyncJob.Status.RETRYING));
        List<Long> orderIds = new ArrayList<>();
        for (PurchaseExcelSyncJob job : jobs) {
            job.setStatus(PurchaseExcelSyncJob.Status.RETRYING);
            job.setAttempts(0);
            job.setNextRetryAt(LocalDateTime.now());
            syncJobRepository.save(job);
            orderIds.add(job.getOrderId());
        }
        return orderIds;
    }

    public Page<PurchaseExcelRecord> getLiveRecords(LocalDateTime from,
                                                    LocalDateTime to,
                                                    Long productId,
                                                    String query,
                                                    String paymentStatus,
                                                    String orderStatus,
                                                    int page,
                                                    int size) {
        PageRequest pageable = PageRequest.of(
                Math.max(0, page),
                Math.max(1, Math.min(size, 200)),
                Sort.by(Sort.Direction.DESC, "orderDate").and(Sort.by(Sort.Direction.DESC, "id")));
        return recordRepository.searchFiltered(from, to, productId, query, paymentStatus, orderStatus, pageable);
    }

    public byte[] exportLiveWorkbookXlsx(LocalDateTime from,
                                         LocalDateTime to,
                                         Long productId,
                                         String query,
                                         String paymentStatus,
                                         String orderStatus) throws IOException {
        List<PurchaseExcelRecord> records = recordRepository.searchFiltered(
                from, to, productId, query, paymentStatus, orderStatus);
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
                r.getOrderStatus(),
                Boolean.TRUE.equals(r.getCountedAsSuccessful()) ? "YES" : "NO"
        )).toList();
        ReportExportService.ReportTable table = new ReportExportService.ReportTable(
                "Purchase Excel Report", WORKBOOK_HEADERS, rows, Map.of("records", rows.size()));
        return reportExportService.toXlsx(table);
    }

    public Map<String, Object> getWorkbookStatus() {
        long synced = syncJobRepository.countByStatus(PurchaseExcelSyncJob.Status.SYNCED);
        long pending = syncJobRepository.countByStatus(PurchaseExcelSyncJob.Status.PENDING)
                + syncJobRepository.countByStatus(PurchaseExcelSyncJob.Status.RETRYING);
        long failed = syncJobRepository.countByStatus(PurchaseExcelSyncJob.Status.FAILED);
        LocalDateTime lastSuccess = syncJobRepository
                .findTopByStatusOrderByLastSyncedAtDesc(PurchaseExcelSyncJob.Status.SYNCED)
                .map(PurchaseExcelSyncJob::getLastSyncedAt)
                .orElse(null);

        String overallStatus;
        if (failed > 0) overallStatus = "ATTENTION_NEEDED";
        else if (pending > 0) overallStatus = "SYNCING";
        else overallStatus = "UP_TO_DATE";

        Map<String, Object> map = new LinkedHashMap<>();
        map.put("syncMode", graphClient.isConfigured() ? "MICROSOFT_GRAPH_EXCEL_ONLINE" : "CENTRALIZED_POSTGRES_WORKBOOK");
        map.put("graphConfigured", graphClient.isConfigured());
        map.put("workbookWebUrl", graphClient.getWorkbookWebUrl());
        map.put("overallStatus", overallStatus);
        map.put("lastSuccessfulSyncAt", lastSuccess);
        map.put("totalRows", recordRepository.count());
        map.put("syncedOrders", synced);
        map.put("pendingOrders", pending);
        map.put("failedOrders", failed);
        return map;
    }

    public String getOrderSyncStatusLabel(Long orderId) {
        if (orderId == null) return "PENDING";
        return syncJobRepository.findByOrderId(orderId)
                .map(j -> j.getStatus().name())
                .orElse("PENDING");
    }

    private void upsertOrderRecordsInternal(Order order) {
        Payment payment = paymentRepository.findByOrderId(order.getId()).orElse(order.getPayment());
        String txId = resolveTransactionId(payment);
        String paymentMethod = payment != null && StringUtils.hasText(payment.getPaymentMethod())
                ? payment.getPaymentMethod()
                : (payment != null ? payment.getPaymentGateway() : "RAZORPAY");
        boolean isSuccessful = isSuccessfulOrder(order);
        String customerName = order.getUser().getFirstName() + " " + order.getUser().getLastName();
        LocalDateTime orderDate = order.getCreatedAt() != null ? order.getCreatedAt() : LocalDateTime.now();

        List<OrderItem> items = order.getItems() != null ? order.getItems() : List.of();
        for (OrderItem item : items) {
            String rowKey = order.getId() + ":" + item.getId();
            PurchaseExcelRecord rec = recordRepository.findByRowKey(rowKey).orElseGet(PurchaseExcelRecord::new);
            rec.setRowKey(rowKey);
            rec.setOrderId(order.getId());
            rec.setOrderNumber(order.getOrderNumber());
            rec.setOrderItemId(item.getId());
            rec.setCustomerId(order.getUser().getId());
            rec.setCustomerName(customerName.trim());
            rec.setCustomerEmail(order.getUser().getEmail());
            rec.setCustomerPhone(order.getUser().getPhone());
            rec.setProductId(item.getProduct().getId());
            rec.setProductName(item.getProductName());
            rec.setQuantity(item.getQuantity());
            rec.setUnitPrice(item.getUnitPrice());
            rec.setLineTotal(item.getTotalPrice());
            rec.setOrderTotal(order.getTotalAmount());
            rec.setPaymentStatus(order.getPaymentStatus().name());
            rec.setPaymentMethod(paymentMethod);
            rec.setTransactionId(txId);
            rec.setOrderDate(orderDate);
            rec.setDeliveryAddress(order.getShippingAddressSnapshot());
            rec.setOrderStatus(order.getOrderStatus().name());
            rec.setCountedAsSuccessful(isSuccessful);
            if (rec.getGraphSyncStatus() == null) {
                rec.setGraphSyncStatus(PurchaseExcelRecord.SyncStatus.PENDING);
            } else if (graphClient.isConfigured()) {
                rec.setGraphSyncStatus(PurchaseExcelRecord.SyncStatus.PENDING);
            }
            recordRepository.save(rec);
        }

        PurchaseExcelSyncJob job = syncJobRepository.findByOrderId(order.getId()).orElseGet(() ->
                PurchaseExcelSyncJob.builder()
                        .orderId(order.getId())
                        .orderNumber(order.getOrderNumber())
                        .build());
        job.setOrderNumber(order.getOrderNumber());
        job.setStatus(PurchaseExcelSyncJob.Status.PENDING);
        job.setNextRetryAt(LocalDateTime.now());
        syncJobRepository.save(job);
    }

    public static boolean isSuccessfulOrder(Order order) {
        return order.getPaymentStatus() == Order.PaymentStatus.PAID
                && order.getOrderStatus() != Order.OrderStatus.CANCELLED
                && order.getOrderStatus() != Order.OrderStatus.REFUNDED;
    }

    private static String resolveTransactionId(Payment payment) {
        if (payment == null) return "";
        if (StringUtils.hasText(payment.getRazorpayPaymentId())) return payment.getRazorpayPaymentId();
        if (StringUtils.hasText(payment.getRazorpayOrderId())) return payment.getRazorpayOrderId();
        return "";
    }

    private static long backoffMinutes(int attempt) {
        return switch (Math.max(1, attempt)) {
            case 1 -> 1;
            case 2 -> 2;
            case 3 -> 5;
            case 4 -> 10;
            default -> 20;
        };
    }

    private static String safe(String s) {
        return s != null ? s : "";
    }

    private static String truncateError(String msg) {
        if (msg == null) return "Unknown synchronization error";
        return msg.length() > 950 ? msg.substring(0, 950) : msg;
    }
}

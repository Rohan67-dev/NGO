package com.ngo.impact.controller.admin;

import com.ngo.impact.dto.ApiResponse;
import com.ngo.impact.entity.ContactMessage;
import com.ngo.impact.entity.EmailNotification;
import com.ngo.impact.entity.Order;
import com.ngo.impact.entity.Product;
import com.ngo.impact.entity.PurchaseExcelSyncJob;
import com.ngo.impact.repository.ContactMessageRepository;
import com.ngo.impact.repository.OrderRepository;
import com.ngo.impact.repository.ProductRepository;
import com.ngo.impact.repository.PurchaseExcelSyncJobRepository;
import com.ngo.impact.security.RolePermissionService;
import com.ngo.impact.security.UserPrincipal;
import com.ngo.impact.service.AuditLogService;
import com.ngo.impact.service.EmailNotificationService;
import com.ngo.impact.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/admin/notifications")
@PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'STAFF', 'INVENTORY_MANAGER', 'DISPATCHER')")
@RequiredArgsConstructor
public class AdminNotificationController {

    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final ContactMessageRepository contactMessageRepository;
    private final RolePermissionService rolePermissionService;
    private final PurchaseExcelSyncJobRepository excelSyncJobRepository;
    private final EmailNotificationService emailNotificationService;
    private final AuditLogService auditLogService;

    @GetMapping
    public ResponseEntity<ApiResponse<Map<String, Object>>> getNotifications(@AuthenticationPrincipal UserPrincipal principal) {
        User.Role role = User.Role.valueOf(principal.getAuthorities().iterator().next().getAuthority().replace("ROLE_", ""));
        List<String> perms = rolePermissionService.getPermissions(role);

        List<Map<String, Object>> alerts = new ArrayList<>();

        if (perms.contains("ORDERS_READ")) {
            long refundsDue = orderRepository.countByPaymentStatusAndOrderStatus(
                    Order.PaymentStatus.PAID, Order.OrderStatus.CANCELLED);
            if (refundsDue > 0) {
                alerts.add(alert("refunds-due", "CRITICAL", "Refunds Pending",
                        refundsDue + " paid order(s) were cancelled and require a Razorpay refund.", "/orders?orderStatus=CANCELLED&paymentStatus=PAID"));
            }
            long confirmedOrders = orderRepository.countByOrderStatus(Order.OrderStatus.CONFIRMED);
            if (confirmedOrders > 0) {
                alerts.add(alert("orders-confirmed", "INFO", "Orders Ready for Fulfillment",
                        confirmedOrders + " paid order(s) are awaiting processing and dispatch.", "/orders?orderStatus=CONFIRMED"));
            }
        }

        if (perms.contains("PRODUCTS_READ")) {
            long outOfStock = productRepository.countByStatus(Product.Status.OUT_OF_STOCK);
            if (outOfStock > 0) {
                alerts.add(alert("out-of-stock", "WARNING", "Out-of-Stock Products",
                        outOfStock + " product(s) currently have zero stock.", "/inventory?filter=OUT"));
            }
            long lowStock = productRepository.countByStockQuantityLessThanAndStatusNot(10, Product.Status.INACTIVE);
            if (lowStock > 0) {
                alerts.add(alert("low-stock", "WARNING", "Low Stock Alert",
                        lowStock + " active product(s) are below the 10-unit threshold.", "/inventory?filter=LOW"));
            }
        }

        if (perms.contains("MESSAGES_MANAGE")) {
            long unreadMessages = contactMessageRepository.countByStatus(ContactMessage.Status.NEW);
            if (unreadMessages > 0) {
                alerts.add(alert("new-messages", "INFO", "Unread Contact Messages",
                        unreadMessages + " new enquiry message(s) need attention.", "/messages?status=NEW"));
            }
        }

        if (perms.contains("ORDERS_READ") && (role == User.Role.ADMIN || role == User.Role.SUPER_ADMIN)) {
            long failedExcel = excelSyncJobRepository.countByStatus(PurchaseExcelSyncJob.Status.FAILED);
            if (failedExcel > 0) {
                alerts.add(alert("excel-sync-failed", "WARNING", "Purchase Excel Sync Attention",
                        failedExcel + " order(s) failed to synchronize with Excel Online and are queued for retry.", "/purchase-excel"));
            }
        }

        return ResponseEntity.ok(ApiResponse.success(Map.of(
                "unreadCount", alerts.size(),
                "items", alerts
        )));
    }

    @GetMapping("/emails")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getEmailDeliveryLogs(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String eventType,
            @RequestParam(required = false) String query,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        Page<EmailNotification> logs = emailNotificationService.searchNotifications(status, eventType, query, page, size);
        return ResponseEntity.ok(ApiResponse.success(Map.of(
                "logs", logs,
                "summary", emailNotificationService.getDeliverySummary(),
                "smtpConfigured", emailNotificationService.isSmtpReady()
        )));
    }

    @PostMapping("/emails/{id}/retry")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<EmailNotification>> retryEmail(@PathVariable Long id) {
        EmailNotification retried = emailNotificationService.retryNotificationNow(id);
        auditLogService.logCurrentActor("EMAIL_NOTIFICATION_RETRIED", "EMAIL_NOTIFICATION", String.valueOf(id),
                "Manually retried email notification #" + id + " (status=" + retried.getStatus() + ")");
        return ResponseEntity.ok(ApiResponse.success("Email retry processed", retried));
    }

    private static Map<String, Object> alert(String id, String severity, String title, String message, String route) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("severity", severity);
        m.put("title", title);
        m.put("message", message);
        m.put("route", route);
        return m;
    }
}

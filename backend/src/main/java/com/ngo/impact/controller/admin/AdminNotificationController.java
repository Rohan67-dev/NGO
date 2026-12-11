package com.ngo.impact.controller.admin;

import com.ngo.impact.dto.ApiResponse;
import com.ngo.impact.entity.ContactMessage;
import com.ngo.impact.entity.Order;
import com.ngo.impact.entity.Product;
import com.ngo.impact.repository.ContactMessageRepository;
import com.ngo.impact.repository.OrderRepository;
import com.ngo.impact.repository.ProductRepository;
import com.ngo.impact.security.RolePermissionService;
import com.ngo.impact.security.UserPrincipal;
import com.ngo.impact.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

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

        return ResponseEntity.ok(ApiResponse.success(Map.of(
                "unreadCount", alerts.size(),
                "items", alerts
        )));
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

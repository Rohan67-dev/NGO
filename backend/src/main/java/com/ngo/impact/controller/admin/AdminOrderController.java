package com.ngo.impact.controller.admin;

import com.ngo.impact.dto.ApiResponse;
import com.ngo.impact.dto.OrderDTO;
import com.ngo.impact.dto.OrderStatusUpdateRequest;
import com.ngo.impact.service.AuditLogService;
import com.ngo.impact.service.OrderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/admin/orders")
@PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'STAFF', 'DISPATCHER')")
@RequiredArgsConstructor
public class AdminOrderController {

    private final OrderService orderService;
    private final AuditLogService auditLogService;

    @GetMapping
    public ResponseEntity<ApiResponse<Page<OrderDTO>>> getAllOrders(
            @RequestParam(required = false) String orderStatus,
            @RequestParam(required = false) String paymentStatus,
            @RequestParam(required = false) String query,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size) {
        Page<OrderDTO> orders = orderService.searchOrdersAdmin(orderStatus, paymentStatus, query, from, to, page, size);
        return ResponseEntity.ok(ApiResponse.success(orders));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<OrderDTO>> getOrder(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(orderService.getOrderAdmin(id)));
    }

    @PutMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<OrderDTO>> updateOrderStatus(
            @PathVariable Long id,
            @Valid @RequestBody OrderStatusUpdateRequest request) {
        OrderDTO updatedOrder = orderService.updateOrderStatus(id, request.getOrderStatus(), request.getTrackingNumber(), request.getShippingCarrier());
        auditLogService.logCurrentActor("ORDER_STATUS_UPDATED", "ORDER", updatedOrder.getOrderNumber(),
                "Order " + updatedOrder.getOrderNumber() + " -> " + updatedOrder.getOrderStatus()
                        + (updatedOrder.getTrackingNumber() != null ? " (tracking: " + updatedOrder.getTrackingNumber() + ")" : ""));
        return ResponseEntity.ok(ApiResponse.success("Order status updated successfully", updatedOrder));
    }

    @PutMapping("/{id}/assign")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<OrderDTO>> assignOrder(
            @PathVariable Long id,
            @RequestBody java.util.Map<String, Long> body) {
        Long staffUserId = body != null ? body.get("staffUserId") : null;
        if (staffUserId == null) {
            throw new com.ngo.impact.exception.BadRequestException("staffUserId is required");
        }
        OrderDTO updatedOrder = orderService.assignOrder(id, staffUserId);
        auditLogService.logCurrentActor("ORDER_ASSIGNED", "ORDER", updatedOrder.getOrderNumber(),
                "Assigned order " + updatedOrder.getOrderNumber() + " to " + updatedOrder.getAssignedToEmail());
        return ResponseEntity.ok(ApiResponse.success("Order assigned successfully", updatedOrder));
    }
}

package com.ngo.impact.controller.admin;

import com.ngo.impact.dto.AdminPaymentDTO;
import com.ngo.impact.dto.ApiResponse;
import com.ngo.impact.entity.Payment;
import com.ngo.impact.exception.BadRequestException;
import com.ngo.impact.exception.ResourceNotFoundException;
import com.ngo.impact.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.Locale;

@RestController
@RequestMapping("/api/admin/payments")
@PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'STAFF', 'DISPATCHER')")
@RequiredArgsConstructor
public class AdminPaymentController {

    private final PaymentRepository paymentRepository;

    @GetMapping
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<Page<AdminPaymentDTO>>> listPayments(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String query,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Payment.Status parsedStatus = null;
        if (StringUtils.hasText(status)) {
            try {
                parsedStatus = Payment.Status.valueOf(status.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw new BadRequestException("Invalid payment status: " + status);
            }
        }
        Page<AdminPaymentDTO> result = paymentRepository.searchAdmin(
                parsedStatus,
                StringUtils.hasText(query) ? query.trim() : null,
                from != null ? from.atStartOfDay() : null,
                to != null ? to.atTime(23, 59, 59) : null,
                PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 100)), Sort.by(Sort.Direction.DESC, "createdAt"))
        ).map(this::mapToDTO);
        return ResponseEntity.ok(ApiResponse.success(result));
    }

    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<AdminPaymentDTO>> getPayment(@PathVariable Long id) {
        Payment payment = paymentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Payment record not found"));
        return ResponseEntity.ok(ApiResponse.success(mapToDTO(payment)));
    }

    private AdminPaymentDTO mapToDTO(Payment p) {
        return AdminPaymentDTO.builder()
                .id(p.getId())
                .orderId(p.getOrder().getId())
                .orderNumber(p.getOrder().getOrderNumber())
                .customerName(p.getOrder().getUser().getFirstName() + " " + p.getOrder().getUser().getLastName())
                .customerEmail(p.getOrder().getUser().getEmail())
                .paymentGateway(p.getPaymentGateway())
                .razorpayOrderId(p.getRazorpayOrderId())
                .razorpayPaymentId(p.getRazorpayPaymentId())
                .amount(p.getAmount())
                .currency(p.getCurrency())
                .status(p.getStatus().name())
                .orderStatus(p.getOrder().getOrderStatus().name())
                .paymentMethod(p.getPaymentMethod())
                .createdAt(p.getCreatedAt())
                .updatedAt(p.getUpdatedAt())
                .build();
    }
}

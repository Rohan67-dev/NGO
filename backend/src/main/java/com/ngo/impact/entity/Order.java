package com.ngo.impact.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "orders", indexes = {
    @Index(name = "idx_order_number", columnList = "orderNumber"),
    @Index(name = "idx_order_user", columnList = "user_id"),
    @Index(name = "idx_order_status", columnList = "orderStatus"),
    @Index(name = "idx_order_payment_status", columnList = "paymentStatus")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String orderNumber;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal subtotal;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal discountAmount;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal shippingAmount;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal taxAmount;

    @Column(nullable = false, precision = 10, scale = 2)
    @Builder.Default
    private BigDecimal giftFee = BigDecimal.ZERO;

    @Column(nullable = false)
    @Builder.Default
    private Boolean isGift = false;

    @Column(length = 300)
    private String giftMessage;

    @Column(nullable = false)
    @Builder.Default
    private Integer coinsEarned = 0;

    @Column(nullable = false)
    @Builder.Default
    private Integer coinsRedeemed = 0;

    @Column(nullable = false, precision = 10, scale = 2)
    @Builder.Default
    private BigDecimal coinDiscountAmount = BigDecimal.ZERO;

    public int getSafeCoinsEarned() {
        return coinsEarned != null ? coinsEarned : 0;
    }

    public int getSafeCoinsRedeemed() {
        return coinsRedeemed != null ? coinsRedeemed : 0;
    }

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal totalAmount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentStatus paymentStatus;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrderStatus orderStatus;

    // Snapshot of shipping address at time of order placement
    @Column(columnDefinition = "TEXT", nullable = false)
    private String shippingAddressSnapshot;

    private String trackingNumber;
    private String shippingCarrier;

    // F7: Delivery estimate snapshot
    private String deliveryZone;
    private Integer estimatedDeliveryDays;
    private LocalDate estimatedDeliveryDate;

    // F4: Assignment and Google Sheets row tracking
    private Long assignedToUserId;
    private String assignedToName;
    private String assignedToEmail;
    private Integer googleSheetRowNumber;

    /** Customer/staff-facing simplified stage: Placed -> Assigned -> Packed -> Shipped -> Delivered / Cancelled. */
    public String getDisplayStage() {
        return switch (orderStatus) {
            case PENDING, CONFIRMED -> assignedToUserId != null ? "ASSIGNED" : "PLACED";
            case PROCESSING -> "ASSIGNED";
            case PACKED -> "PACKED";
            case SHIPPED, OUT_FOR_DELIVERY -> "SHIPPED";
            case DELIVERED -> "DELIVERED";
            case CANCELLED, REFUNDED -> "CANCELLED";
        };
    }

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @Builder.Default
    private List<OrderItem> items = new ArrayList<>();

    @OneToOne(mappedBy = "order", cascade = CascadeType.ALL)
    private Payment payment;

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;

    public enum PaymentStatus {
        PENDING, PAID, FAILED, REFUNDED
    }

    public enum OrderStatus {
        PENDING, CONFIRMED, PROCESSING, PACKED, SHIPPED, OUT_FOR_DELIVERY, DELIVERED, CANCELLED, REFUNDED
    }
}

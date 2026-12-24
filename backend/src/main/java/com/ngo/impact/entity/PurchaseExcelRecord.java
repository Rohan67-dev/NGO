package com.ngo.impact.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "purchase_excel_records", indexes = {
        @Index(name = "idx_pxl_order_id", columnList = "order_id"),
        @Index(name = "idx_pxl_order_num", columnList = "order_number"),
        @Index(name = "idx_pxl_order_date", columnList = "order_date"),
        @Index(name = "idx_pxl_payment_status", columnList = "payment_status"),
        @Index(name = "idx_pxl_order_status", columnList = "order_status"),
        @Index(name = "idx_pxl_sync_status", columnList = "graph_sync_status")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PurchaseExcelRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "row_key", nullable = false, unique = true, length = 100)
    private String rowKey;

    @Column(name = "order_id", nullable = false)
    private Long orderId;

    @Column(name = "order_number", nullable = false, length = 100)
    private String orderNumber;

    @Column(name = "order_item_id", nullable = false)
    private Long orderItemId;

    @Column(name = "customer_id")
    private Long customerId;

    @Column(name = "customer_name", nullable = false)
    private String customerName;

    @Column(name = "customer_email", nullable = false)
    private String customerEmail;

    @Column(name = "customer_phone", length = 100)
    private String customerPhone;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "product_name", nullable = false)
    private String productName;

    @Column(nullable = false)
    private Integer quantity;

    @Column(name = "unit_price", nullable = false, precision = 10, scale = 2)
    private BigDecimal unitPrice;

    @Column(name = "line_total", nullable = false, precision = 12, scale = 2)
    private BigDecimal lineTotal;

    @Column(name = "order_total", nullable = false, precision = 12, scale = 2)
    private BigDecimal orderTotal;

    @Column(name = "payment_status", nullable = false, length = 40)
    private String paymentStatus;

    @Column(name = "payment_method", length = 80)
    private String paymentMethod;

    @Column(name = "transaction_id")
    private String transactionId;

    @Column(name = "order_date", nullable = false)
    private LocalDateTime orderDate;

    @Column(name = "delivery_address", columnDefinition = "TEXT", nullable = false)
    private String deliveryAddress;

    @Column(name = "order_status", nullable = false, length = 40)
    private String orderStatus;

    @Column(name = "counted_as_successful", nullable = false)
    @Builder.Default
    private Boolean countedAsSuccessful = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "graph_sync_status", nullable = false, length = 30)
    @Builder.Default
    private SyncStatus graphSyncStatus = SyncStatus.PENDING;

    @Column(name = "graph_row_index")
    private Integer graphRowIndex;

    @Column(name = "last_synced_at")
    private LocalDateTime lastSyncedAt;

    @Column(name = "sync_attempts", nullable = false)
    @Builder.Default
    private Integer syncAttempts = 0;

    @Column(name = "last_error", length = 1000)
    private String lastError;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public enum SyncStatus {
        PENDING, SYNCED, FAILED, LOCAL_ONLY
    }
}

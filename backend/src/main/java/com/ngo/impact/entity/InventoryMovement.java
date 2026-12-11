package com.ngo.impact.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * Tracks every stock change performed via admin adjustments, imports, or order lifecycle.
 */
@Entity
@Table(name = "inventory_movements", indexes = {
    @Index(name = "idx_inv_mov_product", columnList = "product_id"),
    @Index(name = "idx_inv_mov_created", columnList = "createdAt")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InventoryMovement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Column(nullable = false)
    private String productName;

    @Column(nullable = false)
    private String productSku;

    @Column(nullable = false)
    private Integer previousStock;

    @Column(nullable = false)
    private Integer changeAmount;

    @Column(nullable = false)
    private Integer newStock;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Reason reason;

    @Column(length = 500)
    private String note;

    @Column(nullable = false)
    private String performedByEmail;

    @CreationTimestamp
    @Column(updatable = false, nullable = false)
    private LocalDateTime createdAt;

    public enum Reason {
        RESTOCK, DAMAGE, CORRECTION, RETURN, ORDER_DEDUCTION, ORDER_CANCEL_RESTORE, CSV_IMPORT
    }
}

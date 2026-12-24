package com.ngo.impact.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "loyalty_coin_ledger", indexes = {
    @Index(name = "idx_lcl_user_id", columnList = "user_id"),
    @Index(name = "idx_lcl_order_id", columnList = "order_id"),
    @Index(name = "idx_lcl_entry_type", columnList = "entryType")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LoyaltyCoinLedger {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id")
    private Order order;

    private String orderNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private EntryType entryType;

    /** Signed delta: positive for credits, negative for debits/reversals. */
    @Column(nullable = false)
    private Integer coins;

    @Column(nullable = false)
    private Integer balanceAfter;

    @Column(nullable = false, length = 500)
    private String description;

    @CreationTimestamp
    @Column(updatable = false, nullable = false)
    private LocalDateTime createdAt;

    public enum EntryType {
        EARN,
        REDEEM,
        REVERSAL_EARN,
        REVERSAL_REDEEM
    }
}

package com.ngo.impact.repository;

import com.ngo.impact.entity.LoyaltyCoinLedger;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LoyaltyCoinLedgerRepository extends JpaRepository<LoyaltyCoinLedger, Long> {
    List<LoyaltyCoinLedger> findByUserIdOrderByCreatedAtDesc(Long userId);
    boolean existsByOrderIdAndEntryType(Long orderId, LoyaltyCoinLedger.EntryType entryType);
}

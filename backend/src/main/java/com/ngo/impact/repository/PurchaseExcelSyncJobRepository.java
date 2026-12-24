package com.ngo.impact.repository;

import com.ngo.impact.entity.PurchaseExcelSyncJob;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface PurchaseExcelSyncJobRepository extends JpaRepository<PurchaseExcelSyncJob, Long> {
    Optional<PurchaseExcelSyncJob> findByOrderId(Long orderId);
    List<PurchaseExcelSyncJob> findByStatusInAndNextRetryAtLessThanEqualOrderByUpdatedAtAsc(
            Collection<PurchaseExcelSyncJob.Status> statuses, LocalDateTime now);
    List<PurchaseExcelSyncJob> findByStatusInOrderByUpdatedAtAsc(Collection<PurchaseExcelSyncJob.Status> statuses);
    Optional<PurchaseExcelSyncJob> findTopByStatusOrderByLastSyncedAtDesc(PurchaseExcelSyncJob.Status status);
    long countByStatus(PurchaseExcelSyncJob.Status status);
}

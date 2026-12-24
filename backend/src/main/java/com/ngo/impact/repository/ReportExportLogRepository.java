package com.ngo.impact.repository;

import com.ngo.impact.entity.ReportExportLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ReportExportLogRepository extends JpaRepository<ReportExportLog, Long> {
    Page<ReportExportLog> findAllByOrderByCreatedAtDesc(Pageable pageable);
    Page<ReportExportLog> findByAdminUserIdOrderByCreatedAtDesc(Long adminUserId, Pageable pageable);
}

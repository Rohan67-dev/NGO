package com.ngo.impact.repository;

import com.ngo.impact.entity.ImportJob;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ImportJobRepository extends JpaRepository<ImportJob, Long> {
    Page<ImportJob> findAllByOrderByCreatedAtDesc(Pageable pageable);
    Page<ImportJob> findByEntityTypeOrderByCreatedAtDesc(ImportJob.EntityType entityType, Pageable pageable);
}

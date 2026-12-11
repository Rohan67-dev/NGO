package com.ngo.impact.repository;

import com.ngo.impact.entity.AnnualPerformanceReport;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AnnualPerformanceReportRepository extends JpaRepository<AnnualPerformanceReport, Long> {
    Optional<AnnualPerformanceReport> findByReportYear(Integer reportYear);
    List<AnnualPerformanceReport> findAllByOrderByReportYearDesc();
}

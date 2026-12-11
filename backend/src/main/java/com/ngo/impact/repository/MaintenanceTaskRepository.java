package com.ngo.impact.repository;

import com.ngo.impact.entity.MaintenanceTask;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Repository
public interface MaintenanceTaskRepository extends JpaRepository<MaintenanceTask, Long>, JpaSpecificationExecutor<MaintenanceTask> {
    long countByStatus(MaintenanceTask.Status status);

    default Page<MaintenanceTask> search(MaintenanceTask.Status status,
                                         MaintenanceTask.Category category,
                                         MaintenanceTask.Priority priority,
                                         boolean annualOnly,
                                         String query,
                                         Pageable pageable) {
        Specification<MaintenanceTask> spec = (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null) predicates.add(cb.equal(root.get("status"), status));
            if (category != null) predicates.add(cb.equal(root.get("category"), category));
            if (priority != null) predicates.add(cb.equal(root.get("priority"), priority));
            if (annualOnly) predicates.add(cb.isTrue(root.get("annualRecurring")));
            if (query != null && !query.isBlank()) {
                String pat = "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("title")), pat),
                        cb.like(cb.lower(cb.coalesce(root.get("description"), "")), pat),
                        cb.like(cb.lower(cb.coalesce(root.get("assignedTo"), "")), pat)
                ));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return findAll(spec, pageable);
    }
}

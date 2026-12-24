package com.ngo.impact.repository;

import com.ngo.impact.entity.EmailNotification;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface EmailNotificationRepository extends JpaRepository<EmailNotification, Long>, JpaSpecificationExecutor<EmailNotification> {

    Optional<EmailNotification> findByDedupKey(String dedupKey);

    List<EmailNotification> findByRelatedEntityTypeAndRelatedEntityId(String entityType, String entityId);

    List<EmailNotification> findByStatusInAndNextRetryAtLessThanEqualOrderByCreatedAtAsc(
            Collection<EmailNotification.Status> statuses, LocalDateTime now);

    long countByStatus(EmailNotification.Status status);

    default Page<EmailNotification> searchAdmin(EmailNotification.Status status,
                                                EmailNotification.EventType eventType,
                                                String query,
                                                Pageable pageable) {
        Specification<EmailNotification> spec = (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null) predicates.add(cb.equal(root.get("status"), status));
            if (eventType != null) predicates.add(cb.equal(root.get("eventType"), eventType));
            if (query != null && !query.isBlank()) {
                String pat = "%" + query.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("recipientEmail")), pat),
                        cb.like(cb.lower(root.get("subject")), pat),
                        cb.like(cb.lower(cb.coalesce(root.get("relatedEntityId"), "")), pat)
                ));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return findAll(spec, pageable);
    }
}

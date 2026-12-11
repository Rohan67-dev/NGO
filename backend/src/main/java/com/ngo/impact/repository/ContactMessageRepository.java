package com.ngo.impact.repository;

import com.ngo.impact.entity.ContactMessage;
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
public interface ContactMessageRepository extends JpaRepository<ContactMessage, Long>, JpaSpecificationExecutor<ContactMessage> {
    Page<ContactMessage> findByStatus(ContactMessage.Status status, Pageable pageable);
    long countByStatus(ContactMessage.Status status);

    default Page<ContactMessage> searchAdmin(ContactMessage.Status status,
                                             String category,
                                             Boolean archived,
                                             String query,
                                             Pageable pageable) {
        Specification<ContactMessage> spec = (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null) predicates.add(cb.equal(root.get("status"), status));
            if (category != null && !category.isBlank()) {
                predicates.add(cb.equal(cb.upper(cb.coalesce(root.get("category"), "GENERAL")),
                        category.trim().toUpperCase(Locale.ROOT)));
            }
            if (archived != null) {
                predicates.add(cb.equal(cb.coalesce(root.get("archived"), Boolean.FALSE), archived));
            }
            if (query != null && !query.isBlank()) {
                String pat = "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pat),
                        cb.like(cb.lower(root.get("email")), pat),
                        cb.like(cb.lower(root.get("subject")), pat),
                        cb.like(cb.lower(cb.coalesce(root.get("message"), "")), pat)
                ));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return findAll(spec, pageable);
    }
}

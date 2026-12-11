package com.ngo.impact.repository;

import com.ngo.impact.entity.Payment;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long>, JpaSpecificationExecutor<Payment> {
    Optional<Payment> findByOrderId(Long orderId);
    Optional<Payment> findByRazorpayOrderId(String razorpayOrderId);
    Optional<Payment> findByRazorpayPaymentId(String razorpayPaymentId);
    long countByStatus(Payment.Status status);

    default Page<Payment> searchAdmin(Payment.Status status,
                                      String query,
                                      LocalDateTime fromDate,
                                      LocalDateTime toDate,
                                      Pageable pageable) {
        Specification<Payment> spec = (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null) predicates.add(cb.equal(root.get("status"), status));
            if (fromDate != null) predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), fromDate));
            if (toDate != null) predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), toDate));
            if (query != null && !query.isBlank()) {
                String pat = "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
                var ord = root.join("order");
                var usr = ord.join("user");
                predicates.add(cb.or(
                        cb.like(cb.lower(ord.get("orderNumber")), pat),
                        cb.like(cb.lower(cb.coalesce(root.get("razorpayOrderId"), "")), pat),
                        cb.like(cb.lower(cb.coalesce(root.get("razorpayPaymentId"), "")), pat),
                        cb.like(cb.lower(usr.get("email")), pat)
                ));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return findAll(spec, pageable);
    }
}

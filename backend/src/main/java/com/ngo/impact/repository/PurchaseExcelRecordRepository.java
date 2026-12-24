package com.ngo.impact.repository;

import com.ngo.impact.entity.PurchaseExcelRecord;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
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
public interface PurchaseExcelRecordRepository extends JpaRepository<PurchaseExcelRecord, Long>, JpaSpecificationExecutor<PurchaseExcelRecord> {

    Optional<PurchaseExcelRecord> findByRowKey(String rowKey);

    List<PurchaseExcelRecord> findByOrderIdOrderByIdAsc(Long orderId);

    List<PurchaseExcelRecord> findAllByOrderByOrderDateDescIdDesc();

    default List<PurchaseExcelRecord> searchFiltered(LocalDateTime fromDate,
                                                     LocalDateTime toDate,
                                                     Long productId,
                                                     String customerQuery,
                                                     String paymentStatus,
                                                     String orderStatus) {
        return findAll(buildSpec(fromDate, toDate, productId, customerQuery, paymentStatus, orderStatus),
                Sort.by(Sort.Direction.DESC, "orderDate").and(Sort.by(Sort.Direction.DESC, "id")));
    }

    default Page<PurchaseExcelRecord> searchFiltered(LocalDateTime fromDate,
                                                     LocalDateTime toDate,
                                                     Long productId,
                                                     String customerQuery,
                                                     String paymentStatus,
                                                     String orderStatus,
                                                     Pageable pageable) {
        return findAll(buildSpec(fromDate, toDate, productId, customerQuery, paymentStatus, orderStatus), pageable);
    }

    private static Specification<PurchaseExcelRecord> buildSpec(LocalDateTime fromDate,
                                                                LocalDateTime toDate,
                                                                Long productId,
                                                                String customerQuery,
                                                                String paymentStatus,
                                                                String orderStatus) {
        return (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (fromDate != null) predicates.add(cb.greaterThanOrEqualTo(root.get("orderDate"), fromDate));
            if (toDate != null) predicates.add(cb.lessThanOrEqualTo(root.get("orderDate"), toDate));
            if (productId != null) predicates.add(cb.equal(root.get("productId"), productId));
            if (paymentStatus != null && !paymentStatus.isBlank()) {
                predicates.add(cb.equal(cb.upper(root.get("paymentStatus")), paymentStatus.trim().toUpperCase(Locale.ROOT)));
            }
            if (orderStatus != null && !orderStatus.isBlank()) {
                predicates.add(cb.equal(cb.upper(root.get("orderStatus")), orderStatus.trim().toUpperCase(Locale.ROOT)));
            }
            if (customerQuery != null && !customerQuery.isBlank()) {
                String pat = "%" + customerQuery.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("customerName")), pat),
                        cb.like(cb.lower(root.get("customerEmail")), pat),
                        cb.like(cb.lower(root.get("orderNumber")), pat),
                        cb.like(cb.lower(root.get("productName")), pat)
                ));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}

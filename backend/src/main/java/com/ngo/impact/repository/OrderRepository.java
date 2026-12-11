package com.ngo.impact.repository;

import com.ngo.impact.entity.Order;
import jakarta.persistence.LockModeType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Repository
public interface OrderRepository extends JpaRepository<Order, Long>, JpaSpecificationExecutor<Order> {
    Optional<Order> findByOrderNumber(String orderNumber);
    List<Order> findByUserIdOrderByCreatedAtDesc(Long userId);
    Page<Order> findByUserId(Long userId, Pageable pageable);

    List<Order> findByUserIdAndPaymentStatusInAndOrderStatusOrderByCreatedAtDesc(
            Long userId, List<Order.PaymentStatus> paymentStatuses, Order.OrderStatus orderStatus);

    /** Revenue = verified payments that were not cancelled or refunded. */
    @Query("SELECT SUM(o.totalAmount) FROM Order o WHERE o.paymentStatus = 'PAID' " +
           "AND o.orderStatus <> 'CANCELLED'")
    BigDecimal sumTotalRevenue();

    @Query("SELECT SUM(o.totalAmount) FROM Order o WHERE o.paymentStatus = 'PAID' " +
           "AND o.orderStatus <> 'CANCELLED' AND o.createdAt >= :fromDate AND o.createdAt <= :toDate")
    BigDecimal sumRevenueBetween(@Param("fromDate") LocalDateTime fromDate, @Param("toDate") LocalDateTime toDate);

    default List<Order> findBetween(LocalDateTime fromDate, LocalDateTime toDate) {
        Specification<Order> spec = (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (fromDate != null) predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), fromDate));
            if (toDate != null) predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), toDate));
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return findAll(spec, Sort.by(Sort.Direction.ASC, "createdAt"));
    }

    long countByPaymentStatus(Order.PaymentStatus status);
    long countByOrderStatus(Order.OrderStatus status);
    long countByPaymentStatusAndOrderStatus(Order.PaymentStatus paymentStatus, Order.OrderStatus orderStatus);

    default Page<Order> searchAdmin(Order.OrderStatus orderStatus,
                                    Order.PaymentStatus paymentStatus,
                                    String query,
                                    LocalDateTime fromDate,
                                    LocalDateTime toDate,
                                    Pageable pageable) {
        Specification<Order> spec = (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (orderStatus != null) predicates.add(cb.equal(root.get("orderStatus"), orderStatus));
            if (paymentStatus != null) predicates.add(cb.equal(root.get("paymentStatus"), paymentStatus));
            if (fromDate != null) predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), fromDate));
            if (toDate != null) predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), toDate));
            if (query != null && !query.isBlank()) {
                String pat = "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
                var user = root.join("user");
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("orderNumber")), pat),
                        cb.like(cb.lower(user.get("email")), pat),
                        cb.like(cb.lower(cb.concat(cb.concat(user.get("firstName"), " "), user.get("lastName"))), pat)
                ));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return findAll(spec, pageable);
    }

    default Page<Order> searchAdmin(Order.OrderStatus orderStatus, Order.PaymentStatus paymentStatus,
                                    String query, Pageable pageable) {
        return searchAdmin(orderStatus, paymentStatus, query, null, null, pageable);
    }

    /** Row lock so the checkout callback and the webhook cannot both process the same payment. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Order o WHERE o.id = :id")
    Optional<Order> findByIdForUpdate(@Param("id") Long id);
}

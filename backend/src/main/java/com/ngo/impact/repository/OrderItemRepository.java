package com.ngo.impact.repository;

import com.ngo.impact.entity.OrderItem;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {
    boolean existsByProductId(Long productId);

    @Query("SELECT oi.product.id, oi.productName, oi.productSku, SUM(oi.quantity), SUM(oi.totalPrice) " +
           "FROM OrderItem oi WHERE oi.order.paymentStatus = 'PAID' AND oi.order.orderStatus <> 'CANCELLED' " +
           "GROUP BY oi.product.id, oi.productName, oi.productSku " +
           "ORDER BY SUM(oi.totalPrice) DESC")
    List<Object[]> findTopSellingProducts(Pageable pageable);
}

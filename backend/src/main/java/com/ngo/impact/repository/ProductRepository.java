package com.ngo.impact.repository;

import com.ngo.impact.entity.Product;
import jakarta.persistence.LockModeType;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Repository
public interface ProductRepository extends JpaRepository<Product, Long>, JpaSpecificationExecutor<Product> {
    Optional<Product> findBySlug(String slug);
    Optional<Product> findBySku(String sku);
    List<Product> findBySourceSerialNoIgnoreCase(String sourceSerialNo);

    Page<Product> findByStatus(Product.Status status, Pageable pageable);

    /**
     * Storefront & admin product search built dynamically so PostgreSQL never sees untyped NULL predicates.
     */
    default Page<Product> searchProducts(Collection<Product.Status> statuses,
                                         Long categoryId,
                                         String query,
                                         BigDecimal minPrice,
                                         BigDecimal maxPrice,
                                         boolean inStockOnly,
                                         Pageable pageable) {
        Specification<Product> spec = (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (statuses != null && !statuses.isEmpty()) {
                predicates.add(root.get("status").in(statuses));
            }
            if (categoryId != null) {
                predicates.add(cb.equal(root.get("category").get("id"), categoryId));
            }
            if (query != null && !query.isBlank()) {
                String pat = "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pat),
                        cb.like(cb.lower(cb.coalesce(root.get("description"), "")), pat),
                        cb.like(cb.lower(cb.coalesce(root.get("material"), "")), pat),
                        cb.like(cb.lower(root.get("sku")), pat),
                        cb.like(cb.lower(cb.coalesce(root.get("amazonSkus"), "")), pat)
                ));
            }
            Expression<BigDecimal> effectivePrice = cb.coalesce(root.get("discountPrice"), root.get("price"));
            if (minPrice != null) {
                predicates.add(cb.greaterThanOrEqualTo(effectivePrice, minPrice));
            }
            if (maxPrice != null) {
                predicates.add(cb.lessThanOrEqualTo(effectivePrice, maxPrice));
            }
            if (inStockOnly) {
                predicates.add(cb.greaterThan(root.get("stockQuantity"), 0));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return findAll(spec, pageable);
    }

    List<Product> findByFeaturedTrueAndStatus(Product.Status status);

    List<Product> findByCategoryIdAndStatusAndIdNot(Long categoryId, Product.Status status, Long id, Pageable pageable);

    long countByStockQuantityLessThan(Integer threshold);

    long countByCategoryId(Long categoryId);

    long countByCategoryIdAndStatus(Long categoryId, Product.Status status);

    List<Product> findByStockQuantityLessThanAndStatusNotOrderByStockQuantityAsc(Integer threshold, Product.Status status, Pageable pageable);

    long countByStockQuantityLessThanAndStatusNot(Integer threshold, Product.Status status);

    long countByStatus(Product.Status status);
    long countByStockQuantity(Integer stockQuantity);

    default Page<Product> searchInventory(Long categoryId,
                                          String query,
                                          String stockFilter,
                                          int threshold,
                                          Pageable pageable) {
        Specification<Product> spec = (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (categoryId != null) {
                predicates.add(cb.equal(root.get("category").get("id"), categoryId));
            }
            if (query != null && !query.isBlank()) {
                String pat = "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pat),
                        cb.like(cb.lower(root.get("sku")), pat),
                        cb.like(cb.lower(cb.coalesce(root.get("amazonSkus"), "")), pat)
                ));
            }
            if ("LOW".equals(stockFilter)) {
                predicates.add(cb.greaterThan(root.get("stockQuantity"), 0));
                predicates.add(cb.lessThan(root.get("stockQuantity"), threshold));
                predicates.add(cb.notEqual(root.get("status"), Product.Status.INACTIVE));
            } else if ("OUT".equals(stockFilter)) {
                predicates.add(cb.or(
                        cb.lessThanOrEqualTo(root.get("stockQuantity"), 0),
                        cb.equal(root.get("status"), Product.Status.OUT_OF_STOCK)
                ));
                predicates.add(cb.notEqual(root.get("status"), Product.Status.INACTIVE));
            } else if ("ALERT".equals(stockFilter)) {
                predicates.add(cb.lessThan(root.get("stockQuantity"), threshold));
                predicates.add(cb.notEqual(root.get("status"), Product.Status.INACTIVE));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return findAll(spec, pageable);
    }

    /** Row lock used when decrementing / restoring inventory so concurrent payments cannot oversell. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Product p WHERE p.id = :id")
    Optional<Product> findByIdForUpdate(@Param("id") Long id);
}

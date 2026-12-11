package com.ngo.impact.service;

import com.ngo.impact.dto.InventoryMovementDTO;
import com.ngo.impact.dto.ProductDTO;
import com.ngo.impact.dto.StockAdjustmentRequest;
import com.ngo.impact.entity.InventoryMovement;
import com.ngo.impact.entity.Product;
import com.ngo.impact.exception.BadRequestException;
import com.ngo.impact.exception.ResourceNotFoundException;
import com.ngo.impact.repository.InventoryMovementRepository;
import com.ngo.impact.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class InventoryService {

    public static final int DEFAULT_LOW_STOCK_THRESHOLD = 10;

    private final ProductRepository productRepository;
    private final InventoryMovementRepository movementRepository;
    private final ProductService productService;
    private final AuditLogService auditLogService;

    @Transactional(readOnly = true)
    public Map<String, Object> getSummary() {
        List<Product> all = productRepository.findAll();
        long active = 0;
        long lowStock = 0;
        long outOfStock = 0;
        long totalUnits = 0;
        BigDecimal totalValue = BigDecimal.ZERO;

        for (Product p : all) {
            if (p.getStatus() == Product.Status.ACTIVE) active++;
            if (p.getStatus() != Product.Status.INACTIVE) {
                int qty = p.getStockQuantity() != null ? p.getStockQuantity() : 0;
                totalUnits += qty;
                BigDecimal unit = p.getDiscountPrice() != null ? p.getDiscountPrice() : p.getPrice();
                if (unit != null) {
                    totalValue = totalValue.add(unit.multiply(BigDecimal.valueOf(qty)));
                }
                if (qty <= 0 || p.getStatus() == Product.Status.OUT_OF_STOCK) {
                    outOfStock++;
                } else if (qty < DEFAULT_LOW_STOCK_THRESHOLD) {
                    lowStock++;
                }
            }
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalSkus", all.size());
        summary.put("activeProducts", active);
        summary.put("lowStockCount", lowStock);
        summary.put("outOfStockCount", outOfStock);
        summary.put("totalUnits", totalUnits);
        summary.put("totalInventoryValue", totalValue);
        summary.put("lowStockThreshold", DEFAULT_LOW_STOCK_THRESHOLD);
        return summary;
    }

    @Transactional(readOnly = true)
    public Page<ProductDTO> searchInventory(String filter, Long categoryId, String query, int page, int size) {
        String normalizedFilter = StringUtils.hasText(filter) ? filter.trim().toUpperCase(Locale.ROOT) : "ALL";
        if (!List.of("ALL", "LOW", "OUT", "ALERT").contains(normalizedFilter)) {
            normalizedFilter = "ALL";
        }
        return productRepository.searchInventory(
                categoryId,
                StringUtils.hasText(query) ? query.trim() : null,
                normalizedFilter,
                DEFAULT_LOW_STOCK_THRESHOLD,
                PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 100)), Sort.by("stockQuantity").ascending().and(Sort.by("id")))
        ).map(productService::mapToDTO);
    }

    @Transactional
    public ProductDTO adjustStock(Long productId, StockAdjustmentRequest request, String actorEmail) {
        if (request.getNewStock() < 0) {
            throw new BadRequestException("Stock quantity cannot be negative");
        }
        InventoryMovement.Reason reason;
        try {
            reason = InventoryMovement.Reason.valueOf(request.getReason().trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Invalid adjustment reason: " + request.getReason());
        }

        Product product = productRepository.findByIdForUpdate(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
        int previous = product.getStockQuantity() != null ? product.getStockQuantity() : 0;
        int next = request.getNewStock();
        int delta = next - previous;

        product.setStockQuantity(next);
        ProductService.syncStockStatus(product);
        Product saved = productRepository.save(product);

        recordMovement(saved, previous, delta, next, reason, request.getNote(), actorEmail);
        auditLogService.logCurrentActor("INVENTORY_ADJUSTED", "PRODUCT", String.valueOf(saved.getId()),
                "Adjusted " + saved.getSku() + " stock: " + previous + " -> " + next + " (" + reason + ")");
        return productService.mapToDTO(saved);
    }

    @Transactional(readOnly = true)
    public Page<InventoryMovementDTO> getMovements(Long productId, int page, int size) {
        PageRequest pageable = PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 100)));
        Page<InventoryMovement> rows = productId != null
                ? movementRepository.findByProductIdOrderByCreatedAtDesc(productId, pageable)
                : movementRepository.findAllByOrderByCreatedAtDesc(pageable);
        return rows.map(this::mapMovement);
    }

    public void recordMovement(Product product, int previous, int delta, int next,
                               InventoryMovement.Reason reason, String note, String actorEmail) {
        movementRepository.save(InventoryMovement.builder()
                .product(product)
                .productName(product.getName())
                .productSku(product.getSku())
                .previousStock(previous)
                .changeAmount(delta)
                .newStock(next)
                .reason(reason)
                .note(StringUtils.hasText(note) ? note.trim() : null)
                .performedByEmail(StringUtils.hasText(actorEmail) ? actorEmail : "system")
                .build());
    }

    private InventoryMovementDTO mapMovement(InventoryMovement m) {
        return InventoryMovementDTO.builder()
                .id(m.getId())
                .productId(m.getProduct().getId())
                .productName(m.getProductName())
                .productSku(m.getProductSku())
                .previousStock(m.getPreviousStock())
                .changeAmount(m.getChangeAmount())
                .newStock(m.getNewStock())
                .reason(m.getReason().name())
                .note(m.getNote())
                .performedByEmail(m.getPerformedByEmail())
                .createdAt(m.getCreatedAt())
                .build();
    }
}

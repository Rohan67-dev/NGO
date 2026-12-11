package com.ngo.impact.controller.admin;

import com.ngo.impact.dto.ApiResponse;
import com.ngo.impact.dto.InventoryMovementDTO;
import com.ngo.impact.dto.ProductDTO;
import com.ngo.impact.dto.StockAdjustmentRequest;
import com.ngo.impact.security.UserPrincipal;
import com.ngo.impact.service.InventoryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/admin/inventory")
@PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'INVENTORY_MANAGER')")
@RequiredArgsConstructor
public class AdminInventoryController {

    private final InventoryService inventoryService;

    @GetMapping("/summary")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getSummary() {
        return ResponseEntity.ok(ApiResponse.success(inventoryService.getSummary()));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Page<ProductDTO>>> listInventory(
            @RequestParam(defaultValue = "ALL") String filter,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String query,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        return ResponseEntity.ok(ApiResponse.success(
                inventoryService.searchInventory(filter, categoryId, query, page, size)));
    }

    @PostMapping("/{productId}/adjust")
    public ResponseEntity<ApiResponse<ProductDTO>> adjustStock(
            @PathVariable Long productId,
            @Valid @RequestBody StockAdjustmentRequest request,
            @AuthenticationPrincipal UserPrincipal actor) {
        return ResponseEntity.ok(ApiResponse.success("Inventory updated",
                inventoryService.adjustStock(productId, request, actor.getEmail())));
    }

    @GetMapping("/movements")
    public ResponseEntity<ApiResponse<Page<InventoryMovementDTO>>> getMovements(
            @RequestParam(required = false) Long productId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        return ResponseEntity.ok(ApiResponse.success(inventoryService.getMovements(productId, page, size)));
    }
}

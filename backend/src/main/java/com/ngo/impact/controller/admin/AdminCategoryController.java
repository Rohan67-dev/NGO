package com.ngo.impact.controller.admin;

import com.ngo.impact.dto.ApiResponse;
import com.ngo.impact.dto.CategoryDTO;
import com.ngo.impact.service.AuditLogService;
import com.ngo.impact.service.CategoryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/categories")
@PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'STAFF', 'INVENTORY_MANAGER')")
@RequiredArgsConstructor
public class AdminCategoryController {

    private final CategoryService categoryService;
    private final AuditLogService auditLogService;

    @GetMapping
    public ResponseEntity<ApiResponse<List<CategoryDTO>>> listCategories() {
        return ResponseEntity.ok(ApiResponse.success(categoryService.getAllCategoriesAdmin()));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'INVENTORY_MANAGER')")
    public ResponseEntity<ApiResponse<CategoryDTO>> createCategory(@Valid @RequestBody CategoryDTO request) {
        CategoryDTO category = categoryService.createCategory(request);
        auditLogService.logCurrentActor("CATEGORY_CREATED", "CATEGORY", String.valueOf(category.getId()),
                "Created category: " + category.getName());
        return ResponseEntity.ok(ApiResponse.success("Category created successfully", category));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'INVENTORY_MANAGER')")
    public ResponseEntity<ApiResponse<CategoryDTO>> updateCategory(@PathVariable Long id, @Valid @RequestBody CategoryDTO request) {
        CategoryDTO category = categoryService.updateCategory(id, request);
        auditLogService.logCurrentActor("CATEGORY_UPDATED", "CATEGORY", String.valueOf(category.getId()),
                "Updated category: " + category.getName());
        return ResponseEntity.ok(ApiResponse.success("Category updated successfully", category));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'INVENTORY_MANAGER')")
    public ResponseEntity<ApiResponse<Void>> deleteCategory(@PathVariable Long id) {
        categoryService.deleteCategory(id);
        auditLogService.logCurrentActor("CATEGORY_DELETED", "CATEGORY", String.valueOf(id),
                "Deleted category #" + id);
        return ResponseEntity.ok(ApiResponse.success("Category deleted", null));
    }
}

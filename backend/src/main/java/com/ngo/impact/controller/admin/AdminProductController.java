package com.ngo.impact.controller.admin;

import com.ngo.impact.dto.ApiResponse;
import com.ngo.impact.dto.CatalogueImportResult;
import com.ngo.impact.dto.CreateProductRequest;
import com.ngo.impact.dto.ProductDTO;
import com.ngo.impact.exception.BadRequestException;
import com.ngo.impact.service.AuditLogService;
import com.ngo.impact.service.CatalogueImportService;
import com.ngo.impact.service.FileStorageService;
import com.ngo.impact.service.ProductService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/admin/products")
@PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'STAFF', 'INVENTORY_MANAGER')")
@RequiredArgsConstructor
public class AdminProductController {

    private final ProductService productService;
    private final CatalogueImportService catalogueImportService;
    private final FileStorageService fileStorageService;
    private final AuditLogService auditLogService;

    @PostMapping(value = "/upload-images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'INVENTORY_MANAGER')")
    public ResponseEntity<ApiResponse<List<String>>> uploadProductImages(
            @RequestParam("files") List<MultipartFile> files) {
        List<String> urls = fileStorageService.storeProductImages(files);
        return ResponseEntity.ok(ApiResponse.success("Images uploaded successfully", urls));
    }

    @PostMapping(value = "/upload-image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'INVENTORY_MANAGER')")
    public ResponseEntity<ApiResponse<String>> uploadProductImage(
            @RequestParam("file") MultipartFile file) {
        String url = fileStorageService.storeProductImage(file);
        return ResponseEntity.ok(ApiResponse.success("Image uploaded successfully", url));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Page<ProductDTO>>> listProducts(
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        return ResponseEntity.ok(ApiResponse.success(
                productService.searchProductsAdmin(categoryId, query, status, sortBy, sortDir, page, size)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ProductDTO>> getProduct(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(productService.getProductByIdAdmin(id)));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'INVENTORY_MANAGER')")
    public ResponseEntity<ApiResponse<ProductDTO>> createProduct(@Valid @RequestBody CreateProductRequest request) {
        ProductDTO product = productService.createProduct(request);
        auditLogService.logCurrentActor("PRODUCT_CREATED", "PRODUCT", String.valueOf(product.getId()),
                "Created product " + product.getName() + " (SKU " + product.getSku() + ")");
        return ResponseEntity.ok(ApiResponse.success("Product created successfully", product));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'INVENTORY_MANAGER')")
    public ResponseEntity<ApiResponse<ProductDTO>> updateProduct(@PathVariable Long id, @Valid @RequestBody CreateProductRequest request) {
        ProductDTO product = productService.updateProduct(id, request);
        auditLogService.logCurrentActor("PRODUCT_UPDATED", "PRODUCT", String.valueOf(product.getId()),
                "Updated product " + product.getName() + " (SKU " + product.getSku() + ", status=" + product.getStatus() + ")");
        return ResponseEntity.ok(ApiResponse.success("Product updated successfully", product));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'INVENTORY_MANAGER')")
    public ResponseEntity<ApiResponse<Void>> deleteProduct(@PathVariable Long id) {
        boolean archived = productService.deleteProduct(id);
        String message = archived
                ? "Product has order history, so it was archived (hidden from the shop) instead of deleted"
                : "Product deleted successfully";
        auditLogService.logCurrentActor(archived ? "PRODUCT_ARCHIVED" : "PRODUCT_DELETED",
                "PRODUCT", String.valueOf(id), message);
        return ResponseEntity.ok(ApiResponse.success(message, null));
    }

    /**
     * Imports / updates products from a CSV catalogue (UTF-8, header row required).
     * Rows are matched on SKU; blank cells never overwrite existing values. Use dryRun=true to validate only.
     */
    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'INVENTORY_MANAGER')")
    public ResponseEntity<ApiResponse<CatalogueImportResult>> importCatalogue(
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "false") boolean dryRun,
            @RequestParam(defaultValue = "false") boolean autoGenerateSkuFromSerial,
            @RequestParam(required = false) String defaultCategory) throws IOException {
        if (file.isEmpty()) {
            throw new BadRequestException("Uploaded file is empty");
        }
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase();
        if (!name.endsWith(".csv")) {
            throw new BadRequestException("Only .csv files are supported. Export the spreadsheet as CSV (UTF-8) first.");
        }
        CatalogueImportResult result = catalogueImportService.importCsv(
                new String(file.getBytes(), StandardCharsets.UTF_8), dryRun, autoGenerateSkuFromSerial, defaultCategory);
        if (!dryRun) {
            auditLogService.logCurrentActor("CATALOGUE_IMPORTED", "PRODUCT", null,
                    "CSV import: created=" + result.getCreated() + ", updated=" + result.getUpdated() + ", failed=" + result.getFailed());
        }
        return ResponseEntity.ok(ApiResponse.success(dryRun ? "Dry run complete (nothing saved)" : "Import complete", result));
    }

    @GetMapping(value = "/export", produces = "text/csv")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'INVENTORY_MANAGER')")
    public ResponseEntity<byte[]> exportCatalogue() {
        byte[] csv = catalogueImportService.exportCsv().getBytes(StandardCharsets.UTF_8);
        auditLogService.logCurrentActor("CATALOGUE_EXPORTED", "PRODUCT", null, "Exported product catalogue CSV");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"catalogue-export.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(csv);
    }
}

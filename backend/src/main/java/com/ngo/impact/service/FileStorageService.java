package com.ngo.impact.service;

import com.ngo.impact.exception.BadRequestException;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

@Service
@Slf4j
public class FileStorageService {

    private static final List<String> ALLOWED_EXTENSIONS = Arrays.asList(".jpg", ".jpeg", ".png", ".webp", ".gif", ".svg");
    private static final List<String> ALLOWED_PRIVATE_EXTENSIONS = Arrays.asList(
            ".pdf", ".doc", ".docx", ".xlsx", ".csv", ".txt", ".mp4", ".webm", ".mov", ".png", ".jpg", ".jpeg"
    );
    private static final List<String> ALLOWED_MIME_TYPES = Arrays.asList(
            "image/jpeg", "image/png", "image/webp", "image/gif", "image/svg+xml"
    );

    @Value("${app.upload.dir:uploads}")
    private String uploadDir;

    private Path productsUploadPath;
    private Path adminDocsPath;
    private Path adminTrainingPath;

    @PostConstruct
    public void init() {
        try {
            productsUploadPath = Paths.get(uploadDir, "products").toAbsolutePath().normalize();
            adminDocsPath = Paths.get(uploadDir, "admin-documents").toAbsolutePath().normalize();
            adminTrainingPath = Paths.get(uploadDir, "admin-training").toAbsolutePath().normalize();
            Files.createDirectories(productsUploadPath);
            Files.createDirectories(adminDocsPath);
            Files.createDirectories(adminTrainingPath);
            log.info("Initialized products upload directory at: {}", productsUploadPath);
        } catch (IOException e) {
            log.error("Could not initialize upload directory", e);
            throw new RuntimeException("Could not initialize storage directory", e);
        }
    }

    public String storeProductImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Uploaded image file is empty");
        }

        String originalFilename = StringUtils.cleanPath(file.getOriginalFilename() != null ? file.getOriginalFilename() : "");
        String extension = "";
        int dotIndex = originalFilename.lastIndexOf('.');
        if (dotIndex > 0) {
            extension = originalFilename.substring(dotIndex).toLowerCase();
        }

        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new BadRequestException("Invalid file extension: " + extension + ". Allowed formats: JPG, PNG, WEBP, GIF, SVG");
        }

        String contentType = file.getContentType();
        if (contentType != null && !ALLOWED_MIME_TYPES.contains(contentType.toLowerCase())) {
            log.warn("Uploaded file MIME type {} differs from standard list", contentType);
        }

        String baseName = dotIndex > 0 ? originalFilename.substring(0, dotIndex) : "image";
        String sanitizedBase = baseName.replaceAll("[^a-zA-Z0-9_-]", "_");
        if (sanitizedBase.length() > 30) {
            sanitizedBase = sanitizedBase.substring(0, 30);
        }

        String uniqueFileName = UUID.randomUUID().toString() + "_" + sanitizedBase + extension;

        try {
            Path targetLocation = this.productsUploadPath.resolve(uniqueFileName).normalize();
            if (!targetLocation.getParent().equals(this.productsUploadPath)) {
                throw new BadRequestException("Cannot store file outside target directory");
            }

            try (InputStream inputStream = file.getInputStream()) {
                Files.copy(inputStream, targetLocation, StandardCopyOption.REPLACE_EXISTING);
            }

            log.info("Saved product image {} to {}", uniqueFileName, targetLocation);
            return "/api/uploads/products/" + uniqueFileName;
        } catch (IOException ex) {
            log.error("Failed to store file {}", uniqueFileName, ex);
            throw new RuntimeException("Failed to store file: " + ex.getMessage(), ex);
        }
    }

    public List<String> storeProductImages(List<MultipartFile> files) {
        if (files == null || files.isEmpty()) {
            throw new BadRequestException("No files provided for upload");
        }
        List<String> storedUrls = new ArrayList<>();
        for (MultipartFile file : files) {
            if (file != null && !file.isEmpty()) {
                storedUrls.add(storeProductImage(file));
            }
        }
        if (storedUrls.isEmpty()) {
            throw new BadRequestException("No valid non-empty files were found");
        }
        return storedUrls;
    }

    public record StoredFile(String storedFileName, String originalFileName, String contentType) {}

    public StoredFile storePrivateFile(MultipartFile file, String bucket) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Uploaded file is empty");
        }
        Path root = resolvePrivateBucket(bucket);
        String original = StringUtils.cleanPath(file.getOriginalFilename() != null ? file.getOriginalFilename() : "file");
        int dot = original.lastIndexOf('.');
        String ext = dot > 0 ? original.substring(dot).toLowerCase() : "";
        if (!ALLOWED_PRIVATE_EXTENSIONS.contains(ext)) {
            throw new BadRequestException("Unsupported file format: " + ext + ". Allowed: PDF, Office docs, CSV, TXT, MP4/WEBM/MOV, PNG/JPG.");
        }
        String base = (dot > 0 ? original.substring(0, dot) : original).replaceAll("[^a-zA-Z0-9_-]", "_");
        if (base.length() > 40) base = base.substring(0, 40);
        String storedName = UUID.randomUUID() + "_" + base + ext;

        try {
            Path target = root.resolve(storedName).normalize();
            if (!target.getParent().equals(root)) {
                throw new BadRequestException("Invalid storage path");
            }
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return new StoredFile(storedName, original, file.getContentType());
        } catch (IOException ex) {
            throw new RuntimeException("Failed to store private file: " + ex.getMessage(), ex);
        }
    }

    public byte[] loadPrivateFileBytes(String bucket, String storedFileName) {
        if (!StringUtils.hasText(storedFileName)) {
            throw new BadRequestException("No file attached to this record");
        }
        Path root = resolvePrivateBucket(bucket);
        Path target = root.resolve(storedFileName).normalize();
        if (!target.getParent().equals(root) || !Files.exists(target)) {
            throw new com.ngo.impact.exception.ResourceNotFoundException("Stored file not found");
        }
        try {
            return Files.readAllBytes(target);
        } catch (IOException ex) {
            throw new RuntimeException("Unable to read stored file", ex);
        }
    }

    private Path resolvePrivateBucket(String bucket) {
        return switch (bucket) {
            case "admin-documents" -> adminDocsPath;
            case "admin-training" -> adminTrainingPath;
            default -> throw new BadRequestException("Unknown storage bucket: " + bucket);
        };
    }
}

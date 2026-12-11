package com.ngo.impact.service;

import com.ngo.impact.entity.*;
import com.ngo.impact.exception.BadRequestException;
import com.ngo.impact.exception.ForbiddenException;
import com.ngo.impact.exception.ResourceNotFoundException;
import com.ngo.impact.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class WebsiteOperationsService {

    private static final List<String> PROFILE_KEYS = List.of(
            "ops_org_overview",
            "ops_warli_heritage_notes",
            "ops_domain_name",
            "ops_domain_registrar",
            "ops_domain_renewal_date",
            "ops_hosting_provider",
            "ops_hosting_region",
            "ops_tech_stack_notes",
            "ops_public_store_url"
    );

    private final ProjectDocumentRepository documentRepository;
    private final WebsiteReviewRepository reviewRepository;
    private final MaintenanceTaskRepository maintenanceRepository;
    private final TrainingResourceRepository trainingRepository;
    private final AnnualPerformanceReportRepository annualReportRepository;
    private final PlatformSettingRepository settingRepository;
    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final CampaignRepository campaignRepository;
    private final ImpactProjectRepository impactProjectRepository;
    private final ImpactStoryRepository impactStoryRepository;
    private final FileStorageService fileStorageService;
    private final AuditLogService auditLogService;

    @Value("${GA4_MEASUREMENT_ID:}")
    private String ga4MeasurementId;

    @Value("${GOOGLE_SEARCH_CONSOLE_PROPERTY:}")
    private String gscProperty;

    @Value("${GOOGLE_MERCHANT_ID:}")
    private String googleMerchantId;

    // =========================================================================
    // 1. Project Information & Documentation (non-secret operational metadata)
    // =========================================================================

    @Transactional(readOnly = true)
    public Map<String, String> getProjectProfile() {
        Map<String, String> result = new LinkedHashMap<>();
        result.put("ops_org_overview", "AASHA Foundation / WARLI HERITAGE — NGO Impact-Driven Handicrafts & Artisan Marketplace.");
        result.put("ops_warli_heritage_notes", "Preserves indigenous Warli tribal painting and eco-friendly rural artisan crafts.");
        result.put("ops_domain_name", "");
        result.put("ops_domain_registrar", "");
        result.put("ops_domain_renewal_date", "");
        result.put("ops_hosting_provider", "");
        result.put("ops_hosting_region", "");
        result.put("ops_tech_stack_notes", "React 18 + Vite 5 + Tailwind CSS, Spring Boot 3.2.4 (Java 17), JPA/Hibernate, PostgreSQL/H2.");
        result.put("ops_public_store_url", "http://localhost:5173");

        settingRepository.findAll().forEach(s -> {
            if (PROFILE_KEYS.contains(s.getSettingKey())) {
                result.put(s.getSettingKey(), s.getSettingValue() != null ? s.getSettingValue() : "");
            }
        });
        return result;
    }

    @Transactional
    public Map<String, String> updateProjectProfile(Map<String, String> updates, String actorEmail) {
        for (Map.Entry<String, String> e : updates.entrySet()) {
            if (!PROFILE_KEYS.contains(e.getKey())) continue;
            settingRepository.save(PlatformSetting.builder()
                    .settingKey(e.getKey())
                    .settingValue(e.getValue() != null ? e.getValue().trim() : "")
                    .updatedBy(actorEmail)
                    .build());
        }
        auditLogService.logCurrentActor("OPS_PROJECT_PROFILE_UPDATED", "PROJECT_PROFILE", "global",
                "Updated website operations project & infrastructure profile");
        return getProjectProfile();
    }

    @Transactional(readOnly = true)
    public List<ProjectDocument> listDocuments(boolean isSuperAdmin) {
        return isSuperAdmin
                ? documentRepository.findAllByOrderByUpdatedAtDesc()
                : documentRepository.findByConfidentialFalseOrderByUpdatedAtDesc();
    }

    @Transactional
    public ProjectDocument saveDocument(Long id, String title, String categoryStr, String summary,
                                        String referenceInfo, String externalUrl, boolean confidential,
                                        MultipartFile file, String actorEmail, boolean isSuperAdmin) {
        if (confidential && !isSuperAdmin) {
            throw new ForbiddenException("Only Super Admin can create or edit confidential documents");
        }
        ProjectDocument.Category category = parseEnum(ProjectDocument.Category.class, categoryStr, "document category");
        ProjectDocument doc = id != null
                ? documentRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Project document not found"))
                : new ProjectDocument();
        if (doc.getId() != null && Boolean.TRUE.equals(doc.getConfidential()) && !isSuperAdmin) {
            throw new ForbiddenException("Only Super Admin can modify confidential documents");
        }
        if (!StringUtils.hasText(title)) {
            throw new BadRequestException("Document title is required");
        }
        doc.setTitle(title.trim());
        doc.setCategory(category);
        doc.setSummary(StringUtils.hasText(summary) ? summary.trim() : null);
        doc.setReferenceInfo(StringUtils.hasText(referenceInfo) ? referenceInfo.trim() : null);
        doc.setExternalUrl(StringUtils.hasText(externalUrl) ? externalUrl.trim() : null);
        doc.setConfidential(confidential);
        doc.setUploadedByEmail(actorEmail);

        if (file != null && !file.isEmpty()) {
            FileStorageService.StoredFile stored = fileStorageService.storePrivateFile(file, "admin-documents");
            doc.setStoredFileName(stored.storedFileName());
            doc.setOriginalFileName(stored.originalFileName());
            doc.setContentType(stored.contentType());
        }
        ProjectDocument saved = documentRepository.save(doc);
        auditLogService.logCurrentActor(id == null ? "OPS_DOCUMENT_CREATED" : "OPS_DOCUMENT_UPDATED",
                "PROJECT_DOCUMENT", String.valueOf(saved.getId()),
                "Saved project document: " + saved.getTitle() + " (" + saved.getCategory() + ")");
        return saved;
    }

    @Transactional(readOnly = true)
    public DocumentDownload getDocumentFile(Long id, boolean isSuperAdmin) {
        ProjectDocument doc = documentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Project document not found"));
        if (Boolean.TRUE.equals(doc.getConfidential()) && !isSuperAdmin) {
            throw new ForbiddenException("Access denied: confidential project document requires Super Admin");
        }
        byte[] bytes = fileStorageService.loadPrivateFileBytes("admin-documents", doc.getStoredFileName());
        return new DocumentDownload(bytes, doc.getOriginalFileName(), doc.getContentType());
    }

    @Transactional
    public void deleteDocument(Long id, boolean isSuperAdmin) {
        ProjectDocument doc = documentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Project document not found"));
        if (Boolean.TRUE.equals(doc.getConfidential()) && !isSuperAdmin) {
            throw new ForbiddenException("Only Super Admin can delete confidential documents");
        }
        documentRepository.delete(doc);
        auditLogService.logCurrentActor("OPS_DOCUMENT_DELETED", "PROJECT_DOCUMENT", String.valueOf(id),
                "Deleted project document: " + doc.getTitle());
    }

    public record DocumentDownload(byte[] bytes, String fileName, String contentType) {}

    // =========================================================================
    // 2. Content & Product SEO Administration + 4. Google Marketplace & SEO
    // =========================================================================

    @Transactional(readOnly = true)
    public Map<String, Object> getSeoAndGoogleAudit() {
        List<Product> products = productRepository.findAll(Sort.by("name").ascending());
        List<Map<String, Object>> productIssues = new ArrayList<>();
        int completeSeo = 0;
        int missingImages = 0;
        int missingDescriptions = 0;
        int missingSeoMeta = 0;
        int listedGoogle = 0;

        for (Product p : products) {
            boolean hasImg = p.getImages() != null && !p.getImages().isEmpty();
            boolean hasDesc = StringUtils.hasText(p.getDescription()) && p.getDescription().trim().length() >= 20;
            boolean hasSeo = StringUtils.hasText(p.getSeoTitle()) && StringUtils.hasText(p.getSeoDescription());
            if (!hasImg) missingImages++;
            if (!hasDesc) missingDescriptions++;
            if (!hasSeo) missingSeoMeta++;
            if (hasImg && hasDesc && hasSeo) completeSeo++;
            if (StringUtils.hasText(p.getListingStatus()) && p.getListingStatus().toLowerCase(Locale.ROOT).contains("upload")) {
                listedGoogle++;
            }

            List<String> flags = new ArrayList<>();
            if (!hasImg) flags.add("Missing image");
            if (!hasDesc) flags.add("Short/missing description");
            if (!StringUtils.hasText(p.getSeoTitle())) flags.add("Missing SEO title");
            if (!StringUtils.hasText(p.getSeoDescription())) flags.add("Missing SEO meta description");
            if (!StringUtils.hasText(p.getTags())) flags.add("Missing tags");
            if (!StringUtils.hasText(p.getBrand())) flags.add("Missing brand");

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", p.getId());
            row.put("name", p.getName());
            row.put("sku", p.getSku());
            row.put("status", p.getStatus().name());
            row.put("listingStatus", p.getListingStatus());
            row.put("seoTitle", p.getSeoTitle());
            row.put("seoDescription", p.getSeoDescription());
            row.put("seoKeywords", p.getSeoKeywords());
            row.put("tags", p.getTags());
            row.put("flags", flags);
            productIssues.add(row);
        }

        int total = products.size();
        int seoReadinessPercent = total == 0 ? 0 : Math.round((completeSeo * 100.0f) / total);

        Map<String, Object> integrations = new LinkedHashMap<>();
        integrations.put("ga4Configured", StringUtils.hasText(ga4MeasurementId));
        integrations.put("ga4Property", StringUtils.hasText(ga4MeasurementId) ? ga4MeasurementId : null);
        integrations.put("searchConsoleConfigured", StringUtils.hasText(gscProperty));
        integrations.put("searchConsoleProperty", StringUtils.hasText(gscProperty) ? gscProperty : null);
        integrations.put("googleMerchantConfigured", StringUtils.hasText(googleMerchantId));
        integrations.put("googleMerchantId", StringUtils.hasText(googleMerchantId) ? googleMerchantId : null);
        integrations.put("requiredEnvVars", List.of("GA4_MEASUREMENT_ID", "GOOGLE_SEARCH_CONSOLE_PROPERTY", "GOOGLE_MERCHANT_ID"));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("totalProducts", total);
        result.put("seoReadyProducts", completeSeo);
        result.put("seoReadinessPercent", seoReadinessPercent);
        result.put("missingImagesCount", missingImages);
        result.put("missingDescriptionsCount", missingDescriptions);
        result.put("missingSeoMetaCount", missingSeoMeta);
        result.put("uploadedListingCount", listedGoogle);
        result.put("publishedStoriesCount", impactStoryRepository.countByPublishedTrue());
        result.put("activeCampaignsCount", campaignRepository.countByStatus(Campaign.Status.ACTIVE));
        result.put("activeProjectsCount", impactProjectRepository.countByStatus(ImpactProject.Status.ACTIVE));
        result.put("integrations", integrations);
        result.put("products", productIssues);
        return result;
    }

    @Transactional
    public Map<String, Object> updateProductSeo(Long productId, String seoTitle, String seoDescription,
                                                String seoKeywords, String tags, String listingStatus) {
        Product p = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
        p.setSeoTitle(StringUtils.hasText(seoTitle) ? seoTitle.trim() : null);
        p.setSeoDescription(StringUtils.hasText(seoDescription) ? seoDescription.trim() : null);
        p.setSeoKeywords(StringUtils.hasText(seoKeywords) ? seoKeywords.trim() : null);
        p.setTags(StringUtils.hasText(tags) ? tags.trim() : null);
        if (listingStatus != null) {
            p.setListingStatus(StringUtils.hasText(listingStatus) ? listingStatus.trim() : null);
        }
        Product saved = productRepository.save(p);
        auditLogService.logCurrentActor("PRODUCT_SEO_UPDATED", "PRODUCT", String.valueOf(saved.getId()),
                "Updated SEO & listing metadata for SKU " + saved.getSku());
        return Map.of(
                "id", saved.getId(),
                "sku", saved.getSku(),
                "seoTitle", saved.getSeoTitle() != null ? saved.getSeoTitle() : "",
                "seoDescription", saved.getSeoDescription() != null ? saved.getSeoDescription() : "",
                "seoKeywords", saved.getSeoKeywords() != null ? saved.getSeoKeywords() : "",
                "tags", saved.getTags() != null ? saved.getTags() : "",
                "listingStatus", saved.getListingStatus() != null ? saved.getListingStatus() : ""
        );
    }

    @Transactional(readOnly = true)
    public String generateGoogleMerchantFeedXml() {
        String storeBase = getProjectProfile().getOrDefault("ops_public_store_url", "http://localhost:5173");
        if (storeBase.endsWith("/")) storeBase = storeBase.substring(0, storeBase.length() - 1);

        List<Product> products = productRepository.findAll(Sort.by("id").ascending());
        StringBuilder xml = new StringBuilder();
        xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
           .append("<rss xmlns:g=\"http://base.google.com/ns/1.0\" version=\"2.0\">\n")
           .append("  <channel>\n")
           .append("    <title>WARLI HERITAGE / AASHA Foundation Product Feed</title>\n")
           .append("    <link>").append(escapeXml(storeBase)).append("</link>\n")
           .append("    <description>NGO Impact-Driven Handicrafts Catalogue</description>\n");

        for (Product p : products) {
            if (p.getStatus() == Product.Status.INACTIVE) continue;
            BigDecimal effective = p.getDiscountPrice() != null ? p.getDiscountPrice() : p.getPrice();
            String availability = p.getStockQuantity() != null && p.getStockQuantity() > 0 ? "in_stock" : "out_of_stock";
            String title = StringUtils.hasText(p.getSeoTitle()) ? p.getSeoTitle() : p.getName();
            String desc = StringUtils.hasText(p.getSeoDescription()) ? p.getSeoDescription()
                    : (StringUtils.hasText(p.getDescription()) ? p.getDescription() : p.getName());
            String img = p.getImages() != null && !p.getImages().isEmpty() ? p.getImages().get(0).getImageUrl() : "";

            xml.append("    <item>\n")
               .append("      <g:id>").append(escapeXml(p.getSku())).append("</g:id>\n")
               .append("      <g:title>").append(escapeXml(title)).append("</g:title>\n")
               .append("      <g:description>").append(escapeXml(desc)).append("</g:description>\n")
               .append("      <g:link>").append(escapeXml(storeBase + "/product/" + p.getSlug())).append("</g:link>\n");
            if (StringUtils.hasText(img)) {
                xml.append("      <g:image_link>").append(escapeXml(img.startsWith("http") ? img : storeBase + img)).append("</g:image_link>\n");
            }
            xml.append("      <g:condition>new</g:condition>\n")
               .append("      <g:availability>").append(availability).append("</g:availability>\n")
               .append("      <g:price>").append(effective.toPlainString()).append(" INR</g:price>\n")
               .append("      <g:brand>").append(escapeXml(StringUtils.hasText(p.getBrand()) ? p.getBrand() : "WARLI HERITAGE")).append("</g:brand>\n")
               .append("    </item>\n");
        }
        xml.append("  </channel>\n</rss>\n");
        auditLogService.logCurrentActor("GOOGLE_FEED_GENERATED", "PRODUCT", "feed",
                "Generated Google Merchant XML product feed");
        return xml.toString();
    }

    // =========================================================================
    // 3. Design & Website Review
    // =========================================================================

    @Transactional(readOnly = true)
    public List<WebsiteReview> listReviews() {
        return reviewRepository.findAllByOrderByUpdatedAtDesc();
    }

    @Transactional
    public WebsiteReview saveReview(Long id, Map<String, Object> body, String reviewerEmail) {
        WebsiteReview r = id != null
                ? reviewRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Website review not found"))
                : new WebsiteReview();
        String title = str(body.get("title"));
        if (!StringUtils.hasText(title)) throw new BadRequestException("Review title is required");
        r.setTitle(title.trim());
        r.setReviewArea(parseEnum(WebsiteReview.ReviewArea.class, str(body.get("reviewArea")), "review area"));
        String st = str(body.get("status"));
        r.setStatus(StringUtils.hasText(st) ? parseEnum(WebsiteReview.Status.class, st, "review status") : WebsiteReview.Status.PENDING);
        r.setFindings(str(body.get("findings")));
        r.setActionItems(str(body.get("actionItems")));
        r.setReviewerEmail(reviewerEmail);
        r.setReviewedDate(parseDate(str(body.get("reviewedDate"))));
        r.setNextReviewDate(parseDate(str(body.get("nextReviewDate"))));
        WebsiteReview saved = reviewRepository.save(r);
        auditLogService.logCurrentActor(id == null ? "WEBSITE_REVIEW_CREATED" : "WEBSITE_REVIEW_UPDATED",
                "WEBSITE_REVIEW", String.valueOf(saved.getId()),
                saved.getReviewArea() + ": " + saved.getTitle() + " (" + saved.getStatus() + ")");
        return saved;
    }

    @Transactional
    public void deleteReview(Long id) {
        WebsiteReview r = reviewRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Website review not found"));
        reviewRepository.delete(r);
        auditLogService.logCurrentActor("WEBSITE_REVIEW_DELETED", "WEBSITE_REVIEW", String.valueOf(id),
                "Deleted review: " + r.getTitle());
    }

    // =========================================================================
    // 5 & 6. Website Quality, Security Monitoring & Annual Maintenance
    // =========================================================================

    @Transactional(readOnly = true)
    public Page<MaintenanceTask> listMaintenanceTasks(String statusStr, String catStr, String prioStr,
                                                      boolean annualOnly, String query, int page, int size) {
        MaintenanceTask.Status st = StringUtils.hasText(statusStr) ? parseEnum(MaintenanceTask.Status.class, statusStr, "status") : null;
        MaintenanceTask.Category cat = StringUtils.hasText(catStr) ? parseEnum(MaintenanceTask.Category.class, catStr, "category") : null;
        MaintenanceTask.Priority pr = StringUtils.hasText(prioStr) ? parseEnum(MaintenanceTask.Priority.class, prioStr, "priority") : null;
        return maintenanceRepository.search(
                st, cat, pr, annualOnly,
                StringUtils.hasText(query) ? query.trim() : null,
                PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 100)), Sort.by(Sort.Direction.DESC, "updatedAt"))
        );
    }

    @Transactional
    public MaintenanceTask saveMaintenanceTask(Long id, Map<String, Object> body, String actorEmail) {
        MaintenanceTask t = id != null
                ? maintenanceRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Maintenance task not found"))
                : new MaintenanceTask();
        String title = str(body.get("title"));
        String desc = str(body.get("description"));
        if (!StringUtils.hasText(title) || !StringUtils.hasText(desc)) {
            throw new BadRequestException("Title and description are required");
        }
        t.setTitle(title.trim());
        t.setDescription(desc.trim());
        t.setCategory(parseEnum(MaintenanceTask.Category.class, str(body.get("category")), "maintenance category"));
        String pr = str(body.get("priority"));
        t.setPriority(StringUtils.hasText(pr) ? parseEnum(MaintenanceTask.Priority.class, pr, "priority") : MaintenanceTask.Priority.MEDIUM);
        String st = str(body.get("status"));
        MaintenanceTask.Status status = StringUtils.hasText(st)
                ? parseEnum(MaintenanceTask.Status.class, st, "status")
                : MaintenanceTask.Status.OPEN;
        t.setStatus(status);
        t.setResolutionNotes(str(body.get("resolutionNotes")));
        t.setAffectedArea(str(body.get("affectedArea")));
        t.setAssignedTo(str(body.get("assignedTo")));
        if (t.getReportedByEmail() == null) t.setReportedByEmail(actorEmail);
        t.setScheduledDate(parseDate(str(body.get("scheduledDate"))));
        LocalDate completedDate = parseDate(str(body.get("completedDate")));
        if ((status == MaintenanceTask.Status.RESOLVED || status == MaintenanceTask.Status.CLOSED) && completedDate == null) {
            completedDate = LocalDate.now();
        }
        t.setCompletedDate(completedDate);
        t.setAnnualRecurring(Boolean.TRUE.equals(body.get("annualRecurring")));

        MaintenanceTask saved = maintenanceRepository.save(t);
        auditLogService.logCurrentActor(id == null ? "MAINTENANCE_TASK_CREATED" : "MAINTENANCE_TASK_UPDATED",
                "MAINTENANCE_TASK", String.valueOf(saved.getId()),
                saved.getCategory() + " [" + saved.getStatus() + "]: " + saved.getTitle());
        return saved;
    }

    @Transactional
    public void deleteMaintenanceTask(Long id) {
        MaintenanceTask t = maintenanceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Maintenance task not found"));
        maintenanceRepository.delete(t);
        auditLogService.logCurrentActor("MAINTENANCE_TASK_DELETED", "MAINTENANCE_TASK", String.valueOf(id),
                "Deleted maintenance task: " + t.getTitle());
    }

    // =========================================================================
    // 7. Training & Documentation
    // =========================================================================

    @Transactional(readOnly = true)
    public List<TrainingResource> listTrainingResources() {
        return trainingRepository.findAllByOrderByUpdatedAtDesc();
    }

    @Transactional
    public TrainingResource saveTrainingResource(Long id, String title, String resourceTypeStr, String topicStr,
                                                 String description, String instructions, String externalUrl,
                                                 String targetAudience, String traineeName, Boolean completed,
                                                 String completedDateStr, MultipartFile file, String actorEmail) {
        if (!StringUtils.hasText(title)) throw new BadRequestException("Training title is required");
        TrainingResource tr = id != null
                ? trainingRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Training resource not found"))
                : new TrainingResource();
        tr.setTitle(title.trim());
        tr.setResourceType(parseEnum(TrainingResource.ResourceType.class, resourceTypeStr, "resource type"));
        tr.setTopic(parseEnum(TrainingResource.Topic.class, topicStr, "training topic"));
        tr.setDescription(StringUtils.hasText(description) ? description.trim() : null);
        tr.setInstructions(StringUtils.hasText(instructions) ? instructions.trim() : null);
        tr.setExternalUrl(StringUtils.hasText(externalUrl) ? externalUrl.trim() : null);
        tr.setTargetAudience(StringUtils.hasText(targetAudience) ? targetAudience.trim() : null);
        tr.setTraineeName(StringUtils.hasText(traineeName) ? traineeName.trim() : null);
        tr.setCompleted(Boolean.TRUE.equals(completed));
        LocalDate parsedDone = parseDate(completedDateStr);
        if (Boolean.TRUE.equals(completed) && parsedDone == null) parsedDone = LocalDate.now();
        tr.setCompletedDate(parsedDone);
        tr.setUploadedByEmail(actorEmail);

        if (file != null && !file.isEmpty()) {
            FileStorageService.StoredFile stored = fileStorageService.storePrivateFile(file, "admin-training");
            tr.setStoredFileName(stored.storedFileName());
            tr.setOriginalFileName(stored.originalFileName());
            tr.setContentType(stored.contentType());
        }

        TrainingResource saved = trainingRepository.save(tr);
        auditLogService.logCurrentActor(id == null ? "TRAINING_RESOURCE_CREATED" : "TRAINING_RESOURCE_UPDATED",
                "TRAINING_RESOURCE", String.valueOf(saved.getId()),
                saved.getResourceType() + " (" + saved.getTopic() + "): " + saved.getTitle());
        return saved;
    }

    @Transactional(readOnly = true)
    public DocumentDownload getTrainingFile(Long id) {
        TrainingResource tr = trainingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Training resource not found"));
        byte[] bytes = fileStorageService.loadPrivateFileBytes("admin-training", tr.getStoredFileName());
        return new DocumentDownload(bytes, tr.getOriginalFileName(), tr.getContentType());
    }

    @Transactional
    public void deleteTrainingResource(Long id) {
        TrainingResource tr = trainingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Training resource not found"));
        trainingRepository.delete(tr);
        auditLogService.logCurrentActor("TRAINING_RESOURCE_DELETED", "TRAINING_RESOURCE", String.valueOf(id),
                "Deleted training resource: " + tr.getTitle());
    }

    // =========================================================================
    // 8. Yearly Performance & ROI Reports
    // =========================================================================

    @Transactional(readOnly = true)
    public List<AnnualPerformanceReport> listAnnualReports() {
        return annualReportRepository.findAllByOrderByReportYearDesc();
    }

    @Transactional
    public AnnualPerformanceReport generateOrUpdateAnnualReport(Map<String, Object> body, String actorEmail) {
        int year = body.get("reportYear") instanceof Number n ? n.intValue() : LocalDate.now().getYear();
        if (year < 2020 || year > 2100) throw new BadRequestException("Invalid report year");

        LocalDateTime start = LocalDate.of(year, 1, 1).atStartOfDay();
        LocalDateTime end = LocalDate.of(year, 12, 31).atTime(23, 59, 59);

        List<Order> yearOrders = orderRepository.findBetween(start, end);
        long paidCount = yearOrders.stream()
                .filter(o -> o.getPaymentStatus() == Order.PaymentStatus.PAID && o.getOrderStatus() != Order.OrderStatus.CANCELLED)
                .count();
        BigDecimal yearRev = yearOrders.stream()
                .filter(o -> o.getPaymentStatus() == Order.PaymentStatus.PAID && o.getOrderStatus() != Order.OrderStatus.CANCELLED)
                .map(Order::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        long newCustomers = userRepository.findAll().stream()
                .filter(u -> u.getRole() == User.Role.CUSTOMER && u.getCreatedAt() != null
                        && !u.getCreatedAt().isBefore(start) && !u.getCreatedAt().isAfter(end))
                .count();

        long activeProducts = productRepository.countByStatus(Product.Status.ACTIVE);
        long campaignsCount = campaignRepository.count();
        long maintCompleted = maintenanceRepository.countByStatus(MaintenanceTask.Status.RESOLVED)
                + maintenanceRepository.countByStatus(MaintenanceTask.Status.CLOSED);
        long maintOpen = maintenanceRepository.countByStatus(MaintenanceTask.Status.OPEN)
                + maintenanceRepository.countByStatus(MaintenanceTask.Status.IN_PROGRESS);

        int seoPct = (int) getSeoAndGoogleAudit().getOrDefault("seoReadinessPercent", 0);
        String trafficStatus = StringUtils.hasText(ga4MeasurementId)
                ? "Google Analytics configured (" + ga4MeasurementId + ")"
                : "External traffic analytics not configured (set GA4_MEASUREMENT_ID / GOOGLE_SEARCH_CONSOLE_PROPERTY)";

        AnnualPerformanceReport r = annualReportRepository.findByReportYear(year)
                .orElse(AnnualPerformanceReport.builder().reportYear(year).build());

        r.setTotalRevenue(yearRev);
        r.setTotalOrders((long) yearOrders.size());
        r.setPaidOrders(paidCount);
        r.setNewCustomers(newCustomers);
        r.setActiveProducts(activeProducts);
        r.setCampaignsCount(campaignsCount);
        r.setMaintenanceCompleted(maintCompleted);
        r.setMaintenanceOpen(maintOpen);
        r.setSeoReadinessPercent(seoPct);
        r.setTrafficAnalyticsStatus(trafficStatus);
        r.setRoiSummary(str(body.get("roiSummary")));
        r.setFeatureUpgrades(str(body.get("featureUpgrades")));
        r.setTechnologyUpgrades(str(body.get("technologyUpgrades")));
        r.setPlatformImprovements(str(body.get("platformImprovements")));
        r.setPerformanceImprovements(str(body.get("performanceImprovements")));
        r.setFutureRequirements(str(body.get("futureRequirements")));
        r.setGeneratedByEmail(actorEmail);

        AnnualPerformanceReport saved = annualReportRepository.save(r);
        auditLogService.logCurrentActor("ANNUAL_ROI_REPORT_GENERATED", "ANNUAL_PERFORMANCE_REPORT",
                String.valueOf(saved.getReportYear()),
                "Generated annual performance & ROI report for " + saved.getReportYear());
        return saved;
    }

    @Transactional(readOnly = true)
    public ReportExportService.ReportTable buildAnnualExportTable(int year) {
        AnnualPerformanceReport r = annualReportRepository.findByReportYear(year)
                .orElseThrow(() -> new ResourceNotFoundException("No annual report saved for year " + year + ". Generate it first."));

        List<List<String>> rows = new ArrayList<>();
        rows.add(List.of("Metrics", "Report Year", String.valueOf(r.getReportYear())));
        rows.add(List.of("Financial", "Verified Sales Revenue (INR)", r.getTotalRevenue().toPlainString()));
        rows.add(List.of("Financial", "Total Orders Placed", String.valueOf(r.getTotalOrders())));
        rows.add(List.of("Financial", "Paid Orders", String.valueOf(r.getPaidOrders())));
        rows.add(List.of("Engagement", "New Customer Registrations", String.valueOf(r.getNewCustomers())));
        rows.add(List.of("Catalog", "Active Products", String.valueOf(r.getActiveProducts())));
        rows.add(List.of("NGO Impact", "Total Campaigns", String.valueOf(r.getCampaignsCount())));
        rows.add(List.of("Maintenance", "Completed / Closed Tasks", String.valueOf(r.getMaintenanceCompleted())));
        rows.add(List.of("Maintenance", "Open / In-Progress Tasks", String.valueOf(r.getMaintenanceOpen())));
        rows.add(List.of("SEO", "Catalog SEO Readiness (%)", r.getSeoReadinessPercent() + "%"));
        rows.add(List.of("Analytics", "Traffic / Search Console Status", nonNull(r.getTrafficAnalyticsStatus())));
        rows.add(List.of("ROI", "Project Performance & ROI Summary", nonNull(r.getRoiSummary())));
        rows.add(List.of("Recommendations", "Feature Upgrades", nonNull(r.getFeatureUpgrades())));
        rows.add(List.of("Recommendations", "Technology Upgrades", nonNull(r.getTechnologyUpgrades())));
        rows.add(List.of("Recommendations", "Platform Improvements", nonNull(r.getPlatformImprovements())));
        rows.add(List.of("Recommendations", "Performance Improvements", nonNull(r.getPerformanceImprovements())));
        rows.add(List.of("Recommendations", "Future Development Requirements", nonNull(r.getFutureRequirements())));

        return new ReportExportService.ReportTable(
                "Annual Performance & ROI Report (" + year + ")",
                List.of("Section", "Metric / Topic", "Value / Notes"),
                rows,
                Map.of("year", year, "revenue", r.getTotalRevenue())
        );
    }

    private static String nonNull(String s) {
        return StringUtils.hasText(s) ? s : "Not specified";
    }

    private static String str(Object o) {
        return o == null ? null : o.toString();
    }

    private static LocalDate parseDate(String s) {
        if (!StringUtils.hasText(s)) return null;
        return LocalDate.parse(s.trim());
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> type, String value, String label) {
        try {
            return Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new BadRequestException("Invalid " + label + ": " + value);
        }
    }

    private static String escapeXml(String s) {
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }
}

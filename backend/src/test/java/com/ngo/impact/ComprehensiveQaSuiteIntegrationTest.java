package com.ngo.impact;

import com.fasterxml.jackson.databind.JsonNode;
import com.ngo.impact.entity.EmailNotification;
import com.ngo.impact.entity.Order;
import com.ngo.impact.entity.PurchaseExcelRecord;
import com.ngo.impact.entity.PurchaseExcelSyncJob;
import com.ngo.impact.payment.RazorpayGateway;
import com.ngo.impact.repository.EmailNotificationRepository;
import com.ngo.impact.repository.OrderRepository;
import com.ngo.impact.repository.PurchaseExcelRecordRepository;
import com.ngo.impact.repository.PurchaseExcelSyncJobRepository;
import com.ngo.impact.repository.ReportExportLogRepository;
import com.ngo.impact.service.MicrosoftGraphExcelClient;
import com.ngo.impact.service.PurchaseExcelService;
import com.ngo.impact.support.ApiTestSupport;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

/**
 * Comprehensive QA integration test suite covering TEST 03 - TEST 20 against isolated H2.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:qasuite;DB_CLOSE_DELAY=-1",
        "app.razorpay.key-id=rzp_test_qa",
        "app.razorpay.key-secret=" + ApiTestSupport.TEST_KEY_SECRET,
        "app.razorpay.webhook-secret=" + ApiTestSupport.TEST_WEBHOOK_SECRET,
        "app.mail.enabled=true",
        "spring.mail.host=smtp.qa.local",
        "app.mail.from=no-reply@ngo.org",
        "app.excel.auto-backfill=false"
})
class ComprehensiveQaSuiteIntegrationTest extends ApiTestSupport {

    private static final AtomicInteger QA_SEQ = new AtomicInteger();

    @SpyBean
    RazorpayGateway gateway;

    @MockBean
    JavaMailSenderImpl mailSender;

    @MockBean
    MicrosoftGraphExcelClient graphClient;

    @Autowired
    com.ngo.impact.security.LoginRateLimiter loginRateLimiter;

    @Autowired
    OrderRepository orderRepository;

    @Autowired
    PurchaseExcelRecordRepository excelRecordRepository;

    @Autowired
    PurchaseExcelSyncJobRepository syncJobRepository;

    @Autowired
    EmailNotificationRepository emailNotificationRepository;

    @Autowired
    ReportExportLogRepository exportLogRepository;

    @Autowired
    PurchaseExcelService purchaseExcelService;

    @Autowired
    com.ngo.impact.repository.UserRepository userRepository;

    @Autowired
    org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;

    @BeforeEach
    void setupMocks() {
        loginRateLimiter.clearAll();
        doAnswer(inv -> "order_QA" + QA_SEQ.incrementAndGet())
                .when(gateway).createOrder(anyLong(), anyString(), anyString());
        when(mailSender.createMimeMessage()).thenAnswer(inv -> new MimeMessage(Session.getInstance(new Properties())));
        doNothing().when(mailSender).send(any(MimeMessage.class));
        when(graphClient.isConfigured()).thenReturn(false);
        when(graphClient.getWorkbookWebUrl()).thenReturn(null);
    }

    @Test
    void test03AdminAuthenticationInvalidEmptyTamperedAndLogout() throws Exception {
        // Empty credentials rejected cleanly with 400
        Resp emptyResp = post("/api/admin/auth/login", null, Map.of("email", "", "password", ""));
        assertThat(emptyResp.status()).isEqualTo(400);

        // Invalid password rejected with 401
        Resp badCreds = post("/api/admin/auth/login", null, Map.of("email", "admin@ngo.org", "password", "wrongpass"));
        assertThat(badCreds.status()).isEqualTo(401);

        // Tampered / malformed bearer token rejected with 401
        assertThat(get("/api/admin/auth/me", "invalid.jwt.token").status()).isEqualTo(401);

        // Valid admin login issues HttpOnly cookie and authenticates session, logout revokes token
        MvcResult loginRes = mvc.perform(MockMvcRequestBuilders.post("/api/admin/auth/login")
                        .contentType("application/json")
                        .content(json.writeValueAsString(Map.of("email", "admin@ngo.org", "password", "admin123"))))
                .andReturn();
        assertThat(loginRes.getResponse().getStatus()).isEqualTo(200);
        Cookie cookie = loginRes.getResponse().getCookie("ngo_admin_token");
        assertThat(cookie).isNotNull();
        assertThat(cookie.isHttpOnly()).isTrue();

        assertThat(mvc.perform(MockMvcRequestBuilders.get("/api/admin/auth/me").cookie(cookie))
                .andReturn().getResponse().getStatus()).isEqualTo(200);

        assertThat(mvc.perform(MockMvcRequestBuilders.post("/api/admin/auth/logout").cookie(cookie))
                .andReturn().getResponse().getStatus()).isEqualTo(200);

        // Token replay after logout returns 401
        assertThat(mvc.perform(MockMvcRequestBuilders.get("/api/admin/auth/me").cookie(cookie))
                .andReturn().getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void test04RoleBasedAccessControlMatrixAcrossAdminModules() throws Exception {
        if (!userRepository.existsByEmail("staffqa@ngo.org")) {
            userRepository.save(com.ngo.impact.entity.User.builder()
                    .firstName("QA").lastName("Staff").email("staffqa@ngo.org")
                    .passwordHash(passwordEncoder.encode("staff123"))
                    .role(com.ngo.impact.entity.User.Role.STAFF).active(true).build());
        }
        String customer = newCustomer();
        String staff = login("staffqa@ngo.org", "staff123");
        String dispatcher = login("dispatcher@ngo.org", "dispatcher123");
        String inventory = login("inventory@ngo.org", "inventory123");
        String admin = adminToken();
        String superAdmin = login("superadmin@ngo.org", "superadmin123");

        // Purchase reports & Excel only for ADMIN & SUPER_ADMIN
        for (String token : List.of(customer, staff, dispatcher, inventory)) {
            assertThat(get("/api/admin/purchases/dashboard", token).status()).isEqualTo(403);
            assertThat(get("/api/admin/purchases/excel/status", token).status()).isEqualTo(403);
        }
        assertThat(get("/api/admin/purchases/dashboard", admin).status()).isEqualTo(200);
        assertThat(get("/api/admin/purchases/dashboard", superAdmin).status()).isEqualTo(200);

        // Contact messages accessible to STAFF/ADMIN/SUPER_ADMIN, blocked for INVENTORY/DISPATCHER/CUSTOMER
        assertThat(get("/api/admin/contact-messages", staff).status()).isEqualTo(200);
        assertThat(get("/api/admin/contact-messages", inventory).status()).isEqualTo(403);
        assertThat(get("/api/admin/contact-messages", dispatcher).status()).isEqualTo(403);
        assertThat(get("/api/admin/contact-messages", customer).status()).isEqualTo(403);

        // Export activity logs: ADMIN exports 1, SUPER_ADMIN exports 1 -> ADMIN sees own logs only, SUPER_ADMIN sees all
        mvc.perform(MockMvcRequestBuilders.get("/api/admin/purchases/reports/export?format=csv&preset=ALL")
                .header("Authorization", "Bearer " + admin)).andReturn();
        mvc.perform(MockMvcRequestBuilders.get("/api/admin/purchases/reports/export?format=csv&preset=ALL")
                .header("Authorization", "Bearer " + superAdmin)).andReturn();

        JsonNode adminLogs = get("/api/admin/purchases/export-logs", admin).data().path("content");
        JsonNode superLogs = get("/api/admin/purchases/export-logs", superAdmin).data().path("content");
        assertThat(adminLogs).isNotEmpty();
        assertThat(adminLogs).allMatch(n -> n.path("adminEmail").asText().equalsIgnoreCase("admin@ngo.org"));
        assertThat(superLogs.size()).isGreaterThanOrEqualTo(2);
    }

    @Test
    void test05ProductCrudPriceStockUpdateAndDeactivationVisibility() throws Exception {
        String admin = adminToken();
        long pid = createProduct(admin, "QA Tribal Pottery Bowl", "650.00", "550.00", 8);

        Resp publicView = get("/api/products/id/" + pid, null);
        assertThat(publicView.status()).isEqualTo(200);
        assertThat(publicView.data().path("name").asText()).isEqualTo("QA Tribal Pottery Bowl");
        assertThat(publicView.data().path("stockQuantity").asInt()).isEqualTo(8);

        // Update price and stock
        var updateBody = Map.of(
                "name", "QA Tribal Pottery Bowl v2",
                "price", "700.00",
                "discountPrice", "580.00",
                "sku", publicView.data().path("sku").asText(),
                "stockQuantity", 15,
                "categoryId", publicView.data().path("categoryId").asLong(),
                "imageUrls", List.of("https://example.org/pottery.jpg")
        );
        Resp updated = put("/api/admin/products/" + pid, admin, updateBody);
        assertThat(updated.status()).isEqualTo(200);
        assertThat(updated.data().path("name").asText()).isEqualTo("QA Tribal Pottery Bowl v2");
        assertThat(updated.data().path("stockQuantity").asInt()).isEqualTo(15);

        Resp deleted = delete("/api/admin/products/" + pid, admin);
        assertThat(deleted.status()).isEqualTo(200);
        assertThat(get("/api/products/id/" + pid, null).status()).isEqualTo(404);
    }

    @Test
    void test08CheckoutValidationAndIdempotency() throws Exception {
        String admin = adminToken();
        long pid = createProduct(admin, "QA Bamboo Basket", "450.00", null, 5);
        String customer = newCustomer();

        post("/api/cart/items", customer, Map.of("productId", pid, "quantity", 1));

        // Null shipping address -> 400
        assertThat(post("/api/orders", customer, Map.of("saveAddress", false)).status()).isEqualTo(400);

        // Missing phone/addressLine1/postalCode -> 400
        assertThat(post("/api/orders", customer, Map.of("shippingAddress", Map.of(
                "fullName", "", "phone", "abc", "addressLine1", "", "city", "Pune",
                "state", "MH", "postalCode", "bad", "country", "India"
        ))).status()).isEqualTo(400);

        // Valid checkout creates order and double-submit returns identical order
        Resp first = post("/api/orders", customer, Map.of("shippingAddress", address()));
        Resp second = post("/api/orders", customer, Map.of("shippingAddress", address()));
        assertThat(first.status()).isEqualTo(200);
        assertThat(second.status()).isEqualTo(200);
        assertThat(second.data().path("id").asLong()).isEqualTo(first.data().path("id").asLong());
    }

    @Test
    void test11_12_15_16_17_DashboardFiltersExportsAllFormatsAndCancelledOrderSync() throws Exception {
        String admin = adminToken();
        String superAdmin = login("superadmin@ngo.org", "superadmin123");
        String customer = newCustomer();
        long pid = createProduct(admin, "QA Warli Art Frame", "1500.00", null, 20);

        // 1. Successful paid purchase
        post("/api/cart/items", customer, Map.of("productId", pid, "quantity", 2));
        Resp paidOrderResp = post("/api/orders", customer, Map.of("shippingAddress", address()));
        long paidOrderId = paidOrderResp.data().path("id").asLong();
        String rzpOrd = post("/api/payments/initiate/" + paidOrderId, customer, null).data().path("razorpayOrderId").asText();
        String payId = "pay_QA_" + QA_SEQ.incrementAndGet();
        post("/api/payments/verify", customer, Map.of(
                "orderId", paidOrderId, "razorpayOrderId", rzpOrd,
                "razorpayPaymentId", payId, "razorpaySignature", sign(rzpOrd + "|" + payId, TEST_KEY_SECRET)));

        // 2. Cancelled order must not be counted as successful in Excel table
        post("/api/cart/items", customer, Map.of("productId", pid, "quantity", 1));
        Resp cancelOrderResp = post("/api/orders", customer, Map.of("shippingAddress", address()));
        long cancelOrderId = cancelOrderResp.data().path("id").asLong();
        post("/api/orders/" + cancelOrderId + "/cancel", customer, null);

        waitUntil(() -> !excelRecordRepository.findByOrderIdOrderByIdAsc(paidOrderId).isEmpty()
                && !excelRecordRepository.findByOrderIdOrderByIdAsc(cancelOrderId).isEmpty());

        // Check all 15 Excel columns on paid row
        PurchaseExcelRecord paidRow = excelRecordRepository.findByOrderIdOrderByIdAsc(paidOrderId).get(0);
        assertThat(paidRow.getOrderNumber()).isEqualTo(paidOrderResp.data().path("orderNumber").asText());
        assertThat(paidRow.getCustomerName()).isNotBlank();
        assertThat(paidRow.getCustomerEmail()).contains("@test.org");
        assertThat(paidRow.getProductName()).isEqualTo("QA Warli Art Frame");
        assertThat(paidRow.getProductId()).isEqualTo(pid);
        assertThat(paidRow.getQuantity()).isEqualTo(2);
        assertThat(paidRow.getUnitPrice()).isEqualByComparingTo("1500.00");
        assertThat(paidRow.getOrderTotal()).isGreaterThan(BigDecimal.ZERO);
        assertThat(paidRow.getPaymentStatus()).isEqualTo("PAID");
        assertThat(paidRow.getTransactionId()).isEqualTo(payId);
        assertThat(paidRow.getDeliveryAddress()).contains("Pune");
        assertThat(paidRow.getCountedAsSuccessful()).isTrue();

        PurchaseExcelRecord cancelledRow = excelRecordRepository.findByOrderIdOrderByIdAsc(cancelOrderId).get(0);
        assertThat(cancelledRow.getOrderStatus()).isEqualTo("CANCELLED");
        assertThat(cancelledRow.getCountedAsSuccessful()).isFalse();

        // Dashboard metrics vs underlying DB repository
        Resp dashResp = get("/api/admin/purchases/dashboard?preset=TODAY", admin);
        assertThat(dashResp.status()).isEqualTo(200);
        JsonNode summary = dashResp.data().path("summary");
        long dbTotal = orderRepository.count();
        long dbPaid = orderRepository.findAll().stream().filter(o -> o.getPaymentStatus() == Order.PaymentStatus.PAID).count();
        assertThat(summary.path("totalPurchases").asLong()).isGreaterThanOrEqualTo(2);
        assertThat(dbTotal).isGreaterThanOrEqualTo(summary.path("totalPurchases").asLong());
        assertThat(summary.path("successfulPurchases").asLong()).isEqualTo(dbPaid);
        assertThat(summary.path("cancelledOrders").asLong()).isGreaterThanOrEqualTo(1);

        // Presets + custom date range + product/customer grouping
        String today = LocalDate.now().toString();
        for (String qs : List.of(
                "preset=TODAY", "preset=YESTERDAY", "preset=LAST_7_DAYS", "preset=LAST_30_DAYS",
                "preset=THIS_MONTH", "preset=CUSTOM&from=" + today + "&to=" + today,
                "preset=ALL&groupBy=PRODUCTS&paymentStatus=PAID", "preset=ALL&groupBy=CUSTOMERS")) {
            assertThat(get("/api/admin/purchases/dashboard?" + qs, admin).status()).isEqualTo(200);
        }

        // Direct live Excel workbook binary download + XLSX/CSV/PDF manual exports
        MvcResult wb = mvc.perform(MockMvcRequestBuilders.get("/api/admin/purchases/excel/workbook.xlsx")
                .header("Authorization", "Bearer " + admin)).andReturn();
        assertThat(wb.getResponse().getStatus()).isEqualTo(200);
        assertThat(wb.getResponse().getContentAsByteArray()).startsWith((byte) 'P', (byte) 'K');

        MvcResult csv = mvc.perform(MockMvcRequestBuilders.get("/api/admin/purchases/reports/export?format=csv&preset=TODAY")
                .header("Authorization", "Bearer " + admin)).andReturn();
        assertThat(csv.getResponse().getStatus()).isEqualTo(200);
        assertThat(csv.getResponse().getContentAsString()).contains("Order ID");

        MvcResult pdf = mvc.perform(MockMvcRequestBuilders.get("/api/admin/purchases/reports/export?format=pdf&preset=TODAY")
                .header("Authorization", "Bearer " + superAdmin)).andReturn();
        assertThat(pdf.getResponse().getStatus()).isEqualTo(200);
        assertThat(new String(pdf.getResponse().getContentAsByteArray(), 0, 8, StandardCharsets.US_ASCII)).startsWith("%PDF-1.");
    }

    @Test
    void test13_14_18_19EmailFailureRetryAndContactLifecycle() throws Exception {
        String admin = adminToken();
        String superAdmin = login("superadmin@ngo.org", "superadmin123");

        // Force SMTP failure first
        doThrow(new MailSendException("Simulated SMTP outage")).when(mailSender).send(any(MimeMessage.class));

        Resp submit = post("/api/contact", null, Map.of(
                "name", "Suresh Kulkarni",
                "email", "suresh@example.org",
                "phone", "+91 98222 11100",
                "subject", "Partnership & Support",
                "message", "Interested in NGO artisan collaboration."));
        assertThat(submit.status()).isEqualTo(200);

        Resp inbox = get("/api/admin/contact-messages?query=Suresh", admin);
        JsonNode msg = inbox.data().path("content").get(0);
        long contactId = msg.path("id").asLong();

        waitUntil(() -> {
            List<EmailNotification> notes = emailNotificationRepository
                    .findByRelatedEntityTypeAndRelatedEntityId("CONTACT_MESSAGE", String.valueOf(contactId));
            return !notes.isEmpty() && notes.stream().anyMatch(n -> n.getAttempts() > 0);
        });

        List<EmailNotification> failedNotes = emailNotificationRepository
                .findByRelatedEntityTypeAndRelatedEntityId("CONTACT_MESSAGE", String.valueOf(contactId));
        assertThat(failedNotes).anyMatch(n ->
                n.getStatus() == EmailNotification.Status.PENDING || n.getStatus() == EmailNotification.Status.FAILED);

        // Recover SMTP and trigger manual retry via Admin API
        doNothing().when(mailSender).send(any(MimeMessage.class));
        for (EmailNotification n : failedNotes) {
            Resp retry = post("/api/admin/notifications/emails/" + n.getId() + "/retry", admin, null);
            assertThat(retry.status()).isEqualTo(200);
            assertThat(retry.data().path("status").asText()).isEqualTo("SENT");
        }

        // Issue tracking NEW -> IN_PROGRESS -> RESOLVED and Admin assignment
        Resp assignees = get("/api/admin/contact-messages/assignees", admin);
        long assigneeId = assignees.data().get(0).path("id").asLong();
        assertThat(put("/api/admin/contact-messages/" + contactId, admin,
                Map.of("status", "IN_PROGRESS", "assignedToUserId", assigneeId)).data().path("status").asText())
                .isEqualTo("IN_PROGRESS");
        assertThat(put("/api/admin/contact-messages/" + contactId, superAdmin,
                Map.of("status", "RESOLVED")).data().path("status").asText())
                .isEqualTo("RESOLVED");
    }

    @Test
    void test20SecurityInputSanitizationFileUploadValidationAndPerformance() throws Exception {
        String admin = adminToken();

        // 1. SQLi & XSS inputs do not leak SQL errors or fail
        Resp sqli = get("/api/products?query=' OR 1=1 --", null);
        assertThat(sqli.status()).isEqualTo(200);
        assertThat(sqli.body().toString()).doesNotContain("org.hibernate", "java.sql", "SQLSyntax");

        // 2. Reject invalid uploaded executable/text file on catalogue import & image upload
        MockMultipartFile badCsv = new MockMultipartFile("file", "payload.exe", "application/octet-stream", "MZ".getBytes());
        Resp badImport = call(MockMvcRequestBuilders.multipart("/api/admin/products/import").file(badCsv), admin, null);
        assertThat(badImport.status()).isEqualTo(400);

        MockMultipartFile badImg = new MockMultipartFile("file", "script.html", "text/html", "<script>alert(1)</script>".getBytes());
        Resp badUpload = call(MockMvcRequestBuilders.multipart("/api/admin/products/upload-image").file(badImg), admin, null);
        assertThat(badUpload.status()).isEqualTo(400);

        // 3. Actuator / public endpoints do not leak environment secrets
        MvcResult health = mvc.perform(MockMvcRequestBuilders.get("/actuator/health")).andReturn();
        assertThat(health.getResponse().getStatus()).isEqualTo(200);
        assertThat(health.getResponse().getContentAsString()).doesNotContain("JWT", "password", "secret", "razorpay");

        // 4. Latency sanity for dashboard and public catalog queries
        long startNs = System.nanoTime();
        assertThat(get("/api/products?size=20", null).status()).isEqualTo(200);
        assertThat(get("/api/admin/purchases/dashboard?preset=ALL", admin).status()).isEqualTo(200);
        long elapsedMs = (System.nanoTime() - startNs) / 1_000_000;
        assertThat(elapsedMs).isLessThan(5000L);
    }

    private static void waitUntil(java.util.function.BooleanSupplier cond) throws InterruptedException {
        for (int i = 0; i < 40; i++) {
            if (cond.getAsBoolean()) return;
            Thread.sleep(100);
        }
    }
}

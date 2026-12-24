package com.ngo.impact;

import com.fasterxml.jackson.databind.JsonNode;
import com.ngo.impact.entity.EmailNotification;
import com.ngo.impact.entity.PurchaseExcelRecord;
import com.ngo.impact.entity.PurchaseExcelSyncJob;
import com.ngo.impact.payment.RazorpayGateway;
import com.ngo.impact.repository.EmailNotificationRepository;
import com.ngo.impact.repository.PurchaseExcelRecordRepository;
import com.ngo.impact.repository.PurchaseExcelSyncJobRepository;
import com.ngo.impact.repository.ReportExportLogRepository;
import com.ngo.impact.service.MicrosoftGraphExcelClient;
import com.ngo.impact.service.PurchaseExcelService;
import com.ngo.impact.support.ApiTestSupport;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MvcResult;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:purchase_auto;DB_CLOSE_DELAY=-1",
        "app.razorpay.key-id=rzp_test_unitkey",
        "app.razorpay.key-secret=" + ApiTestSupport.TEST_KEY_SECRET,
        "app.razorpay.webhook-secret=" + ApiTestSupport.TEST_WEBHOOK_SECRET,
        "app.mail.enabled=true",
        "spring.mail.host=smtp.test.local",
        "app.mail.from=no-reply@ngo.org",
        "app.excel.auto-backfill=false"
})
class PurchaseAutomationAndNotificationsIntegrationTest extends ApiTestSupport {

    private static final AtomicInteger RZP_SEQ = new AtomicInteger();

    @SpyBean
    RazorpayGateway gateway;

    @MockBean
    JavaMailSenderImpl mailSender;

    @MockBean
    MicrosoftGraphExcelClient graphClient;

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

    @BeforeEach
    void setupStubs() {
        doAnswer(inv -> "order_PA" + RZP_SEQ.incrementAndGet())
                .when(gateway).createOrder(anyLong(), anyString(), anyString());
        when(mailSender.createMimeMessage()).thenAnswer(inv -> new MimeMessage(Session.getInstance(new Properties())));
        doNothing().when(mailSender).send(any(MimeMessage.class));
        when(graphClient.isConfigured()).thenReturn(false);
        when(graphClient.getWorkbookWebUrl()).thenReturn(null);
    }

    @Test
    void purchasePaymentRecordsExcelSendsEmailsAndHandlesRetriesWithoutDuplicates() throws Exception {
        String admin = adminToken();
        String superAdmin = login("superadmin@ngo.org", "superadmin123");
        String customer = newCustomer();
        long pid = createProduct(admin, "Handwoven Warli Shawl", "1200.00", null, 10);

        post("/api/cart/items", customer, Map.of("productId", pid, "quantity", 2));
        Resp orderResp = post("/api/orders", customer, Map.of("shippingAddress", address()));
        assertThat(orderResp.status()).isEqualTo(200);
        long orderId = orderResp.data().path("id").asLong();
        String orderNumber = orderResp.data().path("orderNumber").asText();

        // Simulate temporary Microsoft Graph outage before payment verification
        when(graphClient.isConfigured()).thenReturn(true);
        when(graphClient.upsertRow(any())).thenThrow(new IOException("Transient Graph 503"));

        Resp initResp = post("/api/payments/initiate/" + orderId, customer, null);
        String rzpOrderId = initResp.data().path("razorpayOrderId").asText();
        String rzpPayId = "pay_PA_" + RZP_SEQ.incrementAndGet();
        String sig = sign(rzpOrderId + "|" + rzpPayId, TEST_KEY_SECRET);

        Resp verifyResp = post("/api/payments/verify", customer, Map.of(
                "orderId", orderId,
                "razorpayOrderId", rzpOrderId,
                "razorpayPaymentId", rzpPayId,
                "razorpaySignature", sig));
        assertThat(verifyResp.status()).isEqualTo(200);

        // Wait briefly for post-commit async tasks
        waitUntil(() -> !emailNotificationRepository.findByRelatedEntityTypeAndRelatedEntityId("ORDER", String.valueOf(orderId)).isEmpty()
                && syncJobRepository.findByOrderId(orderId).map(j -> j.getAttempts() > 0).orElse(false));

        // Purchase saved even though Graph failed, and retry job marked FAILED
        List<PurchaseExcelRecord> rows = excelRecordRepository.findByOrderIdOrderByIdAsc(orderId);
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).getOrderNumber()).isEqualTo(orderNumber);
        assertThat(rows.get(0).getCountedAsSuccessful()).isTrue();
        assertThat(rows.get(0).getTransactionId()).isEqualTo(rzpPayId);

        PurchaseExcelSyncJob failedJob = syncJobRepository.findByOrderId(orderId).orElseThrow();
        assertThat(failedJob.getStatus()).isEqualTo(PurchaseExcelSyncJob.Status.FAILED);

        // Recover Graph and trigger retry via admin API
        reset(graphClient);
        when(graphClient.isConfigured()).thenReturn(true);
        when(graphClient.upsertRow(any())).thenReturn(2);
        when(graphClient.getWorkbookWebUrl()).thenReturn("https://onedrive.live.com/edit.aspx?resid=test");

        Resp retryResp = post("/api/admin/purchases/excel/sync", admin, null);
        assertThat(retryResp.status()).isEqualTo(200);
        assertThat(retryResp.data().path("workbookWebUrl").asText()).contains("onedrive.live.com");

        PurchaseExcelSyncJob syncedJob = syncJobRepository.findByOrderId(orderId).orElseThrow();
        assertThat(syncedJob.getStatus()).isEqualTo(PurchaseExcelSyncJob.Status.SYNCED);

        // Re-verifying the same payment does NOT create duplicate Excel rows or duplicate emails
        post("/api/payments/verify", customer, Map.of(
                "orderId", orderId,
                "razorpayOrderId", rzpOrderId,
                "razorpayPaymentId", rzpPayId,
                "razorpaySignature", sig));
        assertThat(excelRecordRepository.findByOrderIdOrderByIdAsc(orderId)).hasSize(1);

        List<EmailNotification> orderEmails = emailNotificationRepository
                .findByRelatedEntityTypeAndRelatedEntityId("ORDER", String.valueOf(orderId));
        assertThat(orderEmails)
                .extracting(EmailNotification::getEventType)
                .contains(EmailNotification.EventType.PURCHASE_CUSTOMER,
                        EmailNotification.EventType.PURCHASE_ADMIN,
                        EmailNotification.EventType.PURCHASE_SUPER_ADMIN);
        assertThat(orderEmails.stream().filter(e -> e.getEventType() == EmailNotification.EventType.PURCHASE_CUSTOMER).count())
                .isEqualTo(1);

        // Test failed payment does not count as successful in Purchase Dashboard
        post("/api/cart/items", customer, Map.of("productId", pid, "quantity", 1));
        Resp failedOrderResp = post("/api/orders", customer, Map.of("shippingAddress", address()));
        long failedOrderId = failedOrderResp.data().path("id").asLong();
        post("/api/payments/failure", customer, Map.of("orderId", failedOrderId, "reason", "Payment declined"));

        Resp dash = get("/api/admin/purchases/dashboard?preset=TODAY", admin);
        assertThat(dash.status()).isEqualTo(200);
        JsonNode summary = dash.data().path("summary");
        assertThat(summary.path("successfulPurchases").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(summary.path("failedPurchases").asLong()).isGreaterThanOrEqualTo(1);

        // Export purchase report and verify export log + Super Admin email notification
        MvcResult exportRes = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/admin/purchases/reports/export?format=xlsx&preset=TODAY")
                        .header("Authorization", "Bearer " + admin))
                .andReturn();
        assertThat(exportRes.getResponse().getStatus()).isEqualTo(200);
        assertThat(exportRes.getResponse().getContentAsByteArray()).isNotEmpty();

        Resp logsSuper = get("/api/admin/purchases/export-logs", superAdmin);
        assertThat(logsSuper.status()).isEqualTo(200);
        assertThat(logsSuper.data().path("content").size()).isGreaterThanOrEqualTo(1);
        String exportCode = logsSuper.data().path("content").get(0).path("exportCode").asText();

        waitUntil(() -> !emailNotificationRepository.findByRelatedEntityTypeAndRelatedEntityId("REPORT_EXPORT", exportCode).isEmpty());
        List<EmailNotification> exportEmails = emailNotificationRepository
                .findByRelatedEntityTypeAndRelatedEntityId("REPORT_EXPORT", exportCode);
        assertThat(exportEmails).isNotEmpty();
        assertThat(exportEmails).allMatch(e -> e.getEventType() == EmailNotification.EventType.EXPORT_SUPER_ADMIN);
    }

    @Test
    void contactSubmissionNotifiesSuperAdminAndAdminAndSupportsAssignment() throws Exception {
        String admin = adminToken();
        Resp submit = post("/api/contact", null, Map.of(
                "name", "Meera Nair",
                "email", "meera@example.org",
                "phone", "+91 98111 22233",
                "subject", "Bulk artisan order query",
                "message", "Looking for 50 coasters for an event."));
        assertThat(submit.status()).isEqualTo(200);

        Resp list = get("/api/admin/contact-messages?query=Bulk", admin);
        assertThat(list.status()).isEqualTo(200);
        JsonNode msg = list.data().path("content").get(0);
        long contactId = msg.path("id").asLong();

        waitUntil(() -> emailNotificationRepository
                .findByRelatedEntityTypeAndRelatedEntityId("CONTACT_MESSAGE", String.valueOf(contactId))
                .stream().allMatch(n -> n.getStatus() == EmailNotification.Status.SENT));

        List<EmailNotification> contactEmails = emailNotificationRepository
                .findByRelatedEntityTypeAndRelatedEntityId("CONTACT_MESSAGE", String.valueOf(contactId));
        assertThat(contactEmails)
                .extracting(EmailNotification::getEventType)
                .contains(EmailNotification.EventType.CONTACT_SUPER_ADMIN, EmailNotification.EventType.CONTACT_ADMIN);

        // Assign to an admin user & update status
        Resp assignees = get("/api/admin/contact-messages/assignees", admin);
        long assigneeId = assignees.data().get(0).path("id").asLong();
        Resp updated = put("/api/admin/contact-messages/" + contactId, admin,
                Map.of("status", "IN_PROGRESS", "assignedToUserId", assigneeId));
        assertThat(updated.status()).isEqualTo(200);
        assertThat(updated.data().path("status").asText()).isEqualTo("IN_PROGRESS");
        assertThat(updated.data().path("assignedToUserId").asLong()).isEqualTo(assigneeId);
        assertThat(updated.data().path("emailNotificationStatus").asText()).isEqualTo("SENT");
    }

    @Test
    void purchaseDashboardAndExcelRestrictedFromCustomerAndInventoryManager() throws Exception {
        String customer = newCustomer();
        String inv = login("inventory@ngo.org", "inventory123");

        assertThat(get("/api/admin/purchases/dashboard", customer).status()).isEqualTo(403);
        assertThat(get("/api/admin/purchases/excel/status", inv).status()).isEqualTo(403);
        assertThat(get("/api/admin/purchases/dashboard", inv).status()).isEqualTo(403);
    }

    private static void waitUntil(java.util.function.BooleanSupplier cond) throws InterruptedException {
        for (int i = 0; i < 40; i++) {
            if (cond.getAsBoolean()) return;
            Thread.sleep(100);
        }
    }
}

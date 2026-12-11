package com.ngo.impact;

import com.ngo.impact.support.ApiTestSupport;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Security, RBAC, rate limiting, HttpOnly cookie session, audit log, and export verification
 * for the standalone WARLI HERITAGE Admin Portal.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:adminsec;DB_CLOSE_DELAY=-1")
class AdminPortalSecurityIntegrationTest extends ApiTestSupport {

    @Autowired
    private com.ngo.impact.security.LoginRateLimiter loginRateLimiter;

    @Test
    void customerCannotAuthenticateThroughAdminPortalOrAccessAdminEndpoints() throws Exception {
        loginRateLimiter.clearAll();
        String customerToken = newCustomer();

        // 1. Customer login via /api/admin/auth/login is rejected with 403 and no cookie
        MvcResult custAdminLogin = mvc.perform(MockMvcRequestBuilders.post("/api/admin/auth/login")
                        .contentType("application/json")
                        .content(json.writeValueAsString(Map.of("email", "customer@ngo.org", "password", "customer123"))))
                .andReturn();
        assertThat(custAdminLogin.getResponse().getStatus()).isEqualTo(403);
        assertThat(custAdminLogin.getResponse().getCookie("ngo_admin_token")).isNull();

        // 2. Customer Bearer token cannot access any admin APIs
        assertThat(get("/api/admin/analytics", customerToken).status()).isEqualTo(403);
        assertThat(get("/api/admin/users", customerToken).status()).isEqualTo(403);
        assertThat(get("/api/admin/inventory/summary", customerToken).status()).isEqualTo(403);
        assertThat(get("/api/admin/audit-logs", customerToken).status()).isEqualTo(403);
        assertThat(get("/api/admin/payments", customerToken).status()).isEqualTo(403);

        // 3. Unauthenticated request returns 401
        assertThat(get("/api/admin/auth/me", null).status()).isEqualTo(401);
        assertThat(get("/api/admin/analytics", null).status()).isEqualTo(401);
    }

    @Test
    void adminCookieSessionLogoutInvalidatesTokenAndRolePermissionsAreEnforced() throws Exception {
        loginRateLimiter.clearAll();

        // Super admin logs in via dedicated /api/admin/auth/login -> HttpOnly cookie set
        MvcResult loginRes = mvc.perform(MockMvcRequestBuilders.post("/api/admin/auth/login")
                        .contentType("application/json")
                        .content(json.writeValueAsString(Map.of("email", "superadmin@ngo.org", "password", "superadmin123"))))
                .andReturn();
        assertThat(loginRes.getResponse().getStatus()).isEqualTo(200);
        Cookie adminCookie = loginRes.getResponse().getCookie("ngo_admin_token");
        assertThat(adminCookie).isNotNull();
        assertThat(adminCookie.isHttpOnly()).isTrue();

        // Cookie authenticates /api/admin/auth/me and /api/admin/audit-logs
        MvcResult meRes = mvc.perform(MockMvcRequestBuilders.get("/api/admin/auth/me").cookie(adminCookie)).andReturn();
        assertThat(meRes.getResponse().getStatus()).isEqualTo(200);
        assertThat(json.readTree(meRes.getResponse().getContentAsString()).path("data").path("user").path("role").asText())
                .isEqualTo("SUPER_ADMIN");

        MvcResult auditRes = mvc.perform(MockMvcRequestBuilders.get("/api/admin/audit-logs").cookie(adminCookie)).andReturn();
        assertThat(auditRes.getResponse().getStatus()).isEqualTo(200);

        // Logout invalidates the cookie's tokenVersion on the server
        MvcResult logoutRes = mvc.perform(MockMvcRequestBuilders.post("/api/admin/auth/logout").cookie(adminCookie)).andReturn();
        assertThat(logoutRes.getResponse().getStatus()).isEqualTo(200);

        // Replaying the old cookie after logout MUST fail with 401
        MvcResult replayRes = mvc.perform(MockMvcRequestBuilders.get("/api/admin/auth/me").cookie(adminCookie)).andReturn();
        assertThat(replayRes.getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void roleHierarchyPreventsPrivilegeEscalationAndScopesModules() throws Exception {
        loginRateLimiter.clearAll();
        String admin = adminToken(); // ADMIN (not SUPER_ADMIN)
        String inventory = login("inventory@ngo.org", "inventory123");
        String dispatcher = login("dispatcher@ngo.org", "dispatcher123");
        String superAdmin = login("superadmin@ngo.org", "superadmin123");

        // ADMIN cannot access SUPER_ADMIN audit logs or change roles
        assertThat(get("/api/admin/audit-logs", admin).status()).isEqualTo(403);
        assertThat(put("/api/admin/users/1/role", admin, Map.of("role", "SUPER_ADMIN")).status()).isEqualTo(403);

        // INVENTORY_MANAGER can read/adjust inventory and export inventory report, but NOT orders/users/customers report
        assertThat(get("/api/admin/inventory/summary", inventory).status()).isEqualTo(200);
        MvcResult invCsv = mvc.perform(MockMvcRequestBuilders.get("/api/admin/reports/inventory/export?format=csv")
                .header("Authorization", "Bearer " + inventory)).andReturn();
        assertThat(invCsv.getResponse().getStatus()).isEqualTo(200);
        assertThat(invCsv.getResponse().getContentAsString()).startsWith("SKU,Product,Category");
        assertThat(get("/api/admin/reports/customers/export?format=csv", inventory).status()).isEqualTo(403);
        assertThat(get("/api/admin/orders", inventory).status()).isEqualTo(403);
        assertThat(get("/api/admin/users", inventory).status()).isEqualTo(403);

        // DISPATCHER can read orders/payments, but NOT edit products or users
        assertThat(get("/api/admin/orders", dispatcher).status()).isEqualTo(200);
        assertThat(get("/api/admin/payments", dispatcher).status()).isEqualTo(200);
        assertThat(post("/api/admin/products", dispatcher, Map.of("name", "x")).status()).isEqualTo(403);
        assertThat(get("/api/admin/users", dispatcher).status()).isEqualTo(403);

        // SUPER_ADMIN can view audit logs, export XLSX and PDF reports, and adjust inventory
        assertThat(get("/api/admin/audit-logs", superAdmin).status()).isEqualTo(200);

        MvcResult xlsx = mvc.perform(MockMvcRequestBuilders.get("/api/admin/reports/orders/export?format=xlsx")
                .header("Authorization", "Bearer " + superAdmin)).andReturn();
        assertThat(xlsx.getResponse().getStatus()).isEqualTo(200);
        assertThat(xlsx.getResponse().getContentAsByteArray()).startsWith(new byte[]{'P', 'K'});

        MvcResult pdf = mvc.perform(MockMvcRequestBuilders.get("/api/admin/reports/orders/export?format=pdf")
                .header("Authorization", "Bearer " + superAdmin)).andReturn();
        assertThat(pdf.getResponse().getStatus()).isEqualTo(200);
        assertThat(new String(pdf.getResponse().getContentAsByteArray(), 0, 8)).startsWith("%PDF-1.4");
    }

    @Test
    void rateLimiterBlocksRepeatedFailedAdminLogins() throws Exception {
        loginRateLimiter.clearAll();
        for (int i = 0; i < 5; i++) {
            MvcResult bad = mvc.perform(MockMvcRequestBuilders.post("/api/admin/auth/login")
                            .contentType("application/json")
                            .content(json.writeValueAsString(Map.of("email", "admin@ngo.org", "password", "wrongpass"))))
                    .andReturn();
            assertThat(bad.getResponse().getStatus()).isEqualTo(401);
        }
        MvcResult locked = mvc.perform(MockMvcRequestBuilders.post("/api/admin/auth/login")
                        .contentType("application/json")
                        .content(json.writeValueAsString(Map.of("email", "admin@ngo.org", "password", "admin123"))))
                .andReturn();
        assertThat(locked.getResponse().getStatus()).isEqualTo(429);
        loginRateLimiter.clearAll();
    }

    @Test
    void websiteOperationsConfidentialDocsSeoFeedMaintenanceAndAnnualRoiExportsWorkSecurely() throws Exception {
        loginRateLimiter.clearAll();
        String superAdmin = login("superadmin@ngo.org", "superadmin123");
        String admin = adminToken();
        String customer = newCustomer();

        // Customers are blocked from operations endpoints
        assertThat(get("/api/admin/operations/project-profile", customer).status()).isEqualTo(403);

        // Confidential document uploaded by SUPER_ADMIN cannot be viewed or downloaded by regular ADMIN
        org.springframework.mock.web.MockMultipartFile pdfFile = new org.springframework.mock.web.MockMultipartFile(
                "file", "agreement.pdf", "application/pdf", "%PDF-1.4\n%test\n".getBytes());
        MvcResult confUpload = mvc.perform(MockMvcRequestBuilders.multipart("/api/admin/operations/documents")
                        .file(pdfFile)
                        .param("title", "Finalized Pricing Agreement")
                        .param("category", "PRICING_AGREEMENT")
                        .param("confidential", "true")
                        .header("Authorization", "Bearer " + superAdmin))
                .andReturn();
        assertThat(confUpload.getResponse().getStatus()).isEqualTo(200);
        long docId = json.readTree(confUpload.getResponse().getContentAsString()).path("data").path("id").asLong();
        String storedName = json.readTree(confUpload.getResponse().getContentAsString()).path("data").path("storedFileName").asText();

        assertThat(get("/api/admin/operations/documents", superAdmin).data().toString()).contains("Finalized Pricing Agreement");
        assertThat(get("/api/admin/operations/documents", admin).data().toString()).doesNotContain("Finalized Pricing Agreement");
        assertThat(get("/api/admin/operations/documents/" + docId + "/download", admin).status()).isEqualTo(403);
        // Private admin documents must NOT be exposed on public /api/uploads/**
        assertThat(get("/api/uploads/admin-documents/" + storedName, null).status()).isEqualTo(404);

        // SEO audit + Google Merchant XML feed
        Resp seo = get("/api/admin/operations/seo-audit", admin);
        assertThat(seo.status()).isEqualTo(200);
        assertThat(seo.data().path("integrations").path("ga4Configured").asBoolean()).isFalse();

        MvcResult feed = mvc.perform(MockMvcRequestBuilders.get("/api/admin/operations/google-feed.xml")
                .header("Authorization", "Bearer " + admin)).andReturn();
        assertThat(feed.getResponse().getStatus()).isEqualTo(200);
        assertThat(feed.getResponse().getContentAsString()).contains("<g:id>");

        // Website review + Maintenance task lifecycle
        Resp rev = post("/api/admin/operations/reviews", admin, Map.of(
                "reviewArea", "CHECKOUT_TESTING", "title", "Razorpay Checkout QA", "status", "APPROVED"));
        assertThat(rev.status()).isEqualTo(200);

        Resp maint = post("/api/admin/operations/maintenance", admin, Map.of(
                "title", "Optimize Warli hero image", "category", "SPEED", "priority", "HIGH",
                "status", "RESOLVED", "description", "Compress PNG to WebP", "annualRecurring", false));
        assertThat(maint.status()).isEqualTo(200);
        assertThat(maint.data().path("completedDate").asText()).isNotEmpty();

        // Annual Performance & ROI Report generation + PDF / XLSX export
        int currentYear = java.time.LocalDate.now().getYear();
        Resp roi = post("/api/admin/operations/annual-reports/generate", admin, Map.of(
                "reportYear", currentYear,
                "roiSummary", "Strong growth in artisan direct sales.",
                "featureUpgrades", "Add automated GST invoice PDFs"
        ));
        assertThat(roi.status()).isEqualTo(200);

        MvcResult roiPdf = mvc.perform(MockMvcRequestBuilders.get("/api/admin/operations/annual-reports/" + currentYear + "/export?format=pdf")
                .header("Authorization", "Bearer " + admin)).andReturn();
        assertThat(roiPdf.getResponse().getStatus()).isEqualTo(200);
        assertThat(new String(roiPdf.getResponse().getContentAsByteArray(), 0, 8)).startsWith("%PDF-1.4");

        MvcResult roiXlsx = mvc.perform(MockMvcRequestBuilders.get("/api/admin/operations/annual-reports/" + currentYear + "/export?format=xlsx")
                .header("Authorization", "Bearer " + admin)).andReturn();
        assertThat(roiXlsx.getResponse().getStatus()).isEqualTo(200);
        assertThat(roiXlsx.getResponse().getContentAsByteArray()).startsWith(new byte[]{'P', 'K'});
    }
}

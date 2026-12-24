package com.ngo.impact.service;

import com.ngo.impact.entity.PurchaseExcelRecord;
import lombok.extern.slf4j.Slf4j;
import org.json.JSONArray;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Microsoft Graph API client for synchronizing purchase rows into a live OneDrive / SharePoint
 * Excel Online workbook. Activated only when {@code EXCEL_GRAPH_ENABLED=true} and Azure AD credentials
 * are supplied via environment variables.
 */
@Component
@Slf4j
public class MicrosoftGraphExcelClient {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final List<String> HEADERS = List.of(
            "Order ID", "Customer Name", "Customer Email", "Customer Phone",
            "Product Name", "Product ID", "Quantity", "Unit Price (INR)",
            "Total Purchase Amount (INR)", "Payment Status", "Payment Method",
            "Transaction ID", "Order Date & Time", "Delivery Address", "Order Status"
    );

    private final boolean enabled;
    private final String tenantId;
    private final String clientId;
    private final String clientSecret;
    private final String driveId;
    private final String itemId;
    private final String worksheetName;
    private final String configuredWebUrl;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private String cachedToken;
    private Instant tokenExpiresAt = Instant.EPOCH;
    private String cachedWebUrl;
    private boolean headerChecked = false;

    public MicrosoftGraphExcelClient(
            @Value("${app.excel.graph.enabled:false}") boolean enabled,
            @Value("${app.excel.graph.tenant-id:}") String tenantId,
            @Value("${app.excel.graph.client-id:}") String clientId,
            @Value("${app.excel.graph.client-secret:}") String clientSecret,
            @Value("${app.excel.graph.drive-id:}") String driveId,
            @Value("${app.excel.graph.item-id:}") String itemId,
            @Value("${app.excel.graph.worksheet-name:Purchases}") String worksheetName,
            @Value("${app.excel.graph.workbook-web-url:}") String configuredWebUrl) {
        this.enabled = enabled;
        this.tenantId = tenantId;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.driveId = driveId;
        this.itemId = itemId;
        this.worksheetName = StringUtils.hasText(worksheetName) ? worksheetName.trim() : "Purchases";
        this.configuredWebUrl = configuredWebUrl;
    }

    public boolean isConfigured() {
        return enabled
                && StringUtils.hasText(tenantId)
                && StringUtils.hasText(clientId)
                && StringUtils.hasText(clientSecret)
                && StringUtils.hasText(driveId)
                && StringUtils.hasText(itemId);
    }

    public String getWorkbookWebUrl() {
        if (StringUtils.hasText(configuredWebUrl)) {
            return configuredWebUrl.trim();
        }
        if (StringUtils.hasText(cachedWebUrl)) {
            return cachedWebUrl;
        }
        if (!isConfigured()) {
            return null;
        }
        try {
            String token = getAccessToken();
            String url = "https://graph.microsoft.com/v1.0/drives/" + enc(driveId) + "/items/" + enc(itemId) + "?$select=webUrl";
            JSONObject json = sendJson("GET", url, token, null);
            String webUrl = json.optString("webUrl", null);
            if (StringUtils.hasText(webUrl)) {
                cachedWebUrl = webUrl;
            }
            return cachedWebUrl;
        } catch (Exception e) {
            log.debug("Unable to fetch workbook webUrl from Microsoft Graph: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Upserts a single purchase line item into the configured Excel Online worksheet and returns
     * the 1-based Excel row index.
     */
    public synchronized int upsertRow(PurchaseExcelRecord record) throws IOException, InterruptedException {
        if (!isConfigured()) {
            throw new IllegalStateException("Microsoft Graph Excel integration is not configured");
        }
        String token = getAccessToken();
        ensureHeaders(token);

        int rowIndex;
        if (record.getGraphRowIndex() != null && record.getGraphRowIndex() >= 2) {
            rowIndex = record.getGraphRowIndex();
        } else {
            rowIndex = findNextEmptyRow(token);
        }

        JSONArray rowValues = new JSONArray();
        rowValues.put(record.getOrderNumber());
        rowValues.put(nullToEmpty(record.getCustomerName()));
        rowValues.put(nullToEmpty(record.getCustomerEmail()));
        rowValues.put(nullToEmpty(record.getCustomerPhone()));
        rowValues.put(nullToEmpty(record.getProductName()));
        rowValues.put(record.getProductId() != null ? record.getProductId() : "");
        rowValues.put(record.getQuantity() != null ? record.getQuantity() : 0);
        rowValues.put(record.getUnitPrice() != null ? record.getUnitPrice().doubleValue() : 0.0);
        rowValues.put(record.getOrderTotal() != null ? record.getOrderTotal().doubleValue() : 0.0);
        rowValues.put(nullToEmpty(record.getPaymentStatus()));
        rowValues.put(nullToEmpty(record.getPaymentMethod()));
        rowValues.put(nullToEmpty(record.getTransactionId()));
        rowValues.put(record.getOrderDate() != null ? record.getOrderDate().format(DT_FMT) : "");
        rowValues.put(nullToEmpty(record.getDeliveryAddress()));
        rowValues.put(nullToEmpty(record.getOrderStatus()));

        JSONObject body = new JSONObject();
        body.put("values", new JSONArray().put(rowValues));

        String address = "A" + rowIndex + ":O" + rowIndex;
        String patchUrl = worksheetBaseUrl() + "/range(address='" + enc(address) + "')";
        sendJson("PATCH", patchUrl, token, body);
        return rowIndex;
    }

    private void ensureHeaders(String token) throws IOException, InterruptedException {
        if (headerChecked) return;
        String url = worksheetBaseUrl() + "/range(address='A1:O1')";
        JSONObject existing = sendJson("GET", url, token, null);
        JSONArray values = existing.optJSONArray("values");
        boolean needsHeader = values == null || values.length() == 0
                || values.getJSONArray(0).length() == 0
                || !StringUtils.hasText(values.getJSONArray(0).optString(0, ""));
        if (needsHeader) {
            JSONArray hdr = new JSONArray(HEADERS);
            JSONObject body = new JSONObject().put("values", new JSONArray().put(hdr));
            sendJson("PATCH", url, token, body);
        }
        headerChecked = true;
    }

    private int findNextEmptyRow(String token) throws IOException, InterruptedException {
        String url = worksheetBaseUrl() + "/usedRange(valuesOnly=true)";
        JSONObject used = sendJson("GET", url, token, null);
        int rowCount = used.optInt("rowCount", 1);
        JSONArray values = used.optJSONArray("values");
        if (values == null || values.length() == 0) {
            return 2;
        }
        if (rowCount == 1 && !StringUtils.hasText(values.getJSONArray(0).optString(0, ""))) {
            return 2;
        }
        return rowCount + 1;
    }

    private String worksheetBaseUrl() {
        return "https://graph.microsoft.com/v1.0/drives/" + enc(driveId)
                + "/items/" + enc(itemId)
                + "/workbook/worksheets('" + enc(worksheetName) + "')";
    }

    private synchronized String getAccessToken() throws IOException, InterruptedException {
        if (cachedToken != null && Instant.now().isBefore(tokenExpiresAt)) {
            return cachedToken;
        }
        String form = "client_id=" + enc(clientId)
                + "&scope=" + enc("https://graph.microsoft.com/.default")
                + "&client_secret=" + enc(clientSecret)
                + "&grant_type=client_credentials";
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create("https://login.microsoftonline.com/" + enc(tenantId) + "/oauth2/v2.0/token"))
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form))
                .build();
        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            throw new IOException("Microsoft Graph OAuth token error (" + resp.statusCode() + ")");
        }
        JSONObject json = new JSONObject(resp.body());
        cachedToken = json.getString("access_token");
        long expiresIn = json.optLong("expires_in", 3600);
        tokenExpiresAt = Instant.now().plusSeconds(Math.max(60, expiresIn - 60));
        return cachedToken;
    }

    private JSONObject sendJson(String method, String url, String token, JSONObject payload)
            throws IOException, InterruptedException {
        HttpRequest.Builder b = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(20))
                .header("Authorization", "Bearer " + token)
                .header("Accept", "application/json");
        if (payload != null) {
            b.header("Content-Type", "application/json");
            b.method(method, HttpRequest.BodyPublishers.ofString(payload.toString()));
        } else {
            b.method(method, HttpRequest.BodyPublishers.noBody());
        }
        HttpResponse<String> resp = httpClient.send(b.build(), HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            throw new IOException("Microsoft Graph API " + method + " failed (" + resp.statusCode() + "): " + truncate(resp.body()));
        }
        return StringUtils.hasText(resp.body()) ? new JSONObject(resp.body()) : new JSONObject();
    }

    private static String enc(String val) {
        return URLEncoder.encode(val, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String nullToEmpty(String val) {
        return val != null ? val : "";
    }

    private static String truncate(String s) {
        if (s == null) return "";
        return s.length() > 300 ? s.substring(0, 300) : s;
    }
}

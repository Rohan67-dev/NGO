package com.ngo.impact.service;

import com.ngo.impact.entity.Order;
import com.ngo.impact.entity.OrderItem;
import com.ngo.impact.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.json.JSONArray;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Syncs assigned orders to Google Sheets using a service account JWT flow.
 * Appends a row on first assignment and updates the exact same row on subsequent changes.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class GoogleSheetsService {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    private final OrderRepository orderRepository;

    @Value("${app.google.sheets.enabled:false}")
    private boolean enabled;

    @Value("${app.google.sheets.spreadsheet-id:}")
    private String spreadsheetId;

    @Value("${app.google.sheets.tab-name:Orders}")
    private String tabName;

    @Value("${app.google.service-account-json-path:}")
    private String serviceAccountJsonPath;

    public boolean isConfigured() {
        return enabled && StringUtils.hasText(spreadsheetId) && StringUtils.hasText(serviceAccountJsonPath);
    }

    /** Formats the 8 canonical columns: Order ID, Date, Customer, Items, Total, Assignee, Stage, Delivery Estimate. */
    public List<Object> buildRowValues(Order order) {
        String items = order.getItems().stream()
                .map(i -> i.getProductName() + " x" + i.getQuantity())
                .collect(Collectors.joining("; "));
        String date = order.getCreatedAt() != null ? order.getCreatedAt().format(DT_FMT) : "";
        String customer = (order.getUser().getFirstName() + " " + order.getUser().getLastName()).trim()
                + " (" + order.getUser().getEmail() + ")";
        String assignee = StringUtils.hasText(order.getAssignedToName())
                ? order.getAssignedToName() + " (" + order.getAssignedToEmail() + ")"
                : "Unassigned";
        String est = order.getEstimatedDeliveryDate() != null
                ? order.getEstimatedDeliveryDate().toString()
                + (order.getEstimatedDeliveryDays() != null ? " (" + order.getEstimatedDeliveryDays() + "d)" : "")
                : "";
        return List.of(
                order.getOrderNumber(),
                date,
                customer,
                items,
                "INR " + order.getTotalAmount().toPlainString(),
                assignee,
                order.getDisplayStage(),
                est
        );
    }

    public void upsertOrderRow(Order order) {
        if (!isConfigured()) {
            log.debug("Google Sheets sync disabled or unconfigured; skipping order {}", order.getOrderNumber());
            return;
        }
        try {
            String accessToken = fetchAccessToken("https://www.googleapis.com/auth/spreadsheets");
            JSONObject body = new JSONObject().put("values", new JSONArray().put(new JSONArray(buildRowValues(order))));
            String encTab = URLEncoder.encode(tabName, StandardCharsets.UTF_8);

            if (order.getGoogleSheetRowNumber() != null && order.getGoogleSheetRowNumber() > 0) {
                int row = order.getGoogleSheetRowNumber();
                String url = "https://sheets.googleapis.com/v4/spreadsheets/" + spreadsheetId
                        + "/values/" + encTab + "!A" + row + ":H" + row + "?valueInputOption=USER_ENTERED";
                HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                        .header("Authorization", "Bearer " + accessToken)
                        .header("Content-Type", "application/json")
                        .PUT(HttpRequest.BodyPublishers.ofString(body.toString()))
                        .build();
                HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
                if (resp.statusCode() >= 400) {
                    log.error("Google Sheets update failed (row {}) for {}: {}", row, order.getOrderNumber(), resp.body());
                }
            } else {
                String url = "https://sheets.googleapis.com/v4/spreadsheets/" + spreadsheetId
                        + "/values/" + encTab + "!A:H:append?valueInputOption=USER_ENTERED&insertDataOption=INSERT_ROWS";
                HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                        .header("Authorization", "Bearer " + accessToken)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                        .build();
                HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
                if (resp.statusCode() < 400) {
                    Integer rowNum = parseAppendedRowNumber(new JSONObject(resp.body()));
                    if (rowNum != null) {
                        order.setGoogleSheetRowNumber(rowNum);
                        orderRepository.save(order);
                    }
                } else {
                    log.error("Google Sheets append failed for {}: {}", order.getOrderNumber(), resp.body());
                }
            }
        } catch (Exception e) {
            log.error("Google Sheets sync error for order {}: {}", order.getOrderNumber(), e.getMessage());
        }
    }

    public static Integer parseAppendedRowNumber(JSONObject response) {
        try {
            String updatedRange = response.getJSONObject("updates").getString("updatedRange");
            // Example: "Orders!A12:H12"
            int excl = updatedRange.lastIndexOf('!');
            String cellRange = excl >= 0 ? updatedRange.substring(excl + 1) : updatedRange;
            String firstCell = cellRange.split(":")[0];
            String digits = firstCell.replaceAll("\\D+", "");
            return digits.isEmpty() ? null : Integer.parseInt(digits);
        } catch (Exception e) {
            return null;
        }
    }

    String fetchAccessToken(String scope) throws Exception {
        String jsonText = Files.readString(Path.of(serviceAccountJsonPath));
        return fetchAccessTokenFromJson(jsonText, scope);
    }

    public static String fetchAccessTokenFromJson(String serviceAccountJson, String scope) throws Exception {
        JSONObject sa = new JSONObject(serviceAccountJson);
        String clientEmail = sa.getString("client_email");
        String privateKeyPem = sa.getString("private_key")
                .replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .replaceAll("\\s+", "");
        byte[] keyBytes = Base64.getDecoder().decode(privateKeyPem);
        PrivateKey privateKey = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(keyBytes));

        long now = Instant.now().getEpochSecond();
        String header = base64Url(new JSONObject().put("alg", "RS256").put("typ", "JWT").toString());
        String claims = base64Url(new JSONObject()
                .put("iss", clientEmail)
                .put("scope", scope)
                .put("aud", "https://oauth2.googleapis.com/token")
                .put("iat", now)
                .put("exp", now + 3600)
                .toString());
        String signingInput = header + "." + claims;
        Signature sig = Signature.getInstance("SHA256withRSA");
        sig.initSign(privateKey);
        sig.update(signingInput.getBytes(StandardCharsets.UTF_8));
        String jwt = signingInput + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(sig.sign());

        String form = "grant_type=" + URLEncoder.encode("urn:ietf:params:oauth:grant-type:jwt-bearer", StandardCharsets.UTF_8)
                + "&assertion=" + URLEncoder.encode(jwt, StandardCharsets.UTF_8);
        HttpRequest req = HttpRequest.newBuilder(URI.create("https://oauth2.googleapis.com/token"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form))
                .build();
        HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() >= 400) {
            throw new IllegalStateException("Google OAuth token exchange failed: " + resp.body());
        }
        return new JSONObject(resp.body()).getString("access_token");
    }

    private static String base64Url(String s) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(s.getBytes(StandardCharsets.UTF_8));
    }
}

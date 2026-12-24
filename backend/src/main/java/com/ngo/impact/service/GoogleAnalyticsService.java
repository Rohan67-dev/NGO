package com.ngo.impact.service;

import lombok.extern.slf4j.Slf4j;
import org.json.JSONArray;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Queries the Google Analytics 4 Data API using a service account (read-only).
 * Never returns fabricated metrics when unconfigured or unreachable.
 */
@Service
@Slf4j
public class GoogleAnalyticsService {

    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final String SCOPE = "https://www.googleapis.com/auth/analytics.readonly";

    @Value("${app.google.analytics.enabled:false}")
    private boolean enabled;

    @Value("${app.google.analytics.property-id:}")
    private String propertyId;

    @Value("${app.google.service-account-json-path:}")
    private String serviceAccountJsonPath;

    public boolean isConfigured() {
        return enabled && StringUtils.hasText(propertyId) && StringUtils.hasText(serviceAccountJsonPath);
    }

    public Map<String, Object> fetchReport(int days) {
        int clampedDays = Math.max(1, Math.min(days, 365));
        if (!isConfigured()) {
            return Map.of(
                    "configured", false,
                    "days", clampedDays,
                    "message", "GA4 Data API is not configured. Set GA4_ENABLED=true, GA4_PROPERTY_ID, and GOOGLE_SERVICE_ACCOUNT_JSON_PATH."
            );
        }

        try {
            String json = Files.readString(Path.of(serviceAccountJsonPath));
            String token = GoogleSheetsService.fetchAccessTokenFromJson(json, SCOPE);
            String startDate = clampedDays + "daysAgo";

            JSONObject summary = runReport(token, new JSONObject()
                    .put("dateRanges", new JSONArray().put(new JSONObject().put("startDate", startDate).put("endDate", "today")))
                    .put("metrics", new JSONArray()
                            .put(new JSONObject().put("name", "activeUsers"))
                            .put(new JSONObject().put("name", "sessions"))
                            .put(new JSONObject().put("name", "ecommercePurchases"))
                            .put(new JSONObject().put("name", "purchaseRevenue"))));

            JSONObject sources = runReport(token, new JSONObject()
                    .put("dateRanges", new JSONArray().put(new JSONObject().put("startDate", startDate).put("endDate", "today")))
                    .put("dimensions", new JSONArray().put(new JSONObject().put("name", "sessionSourceMedium")))
                    .put("metrics", new JSONArray().put(new JSONObject().put("name", "sessions")))
                    .put("limit", 10));

            JSONObject topPages = runReport(token, new JSONObject()
                    .put("dateRanges", new JSONArray().put(new JSONObject().put("startDate", startDate).put("endDate", "today")))
                    .put("dimensions", new JSONArray().put(new JSONObject().put("name", "pagePath")))
                    .put("metrics", new JSONArray().put(new JSONObject().put("name", "screenPageViews")))
                    .put("limit", 10));

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("configured", true);
            result.put("days", clampedDays);
            result.put("summary", parseSummary(summary));
            result.put("sources", parseRows(sources, "source", "sessions"));
            result.put("topPages", parseRows(topPages, "page", "views"));
            return result;
        } catch (Exception e) {
            log.error("GA4 Data API query failed: {}", e.getMessage());
            return Map.of(
                    "configured", true,
                    "days", clampedDays,
                    "error", "Could not fetch GA4 report: " + e.getMessage()
            );
        }
    }

    private JSONObject runReport(String accessToken, JSONObject body) throws Exception {
        String url = "https://analyticsdata.googleapis.com/v1beta/properties/" + propertyId + ":runReport";
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .header("Authorization", "Bearer " + accessToken)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();
        HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() >= 400) {
            throw new IllegalStateException("GA4 API HTTP " + resp.statusCode() + ": " + resp.body());
        }
        return new JSONObject(resp.body());
    }

    private static Map<String, Object> parseSummary(JSONObject report) {
        Map<String, Object> out = new LinkedHashMap<>();
        JSONArray rows = report.optJSONArray("rows");
        if (rows == null || rows.isEmpty()) {
            out.put("visitors", 0);
            out.put("sessions", 0);
            out.put("purchases", 0);
            out.put("revenue", 0.0);
            return out;
        }
        JSONArray vals = rows.getJSONObject(0).getJSONArray("metricValues");
        out.put("visitors", Long.parseLong(vals.getJSONObject(0).optString("value", "0")));
        out.put("sessions", Long.parseLong(vals.getJSONObject(1).optString("value", "0")));
        out.put("purchases", Long.parseLong(vals.getJSONObject(2).optString("value", "0")));
        out.put("revenue", Double.parseDouble(vals.getJSONObject(3).optString("value", "0")));
        return out;
    }

    private static List<Map<String, Object>> parseRows(JSONObject report, String dimKey, String metricKey) {
        List<Map<String, Object>> list = new ArrayList<>();
        JSONArray rows = report.optJSONArray("rows");
        if (rows == null) return list;
        for (int i = 0; i < rows.length(); i++) {
            JSONObject r = rows.getJSONObject(i);
            String dim = r.getJSONArray("dimensionValues").getJSONObject(0).optString("value", "(unknown)");
            long metric = Long.parseLong(r.getJSONArray("metricValues").getJSONObject(0).optString("value", "0"));
            list.add(Map.of(dimKey, dim, metricKey, metric));
        }
        return list;
    }
}

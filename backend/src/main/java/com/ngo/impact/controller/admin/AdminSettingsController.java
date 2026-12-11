package com.ngo.impact.controller.admin;

import com.ngo.impact.dto.ApiResponse;
import com.ngo.impact.entity.PlatformSetting;
import com.ngo.impact.payment.PaymentGateway;
import com.ngo.impact.repository.PlatformSettingRepository;
import com.ngo.impact.security.UserPrincipal;
import com.ngo.impact.service.AuditLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/admin/settings")
@PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'STAFF', 'INVENTORY_MANAGER', 'DISPATCHER')")
@RequiredArgsConstructor
public class AdminSettingsController {

    private static final Set<String> ALLOWED_KEYS = Set.of(
            "lowStockThreshold",
            "notifyOnNewOrder",
            "notifyOnLowStock",
            "notifyOnContactMessage",
            "adminSessionNote"
    );

    private final PlatformSettingRepository settingRepository;
    private final PaymentGateway paymentGateway;
    private final AuditLogService auditLogService;

    @Value("${app.jwt.admin-expiration-ms:28800000}")
    private long adminSessionMs;

    @Value("${app.jwt.cookie-secure:false}")
    private boolean cookieSecure;

    @GetMapping
    public ResponseEntity<ApiResponse<Map<String, Object>>> getSettings() {
        Map<String, String> stored = new LinkedHashMap<>();
        stored.put("lowStockThreshold", "10");
        stored.put("notifyOnNewOrder", "true");
        stored.put("notifyOnLowStock", "true");
        stored.put("notifyOnContactMessage", "true");
        stored.put("adminSessionNote", "");
        settingRepository.findAll().forEach(s -> {
            if (ALLOWED_KEYS.contains(s.getSettingKey())) {
                stored.put(s.getSettingKey(), s.getSettingValue());
            }
        });

        Map<String, Object> security = new LinkedHashMap<>();
        security.put("httpOnlyCookieEnabled", true);
        security.put("cookieSecure", cookieSecure);
        security.put("adminSessionMinutes", adminSessionMs / 60000L);
        security.put("rateLimitingEnabled", true);
        security.put("razorpayConfigured", paymentGateway.isConfigured());

        return ResponseEntity.ok(ApiResponse.success(Map.of(
                "preferences", stored,
                "security", security
        )));
    }

    @PutMapping
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, String>>> updateSettings(
            @RequestBody Map<String, String> updates,
            @AuthenticationPrincipal UserPrincipal actor) {
        Map<String, String> saved = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : updates.entrySet()) {
            if (!ALLOWED_KEYS.contains(entry.getKey())) continue;
            String val = entry.getValue() != null ? entry.getValue().trim() : "";
            settingRepository.save(PlatformSetting.builder()
                    .settingKey(entry.getKey())
                    .settingValue(val)
                    .updatedBy(actor.getEmail())
                    .build());
            saved.put(entry.getKey(), val);
        }
        auditLogService.logCurrentActor("SETTINGS_UPDATED", "PLATFORM_SETTING", "global",
                "Updated platform preferences: " + saved.keySet());
        return ResponseEntity.ok(ApiResponse.success("Settings saved", saved));
    }
}

package com.ngo.impact.controller.admin;

import com.ngo.impact.dto.AdminAnalyticsDTO;
import com.ngo.impact.dto.ApiResponse;
import com.ngo.impact.service.AdminAnalyticsService;
import com.ngo.impact.service.GoogleAnalyticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/analytics")
@PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'STAFF', 'INVENTORY_MANAGER', 'DISPATCHER')")
@RequiredArgsConstructor
public class AdminAnalyticsController {

    private final AdminAnalyticsService adminAnalyticsService;
    private final GoogleAnalyticsService googleAnalyticsService;

    @GetMapping
    public ResponseEntity<ApiResponse<AdminAnalyticsDTO>> getAnalyticsOverview(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        AdminAnalyticsDTO analytics = adminAnalyticsService.getAnalyticsOverview(from, to);
        return ResponseEntity.ok(ApiResponse.success(analytics));
    }

    @GetMapping("/ga4")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getGa4Report(
            @RequestParam(defaultValue = "30") int days) {
        return ResponseEntity.ok(ApiResponse.success(googleAnalyticsService.fetchReport(days)));
    }
}

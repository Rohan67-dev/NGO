package com.ngo.impact.controller;

import com.ngo.impact.dto.ApiResponse;
import com.ngo.impact.dto.LoyaltySummaryDTO;
import com.ngo.impact.security.UserPrincipal;
import com.ngo.impact.service.LoyaltyCoinService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/loyalty")
@RequiredArgsConstructor
public class LoyaltyController {

    private final LoyaltyCoinService loyaltyCoinService;

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<LoyaltySummaryDTO>> getMyLoyalty(
            @AuthenticationPrincipal UserPrincipal userPrincipal) {
        return ResponseEntity.ok(ApiResponse.success(loyaltyCoinService.getCustomerSummary(userPrincipal.getId())));
    }
}

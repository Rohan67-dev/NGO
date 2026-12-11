package com.ngo.impact.controller.admin;

import com.ngo.impact.dto.AdminAuthResponse;
import com.ngo.impact.dto.ApiResponse;
import com.ngo.impact.dto.ChangePasswordRequest;
import com.ngo.impact.dto.LoginRequest;
import com.ngo.impact.dto.UpdateProfileRequest;
import com.ngo.impact.security.JwtAuthenticationFilter;
import com.ngo.impact.security.UserPrincipal;
import com.ngo.impact.service.AdminAuthService;
import com.ngo.impact.service.AuditLogService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;

/**
 * Dedicated authentication endpoints for the standalone Admin Portal.
 * Uses an HttpOnly cookie scoped to /api/admin so tokens are never stored in browser localStorage.
 */
@RestController
@RequestMapping("/api/admin/auth")
@RequiredArgsConstructor
public class AdminAuthController {

    private final AdminAuthService adminAuthService;

    @Value("${app.jwt.cookie-secure:false}")
    private boolean cookieSecure;

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AdminAuthResponse>> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        String ip = AuditLogService.extractIp(httpRequest);
        AdminAuthService.LoginOutcome outcome = adminAuthService.login(request, ip);

        ResponseCookie cookie = buildAdminCookie(outcome.jwt(), Duration.ofMillis(adminAuthService.getAdminExpirationMs()));
        httpResponse.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());

        return ResponseEntity.ok(ApiResponse.success("Administrator login successful", outcome.response()));
    }

    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(
            @AuthenticationPrincipal UserPrincipal principal,
            HttpServletResponse httpResponse) {
        adminAuthService.logout(principal);
        ResponseCookie expired = buildAdminCookie("", Duration.ZERO);
        httpResponse.addHeader(HttpHeaders.SET_COOKIE, expired.toString());
        return ResponseEntity.ok(ApiResponse.success("Signed out", null));
    }

    @GetMapping("/me")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'STAFF', 'INVENTORY_MANAGER', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<AdminAuthResponse>> me(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(ApiResponse.success(adminAuthService.getSession(principal.getId())));
    }

    @PutMapping("/profile")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'STAFF', 'INVENTORY_MANAGER', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<AdminAuthResponse>> updateProfile(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody UpdateProfileRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Profile updated",
                adminAuthService.updateOwnProfile(principal.getId(), request)));
    }

    @PutMapping("/password")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'STAFF', 'INVENTORY_MANAGER', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<Void>> changePassword(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody ChangePasswordRequest request,
            HttpServletResponse httpResponse) {
        String newJwt = adminAuthService.changeOwnPassword(principal.getId(), request);
        ResponseCookie cookie = buildAdminCookie(newJwt, Duration.ofMillis(adminAuthService.getAdminExpirationMs()));
        httpResponse.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
        return ResponseEntity.ok(ApiResponse.success("Password updated", null));
    }

    private ResponseCookie buildAdminCookie(String value, Duration maxAge) {
        return ResponseCookie.from(JwtAuthenticationFilter.ADMIN_COOKIE_NAME, value)
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Lax")
                .path("/api/admin")
                .maxAge(maxAge)
                .build();
    }
}

package com.ngo.impact.service;

import com.ngo.impact.dto.AdminAuthResponse;
import com.ngo.impact.dto.ChangePasswordRequest;
import com.ngo.impact.dto.LoginRequest;
import com.ngo.impact.dto.UpdateProfileRequest;
import com.ngo.impact.entity.AuditLog;
import com.ngo.impact.entity.User;
import com.ngo.impact.exception.BadRequestException;
import com.ngo.impact.exception.ForbiddenException;
import com.ngo.impact.exception.ResourceNotFoundException;
import com.ngo.impact.repository.UserRepository;
import com.ngo.impact.security.JwtTokenProvider;
import com.ngo.impact.security.LoginRateLimiter;
import com.ngo.impact.security.RolePermissionService;
import com.ngo.impact.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class AdminAuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtTokenProvider tokenProvider;
    private final RolePermissionService rolePermissionService;
    private final LoginRateLimiter loginRateLimiter;
    private final AuditLogService auditLogService;
    private final AuthService authService;

    @Value("${app.jwt.admin-expiration-ms:28800000}")
    private long adminExpirationMs;

    public record LoginOutcome(AdminAuthResponse response, String jwt) {}

    @Transactional
    public LoginOutcome login(LoginRequest request, String clientIp) {
        String email = normalizeEmail(request.getEmail());
        String rateKey = (clientIp != null ? clientIp : "unknown") + "|" + email;
        loginRateLimiter.checkAllowed(rateKey);

        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(email, request.getPassword())
            );
        } catch (BadCredentialsException | DisabledException ex) {
            loginRateLimiter.recordFailure(rateKey);
            auditLogService.logEvent(null, email, "UNKNOWN", "ADMIN_LOGIN_FAILED", "USER", null,
                    ex instanceof DisabledException ? "Account disabled" : "Invalid credentials",
                    AuditLog.Result.FAILURE);
            throw ex;
        }

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (!rolePermissionService.isAdminPortalRole(user.getRole())) {
            loginRateLimiter.recordFailure(rateKey);
            auditLogService.logEvent(user.getId(), user.getEmail(), user.getRole().name(),
                    "ADMIN_LOGIN_DENIED", "USER", String.valueOf(user.getId()),
                    "Non-staff account attempted to log into Admin Portal", AuditLog.Result.DENIED);
            throw new ForbiddenException("Access denied: Customer accounts cannot sign in to the Admin Portal");
        }

        loginRateLimiter.reset(rateKey);
        user.setLastLoginAt(LocalDateTime.now());
        user = userRepository.save(user);

        UserPrincipal principal = UserPrincipal.create(user);
        String jwt = tokenProvider.generateAdminToken(principal, adminExpirationMs);
        Instant expiresAt = tokenProvider.getExpirationFromJWT(jwt).toInstant();

        auditLogService.logEvent(user.getId(), user.getEmail(), user.getRole().name(),
                "ADMIN_LOGIN_SUCCESS", "USER", String.valueOf(user.getId()),
                "Administrator signed in to standalone Admin Portal", AuditLog.Result.SUCCESS);

        AdminAuthResponse response = AdminAuthResponse.builder()
                .user(authService.mapToUserDTO(user))
                .permissions(rolePermissionService.getPermissions(user.getRole()))
                .expiresAt(expiresAt)
                .build();
        return new LoginOutcome(response, jwt);
    }

    @Transactional
    public void logout(UserPrincipal principal) {
        if (principal == null) return;
        userRepository.findById(principal.getId()).ifPresent(user -> {
            user.incrementTokenVersion();
            userRepository.save(user);
            auditLogService.logEvent(user.getId(), user.getEmail(), user.getRole().name(),
                    "ADMIN_LOGOUT", "USER", String.valueOf(user.getId()),
                    "Administrator signed out and session invalidated", AuditLog.Result.SUCCESS);
        });
    }

    @Transactional(readOnly = true)
    public AdminAuthResponse getSession(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (!rolePermissionService.isAdminPortalRole(user.getRole()) || !Boolean.TRUE.equals(user.getActive())) {
            throw new ForbiddenException("Administrator access revoked");
        }
        return AdminAuthResponse.builder()
                .user(authService.mapToUserDTO(user))
                .permissions(rolePermissionService.getPermissions(user.getRole()))
                .build();
    }

    @Transactional
    public AdminAuthResponse updateOwnProfile(Long userId, UpdateProfileRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        user.setFirstName(request.getFirstName().trim());
        user.setLastName(request.getLastName().trim());
        user.setPhone(request.getPhone());
        User saved = userRepository.save(user);
        auditLogService.logCurrentActor("ADMIN_PROFILE_UPDATED", "USER", String.valueOf(saved.getId()),
                "Updated own profile");
        return AdminAuthResponse.builder()
                .user(authService.mapToUserDTO(saved))
                .permissions(rolePermissionService.getPermissions(saved.getRole()))
                .build();
    }

    @Transactional
    public String changeOwnPassword(Long userId, ChangePasswordRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPasswordHash())) {
            throw new BadRequestException("Current password is incorrect");
        }
        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        user.incrementTokenVersion();
        User saved = userRepository.save(user);
        auditLogService.logCurrentActor("ADMIN_PASSWORD_CHANGED", "USER", String.valueOf(saved.getId()),
                "Changed own administrator password");
        return tokenProvider.generateAdminToken(UserPrincipal.create(saved), adminExpirationMs);
    }

    public long getAdminExpirationMs() {
        return adminExpirationMs;
    }

    private String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }
}

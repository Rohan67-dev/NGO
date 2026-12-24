package com.ngo.impact.controller;

import com.ngo.impact.dto.ApiResponse;
import com.ngo.impact.entity.OtpToken;
import com.ngo.impact.exception.BadRequestException;
import com.ngo.impact.service.OtpService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/api/auth/otp")
@RequiredArgsConstructor
public class OtpController {

    private final OtpService otpService;

    @PostMapping("/send")
    public ResponseEntity<ApiResponse<Map<String, Object>>> send(@Valid @RequestBody SendOtpRequest req) {
        OtpToken.Purpose purpose = parsePurpose(req.getPurpose());
        int cooldown = otpService.sendOtp(req.getEmail(), purpose);
        return ResponseEntity.ok(ApiResponse.success("OTP sent if eligible", Map.of(
                "cooldownSeconds", cooldown,
                "expiryMinutes", OtpService.EXPIRY_MINUTES
        )));
    }

    @PostMapping("/verify")
    public ResponseEntity<ApiResponse<Boolean>> verify(@Valid @RequestBody VerifyOtpRequest req) {
        otpService.verifyAndConsume(req.getEmail(), parsePurpose(req.getPurpose()), req.getCode());
        return ResponseEntity.ok(ApiResponse.success("OTP verified", true));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse<Void>> resetPassword(@Valid @RequestBody ResetPasswordRequest req) {
        otpService.resetPasswordWithOtp(req.getEmail(), req.getCode(), req.getNewPassword());
        return ResponseEntity.ok(ApiResponse.success("Password reset successfully", null));
    }

    private static OtpToken.Purpose parsePurpose(String value) {
        try {
            return OtpToken.Purpose.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (Exception e) {
            throw new BadRequestException("Invalid OTP purpose. Use REGISTRATION or PASSWORD_RESET.");
        }
    }

    @Data
    public static class SendOtpRequest {
        @NotBlank @Email private String email;
        @NotBlank private String purpose;
    }

    @Data
    public static class VerifyOtpRequest {
        @NotBlank @Email private String email;
        @NotBlank private String purpose;
        @NotBlank private String code;
    }

    @Data
    public static class ResetPasswordRequest {
        @NotBlank @Email private String email;
        @NotBlank private String code;
        @NotBlank @Size(min = 8) private String newPassword;
    }
}

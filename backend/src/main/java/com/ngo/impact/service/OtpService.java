package com.ngo.impact.service;

import com.ngo.impact.entity.OtpToken;
import com.ngo.impact.entity.User;
import com.ngo.impact.exception.BadRequestException;
import com.ngo.impact.exception.TooManyRequestsException;
import com.ngo.impact.repository.OtpTokenRepository;
import com.ngo.impact.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Server-side OTP service: 6 digits, BCrypt-hashed, single-use, 10-minute expiry,
 * max 5 attempts, 60-second resend cooldown, new OTP voids previous active OTPs.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class OtpService {

    public static final int EXPIRY_MINUTES = 10;
    public static final int MAX_ATTEMPTS = 5;
    public static final int RESEND_COOLDOWN_SECONDS = 60;

    private static final SecureRandom RANDOM = new SecureRandom();

    private final OtpTokenRepository otpRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailNotificationService emailNotificationService;

    @Transactional
    public int sendOtp(String rawEmail, OtpToken.Purpose purpose) {
        String email = normalize(rawEmail);
        LocalDateTime now = LocalDateTime.now();

        // Enforce 60-second resend cooldown server-side.
        Optional<OtpToken> latest = otpRepository.findTopByEmailAndPurposeOrderByCreatedAtDesc(email, purpose);
        if (latest.isPresent() && latest.get().getCreatedAt() != null) {
            long elapsed = Duration.between(latest.get().getCreatedAt(), now).getSeconds();
            if (elapsed < RESEND_COOLDOWN_SECONDS) {
                long remaining = RESEND_COOLDOWN_SECONDS - elapsed;
                throw new TooManyRequestsException("Please wait " + remaining + " seconds before requesting a new OTP.");
            }
        }

        if (purpose == OtpToken.Purpose.REGISTRATION && Boolean.TRUE.equals(userRepository.existsByEmail(email))) {
            throw new BadRequestException("Email is already registered");
        }

        // For PASSWORD_RESET, avoid revealing whether an account exists.
        if (purpose == OtpToken.Purpose.PASSWORD_RESET && !Boolean.TRUE.equals(userRepository.existsByEmail(email))) {
            return RESEND_COOLDOWN_SECONDS;
        }

        // Void any previous active OTP for the same (email, purpose).
        List<OtpToken> active = otpRepository.findByEmailAndPurposeAndVoidedFalseAndUsedAtIsNull(email, purpose);
        for (OtpToken old : active) {
            old.setVoided(true);
        }
        if (!active.isEmpty()) {
            otpRepository.saveAll(active);
        }

        String code = String.format("%06d", RANDOM.nextInt(1_000_000));
        OtpToken token = OtpToken.builder()
                .email(email)
                .purpose(purpose)
                .codeHash(passwordEncoder.encode(code))
                .attempts(0)
                .maxAttempts(MAX_ATTEMPTS)
                .expiresAt(now.plusMinutes(EXPIRY_MINUTES))
                .voided(false)
                .createdAt(now)
                .build();
        otpRepository.save(token);

        String purposeLabel = purpose == OtpToken.Purpose.REGISTRATION ? "Registration" : "Password Reset";
        emailNotificationService.sendOtpEmail(email, purposeLabel, code, EXPIRY_MINUTES);
        log.info("Issued {} OTP for {} (expires in {} min)", purpose, email, EXPIRY_MINUTES);
        return RESEND_COOLDOWN_SECONDS;
    }

    /** Verifies and consumes a single-use OTP. Throws on expired, voided, exhausted, or mismatched codes. */
    @Transactional(noRollbackFor = BadRequestException.class)
    public void verifyAndConsume(String rawEmail, OtpToken.Purpose purpose, String code) {
        String email = normalize(rawEmail);
        if (code == null || !code.trim().matches("\\d{6}")) {
            throw new BadRequestException("OTP must be a 6-digit code");
        }
        OtpToken token = otpRepository.findTopByEmailAndPurposeAndVoidedFalseAndUsedAtIsNullOrderByCreatedAtDesc(email, purpose)
                .orElseThrow(() -> new BadRequestException("No active OTP found. Please request a new code."));

        LocalDateTime now = LocalDateTime.now();
        if (now.isAfter(token.getExpiresAt())) {
            token.setVoided(true);
            otpRepository.save(token);
            throw new BadRequestException("OTP has expired. Please request a new code.");
        }
        if (token.getAttempts() >= token.getMaxAttempts()) {
            token.setVoided(true);
            otpRepository.save(token);
            throw new BadRequestException("Maximum OTP attempts exceeded. Please request a new code.");
        }
        if (!passwordEncoder.matches(code.trim(), token.getCodeHash())) {
            int nextAttempts = token.getAttempts() + 1;
            token.setAttempts(nextAttempts);
            if (nextAttempts >= token.getMaxAttempts()) {
                token.setVoided(true);
            }
            otpRepository.save(token);
            int remaining = Math.max(0, token.getMaxAttempts() - nextAttempts);
            throw new BadRequestException(remaining == 0
                    ? "Maximum OTP attempts exceeded. Please request a new code."
                    : "Invalid OTP code. " + remaining + " attempt(s) remaining.");
        }

        token.setUsedAt(now);
        otpRepository.save(token);
    }

    @Transactional
    public void resetPasswordWithOtp(String rawEmail, String code, String newPassword) {
        if (newPassword == null || newPassword.length() < 8) {
            throw new BadRequestException("New password must be at least 8 characters long");
        }
        verifyAndConsume(rawEmail, OtpToken.Purpose.PASSWORD_RESET, code);
        String email = normalize(rawEmail);
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new BadRequestException("Account not found"));
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.incrementTokenVersion();
        userRepository.save(user);
    }

    private static String normalize(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }
}

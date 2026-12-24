package com.ngo.impact;

import com.ngo.impact.entity.OtpToken;
import com.ngo.impact.exception.BadRequestException;
import com.ngo.impact.exception.TooManyRequestsException;
import com.ngo.impact.repository.OtpTokenRepository;
import com.ngo.impact.repository.UserRepository;
import com.ngo.impact.service.EmailNotificationService;
import com.ngo.impact.service.OtpService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class OtpServiceTest {

    private OtpTokenRepository otpRepository;
    private UserRepository userRepository;
    private PasswordEncoder passwordEncoder;
    private String lastOtpEmail;
    private String lastOtpCode;
    private String lastOtpPurpose;
    private int lastOtpExpiry;
    private OtpService otpService;

    @BeforeEach
    void setUp() {
        otpRepository = mock(OtpTokenRepository.class);
        userRepository = mock(UserRepository.class);
        passwordEncoder = new BCryptPasswordEncoder();
        lastOtpEmail = null;
        lastOtpCode = null;
        lastOtpPurpose = null;
        lastOtpExpiry = 0;

        EmailNotificationService emailService = new EmailNotificationService(null, null, null, null, null, null) {
            @Override
            public boolean sendOtpEmail(String recipientEmail, String purposeLabel, String otpCode, int expiryMinutes) {
                lastOtpEmail = recipientEmail;
                lastOtpPurpose = purposeLabel;
                lastOtpCode = otpCode;
                lastOtpExpiry = expiryMinutes;
                return true;
            }
        };
        otpService = new OtpService(otpRepository, userRepository, passwordEncoder, emailService);
    }

    @Test
    void enforces60SecondResendCooldown() {
        OtpToken recent = OtpToken.builder()
                .createdAt(LocalDateTime.now().minusSeconds(20))
                .build();
        when(otpRepository.findTopByEmailAndPurposeOrderByCreatedAtDesc("u@example.com", OtpToken.Purpose.REGISTRATION))
                .thenReturn(Optional.of(recent));

        assertThatThrownBy(() -> otpService.sendOtp("u@example.com", OtpToken.Purpose.REGISTRATION))
                .isInstanceOf(TooManyRequestsException.class)
                .hasMessageContaining("seconds");
    }

    @Test
    void voidsOldOtpAndHashesNewOne() {
        OtpToken old = OtpToken.builder().id(1L).voided(false).build();
        when(otpRepository.findTopByEmailAndPurposeOrderByCreatedAtDesc("u@example.com", OtpToken.Purpose.REGISTRATION))
                .thenReturn(Optional.empty());
        when(userRepository.existsByEmail("u@example.com")).thenReturn(false);
        when(otpRepository.findByEmailAndPurposeAndVoidedFalseAndUsedAtIsNull("u@example.com", OtpToken.Purpose.REGISTRATION))
                .thenReturn(List.of(old));

        otpService.sendOtp("u@example.com", OtpToken.Purpose.REGISTRATION);

        assertThat(old.getVoided()).isTrue();
        ArgumentCaptor<OtpToken> cap = ArgumentCaptor.forClass(OtpToken.class);
        verify(otpRepository).save(cap.capture());
        assertThat(cap.getValue().getCodeHash()).startsWith("$2");
        assertThat(lastOtpEmail).isEqualTo("u@example.com");
        assertThat(lastOtpPurpose).isEqualTo("Registration");
        assertThat(lastOtpCode).matches("\\d{6}");
        assertThat(lastOtpExpiry).isEqualTo(10);
    }

    @Test
    void rejectsExpiredOtp() {
        OtpToken expired = OtpToken.builder()
                .codeHash(passwordEncoder.encode("123456"))
                .attempts(0)
                .maxAttempts(5)
                .expiresAt(LocalDateTime.now().minusMinutes(1))
                .voided(false)
                .build();
        when(otpRepository.findTopByEmailAndPurposeAndVoidedFalseAndUsedAtIsNullOrderByCreatedAtDesc("u@example.com", OtpToken.Purpose.REGISTRATION))
                .thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> otpService.verifyAndConsume("u@example.com", OtpToken.Purpose.REGISTRATION, "123456"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("expired");
        assertThat(expired.getVoided()).isTrue();
    }

    @Test
    void voidsAfterFifthWrongAttempt() {
        OtpToken token = OtpToken.builder()
                .codeHash(passwordEncoder.encode("123456"))
                .attempts(4)
                .maxAttempts(5)
                .expiresAt(LocalDateTime.now().plusMinutes(5))
                .voided(false)
                .build();
        when(otpRepository.findTopByEmailAndPurposeAndVoidedFalseAndUsedAtIsNullOrderByCreatedAtDesc("u@example.com", OtpToken.Purpose.REGISTRATION))
                .thenReturn(Optional.of(token));

        assertThatThrownBy(() -> otpService.verifyAndConsume("u@example.com", OtpToken.Purpose.REGISTRATION, "000000"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Maximum OTP attempts");
        assertThat(token.getAttempts()).isEqualTo(5);
        assertThat(token.getVoided()).isTrue();
    }

    @Test
    void marksUsedOnSuccess() {
        OtpToken token = OtpToken.builder()
                .codeHash(passwordEncoder.encode("654321"))
                .attempts(0)
                .maxAttempts(5)
                .expiresAt(LocalDateTime.now().plusMinutes(5))
                .voided(false)
                .build();
        when(otpRepository.findTopByEmailAndPurposeAndVoidedFalseAndUsedAtIsNullOrderByCreatedAtDesc("u@example.com", OtpToken.Purpose.REGISTRATION))
                .thenReturn(Optional.of(token));

        otpService.verifyAndConsume("u@example.com", OtpToken.Purpose.REGISTRATION, "654321");

        assertThat(token.getUsedAt()).isNotNull();
        verify(otpRepository).save(token);
    }
}

package com.ngo.impact.repository;

import com.ngo.impact.entity.OtpToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface OtpTokenRepository extends JpaRepository<OtpToken, Long> {
    Optional<OtpToken> findTopByEmailAndPurposeAndVoidedFalseAndUsedAtIsNullOrderByCreatedAtDesc(
            String email, OtpToken.Purpose purpose);

    Optional<OtpToken> findTopByEmailAndPurposeOrderByCreatedAtDesc(
            String email, OtpToken.Purpose purpose);

    List<OtpToken> findByEmailAndPurposeAndVoidedFalseAndUsedAtIsNull(
            String email, OtpToken.Purpose purpose);
}

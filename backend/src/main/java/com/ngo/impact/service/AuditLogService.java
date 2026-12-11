package com.ngo.impact.service;

import com.ngo.impact.entity.AuditLog;
import com.ngo.impact.repository.AuditLogRepository;
import com.ngo.impact.security.UserPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logCurrentActor(String action, String entityType, String entityId, String details) {
        UserPrincipal principal = currentPrincipal();
        Long userId = principal != null ? principal.getId() : null;
        String email = principal != null ? principal.getEmail() : "system";
        String role = principal != null && !principal.getAuthorities().isEmpty()
                ? principal.getAuthorities().iterator().next().getAuthority().replace("ROLE_", "")
                : "UNKNOWN";
        saveEntry(userId, email, role, action, entityType, entityId, details, AuditLog.Result.SUCCESS);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logEvent(Long actorUserId, String actorEmail, String actorRole,
                         String action, String entityType, String entityId,
                         String details, AuditLog.Result result) {
        saveEntry(actorUserId, StringUtils.hasText(actorEmail) ? actorEmail : "anonymous",
                actorRole, action, entityType, entityId, details, result);
    }

    @Transactional(readOnly = true)
    public Page<AuditLog> search(String action, String actor, String entityType, String resultStr,
                                 LocalDateTime fromDate, LocalDateTime toDate, int page, int size) {
        AuditLog.Result result = null;
        if (StringUtils.hasText(resultStr)) {
            result = AuditLog.Result.valueOf(resultStr.trim().toUpperCase());
        }
        return auditLogRepository.search(
                StringUtils.hasText(action) ? action.trim() : null,
                StringUtils.hasText(actor) ? actor.trim() : null,
                StringUtils.hasText(entityType) ? entityType.trim() : null,
                result,
                fromDate,
                toDate,
                PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 100)), Sort.by(Sort.Direction.DESC, "createdAt"))
        );
    }

    private void saveEntry(Long actorUserId, String actorEmail, String actorRole,
                           String action, String entityType, String entityId,
                           String details, AuditLog.Result result) {
        HttpServletRequest req = currentRequest();
        String ip = req != null ? extractIp(req) : null;
        String ua = req != null ? truncate(req.getHeader("User-Agent"), 500) : null;

        auditLogRepository.save(AuditLog.builder()
                .actorUserId(actorUserId)
                .actorEmail(actorEmail)
                .actorRole(actorRole)
                .action(action)
                .entityType(entityType)
                .entityId(entityId)
                .details(details)
                .result(result)
                .ipAddress(ip)
                .userAgent(ua)
                .build());
    }

    private static UserPrincipal currentPrincipal() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UserPrincipal up) {
            return up;
        }
        return null;
    }

    private static HttpServletRequest currentRequest() {
        var attrs = RequestContextHolder.getRequestAttributes();
        return attrs instanceof ServletRequestAttributes sra ? sra.getRequest() : null;
    }

    public static String extractIp(HttpServletRequest req) {
        String forwarded = req.getHeader("X-Forwarded-For");
        if (StringUtils.hasText(forwarded)) {
            return forwarded.split(",")[0].trim();
        }
        return req.getRemoteAddr();
    }

    private static String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }
}

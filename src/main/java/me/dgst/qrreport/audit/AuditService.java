package me.dgst.qrreport.audit;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import jakarta.persistence.EntityManager;
import me.dgst.qrreport.auth.AppUserPrincipal;
import me.dgst.qrreport.organization.AppUser;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Service
public class AuditService {

    private static final int SUMMARY_VALUE_LIMIT = 500;
    private final EntityManager entityManager;

    public AuditService(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(AuditAction action, String targetType, UUID targetId, Map<String, ?> summary) {
        recordInternal(actorFromSecurityContext(), action, targetType, targetId, summary);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordAs(UUID actorId, AuditAction action, String targetType, UUID targetId, Map<String, ?> summary) {
        recordInternal(actorId, action, targetType, targetId, summary);
    }

    private void recordInternal(UUID actorId, AuditAction action, String targetType, UUID targetId, Map<String, ?> summary) {
        entityManager.persist(new AuditLog(knownActor(actorId), action, targetType, targetId, sanitize(summary), requestIpAddress()));
    }

    private UUID knownActor(UUID actorId) {
        return actorId != null && entityManager.find(AppUser.class, actorId) != null ? actorId : null;
    }

    private UUID actorFromSecurityContext() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof AppUserPrincipal principal) {
            return principal.userId();
        }
        return null;
    }

    private String requestIpAddress() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes instanceof ServletRequestAttributes servletAttributes) {
            return servletAttributes.getRequest().getRemoteAddr();
        }
        return null;
    }

    private String sanitize(Map<String, ?> summary) {
        if (summary == null || summary.isEmpty()) {
            return "";
        }
        Map<String, String> safeValues = new LinkedHashMap<>();
        summary.forEach((key, value) -> {
            if (!sensitiveKey(key)) {
                safeValues.put(key, truncate(String.valueOf(value)));
            }
        });
        return safeValues.entrySet().stream()
                .map(entry -> entry.getKey() + "=" + entry.getValue())
                .collect(Collectors.joining(", "));
    }

    private boolean sensitiveKey(String key) {
        String normalized = key == null ? "" : key.toLowerCase(java.util.Locale.ROOT);
        return normalized.contains("password") || normalized.contains("secret") || normalized.contains("token")
                || normalized.contains("content") || normalized.contains("file") || normalized.contains("object");
    }

    private String truncate(String value) {
        return value.length() <= SUMMARY_VALUE_LIMIT ? value : value.substring(0, SUMMARY_VALUE_LIMIT);
    }
}

package com.circularchain.service;

import com.circularchain.entity.AuditEvent;
import com.circularchain.repository.AuditEventRepository;
import com.circularchain.security.AccountPrincipal;
import com.circularchain.web.RequestIdFilter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writes append-only audit events.
 *
 * <p>Only identifiers and short factual metadata are stored. Passwords, PINs,
 * JWTs, refresh tokens and free-form personal data must never be passed in.</p>
 */
@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);
    private static final int MAX_METADATA = 1000;

    private final AuditEventRepository repository;

    public AuditService(AuditEventRepository repository) {
        this.repository = repository;
    }

    /** Records an event for the caller read from the security context. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(String action, String entityType, Object entityId, String metadata) {
        AccountPrincipal principal = currentPrincipal();
        write(principal == null ? null : principal.accountId(),
                principal == null ? null : principal.phone(),
                principal == null ? null : principal.role().name(),
                action, entityType, entityId, metadata);
    }

    /** Records an event for an explicit actor, used by login before a principal exists. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(String action, String actorPhone, String actorRole,
                       String entityType, Object entityId, String metadata) {
        write(null, actorPhone, actorRole, action, entityType, entityId, metadata);
    }

    private void write(Long accountId, String phone, String role, String action,
                       String entityType, Object entityId, String metadata) {
        try {
            AuditEvent event = new AuditEvent();
            event.setActorAccountId(accountId);
            event.setActorPhone(phone);
            event.setActorRole(role);
            event.setAction(action);
            event.setEntityType(entityType);
            event.setEntityId(entityId == null ? null : String.valueOf(entityId));
            event.setRequestId(MDC.get(RequestIdFilter.MDC_KEY));
            event.setMetadata(trim(metadata));
            repository.save(event);
        } catch (RuntimeException ex) {
            // An audit failure must never break the business action, but it must
            // be visible in the log so it can be investigated.
            log.error("Could not write audit event {} for {}", action, entityType, ex);
        }
    }

    private String trim(String metadata) {
        if (metadata == null) {
            return null;
        }
        return metadata.length() <= MAX_METADATA ? metadata : metadata.substring(0, MAX_METADATA);
    }

    private AccountPrincipal currentPrincipal() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof AccountPrincipal p) {
            return p;
        }
        return null;
    }
}

package com.circularchain.repository;

import com.circularchain.entity.AuditEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;

public interface AuditEventRepository extends JpaRepository<AuditEvent, Long> {

    Page<AuditEvent> findAllByOrderByCreatedAtDesc(Pageable pageable);

    long countByAction(String action);

    long countByActionIn(Collection<String> actions);

    /**
     * Retention only. The immutability trigger blocks row-level DELETE, so the
     * retention job must temporarily disable it. This is the single approved
     * path and it is documented in docs/RETENTION.md.
     */
    @Modifying
    @Query(value = "alter table audit_event disable trigger trg_audit_event_immutable", nativeQuery = true)
    void disableImmutability();

    @Modifying
    @Query(value = "alter table audit_event enable trigger trg_audit_event_immutable", nativeQuery = true)
    void enableImmutability();

    @Modifying
    @Query(value = "delete from audit_event where created_at < :before", nativeQuery = true)
    int deleteOlderThan(@Param("before") Instant before);
}

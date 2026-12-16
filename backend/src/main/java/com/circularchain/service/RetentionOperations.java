package com.circularchain.service;

import com.circularchain.config.CircularChainProperties;
import com.circularchain.entity.MediaRecord;
import com.circularchain.repository.AuditEventRepository;
import com.circularchain.repository.DataRequestRepository;
import com.circularchain.repository.LotRepository;
import com.circularchain.repository.MediaRecordRepository;
import com.circularchain.repository.RefreshTokenRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * The transactional half of retention.
 *
 * <p>These methods live in their own bean. The scheduler calls them through the
 * Spring proxy, so each one really runs inside a transaction. Calling a
 * {@code @Transactional} method from inside the same class would bypass the
 * proxy and run with no transaction at all.</p>
 */
@Service
public class RetentionOperations {

    private static final Logger log = LoggerFactory.getLogger(RetentionOperations.class);

    private final RefreshTokenRepository refreshTokenRepository;
    private final AuditEventRepository auditEventRepository;
    private final DataRequestRepository dataRequestRepository;
    private final MediaRecordRepository mediaRecordRepository;
    private final LotRepository lotRepository;
    private final MediaService mediaService;
    private final CircularChainProperties properties;

    public RetentionOperations(RefreshTokenRepository refreshTokenRepository,
                               AuditEventRepository auditEventRepository,
                               DataRequestRepository dataRequestRepository,
                               MediaRecordRepository mediaRecordRepository,
                               LotRepository lotRepository,
                               MediaService mediaService,
                               CircularChainProperties properties) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.auditEventRepository = auditEventRepository;
        this.dataRequestRepository = dataRequestRepository;
        this.mediaRecordRepository = mediaRecordRepository;
        this.lotRepository = lotRepository;
        this.mediaService = mediaService;
        this.properties = properties;
    }

    /** Expired and revoked refresh tokens are useless; remove them. */
    @Transactional
    public int purgeExpiredTokens() {
        int removed = refreshTokenRepository.deleteExpired(Instant.now());
        log.info("Retention: removed {} expired refresh tokens", removed);
        return removed;
    }

    /**
     * Deletes audit rows older than the retention window. The append-only
     * trigger is disabled for this one statement and re-enabled in a finally
     * block, so a failure cannot leave the table writable.
     */
    @Transactional
    public int purgeOldAuditEvents() {
        int days = properties.getPrivacy().getRetentionAuditDays();
        if (days <= 0) {
            log.info("Retention: audit retention is disabled (retention-audit-days <= 0)");
            return 0;
        }
        Instant before = Instant.now().minus(days, ChronoUnit.DAYS);
        auditEventRepository.disableImmutability();
        int removed;
        try {
            removed = auditEventRepository.deleteOlderThan(before);
        } finally {
            auditEventRepository.enableImmutability();
        }
        log.info("Retention: removed {} audit events older than {}", removed, before);
        return removed;
    }

    /** Uploads that were never attached to a lot are removed after a short grace period. */
    @Transactional
    public int purgeUnattachedMedia() {
        int hours = properties.getPrivacy().getRetentionUnattachedMediaHours();
        if (hours <= 0) {
            return 0;
        }
        Instant before = Instant.now().minus(hours, ChronoUnit.HOURS);
        List<MediaRecord> candidates = mediaRecordRepository
                .findTop200ByLotIdIsNullAndDeletedAtIsNullAndCreatedAtBeforeOrderByCreatedAtAsc(before);
        int removed = 0;
        for (MediaRecord record : candidates) {
            if (lotRepository.existsByPhotoPath(record.getStoragePath())) {
                continue;
            }
            try {
                mediaService.deleteFile(record.getStoragePath());
                record.setDeletedAt(Instant.now());
                mediaRecordRepository.save(record);
                removed++;
            } catch (RuntimeException ex) {
                log.warn("Retention: could not remove abandoned upload {}", record.getStoragePath(), ex);
            }
        }
        log.info("Retention: removed {} abandoned uploads older than {} hours", removed, hours);
        return removed;
    }

    /**
     * Old media rows whose file is not used by a lot. The file list is bounded
     * per run so one large cleanup cannot hold a transaction for a long time.
     */
    @Transactional
    public int purgeOrphanMedia() {
        int days = properties.getPrivacy().getRetentionMediaDays();
        if (days <= 0) {
            return 0;
        }
        Instant before = Instant.now().minus(days, ChronoUnit.DAYS);
        List<MediaRecord> candidates = mediaRecordRepository
                .findTop200ByCreatedAtBeforeOrderByCreatedAtAsc(before);
        int removed = 0;
        for (MediaRecord record : candidates) {
            if (record.isDeleted()) {
                continue;
            }
            if (lotRepository.existsByPhotoPath(record.getStoragePath())) {
                continue;
            }
            try {
                mediaService.deleteFile(record.getStoragePath());
                record.setDeletedAt(Instant.now());
                mediaRecordRepository.save(record);
                removed++;
            } catch (RuntimeException ex) {
                log.warn("Retention: could not remove orphan media {}", record.getStoragePath(), ex);
            }
        }
        log.info("Retention: removed {} orphaned media files older than {}", removed, before);
        return removed;
    }

    /** Old privacy request rows are kept only for the documented window. */
    @Transactional
    public int purgeOldDataRequests() {
        int days = properties.getPrivacy().getRetentionDataRequestDays();
        if (days <= 0) {
            return 0;
        }
        Instant before = Instant.now().minus(days, ChronoUnit.DAYS);
        int removed = dataRequestRepository.deleteCompletedBefore(before);
        log.info("Retention: removed {} completed data requests older than {}", removed, before);
        return removed;
    }
}

package com.circularchain.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.function.IntSupplier;

/**
 * Scheduled retention.
 *
 * <p>Every step runs in its own transaction through {@link RetentionOperations},
 * and every step is wrapped in its own try/catch. One failing cleanup is logged
 * and does not hide the outcome of the others. Ledger rows and handover records
 * are never deleted. See docs/RETENTION.md.</p>
 */
@Service
public class RetentionService {

    private static final Logger log = LoggerFactory.getLogger(RetentionService.class);

    private final RetentionOperations operations;

    public RetentionService(RetentionOperations operations) {
        this.operations = operations;
    }

    /** Runs nightly at 02:30 server time. */
    @Scheduled(cron = "${circularchain.retention-cron:0 30 2 * * *}")
    public void runNightly() {
        run("refresh tokens", operations::purgeExpiredTokens);
        run("audit events", operations::purgeOldAuditEvents);
        run("abandoned uploads", operations::purgeUnattachedMedia);
        run("orphan media", operations::purgeOrphanMedia);
        run("data requests", operations::purgeOldDataRequests);
    }

    private void run(String name, IntSupplier step) {
        try {
            int removed = step.getAsInt();
            log.info("Retention step '{}' finished: {} rows", name, removed);
        } catch (RuntimeException ex) {
            log.error("Retention step '{}' failed. Other steps continue.", name, ex);
        }
    }
}

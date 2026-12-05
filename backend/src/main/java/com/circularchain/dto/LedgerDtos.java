package com.circularchain.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class LedgerDtos {

    private LedgerDtos() {
    }

    public record LedgerEntryResponse(
            Long id,
            Long lotId,
            String lotStatus,
            String materialName,
            String entryType,
            BigDecimal amount,
            String description,
            String recyclerName,
            Instant createdAt
    ) {
    }

    public record LedgerSummary(
            BigDecimal totalEarned,
            BigDecimal pendingEarnings,
            BigDecimal completedEarnings,
            int completedTransactions,
            int activeLots,
            BigDecimal averagePerTransaction,
            List<LedgerEntryResponse> entries
    ) {
    }
}

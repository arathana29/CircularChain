package com.circularchain.service;

import com.circularchain.dto.LedgerDtos;
import com.circularchain.entity.Collector;
import com.circularchain.entity.HandoverStatus;
import com.circularchain.entity.LedgerEntry;
import com.circularchain.entity.LedgerEntryType;
import com.circularchain.entity.Lot;
import com.circularchain.entity.LotStatus;
import com.circularchain.exception.ApiException;
import com.circularchain.matching.Money;
import com.circularchain.repository.CollectorRepository;
import com.circularchain.repository.HandoverRepository;
import com.circularchain.repository.LedgerEntryRepository;
import com.circularchain.repository.LotRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/**
 * Collector earnings.
 *
 * <p>Every number is derived from append-only ledger rows and handover status,
 * never from a mutable counter. A pending handover contributes to
 * {@code pendingEarnings} only; it never appears as earned money, and a
 * rejected handover contributes nothing.</p>
 */
@Service
public class LedgerService {

    private final LedgerEntryRepository ledgerEntryRepository;
    private final LotRepository lotRepository;
    private final HandoverRepository handoverRepository;
    private final CollectorRepository collectorRepository;
    private final AuditService auditService;

    public LedgerService(LedgerEntryRepository ledgerEntryRepository,
                         LotRepository lotRepository,
                         HandoverRepository handoverRepository,
                         CollectorRepository collectorRepository,
                         AuditService auditService) {
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.lotRepository = lotRepository;
        this.handoverRepository = handoverRepository;
        this.collectorRepository = collectorRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<LedgerDtos.LedgerEntryResponse> entries(Long collectorId) {
        return ledgerEntryRepository.findByCollectorIdOrderByCreatedAtDesc(collectorId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public LedgerDtos.LedgerSummary summary(Long collectorId) {
        List<LedgerEntry> entries = ledgerEntryRepository
                .findByCollectorIdOrderByCreatedAtDesc(collectorId);

        BigDecimal earnings = entries.stream()
                .filter(e -> e.getEntryType() == LedgerEntryType.EARNING)
                .map(LedgerEntry::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal adjustments = entries.stream()
                .filter(e -> e.getEntryType() == LedgerEntryType.ADJUSTMENT)
                .map(LedgerEntry::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal completedEarnings = Money.round(earnings);
        BigDecimal totalEarned = Money.round(earnings.add(adjustments));

        long completed = handoverRepository.countByLotCollectorIdAndStatus(
                collectorId, HandoverStatus.COMPLETED);

        BigDecimal pending = handoverRepository.totalForCollectorByStatus(
                collectorId, HandoverStatus.PENDING_CONFIRMATION);
        pending = pending == null ? BigDecimal.ZERO : Money.round(pending);

        List<Lot> activeLots = lotRepository.findByCollectorIdOrderByCreatedAtDesc(collectorId).stream()
                .filter(lot -> EnumSet.of(LotStatus.MATCHED, LotStatus.HANDED_OVER,
                                LotStatus.PENDING_CONFIRMATION, LotStatus.DISPUTED)
                        .contains(lot.getStatus()))
                .toList();

        BigDecimal average = completed == 0
                ? BigDecimal.ZERO
                : completedEarnings.divide(BigDecimal.valueOf(completed), 2, RoundingMode.HALF_UP);

        return new LedgerDtos.LedgerSummary(
                totalEarned,
                pending,
                completedEarnings,
                (int) completed,
                activeLots.size(),
                average,
                entries.stream().map(this::toResponse).toList());
    }

    /**
     * A correction is a new ADJUSTMENT row. The database trigger blocks edits
     * and deletes of ledger rows, so an adjustment is the only safe way to fix
     * a recorded amount.
     */
    @Transactional
    public LedgerDtos.LedgerEntryResponse adjust(Long lotId, BigDecimal amount,
                                                 String reason, UUID requestId) {
        if (requestId == null) {
            throw ApiException.badRequest("An adjustment request id is required.");
        }
        if (amount == null || amount.signum() == 0) {
            throw ApiException.badRequest("Please enter a non-zero adjustment amount.");
        }
        BigDecimal rounded = Money.round(amount);
        if (rounded.abs().compareTo(new BigDecimal("999999999999.99")) > 0) {
            throw ApiException.badRequest("The adjustment amount is too large.");
        }
        if (reason == null || reason.trim().length() < 3) {
            throw ApiException.badRequest("An adjustment needs a meaningful reason.");
        }

        // Lock the lot so two concurrent submissions for the same lot serialise.
        Lot lot = lotRepository.findByIdForUpdate(lotId)
                .orElseThrow(() -> ApiException.notFound("Lot not found"));
        if (lot.getSelectedRecycler() == null) {
            throw ApiException.badRequest("This lot has no recycler to attach the adjustment to.");
        }

        LedgerEntry existing = ledgerEntryRepository.findByAdjustmentRequestId(requestId).orElse(null);
        if (existing != null) {
            boolean same = existing.getLot().getId().equals(lotId)
                    && existing.getAmount().compareTo(rounded) == 0
                    && existing.getEntryType() == LedgerEntryType.ADJUSTMENT;
            if (!same) {
                throw ApiException.conflict("This request id was already used for a different adjustment.");
            }
            return toResponse(existing);
        }

        Collector collector = lot.getCollector();
        LedgerEntry entry = new LedgerEntry();
        entry.setLot(lot);
        entry.setCollector(collector);
        entry.setRecycler(lot.getSelectedRecycler());
        entry.setEntryType(LedgerEntryType.ADJUSTMENT);
        entry.setAmount(rounded);
        entry.setDescription("Adjustment for lot #" + lotId + ": " + reason.trim());
        entry.setAdjustmentRequestId(requestId);
        entry = ledgerEntryRepository.save(entry);

        auditService.record("LEDGER_ADJUSTMENT", "ledger_entry", entry.getId(),
                "lot=" + lotId + " amount=" + entry.getAmount().toPlainString());
        return toResponse(entry);
    }

    @Transactional(readOnly = true)
    public List<LedgerDtos.LedgerEntryResponse> entriesForLot(Long lotId) {
        return ledgerEntryRepository.findByLotIdOrderByCreatedAtAsc(lotId).stream()
                .map(this::toResponse)
                .toList();
    }

    private LedgerDtos.LedgerEntryResponse toResponse(LedgerEntry entry) {
        String materialName = entry.getLot().getItems().stream()
                .map(item -> item.getMaterial().getName())
                .distinct()
                .reduce((a, b) -> a + ", " + b)
                .orElse("-");
        return new LedgerDtos.LedgerEntryResponse(
                entry.getId(),
                entry.getLot().getId(),
                entry.getLot().getStatus().name(),
                materialName,
                entry.getEntryType().name(),
                entry.getAmount(),
                entry.getDescription(),
                entry.getRecycler().getName(),
                entry.getCreatedAt());
    }
}

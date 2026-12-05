package com.circularchain.service;

import com.circularchain.dto.LedgerDtos;
import com.circularchain.entity.LedgerEntry;
import com.circularchain.entity.LedgerEntryType;
import com.circularchain.entity.Lot;
import com.circularchain.entity.LotItem;
import com.circularchain.entity.LotStatus;
import com.circularchain.entity.RecyclerOffer;
import com.circularchain.matching.Money;
import com.circularchain.repository.LedgerEntryRepository;
import com.circularchain.repository.LotRepository;
import com.circularchain.repository.RecyclerOfferRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Service
public class LedgerService {

    private final LedgerEntryRepository ledgerEntryRepository;
    private final LotRepository lotRepository;
    private final RecyclerOfferRepository offerRepository;

    public LedgerService(LedgerEntryRepository ledgerEntryRepository,
                         LotRepository lotRepository,
                         RecyclerOfferRepository offerRepository) {
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.lotRepository = lotRepository;
        this.offerRepository = offerRepository;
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

        BigDecimal earned = entries.stream()
                .map(LedgerEntry::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        earned = Money.round(earned);

        long completed = entries.stream()
                .filter(e -> e.getEntryType() == LedgerEntryType.EARNING)
                .count();

        List<Lot> activeLots = lotRepository.findByCollectorIdOrderByCreatedAtDesc(collectorId).stream()
                .filter(lot -> lot.getStatus() == LotStatus.MATCHED
                        || lot.getStatus() == LotStatus.HANDED_OVER)
                .toList();

        BigDecimal pending = BigDecimal.ZERO;
        for (Lot lot : activeLots) {
            BigDecimal price = null;
            if (lot.getSelectedRecycler() != null) {
                RecyclerOffer offer = offerRepository
                        .findTopByLotIdAndRecyclerIdOrderByCreatedAtDesc(
                                lot.getId(), lot.getSelectedRecycler().getId())
                        .orElse(null);
                if (offer != null) {
                    price = offer.getPricePerKg();
                } else if (!lot.getItems().isEmpty()) {
                    LotItem first = lot.getItems().get(0);
                    price = lot.getSelectedRecycler().priceFor(first.getMaterial().getId());
                }
            }
            if (price != null) {
                pending = pending.add(price.multiply(lot.getEstimatedWeightKg()));
            }
        }
        pending = Money.round(pending);

        BigDecimal average = completed == 0
                ? BigDecimal.ZERO
                : earned.divide(BigDecimal.valueOf(completed), 2, RoundingMode.HALF_UP);

        return new LedgerDtos.LedgerSummary(
                earned,
                pending,
                earned,
                (int) completed,
                activeLots.size(),
                average,
                entries.stream().map(this::toResponse).toList());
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

package com.circularchain.service;

import com.circularchain.config.CircularChainProperties;
import com.circularchain.dto.LotDtos;
import com.circularchain.dto.RecyclerDtos;
import com.circularchain.entity.Handover;
import com.circularchain.entity.LedgerEntry;
import com.circularchain.entity.LedgerEntryType;
import com.circularchain.entity.Lot;
import com.circularchain.entity.LotItem;
import com.circularchain.entity.LotStatus;
import com.circularchain.entity.OfferStatus;
import com.circularchain.entity.Recycler;
import com.circularchain.entity.RecyclerOffer;
import com.circularchain.exception.ApiException;
import com.circularchain.matching.Geo;
import com.circularchain.matching.Money;
import com.circularchain.repository.HandoverRepository;
import com.circularchain.repository.LedgerEntryRepository;
import com.circularchain.repository.LotEventRepository;
import com.circularchain.repository.LotRepository;
import com.circularchain.repository.RecyclerOfferRepository;
import com.circularchain.repository.RecyclerRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;

/**
 * Everything the recycler does with an assigned lot.
 *
 * <p>The important method is {@link #confirmHandover}. It runs in ONE database
 * transaction and starts with {@code SELECT ... FOR UPDATE} on the lot row:</p>
 *
 * <pre>
 * begin;
 *   select * from lot where id = ? for update;   -- second caller waits here
 *   check status / existing handover
 *   insert handover
 *   insert ledger_entry (unique per handover)
 *   update lot status = COMPLETED
 *   insert lot_event
 *   update recycler reliability
 * commit;
 * </pre>
 *
 * <p>If two phones confirm at once, the database serialises them: the second
 * transaction sees COMPLETED and is rejected, so exactly one handover and one
 * ledger entry exist. The unique constraints on handover.lot_id and the partial
 * unique index on ledger_entry(handover_id) are the second line of defence.</p>
 */
@Service
public class HandoverService {

    private final LotRepository lotRepository;
    private final RecyclerRepository recyclerRepository;
    private final HandoverRepository handoverRepository;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final RecyclerOfferRepository offerRepository;
    private final LotEventRepository lotEventRepository;
    private final CircularChainProperties properties;

    public HandoverService(LotRepository lotRepository,
                           RecyclerRepository recyclerRepository,
                           HandoverRepository handoverRepository,
                           LedgerEntryRepository ledgerEntryRepository,
                           RecyclerOfferRepository offerRepository,
                           LotEventRepository lotEventRepository,
                           CircularChainProperties properties) {
        this.lotRepository = lotRepository;
        this.recyclerRepository = recyclerRepository;
        this.handoverRepository = handoverRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.offerRepository = offerRepository;
        this.lotEventRepository = lotEventRepository;
        this.properties = properties;
    }

    // ------------------------------------------------------------------
    // reads
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<RecyclerDtos.IncomingLotResponse> incoming(Long recyclerId) {
        Recycler recycler = recycler(recyclerId);
        List<Lot> lots = lotRepository.findBySelectedRecyclerIdAndStatusInOrderByCreatedAtDesc(
                recyclerId,
                List.of(LotStatus.MATCHED, LotStatus.HANDED_OVER, LotStatus.COMPLETED));

        return lots.stream().map(lot -> toIncoming(lot, recycler)).toList();
    }

    @Transactional(readOnly = true)
    public RecyclerDtos.IncomingLotResponse one(Long lotId, Long recyclerId) {
        Recycler recycler = recycler(recyclerId);
        Lot lot = lotRepository.findById(lotId)
                .orElseThrow(() -> ApiException.notFound("Lot not found"));
        if (lot.getSelectedRecycler() == null || !lot.getSelectedRecycler().getId().equals(recyclerId)) {
            throw ApiException.notFound("Lot not found");
        }
        return toIncoming(lot, recycler);
    }

    // ------------------------------------------------------------------
    // accept / reject / offer
    // ------------------------------------------------------------------

    @Transactional
    public RecyclerDtos.IncomingLotResponse accept(Long lotId, Long recyclerId, String confirmedByPhone) {
        Recycler recycler = recycler(recyclerId);
        Lot lot = ownedLot(lotId, recyclerId);
        if (lot.getStatus() != LotStatus.MATCHED) {
            throw ApiException.conflict("This lot is not waiting for acceptance.");
        }
        if (!lot.getStatus().canMoveTo(LotStatus.HANDED_OVER)) {
            throw ApiException.conflict("This lot cannot move to handover from " + lot.getStatus() + ".");
        }

        lot.setStatus(LotStatus.HANDED_OVER);
        lotRepository.save(lot);

        BigDecimal price = agreedPrice(lot, recycler);
        RecyclerOffer offer = offerRepository
                .findTopByLotIdAndRecyclerIdOrderByCreatedAtDesc(lotId, recyclerId)
                .orElseGet(() -> {
                    RecyclerOffer created = new RecyclerOffer();
                    created.setLot(lot);
                    created.setRecycler(recycler);
                    return created;
                });
        if (offer.getPricePerKg() == null || price != null) {
            offer.setPricePerKg(price);
        }
        offer.setStatus(OfferStatus.ACCEPTED);
        offerRepository.save(offer);

        recordEvent(lot, LotStatus.HANDED_OVER,
                "Recycler accepted the lot at Rs " + (price == null ? "-" : price.toPlainString()) + " per kg",
                "RECYCLER");
        return toIncoming(lot, recycler);
    }

    @Transactional
    public RecyclerDtos.IncomingLotResponse reject(Long lotId, Long recyclerId, String reason) {
        Recycler recycler = recycler(recyclerId);
        Lot lot = ownedLot(lotId, recyclerId);
        if (lot.getStatus() != LotStatus.MATCHED && lot.getStatus() != LotStatus.HANDED_OVER) {
            throw ApiException.conflict("This lot can no longer be rejected.");
        }

        lot.setStatus(LotStatus.REJECTED);
        lot.setSelectedRecycler(null);
        lotRepository.save(lot);

        offerRepository.findTopByLotIdAndRecyclerIdOrderByCreatedAtDesc(lotId, recyclerId)
                .ifPresent(offer -> {
                    offer.setStatus(OfferStatus.REJECTED);
                    offerRepository.save(offer);
                });

        // A rejection nudges reliability down slightly (toward 0), bounded at 0.
        BigDecimal lower = recycler.getReliability()
                .multiply(new BigDecimal("0.95"))
                .setScale(3, RoundingMode.HALF_UP);
        recycler.setReliability(lower);
        recyclerRepository.save(recycler);

        recordEvent(lot, LotStatus.REJECTED,
                "Recycler could not take this lot" + (reason == null || reason.isBlank() ? "" : ": " + reason),
                "RECYCLER");
        return toIncoming(lot, recycler);
    }

    @Transactional
    public LotDtos.OfferView offer(Long lotId, Long recyclerId,
                                   RecyclerDtos.OfferRequest request) {
        Recycler recycler = recycler(recyclerId);
        Lot lot = ownedLot(lotId, recyclerId);
        if (lot.getStatus() != LotStatus.MATCHED && lot.getStatus() != LotStatus.HANDED_OVER) {
            throw ApiException.conflict("Offers can only be made while the lot is active.");
        }

        RecyclerOffer offer = new RecyclerOffer();
        offer.setLot(lot);
        offer.setRecycler(recycler);
        offer.setPricePerKg(Money.round(request.pricePerKg()));
        offer.setStatus(OfferStatus.PENDING);
        offer.setNote(request.note());
        offer = offerRepository.save(offer);

        recordEvent(lot, lot.getStatus(),
                "Recycler offered Rs " + offer.getPricePerKg().toPlainString() + " per kg", "RECYCLER");

        return new LotDtos.OfferView(offer.getId(), recycler.getId(), recycler.getName(),
                offer.getPricePerKg(), offer.getStatus().name(), offer.getNote(), offer.getCreatedAt());
    }

    // ------------------------------------------------------------------
    // the critical transaction
    // ------------------------------------------------------------------

    @Transactional
    public RecyclerDtos.HandoverResponse confirmHandover(Long lotId, Long recyclerId,
                                                         String confirmedByPhone,
                                                         RecyclerDtos.ConfirmHandoverRequest request) {
        // 1. Lock the lot row. Concurrent confirmations queue up here.
        Lot lot = lotRepository.findByIdForUpdate(lotId)
                .orElseThrow(() -> ApiException.notFound("Lot not found"));

        if (lot.getSelectedRecycler() == null || !lot.getSelectedRecycler().getId().equals(recyclerId)) {
            throw ApiException.forbidden("This lot is not assigned to you.");
        }
        if (lot.getStatus() == LotStatus.COMPLETED || handoverRepository.existsByLotId(lotId)) {
            throw ApiException.conflict("This lot has already been confirmed.");
        }
        if (lot.getStatus() != LotStatus.MATCHED && lot.getStatus() != LotStatus.HANDED_OVER) {
            throw ApiException.conflict("This lot cannot be confirmed in status " + lot.getStatus() + ".");
        }

        Recycler recycler = lot.getSelectedRecycler();

        // 2. Money is always BigDecimal, rounded once at the end.
        BigDecimal actualWeight = Money.kg(request.actualWeightKg());
        BigDecimal finalPrice = Money.round(request.finalPricePerKg());
        BigDecimal total = Money.round(actualWeight.multiply(finalPrice));

        Handover handover = new Handover();
        handover.setLot(lot);
        handover.setRecycler(recycler);
        handover.setActualWeightKg(actualWeight);
        handover.setFinalPricePerKg(finalPrice);
        handover.setTotalAmount(total);
        handover.setPaymentMode(request.paymentMode());
        handover.setConfirmedBy(confirmedByPhone);
        handover = handoverRepository.save(handover);

        // 3. Status change.
        lot.setStatus(LotStatus.COMPLETED);
        lotRepository.save(lot);

        // 4. Append-only ledger entry.
        LedgerEntry entry = new LedgerEntry();
        entry.setHandover(handover);
        entry.setLot(lot);
        entry.setCollector(lot.getCollector());
        entry.setRecycler(recycler);
        entry.setEntryType(LedgerEntryType.EARNING);
        entry.setAmount(total);
        entry.setDescription("Payment for lot #" + lot.getId() + " - "
                + materialNames(lot) + " (" + actualWeight.stripTrailingZeros().toPlainString() + " kg)");
        entry = ledgerEntryRepository.save(entry);

        // 5. Audit trail.
        recordEvent(lot, LotStatus.COMPLETED,
                "Handover confirmed: " + actualWeight.stripTrailingZeros().toPlainString()
                        + " kg at Rs " + finalPrice.toPlainString() + " per kg (Rs " + total.toPlainString() + ")",
                "RECYCLER");

        // 6. Reliability moves 10% toward 1.0 after a clean handover.
        BigDecimal improved = recycler.getReliability()
                .multiply(new BigDecimal("0.90"))
                .add(new BigDecimal("0.10"))
                .setScale(3, RoundingMode.HALF_UP);
        recycler.setReliability(Money.clamp(improved, BigDecimal.ZERO, BigDecimal.ONE));
        recyclerRepository.save(recycler);

        return new RecyclerDtos.HandoverResponse(
                handover.getId(),
                lot.getId(),
                lot.getStatus().name(),
                actualWeight,
                finalPrice,
                total,
                handover.getPaymentMode().name(),
                recycler.getReliability(),
                entry.getId(),
                handover.getConfirmedAt() == null ? Instant.now() : handover.getConfirmedAt());
    }

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------

    private Recycler recycler(Long recyclerId) {
        return recyclerRepository.findById(recyclerId)
                .orElseThrow(() -> ApiException.notFound("Recycler profile not found"));
    }

    private Lot ownedLot(Long lotId, Long recyclerId) {
        Lot lot = lotRepository.findById(lotId)
                .orElseThrow(() -> ApiException.notFound("Lot not found"));
        if (lot.getSelectedRecycler() == null || !lot.getSelectedRecycler().getId().equals(recyclerId)) {
            throw ApiException.forbidden("This lot is not assigned to you.");
        }
        return lot;
    }

    private BigDecimal agreedPrice(Lot lot, Recycler recycler) {
        RecyclerOffer latest = offerRepository
                .findTopByLotIdAndRecyclerIdOrderByCreatedAtDesc(lot.getId(), recycler.getId())
                .orElse(null);
        if (latest != null) {
            return latest.getPricePerKg();
        }
        if (lot.getItems().isEmpty()) {
            return null;
        }
        Long materialId = lot.getItems().get(0).getMaterial().getId();
        return recycler.priceFor(materialId);
    }

    private void recordEvent(Lot lot, LotStatus status, String note, String role) {
        var event = new com.circularchain.entity.LotEvent();
        event.setLot(lot);
        event.setStatus(status.name());
        event.setNote(note);
        event.setActorRole(role);
        lotEventRepository.save(event);
    }

    private String materialNames(Lot lot) {
        return lot.getItems().stream()
                .map(item -> item.getMaterial().getName())
                .distinct()
                .reduce((a, b) -> a + ", " + b)
                .orElse("material");
    }

    private RecyclerDtos.IncomingLotResponse toIncoming(Lot lot, Recycler recycler) {
        List<LotDtos.LotItemView> items = lot.getItems().stream()
                .map(item -> new LotDtos.LotItemView(
                        item.getId(),
                        item.getMaterial().getId(),
                        item.getMaterial().getCode(),
                        item.getMaterial().getName(),
                        item.getMaterial().isHazardous(),
                        item.getPhotoPath() != null ? item.getPhotoPath() : lot.getPhotoPath(),
                        item.getEstimatedWeightKg(),
                        item.getPredictedLabel(),
                        item.getPredictedConfidence()))
                .toList();

        java.math.BigDecimal distance = null;
        if (lot.getLatitude() != null && lot.getLongitude() != null
                && recycler.getLatitude() != null && recycler.getLongitude() != null) {
            double roadKm = Geo.roadKm(
                    recycler.getLatitude().doubleValue(), recycler.getLongitude().doubleValue(),
                    lot.getLatitude().doubleValue(), lot.getLongitude().doubleValue(),
                    properties.getMatching().getRoadFactor().doubleValue());
            distance = Geo.roundKm(roadKm);
        }

        BigDecimal price = agreedPrice(lot, recycler);
        BigDecimal estimatedValue = price == null ? null
                : Money.round(price.multiply(lot.getEstimatedWeightKg()));

        LotDtos.OfferView myOffer = offerRepository
                .findTopByLotIdAndRecyclerIdOrderByCreatedAtDesc(lot.getId(), recycler.getId())
                .map(o -> new LotDtos.OfferView(o.getId(), recycler.getId(), recycler.getName(),
                        o.getPricePerKg(), o.getStatus().name(), o.getNote(), o.getCreatedAt()))
                .orElse(null);

        return new RecyclerDtos.IncomingLotResponse(
                lot.getId(),
                lot.getStatus().name(),
                items,
                lot.getEstimatedWeightKg(),
                lot.getCity(),
                lot.getAddress(),
                lot.getLatitude(),
                lot.getLongitude(),
                distance,
                price,
                estimatedValue,
                lot.getCollector().getName(),
                lot.getCollector().getPhone(),
                lot.getCreatedAt(),
                true,
                myOffer);
    }
}

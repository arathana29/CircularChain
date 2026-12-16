package com.circularchain.service;

import com.circularchain.config.CircularChainProperties;
import com.circularchain.dto.LotDtos;
import com.circularchain.dto.PaymentDtos;
import com.circularchain.dto.RecyclerDtos;
import com.circularchain.entity.Handover;
import com.circularchain.entity.HandoverStatus;
import com.circularchain.entity.LedgerEntry;
import com.circularchain.entity.LedgerEntryType;
import com.circularchain.entity.Lot;
import com.circularchain.entity.LotStatus;
import com.circularchain.entity.OfferStatus;
import com.circularchain.entity.Payment;
import com.circularchain.entity.PaymentStatus;
import com.circularchain.entity.Recycler;
import com.circularchain.entity.RecyclerOffer;
import com.circularchain.exception.ApiException;
import com.circularchain.matching.Geo;
import com.circularchain.matching.Money;
import com.circularchain.repository.HandoverRepository;
import com.circularchain.repository.LedgerEntryRepository;
import com.circularchain.repository.LotEventRepository;
import com.circularchain.repository.LotRepository;
import com.circularchain.repository.PaymentRepository;
import com.circularchain.repository.RecyclerOfferRepository;
import com.circularchain.repository.RecyclerRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;

/**
 * Everything the recycler and collector do with an assigned lot.
 *
 * <p>The handover is two-sided:</p>
 * <ol>
 *   <li>The recycler submits the final weight and price. The handover is
 *       stored as PENDING_CONFIRMATION and no ledger entry exists.</li>
 *   <li>The collector sees the same numbers and confirms or rejects.</li>
 *   <li>Only the collector confirmation completes the lot and writes exactly
 *       one EARNING row. Both steps start with {@code SELECT ... FOR UPDATE}
 *       on the lot row, so concurrent confirmations serialise.</li>
 * </ol>
 */
@Service
public class HandoverService {

    private final LotRepository lotRepository;
    private final RecyclerRepository recyclerRepository;
    private final HandoverRepository handoverRepository;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final RecyclerOfferRepository offerRepository;
    private final LotEventRepository lotEventRepository;
    private final PaymentRepository paymentRepository;
    private final PriceStatsService priceStatsService;
    private final MediaUrlService mediaUrlService;
    private final AuditService auditService;
    private final CircularChainProperties properties;

    public HandoverService(LotRepository lotRepository,
                           RecyclerRepository recyclerRepository,
                           HandoverRepository handoverRepository,
                           LedgerEntryRepository ledgerEntryRepository,
                           RecyclerOfferRepository offerRepository,
                           LotEventRepository lotEventRepository,
                           PaymentRepository paymentRepository,
                           PriceStatsService priceStatsService,
                           MediaUrlService mediaUrlService,
                           AuditService auditService,
                           CircularChainProperties properties) {
        this.lotRepository = lotRepository;
        this.recyclerRepository = recyclerRepository;
        this.handoverRepository = handoverRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.offerRepository = offerRepository;
        this.lotEventRepository = lotEventRepository;
        this.paymentRepository = paymentRepository;
        this.priceStatsService = priceStatsService;
        this.mediaUrlService = mediaUrlService;
        this.auditService = auditService;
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
                List.of(LotStatus.MATCHED, LotStatus.HANDED_OVER,
                        LotStatus.PENDING_CONFIRMATION, LotStatus.COMPLETED));

        return lots.stream().map(lot -> toIncoming(lot, recycler)).toList();
    }

    @Transactional(readOnly = true)
    public RecyclerDtos.IncomingLotResponse one(Long lotId, Long recyclerId) {
        Recycler recycler = recycler(recyclerId);
        Lot lot = ownedLot(lotId, recyclerId);
        return toIncoming(lot, recycler);
    }

    /** Handover and payment records for the authenticated recycler only. */
    @Transactional(readOnly = true)
    public List<RecyclerDtos.RecyclerTransactionResponse> transactions(Long recyclerId) {
        recycler(recyclerId);
        return handoverRepository.findByRecyclerIdOrderBySubmittedAtDesc(recyclerId).stream()
                .map(handover -> new RecyclerDtos.RecyclerTransactionResponse(
                        handover.getId(),
                        handover.getLot().getId(),
                        handover.getLot().getStatus().name(),
                        handover.getLot().getCollector().getName(),
                        handover.getLot().getItems().stream()
                                .map(item -> item.getMaterial().getName())
                                .distinct()
                                .reduce((a, b) -> a + ", " + b)
                                .orElse("-"),
                        handover.getActualWeightKg(),
                        handover.getFinalPricePerKg(),
                        handover.getTotalAmount(),
                        handover.getPaymentMode().name(),
                        handover.getStatus().name(),
                        handover.getSubmittedAt(),
                        handover.getConfirmedAt(),
                        handover.getCollectorConfirmedAt(),
                        paymentRepository.findByHandoverId(handover.getId())
                                .map(this::toPaymentView)
                                .orElse(null)))
                .toList();
    }

    // ------------------------------------------------------------------
    // accept / reject / offer
    // ------------------------------------------------------------------

    @Transactional
    public RecyclerDtos.IncomingLotResponse accept(Long lotId, Long recyclerId, String confirmedByPhone) {
        Recycler recycler = recycler(recyclerId);
        Lot lot = lotRepository.findByIdForUpdate(lotId)
                .orElseThrow(() -> ApiException.notFound("Lot not found"));
        if (lot.getSelectedRecycler() == null || !lot.getSelectedRecycler().getId().equals(recyclerId)) {
            throw ApiException.forbidden("This lot is not assigned to you.");
        }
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
        auditService.record("LOT_ACCEPTED", "lot", lot.getId(), null);
        return toIncoming(lot, recycler);
    }

    @Transactional
    public RecyclerDtos.IncomingLotResponse reject(Long lotId, Long recyclerId, String reason) {
        Recycler recycler = recycler(recyclerId);
        Lot lot = lotRepository.findByIdForUpdate(lotId)
                .orElseThrow(() -> ApiException.notFound("Lot not found"));
        if (lot.getSelectedRecycler() == null || !lot.getSelectedRecycler().getId().equals(recyclerId)) {
            throw ApiException.forbidden("This lot is not assigned to you.");
        }
        if (lot.getStatus() != LotStatus.MATCHED && lot.getStatus() != LotStatus.HANDED_OVER
                && lot.getStatus() != LotStatus.PENDING_CONFIRMATION) {
            throw ApiException.conflict("This lot can no longer be rejected.");
        }
        if (lot.getStatus() == LotStatus.PENDING_CONFIRMATION) {
            throw ApiException.conflict(
                    "You already submitted the final numbers. Ask the collector to reject them instead.");
        }

        lot.setStatus(LotStatus.REJECTED);
        lot.setSelectedRecycler(null);
        lotRepository.save(lot);

        offerRepository.findTopByLotIdAndRecyclerIdOrderByCreatedAtDesc(lotId, recyclerId)
                .ifPresent(offer -> {
                    offer.setStatus(OfferStatus.REJECTED);
                    offerRepository.save(offer);
                });

        BigDecimal lower = recycler.getReliability()
                .multiply(new BigDecimal("0.95"))
                .setScale(3, RoundingMode.HALF_UP);
        recycler.setReliability(Money.clamp(lower, BigDecimal.ZERO, BigDecimal.ONE));
        recyclerRepository.save(recycler);

        recordEvent(lot, LotStatus.REJECTED,
                "Recycler could not take this lot" + (reason == null || reason.isBlank() ? "" : ": " + reason),
                "RECYCLER");
        auditService.record("LOT_REJECTED_BY_RECYCLER", "lot", lot.getId(), safeReason(reason));
        return toIncoming(lot, recycler);
    }

    @Transactional
    public LotDtos.OfferView offer(Long lotId, Long recyclerId,
                                   RecyclerDtos.OfferRequest request) {
        Recycler recycler = recycler(recyclerId);
        Lot lot = lotRepository.findByIdForUpdate(lotId)
                .orElseThrow(() -> ApiException.notFound("Lot not found"));
        if (lot.getSelectedRecycler() == null || !lot.getSelectedRecycler().getId().equals(recyclerId)) {
            throw ApiException.forbidden("This lot is not assigned to you.");
        }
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
    // step one: recycler submits the final numbers
    // ------------------------------------------------------------------

    @Transactional
    public RecyclerDtos.HandoverResponse submitHandover(Long lotId, Long recyclerId,
                                                        String submittedByPhone,
                                                        RecyclerDtos.SubmitHandoverRequest request) {
        Lot lot = lotRepository.findByIdForUpdate(lotId)
                .orElseThrow(() -> ApiException.notFound("Lot not found"));

        if (lot.getSelectedRecycler() == null || !lot.getSelectedRecycler().getId().equals(recyclerId)) {
            throw ApiException.forbidden("This lot is not assigned to you.");
        }
        if (lot.getStatus() == LotStatus.COMPLETED) {
            throw ApiException.conflict("This lot has already been completed.");
        }
        if (!lot.getStatus().canMoveTo(LotStatus.PENDING_CONFIRMATION)) {
            throw ApiException.conflict("This lot cannot be submitted in status " + lot.getStatus() + ".");
        }

        Recycler recycler = lot.getSelectedRecycler();
        BigDecimal actualWeight = Money.kg(request.actualWeightKg());
        BigDecimal finalPrice = Money.round(request.finalPricePerKg());
        BigDecimal total = Money.round(actualWeight.multiply(finalPrice));

        Handover handover = handoverRepository.findByLotId(lotId).orElse(null);
        if (handover != null && handover.getStatus() != HandoverStatus.PENDING_CONFIRMATION) {
            throw ApiException.conflict("This lot already has a final handover decision.");
        }
        if (handover == null) {
            handover = new Handover();
            handover.setLot(lot);
            handover.setRecycler(recycler);
        }

        BigDecimal deviation = priceDeviation(lot, finalPrice);

        handover.setActualWeightKg(actualWeight);
        handover.setFinalPricePerKg(finalPrice);
        handover.setTotalAmount(total);
        handover.setPaymentMode(request.paymentMode());
        handover.setConfirmedBy(submittedByPhone);
        handover.setSubmittedBy(submittedByPhone);
        handover.setSubmittedAt(Instant.now());
        handover.setConfirmedAt(Instant.now());
        handover.setPriceDeviationPercent(deviation);
        handover.setNote(request.note());
        handover.setStatus(HandoverStatus.PENDING_CONFIRMATION);
        handover = handoverRepository.save(handover);

        lot.setStatus(LotStatus.PENDING_CONFIRMATION);
        lotRepository.save(lot);

        recordEvent(lot, LotStatus.PENDING_CONFIRMATION,
                "Recycler submitted " + actualWeight.stripTrailingZeros().toPlainString()
                        + " kg at Rs " + finalPrice.toPlainString() + " per kg (Rs "
                        + total.toPlainString() + "). Waiting for the collector to confirm.",
                "RECYCLER");
        auditService.record("HANDOVER_SUBMITTED", "handover", handover.getId(),
                "lot=" + lotId + " total=" + total.toPlainString());

        return new RecyclerDtos.HandoverResponse(
                handover.getId(),
                lot.getId(),
                lot.getStatus().name(),
                handover.getStatus().name(),
                actualWeight,
                finalPrice,
                total,
                handover.getPaymentMode().name(),
                recycler.getReliability(),
                null,
                deviation,
                priceWarning(deviation),
                true,
                handover.getSubmittedAt());
    }

    // ------------------------------------------------------------------
    // step two: the collector confirms or rejects
    // ------------------------------------------------------------------

    @Transactional
    public LotDtos.HandoverView confirmByCollector(Long lotId, Long collectorId,
                                                   String collectorPhone,
                                                   LotDtos.ConfirmHandoverRequest request) {
        Lot lot = lotRepository.findByIdForUpdate(lotId)
                .orElseThrow(() -> ApiException.notFound("Lot not found"));
        if (!lot.getCollector().getId().equals(collectorId)) {
            throw ApiException.notFound("Lot not found");
        }

        Handover handover = handoverRepository.findByLotId(lotId)
                .orElseThrow(() -> ApiException.conflict("The recycler has not submitted final numbers yet."));

        if (handover.getStatus() == HandoverStatus.COMPLETED
                || ledgerEntryRepository.existsByHandoverId(handover.getId())) {
            throw ApiException.conflict("This handover is already completed.");
        }
        if (handover.getStatus() != HandoverStatus.PENDING_CONFIRMATION) {
            throw ApiException.conflict("This handover is not waiting for your confirmation.");
        }
        if (lot.getStatus() != LotStatus.PENDING_CONFIRMATION) {
            throw ApiException.conflict("This lot is not waiting for confirmation.");
        }

        BigDecimal deviation = handover.getPriceDeviationPercent();
        boolean largeDeviation = deviation != null
                && deviation.abs().compareTo(properties.getPricing().getPriceDeviationWarningPercent()) > 0;
        if (largeDeviation && !Boolean.TRUE.equals(request.acceptPriceDeviation())) {
            throw new ApiException(org.springframework.http.HttpStatus.CONFLICT,
                    "PRICE_DEVIATION_REQUIRED",
                    "The final price differs by " + deviation.abs().toPlainString()
                            + "% from the reference price. Please review the difference and confirm "
                            + "that you accept it, or reject the handover.");
        }

        Instant now = Instant.now();
        handover.setStatus(HandoverStatus.COMPLETED);
        handover.setCollectorConfirmedAt(now);
        handover.setCollectorConfirmedBy(collectorPhone);
        handover.setConfirmedAt(now);
        handover.setLegacy(false);
        handover = handoverRepository.save(handover);

        lot.setStatus(LotStatus.COMPLETED);
        lotRepository.save(lot);

        Long ledgerEntryId = createEarning(lot, handover).getId();

        recordEvent(lot, LotStatus.COMPLETED,
                "Collector confirmed " + handover.getActualWeightKg().stripTrailingZeros().toPlainString()
                        + " kg at Rs " + handover.getFinalPricePerKg().toPlainString()
                        + " per kg (Rs " + handover.getTotalAmount().toPlainString() + ")",
                "COLLECTOR");
        auditService.record("HANDOVER_CONFIRMED", "handover", handover.getId(),
                "lot=" + lotId + " ledger=" + ledgerEntryId);

        Recycler recycler = handover.getRecycler();
        BigDecimal improved = recycler.getReliability()
                .multiply(new BigDecimal("0.90"))
                .add(new BigDecimal("0.10"))
                .setScale(3, RoundingMode.HALF_UP);
        recycler.setReliability(Money.clamp(improved, BigDecimal.ZERO, BigDecimal.ONE));
        recyclerRepository.save(recycler);

        return toHandoverView(handover);
    }

    @Transactional
    public LotDtos.HandoverView rejectByCollector(Long lotId, Long collectorId, String reason) {
        Lot lot = lotRepository.findByIdForUpdate(lotId)
                .orElseThrow(() -> ApiException.notFound("Lot not found"));
        if (!lot.getCollector().getId().equals(collectorId)) {
            throw ApiException.notFound("Lot not found");
        }
        Handover handover = handoverRepository.findByLotId(lotId)
                .orElseThrow(() -> ApiException.conflict("Nothing to reject for this lot."));
        if (handover.getStatus() != HandoverStatus.PENDING_CONFIRMATION) {
            throw ApiException.conflict("This handover is not waiting for your confirmation.");
        }

        handover.setStatus(HandoverStatus.DISPUTED);
        handover.setCollectorRejectedAt(Instant.now());
        handover.setCollectorRejectReason(safeReason(reason));
        handoverRepository.save(handover);

        lot.setStatus(LotStatus.DISPUTED);
        lotRepository.save(lot);

        recordEvent(lot, LotStatus.DISPUTED,
                "Collector rejected the final weight or price"
                        + (reason == null || reason.isBlank() ? "" : ": " + reason), "COLLECTOR");
        auditService.record("HANDOVER_REJECTED", "handover", handover.getId(),
                "lot=" + lotId + " " + safeReason(reason));
        return toHandoverView(handover);
    }

    // ------------------------------------------------------------------
    // payments
    // ------------------------------------------------------------------

    /**
     * Records what the recycler says he paid.
     *
     * <p>Partial payments are not supported: the recorded amount must equal the
     * agreed settlement amount exactly. A payment record is still only a
     * statement, not proof that money moved. Once the collector confirms
     * receipt, the record can no longer be changed.</p>
     */
    @Transactional
    public PaymentDtos.PaymentView recordPayment(Long handoverId, Long recyclerId,
                                                 String recordedByPhone,
                                                 PaymentDtos.RecordPaymentRequest request) {
        Handover handover = handoverRepository.findById(handoverId)
                .orElseThrow(() -> ApiException.notFound("Handover not found"));
        if (!handover.getRecycler().getId().equals(recyclerId)) {
            throw ApiException.forbidden("This handover is not yours.");
        }
        if (handover.getStatus() != HandoverStatus.COMPLETED
                || handover.getLot().getStatus() != LotStatus.COMPLETED) {
            throw ApiException.conflict(
                    "A payment can only be recorded after the collector confirms the handover.");
        }
        if (request.reference() != null && request.reference().length() > 120) {
            throw ApiException.badRequest("The payment reference is too long.");
        }

        BigDecimal agreed = Money.round(handover.getTotalAmount());
        BigDecimal amount = request.amount() == null ? agreed : Money.round(request.amount());
        if (amount.compareTo(agreed) != 0) {
            throw new ApiException(org.springframework.http.HttpStatus.BAD_REQUEST,
                    "PAYMENT_AMOUNT_MISMATCH",
                    "The recorded amount must equal the agreed handover total of Rs "
                            + agreed.toPlainString() + ". Partial payments are not supported yet.");
        }

        Payment payment = paymentRepository.findByHandoverId(handoverId).orElseGet(Payment::new);
        if (payment.getId() != null && payment.getCollectorConfirmedAt() != null) {
            throw ApiException.conflict(
                    "The collector already confirmed this payment. It can no longer be changed.");
        }

        payment.setHandover(handover);
        payment.setMode(request.mode());
        payment.setStatus(request.status());
        payment.setReference(trim(request.reference()));
        payment.setAmount(agreed);
        payment.setNote(trim(request.note()));
        payment.setRecordedBy(recordedByPhone);
        if (request.status() == PaymentStatus.PAID) {
            // The first PAID timestamp is preserved, so later edits do not
            // rewrite when the money is claimed to have arrived.
            payment.setPaidAt(payment.getPaidAt() == null ? Instant.now() : payment.getPaidAt());
        } else {
            payment.setPaidAt(null);
        }
        payment = paymentRepository.save(payment);

        recordEvent(handover.getLot(), handover.getLot().getStatus(),
                "Recycler recorded a " + request.status().name() + " payment of Rs "
                        + agreed.toPlainString() + " by " + request.mode().name()
                        + " (not yet confirmed by the collector)", "RECYCLER");
        auditService.record("PAYMENT_RECORDED", "payment", payment.getId(),
                "handover=" + handoverId + " status=" + request.status().name());
        return toPaymentView(payment);
    }

    /**
     * The collector confirms that the money arrived.
     *
     * <p>Only a record already marked PAID can be confirmed. Confirmation is
     * idempotency-checked, and the lot row is locked so two confirmations at the
     * same moment cannot both succeed.</p>
     */
    @Transactional
    public PaymentDtos.PaymentView confirmPaymentReceived(Long lotId, Long collectorId) {
        Lot lot = lotRepository.findByIdForUpdate(lotId)
                .orElseThrow(() -> ApiException.notFound("Lot not found"));
        if (!lot.getCollector().getId().equals(collectorId)) {
            throw ApiException.notFound("Lot not found");
        }
        if (lot.getStatus() != LotStatus.COMPLETED) {
            throw ApiException.conflict(
                    "The handover is not complete, so a payment cannot be confirmed yet.");
        }
        Handover handover = handoverRepository.findByLotId(lotId)
                .orElseThrow(() -> ApiException.conflict("This lot has no handover yet."));
        if (handover.getStatus() != HandoverStatus.COMPLETED) {
            throw ApiException.conflict("The handover is not complete yet.");
        }
        Payment payment = paymentRepository.findByHandoverId(handover.getId())
                .orElseThrow(() -> ApiException.conflict("No payment has been recorded yet."));
        if (payment.getCollectorConfirmedAt() != null) {
            throw ApiException.conflict("You already confirmed this payment.");
        }
        if (payment.getStatus() != PaymentStatus.PAID) {
            throw ApiException.conflict(
                    "The recycler has not marked this payment as paid. There is nothing to confirm.");
        }
        if (payment.getAmount() == null
                || payment.getAmount().compareTo(handover.getTotalAmount()) != 0) {
            throw ApiException.conflict(
                    "The recorded amount does not match the handover total. Ask the recycler to correct it.");
        }

        payment.setCollectorConfirmedAt(Instant.now());
        paymentRepository.save(payment);

        recordEvent(lot, lot.getStatus(),
                "Collector confirmed receiving the recorded payment. This is a receipt statement, "
                        + "not a bank verification.", "COLLECTOR");
        auditService.record("PAYMENT_CONFIRMED", "payment", payment.getId(),
                "handover=" + handover.getId());
        return toPaymentView(payment);
    }

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------

    private LedgerEntry createEarning(Lot lot, Handover handover) {
        if (ledgerEntryRepository.existsByHandoverId(handover.getId())) {
            throw ApiException.conflict("A ledger entry already exists for this handover.");
        }
        LedgerEntry entry = new LedgerEntry();
        entry.setHandover(handover);
        entry.setLot(lot);
        entry.setCollector(lot.getCollector());
        entry.setRecycler(handover.getRecycler());
        entry.setEntryType(LedgerEntryType.EARNING);
        entry.setAmount(handover.getTotalAmount());
        entry.setDescription("Handover for lot #" + lot.getId() + " - "
                + materialNames(lot) + " ("
                + handover.getActualWeightKg().stripTrailingZeros().toPlainString() + " kg)");
        return ledgerEntryRepository.save(entry);
    }

    /** Signed deviation of the final price from the sourced reference midpoint, or null. */
    public BigDecimal priceDeviation(Lot lot, BigDecimal finalPrice) {
        if (lot.getItems().isEmpty() || finalPrice == null) {
            return null;
        }
        var stats = priceStatsService.calculate(
                lot.getItems().get(0).getMaterial().getId(), lot.getCity(), null);
        if (stats.midpoint() == null || stats.midpoint().signum() <= 0) {
            return null;
        }
        return finalPrice.subtract(stats.midpoint())
                .multiply(BigDecimal.valueOf(100))
                .divide(stats.midpoint(), 2, RoundingMode.HALF_UP);
    }

    private String priceWarning(BigDecimal deviation) {
        if (deviation == null) {
            return null;
        }
        BigDecimal threshold = properties.getPricing().getPriceDeviationWarningPercent();
        if (deviation.abs().compareTo(threshold) <= 0) {
            return null;
        }
        String direction = deviation.signum() > 0 ? "above" : "below";
        return "The final price is " + deviation.abs().toPlainString() + "% " + direction
                + " the reference price. The collector must explicitly accept this difference.";
    }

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

    private String safeReason(String reason) {
        return reason == null || reason.isBlank() ? null
                : reason.substring(0, Math.min(reason.length(), 300));
    }

    private String trim(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public LotDtos.HandoverView toHandoverView(Handover handover) {
        PaymentDtos.PaymentView payment = paymentRepository.findByHandoverId(handover.getId())
                .map(this::toPaymentView)
                .orElse(null);
        return new LotDtos.HandoverView(
                handover.getId(),
                handover.getActualWeightKg(),
                handover.getFinalPricePerKg(),
                handover.getTotalAmount(),
                handover.getPaymentMode().name(),
                handover.getStatus().name(),
                handover.getPriceDeviationPercent(),
                handover.getSubmittedAt(),
                handover.getSubmittedBy(),
                handover.getCollectorConfirmedAt(),
                handover.getCollectorConfirmedBy(),
                handover.getCollectorRejectedAt(),
                handover.getCollectorRejectReason(),
                handover.getConfirmedAt(),
                handover.getConfirmedBy(),
                handover.isLegacy(),
                payment);
    }

    public PaymentDtos.PaymentView toPaymentView(Payment payment) {
        return new PaymentDtos.PaymentView(
                payment.getId(),
                payment.getHandover().getId(),
                payment.getMode().name(),
                payment.getStatus().name(),
                payment.getReference(),
                payment.getAmount(),
                payment.getNote(),
                payment.getPaidAt(),
                payment.getCollectorConfirmedAt(),
                payment.getCreatedAt(),
                payment.getCollectorConfirmedAt() != null);
    }

    private RecyclerDtos.IncomingLotResponse toIncoming(Lot lot, Recycler recycler) {
        List<LotDtos.LotItemView> items = lot.getItems().stream()
                .map(item -> new LotDtos.LotItemView(
                        item.getId(),
                        item.getMaterial().getId(),
                        item.getMaterial().getCode(),
                        item.getMaterial().getName(),
                        item.getMaterial().isHazardous(),
                        mediaUrlService.sign(
                                item.getPhotoPath() != null ? item.getPhotoPath() : lot.getPhotoPath(),
                                lot.getId()),
                        item.getEstimatedWeightKg(),
                        item.getPredictedLabel(),
                        item.getPredictedConfidence(),
                        item.isVerified()))
                .toList();

        BigDecimal distance = null;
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

        LotDtos.HandoverView handover = handoverRepository.findByLotId(lot.getId())
                .map(this::toHandoverView)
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
                myOffer,
                handover);
    }
}

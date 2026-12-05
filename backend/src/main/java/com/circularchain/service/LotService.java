package com.circularchain.service;

import com.circularchain.dto.LotDtos;
import com.circularchain.dto.PriceDtos;
import com.circularchain.entity.Collector;
import com.circularchain.entity.Handover;
import com.circularchain.entity.Lot;
import com.circularchain.entity.LotEvent;
import com.circularchain.entity.LotItem;
import com.circularchain.entity.LotStatus;
import com.circularchain.entity.Material;
import com.circularchain.entity.OfferStatus;
import com.circularchain.entity.Recycler;
import com.circularchain.entity.RecyclerOffer;
import com.circularchain.exception.ApiException;
import com.circularchain.matching.Money;
import com.circularchain.repository.CollectorRepository;
import com.circularchain.repository.HandoverRepository;
import com.circularchain.repository.LedgerEntryRepository;
import com.circularchain.repository.LotEventRepository;
import com.circularchain.repository.LotRepository;
import com.circularchain.repository.MaterialRepository;
import com.circularchain.repository.RecyclerOfferRepository;
import com.circularchain.repository.RecyclerRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class LotService {

    private final LotRepository lotRepository;
    private final CollectorRepository collectorRepository;
    private final MaterialRepository materialRepository;
    private final RecyclerRepository recyclerRepository;
    private final RecyclerOfferRepository offerRepository;
    private final HandoverRepository handoverRepository;
    private final LotEventRepository lotEventRepository;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final PriceStatsService priceStatsService;
    private final TransactionTemplate transactionTemplate;

    public LotService(LotRepository lotRepository,
                      CollectorRepository collectorRepository,
                      MaterialRepository materialRepository,
                      RecyclerRepository recyclerRepository,
                      RecyclerOfferRepository offerRepository,
                      HandoverRepository handoverRepository,
                      LotEventRepository lotEventRepository,
                      LedgerEntryRepository ledgerEntryRepository,
                      PriceStatsService priceStatsService,
                      PlatformTransactionManager transactionManager) {
        this.lotRepository = lotRepository;
        this.collectorRepository = collectorRepository;
        this.materialRepository = materialRepository;
        this.recyclerRepository = recyclerRepository;
        this.offerRepository = offerRepository;
        this.handoverRepository = handoverRepository;
        this.lotEventRepository = lotEventRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.priceStatsService = priceStatsService;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    // ------------------------------------------------------------------
    // creation
    // ------------------------------------------------------------------

    @Transactional
    public LotDtos.LotDetail create(LotDtos.CreateLotRequest request, Long collectorId) {
        Collector collector = collectorRepository.findById(collectorId)
                .orElseThrow(() -> ApiException.notFound("Collector profile not found"));

        // Idempotency: the same client UUID always returns the same lot.
        Lot existing = lotRepository.findByCollectorIdAndClientUuid(collectorId, request.clientUuid())
                .orElse(null);
        if (existing != null) {
            return detail(existing);
        }

        Material material = materialRepository.findById(request.materialId())
                .filter(Material::isActive)
                .orElseThrow(() -> ApiException.badRequest("Please choose an available material."));

        Lot lot = new Lot();
        lot.setCollector(collector);
        lot.setClientUuid(request.clientUuid());
        lot.setStatus(LotStatus.SYNCED);
        lot.setEstimatedWeightKg(Money.kg(request.estimatedWeightKg()));
        lot.setLatitude(request.latitude());
        lot.setLongitude(request.longitude());
        lot.setAddress(request.address());
        lot.setCity(request.city());
        lot.setPhotoPath(request.photoPath());
        lot.setNotes(request.notes());

        LotItem item = new LotItem();
        item.setMaterial(material);
        item.setEstimatedWeightKg(Money.kg(request.estimatedWeightKg()));
        item.setPhotoPath(request.photoPath());
        item.setPredictedLabel(request.predictedLabel());
        item.setPredictedConfidence(request.predictedConfidence());
        lot.addItem(item);

        Lot saved = lotRepository.save(lot);
        recordEvent(saved, LotStatus.SYNCED, "Lot created on the collector's phone and received by the server",
                "COLLECTOR");
        return detail(saved);
    }

    /**
     * Bulk synchronisation from the offline queue.
     *
     * <p>Each lot runs in its own transaction, so one bad lot cannot roll back
     * the others. Everything is idempotent on client_uuid.</p>
     */
    public LotDtos.SyncLotsResponse sync(LotDtos.SyncLotsRequest request, Long collectorId) {
        List<LotDtos.SyncResult> results = new ArrayList<>();
        int synced = 0;
        int failed = 0;

        for (LotDtos.SyncLotRequest incoming : request.lots()) {
            try {
                Lot saved = transactionTemplate.execute(status -> createFromSync(incoming, collectorId));
                String uuid = incoming.clientUuid().toString();
                boolean duplicate = saved != null && !saved.getCreatedAt().isAfter(
                        java.time.Instant.now().minusSeconds(5));
                results.add(new LotDtos.SyncResult(uuid, true, saved.getId(), saved.getStatus().name(), null));
                synced++;
            } catch (ApiException ex) {
                failed++;
                results.add(new LotDtos.SyncResult(incoming.clientUuid().toString(), false, null, null,
                        ex.getMessage()));
            } catch (RuntimeException ex) {
                failed++;
                results.add(new LotDtos.SyncResult(incoming.clientUuid().toString(), false, null, null,
                        "This lot could not be synchronised. It will be retried."));
            }
        }
        return new LotDtos.SyncLotsResponse(synced, failed, results);
    }

    private Lot createFromSync(LotDtos.SyncLotRequest incoming, Long collectorId) {
        Collector collector = collectorRepository.findById(collectorId)
                .orElseThrow(() -> ApiException.notFound("Collector profile not found"));

        Lot existing = lotRepository.findByCollectorIdAndClientUuid(collectorId, incoming.clientUuid())
                .orElse(null);
        if (existing != null) {
            return existing;
        }

        Material material = materialRepository.findById(incoming.materialId())
                .filter(Material::isActive)
                .orElseThrow(() -> ApiException.badRequest("Material is no longer available."));

        Lot lot = new Lot();
        lot.setCollector(collector);
        lot.setClientUuid(incoming.clientUuid());
        lot.setStatus(LotStatus.SYNCED);
        lot.setEstimatedWeightKg(Money.kg(incoming.estimatedWeightKg()));
        lot.setLatitude(incoming.latitude());
        lot.setLongitude(incoming.longitude());
        lot.setAddress(incoming.address());
        lot.setCity(incoming.city());
        lot.setPhotoPath(incoming.photoPath());
        lot.setNotes(incoming.notes());

        LotItem item = new LotItem();
        item.setMaterial(material);
        item.setEstimatedWeightKg(Money.kg(incoming.estimatedWeightKg()));
        item.setPhotoPath(incoming.photoPath());
        item.setPredictedLabel(incoming.predictedLabel());
        item.setPredictedConfidence(incoming.predictedConfidence());
        lot.addItem(item);

        Lot saved = lotRepository.save(lot);
        recordEvent(saved, LotStatus.SYNCED, "Offline lot synchronised from the collector's phone", "COLLECTOR");
        return saved;
    }

    // ------------------------------------------------------------------
    // reads
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<LotDtos.LotSummary> listForCollector(Long collectorId) {
        return lotRepository.findByCollectorIdOrderByCreatedAtDesc(collectorId).stream()
                .map(this::summary)
                .toList();
    }

    @Transactional(readOnly = true)
    public LotDtos.LotDetail getForCollector(Long lotId, Long collectorId) {
        Lot lot = lotRepository.findById(lotId)
                .orElseThrow(() -> ApiException.notFound("Lot not found"));
        if (!lot.getCollector().getId().equals(collectorId)) {
            throw ApiException.notFound("Lot not found");
        }
        return detail(lot);
    }

    @Transactional(readOnly = true)
    public List<LotDtos.JourneyView> journey(Long lotId, Long collectorId) {
        Lot lot = lotRepository.findById(lotId)
                .orElseThrow(() -> ApiException.notFound("Lot not found"));
        if (!lot.getCollector().getId().equals(collectorId)) {
            throw ApiException.notFound("Lot not found");
        }
        return journeyOf(lot);
    }

    // ------------------------------------------------------------------
    // recycler selection
    // ------------------------------------------------------------------

    @Transactional
    public LotDtos.LotDetail selectRecycler(Long lotId, Long recyclerId, Long collectorId) {
        Lot lot = lotRepository.findById(lotId)
                .orElseThrow(() -> ApiException.notFound("Lot not found"));
        if (!lot.getCollector().getId().equals(collectorId)) {
            throw ApiException.notFound("Lot not found");
        }
        if (lot.getStatus() == LotStatus.COMPLETED || lot.getStatus() == LotStatus.HANDED_OVER) {
            throw ApiException.conflict("This lot can no longer change recycler.");
        }
        Recycler recycler = recyclerRepository.findById(recyclerId)
                .orElseThrow(() -> ApiException.notFound("Recycler not found"));
        if (!recycler.isActive() || !recycler.isAuthorized()) {
            throw ApiException.badRequest("This recycler is not available for new lots.");
        }
        for (LotItem item : lot.getItems()) {
            Long materialId = item.getMaterial().getId();
            if (!recycler.accepts(materialId) || recycler.priceFor(materialId) == null) {
                throw ApiException.badRequest(
                        "This recycler does not currently buy " + item.getMaterial().getName() + ".");
            }
        }

        lot.setSelectedRecycler(recycler);
        lot.setStatus(LotStatus.MATCHED);
        Lot saved = lotRepository.save(lot);
        recordEvent(saved, LotStatus.MATCHED, "Collector selected " + recycler.getName(), "COLLECTOR");
        return detail(saved);
    }

    @Transactional
    public LotDtos.LotDetail cancelSelection(Long lotId, Long collectorId) {
        Lot lot = lotRepository.findById(lotId)
                .orElseThrow(() -> ApiException.notFound("Lot not found"));
        if (!lot.getCollector().getId().equals(collectorId)) {
            throw ApiException.notFound("Lot not found");
        }
        if (lot.getStatus() != LotStatus.MATCHED) {
            throw ApiException.conflict("Only a lot waiting for the recycler can be changed.");
        }
        lot.setSelectedRecycler(null);
        lot.setStatus(LotStatus.SYNCED);
        Lot saved = lotRepository.save(lot);
        recordEvent(saved, LotStatus.SYNCED, "Collector changed the recycler", "COLLECTOR");
        return detail(saved);
    }

    // ------------------------------------------------------------------
    // mapping helpers (also used by recycler/admin services)
    // ------------------------------------------------------------------

    public LotDtos.LotSummary summary(Lot lot) {
        List<String> names = lot.getItems().stream()
                .map(item -> item.getMaterial().getName())
                .distinct()
                .toList();
        return new LotDtos.LotSummary(
                lot.getId(),
                lot.getClientUuid().toString(),
                names,
                names.isEmpty() ? "-" : names.get(0),
                lot.getEstimatedWeightKg(),
                lot.getStatus().name(),
                lot.getCity(),
                lot.getPhotoPath(),
                lot.getSelectedRecycler() == null ? null : lot.getSelectedRecycler().getName(),
                lot.getCreatedAt(),
                lot.getUpdatedAt());
    }

    @Transactional(readOnly = true)
    public LotDtos.LotDetail detail(Lot lot) {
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

        LotDtos.RecyclerBrief recyclerBrief = null;
        if (lot.getSelectedRecycler() != null) {
            Recycler r = lot.getSelectedRecycler();
            recyclerBrief = new LotDtos.RecyclerBrief(
                    r.getId(), r.getName(), r.getCity(), r.getPhone(),
                    r.getAuthorizationNo(), r.getReliability());
        }

        Handover handover = handoverRepository.findByLotId(lot.getId()).orElse(null);
        LotDtos.HandoverView handoverView = handover == null ? null : new LotDtos.HandoverView(
                handover.getActualWeightKg(),
                handover.getFinalPricePerKg(),
                handover.getTotalAmount(),
                handover.getPaymentMode().name(),
                handover.getConfirmedAt(),
                handover.getConfirmedBy());

        List<LotDtos.OfferView> offers = offerRepository.findByLotIdOrderByCreatedAtDesc(lot.getId()).stream()
                .map(offer -> new LotDtos.OfferView(
                        offer.getId(),
                        offer.getRecycler().getId(),
                        offer.getRecycler().getName(),
                        offer.getPricePerKg(),
                        offer.getStatus().name(),
                        offer.getNote(),
                        offer.getCreatedAt()))
                .toList();

        PriceDtos.PriceStatsResponse priceEstimate = null;
        if (!lot.getItems().isEmpty()) {
            priceEstimate = priceStatsService.calculate(
                    lot.getItems().get(0).getMaterial().getId(), lot.getCity(), null);
        }

        return new LotDtos.LotDetail(
                lot.getId(),
                lot.getClientUuid().toString(),
                lot.getStatus().name(),
                lot.getCollector().getName(),
                lot.getCollector().getPhone(),
                lot.getCity(),
                lot.getAddress(),
                lot.getLatitude(),
                lot.getLongitude(),
                lot.getNotes(),
                lot.getEstimatedWeightKg(),
                lot.getPhotoPath(),
                lot.getCreatedAt(),
                lot.getUpdatedAt(),
                items,
                recyclerBrief,
                handoverView,
                offers,
                journeyOf(lot),
                priceEstimate);
    }

    public List<LotDtos.JourneyView> journeyOf(Lot lot) {
        return lotEventRepository.findByLotIdOrderByCreatedAtAsc(lot.getId()).stream()
                .map(event -> new LotDtos.JourneyView(
                        event.getId(), event.getStatus(), event.getNote(), event.getActorRole(),
                        event.getCreatedAt()))
                .toList();
    }

    public void recordEvent(Lot lot, LotStatus status, String note, String actorRole) {
        LotEvent event = new LotEvent();
        event.setLot(lot);
        event.setStatus(status.name());
        event.setNote(note);
        event.setActorRole(actorRole);
        lotEventRepository.save(event);
    }

    /** Estimated value of a lot at the selected recycler's price. */
    public BigDecimal estimatedValue(Lot lot) {
        if (lot.getSelectedRecycler() == null || lot.getItems().isEmpty()) {
            return BigDecimal.ZERO;
        }
        BigDecimal total = BigDecimal.ZERO;
        for (LotItem item : lot.getItems()) {
            BigDecimal price = lot.getSelectedRecycler().priceFor(item.getMaterial().getId());
            if (price != null) {
                total = total.add(price.multiply(item.getEstimatedWeightKg()));
            }
        }
        return Money.round(total);
    }

    /** Used by the ledger when a lot has an agreed offer. */
    public Map<Long, BigDecimal> acceptedOfferPrices(Lot lot) {
        return offerRepository.findByLotIdOrderByCreatedAtDesc(lot.getId()).stream()
                .filter(o -> o.getStatus() == OfferStatus.ACCEPTED)
                .collect(Collectors.toMap(
                        o -> o.getRecycler().getId(),
                        RecyclerOffer::getPricePerKg,
                        (a, b) -> a));
    }

    public static UUID parseUuid(String value) {
        try {
            return UUID.fromString(Objects.requireNonNull(value));
        } catch (RuntimeException ex) {
            throw ApiException.badRequest("Invalid lot identifier.");
        }
    }
}

package com.circularchain.service;

import com.circularchain.dto.LotDtos;
import com.circularchain.dto.PriceDtos;
import com.circularchain.entity.Collector;
import com.circularchain.entity.Lot;
import com.circularchain.entity.LotEditHistory;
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
import com.circularchain.repository.LotEditHistoryRepository;
import com.circularchain.repository.LotEventRepository;
import com.circularchain.repository.LotRepository;
import com.circularchain.repository.PaymentRepository;
import com.circularchain.repository.MaterialRepository;
import com.circularchain.repository.RecyclerOfferRepository;
import com.circularchain.repository.RecyclerRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.http.HttpStatus;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class LotService {

    private static final int DEFAULT_PAGE_SIZE = 50;
    private static final int MAX_PAGE_SIZE = 100;

    private final LotRepository lotRepository;
    private final CollectorRepository collectorRepository;
    private final MaterialRepository materialRepository;
    private final RecyclerRepository recyclerRepository;
    private final RecyclerOfferRepository offerRepository;
    private final HandoverRepository handoverRepository;
    private final LotEventRepository lotEventRepository;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final PriceStatsService priceStatsService;
    private final HandoverService handoverService;
    private final MediaUrlService mediaUrlService;
    private final MediaService mediaService;
    private final AiPredictionService aiPredictionService;
    private final AuditService auditService;
    private final LotEditHistoryRepository editHistoryRepository;
    private final PaymentRepository paymentRepository;
    private final ObjectMapper objectMapper;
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
                      HandoverService handoverService,
                      MediaUrlService mediaUrlService,
                      MediaService mediaService,
                      AiPredictionService aiPredictionService,
                      AuditService auditService,
                      LotEditHistoryRepository editHistoryRepository,
                      PaymentRepository paymentRepository,
                      ObjectMapper objectMapper,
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
        this.handoverService = handoverService;
        this.mediaUrlService = mediaUrlService;
        this.mediaService = mediaService;
        this.aiPredictionService = aiPredictionService;
        this.auditService = auditService;
        this.editHistoryRepository = editHistoryRepository;
        this.paymentRepository = paymentRepository;
        this.objectMapper = objectMapper;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    // ------------------------------------------------------------------
    // creation
    // ------------------------------------------------------------------

    @Transactional
    public LotDtos.LotDetail create(LotDtos.CreateLotRequest request, Long collectorId) {
        return create(request, collectorId, null);
    }

    @Transactional
    public LotDtos.LotDetail create(LotDtos.CreateLotRequest request, Long collectorId, Long accountId) {
        Collector collector = collectorRepository.findById(collectorId)
                .orElseThrow(() -> ApiException.notFound("Collector profile not found"));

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
        lot.setDistrict(trim(request.district()));
        lot.setState(trim(request.state()));
        lot.setNotes(request.notes());

        LotItem item = new LotItem();
        item.setMaterial(material);
        item.setEstimatedWeightKg(Money.kg(request.estimatedWeightKg()));
        item.setPredictedLabel(request.predictedLabel());
        item.setPredictedConfidence(request.predictedConfidence());
        lot.addItem(item);

        Lot saved = lotRepository.save(lot);
        saved = attachPhoto(accountId, request.photoPath(), saved);
        aiPredictionService.recordClientSuggestion(
                saved.getItems().get(0), request.predictedLabel(), request.predictedConfidence());
        scheduleInference(saved);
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
        return sync(request, collectorId, null);
    }

    public LotDtos.SyncLotsResponse sync(LotDtos.SyncLotsRequest request, Long collectorId, Long accountId) {
        List<LotDtos.SyncResult> results = new ArrayList<>();
        int synced = 0;
        int failed = 0;

        for (LotDtos.SyncLotRequest incoming : request.lots()) {
            try {
                Lot saved = transactionTemplate.execute(
                        status -> createFromSync(incoming, collectorId, accountId));
                results.add(new LotDtos.SyncResult(incoming.clientUuid().toString(), true,
                        saved.getId(), saved.getStatus().name(), null));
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

    private Lot createFromSync(LotDtos.SyncLotRequest incoming, Long collectorId, Long accountId) {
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
        lot.setNotes(incoming.notes());

        LotItem item = new LotItem();
        item.setMaterial(material);
        item.setEstimatedWeightKg(Money.kg(incoming.estimatedWeightKg()));
        item.setPredictedLabel(incoming.predictedLabel());
        item.setPredictedConfidence(incoming.predictedConfidence());
        lot.addItem(item);

        Lot saved = lotRepository.save(lot);
        saved = attachPhoto(accountId, incoming.photoPath(), saved);
        aiPredictionService.recordClientSuggestion(
                saved.getItems().get(0), incoming.predictedLabel(), incoming.predictedConfidence());
        scheduleInference(saved);
        recordEvent(saved, LotStatus.SYNCED, "Offline lot synchronised from the collector's phone", "COLLECTOR");
        return saved;
    }

    // ------------------------------------------------------------------
    // reads
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<LotDtos.LotSummary> listForCollector(Long collectorId, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = size <= 0 ? DEFAULT_PAGE_SIZE : Math.min(size, MAX_PAGE_SIZE);
        return lotRepository
                .findByCollectorIdOrderByCreatedAtDesc(collectorId, PageRequest.of(safePage, safeSize))
                .stream()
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

    /**
     * Records that the collector confirmed or corrected the material for one
     * item. This is the human verification step; it never changes a past
     * prediction row.
     */
    @Transactional
    public LotDtos.LotDetail verifyMaterial(Long lotId, Long itemId, Long collectorId, String phone) {
        Lot lot = lotRepository.findById(lotId)
                .orElseThrow(() -> ApiException.notFound("Lot not found"));
        if (!lot.getCollector().getId().equals(collectorId)) {
            throw ApiException.notFound("Lot not found");
        }
        LotItem item = lot.getItems().stream()
                .filter(candidate -> candidate.getId().equals(itemId))
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("Lot item not found"));

        item.setVerified(true);
        item.setVerifiedBy(phone);
        item.setVerifiedAt(Instant.now());
        lotRepository.save(lot);

        aiPredictionService.recordHumanDecision(itemId, true, phone);
        recordEvent(lot, lot.getStatus(),
                "Collector confirmed the material: " + item.getMaterial().getName(), "COLLECTOR");
        auditService.record("MATERIAL_VERIFIED", "lot_item", itemId,
                "lot=" + lotId + " material=" + item.getMaterial().getCode());
        return detail(lot);
    }

    /**
     * Human correction of the material classification.
     *
     * <p>The collector is the authority on what the material is. The correction
     * changes the human-confirmed material and adds a new row to the prediction
     * history; the original suggestion is never rewritten. Corrections are kept
     * so a future model can be evaluated against them.</p>
     */
    @Transactional
    public LotDtos.LotDetail correctMaterial(Long lotId, Long itemId, Long collectorId,
                                             String phone, Long materialId) {
        Lot lot = lotRepository.findById(lotId)
                .orElseThrow(() -> ApiException.notFound("Lot not found"));
        if (!lot.getCollector().getId().equals(collectorId)) {
            throw ApiException.notFound("Lot not found");
        }
        if (lot.getStatus() != LotStatus.SYNCED && lot.getStatus() != LotStatus.MATCHED) {
            throw ApiException.conflict(
                    "The material cannot be corrected after the recycler starts the handover.");
        }
        LotItem item = lot.getItems().stream()
                .filter(candidate -> candidate.getId().equals(itemId))
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("Lot item not found"));
        Material material = materialRepository.findById(materialId)
                .filter(Material::isActive)
                .orElseThrow(() -> ApiException.badRequest("Please choose an available material."));
        if (item.getMaterial().getId().equals(material.getId())) {
            return detail(lot);
        }
        if (lot.getStatus() == LotStatus.MATCHED && lot.getSelectedRecycler() != null) {
            Recycler selected = lot.getSelectedRecycler();
            if (!selected.accepts(material.getId()) || selected.priceFor(material.getId()) == null) {
                throw ApiException.badRequest("The selected recycler does not buy "
                        + material.getName() + ". Choose another recycler first.");
            }
        }

        String previous = item.getMaterial().getName();
        item.setMaterial(material);
        item.setVerified(true);
        item.setVerifiedBy(phone);
        item.setVerifiedAt(Instant.now());
        lotRepository.save(lot);

        aiPredictionService.recordHumanCorrection(item, material.getName(), phone);
        recordEvent(lot, lot.getStatus(),
                "Collector corrected the material from " + previous + " to " + material.getName(),
                "COLLECTOR");
        auditService.record("MATERIAL_CORRECTED", "lot_item", itemId,
                "lot=" + lotId + " from=" + previous + " to=" + material.getCode());
        return detail(lot);
    }

    // ------------------------------------------------------------------
    // safe collector editing
    // ------------------------------------------------------------------

    /**
     * Edits a lot only while it is genuinely untouched by the recycler side.
     * The lot row is locked, the request carries the version the collector
     * saw, and the edit is idempotent on request id. AI predictions are never
     * changed; a material change is an explicit human correction.
     */
    @Transactional
    public LotDtos.LotDetail edit(Long lotId, LotDtos.EditLotRequest request,
                                  Long collectorId, Long accountId, String phone) {
        if (request.requestId() == null) {
            throw ApiException.badRequest("An edit request id is required.");
        }
        Lot lot = lotRepository.findByIdForUpdate(lotId)
                .orElseThrow(() -> ApiException.notFound("Lot not found"));
        if (!lot.getCollector().getId().equals(collectorId)) {
            throw ApiException.notFound("Lot not found");
        }

        BigDecimal newWeight = Money.kg(request.estimatedWeightKg());
        String newAddress = trim(request.address());
        String newCity = trim(request.city());
        String newDistrict = trim(request.district());
        String newState = trim(request.state());
        String newNotes = trim(request.notes());
        String newReason = trim(request.reason());

        // Idempotent replay: the same request id returns the existing edit and
        // never appends a second history row, event or audit record.
        LotEditHistory existingEdit = editHistoryRepository.findByRequestId(request.requestId()).orElse(null);
        if (existingEdit != null) {
            Map<String, Object> storedAfter = parseSnapshot(existingEdit.getAfterValues());
            boolean same = existingEdit.getLot().getId().equals(lotId)
                    && Objects.equals(existingEdit.getActorAccountId(), accountId)
                    && Objects.equals(existingEdit.getReason(), newReason)
                    && sameSnapshotValue(storedAfter.get("materialId"), request.materialId())
                    && sameSnapshotValue(storedAfter.get("estimatedWeightKg"), newWeight)
                    && Objects.equals(storedAfter.get("address"), newAddress)
                    && Objects.equals(storedAfter.get("city"), newCity)
                    && Objects.equals(storedAfter.get("district"), newDistrict)
                    && Objects.equals(storedAfter.get("state"), newState)
                    && sameSnapshotValue(storedAfter.get("latitude"), request.latitude())
                    && sameSnapshotValue(storedAfter.get("longitude"), request.longitude())
                    && Objects.equals(storedAfter.get("notes"), newNotes);
            if (!same) {
                throw new ApiException(HttpStatus.CONFLICT, "EDIT_REQUEST_CONFLICT",
                        "This request id was already used for a different lot edit.");
            }
            return detail(lot);
        }

        if (lot.getEditVersion() != request.expectedVersion()) {
            throw new ApiException(HttpStatus.CONFLICT, "STALE_LOT_VERSION",
                    "This lot changed after you opened it. Reload the lot and try again.");
        }

        String blockReason = editBlockReason(lot);
        if (blockReason != null) {
            throw new ApiException(HttpStatus.CONFLICT, "LOT_NOT_EDITABLE", editBlockMessage(blockReason));
        }

        Material material = materialRepository.findById(request.materialId())
                .filter(Material::isActive)
                .orElseThrow(() -> ApiException.badRequest("Please choose an available material."));
        LotItem item = lot.getItems().get(0);
        boolean materialChanged = !item.getMaterial().getId().equals(material.getId());
        if (materialChanged && !Boolean.TRUE.equals(request.confirmMaterialChange())) {
            throw new ApiException(HttpStatus.CONFLICT, "MATERIAL_CONFIRMATION_REQUIRED",
                    "Please confirm the material change explicitly.");
        }

        Map<String, Object> before = snapshot(item, item.getMaterial(), item.getEstimatedWeightKg(),
                lot.getCity(), lot.getDistrict(), lot.getState(), lot.getAddress(),
                lot.getLatitude(), lot.getLongitude(), lot.getNotes());
        Map<String, Object> after = snapshot(item, material, newWeight,
                newCity, newDistrict, newState, newAddress,
                request.latitude(), request.longitude(), newNotes);

        lot.setEstimatedWeightKg(newWeight);
        item.setEstimatedWeightKg(newWeight);
        lot.setAddress(newAddress);
        lot.setCity(newCity);
        lot.setDistrict(newDistrict);
        lot.setState(newState);
        lot.setLatitude(request.latitude());
        lot.setLongitude(request.longitude());
        lot.setNotes(newNotes);
        if (materialChanged) {
            item.setMaterial(material);
            item.setVerified(true);
            item.setVerifiedBy(phone);
            item.setVerifiedAt(Instant.now());
        }
        lot.setEditVersion(lot.getEditVersion() + 1);
        Lot saved = lotRepository.save(lot);

        if (materialChanged) {
            aiPredictionService.recordHumanCorrection(item, material.getName(), phone);
        }

        LotEditHistory history = new LotEditHistory();
        history.setLot(saved);
        history.setActorAccountId(accountId);
        history.setActorPhone(phone);
        history.setActorRole("COLLECTOR");
        history.setReason(newReason);
        history.setBeforeValues(writeSnapshot(before));
        history.setAfterValues(writeSnapshot(after));
        history.setRequestId(request.requestId());
        editHistoryRepository.save(history);

        recordEvent(saved, LotStatus.SYNCED, "Collector edited the lot details", "COLLECTOR");
        auditService.record("LOT_EDITED", "lot", lot.getId(),
                "lot=" + lot.getId() + " fields=" + String.join(",", changedFields(before, after))
                        + " request=" + request.requestId());
        return detail(saved);
    }

    private String editBlockReason(Lot lot) {
        if (lot.getStatus() != LotStatus.SYNCED) {
            return "STATUS_LOCKED";
        }
        if (lot.getSelectedRecycler() != null
                || offerRepository.existsByLotId(lot.getId())
                || lotEventRepository.existsByLotIdAndStatusNot(lot.getId(), "SYNCED")
                || handoverRepository.existsByLotId(lot.getId())
                || ledgerEntryRepository.existsByLotId(lot.getId())
                || paymentRepository.existsForLot(lot.getId())) {
            return "ACTIVITY_LOCKED";
        }
        if (lot.getItems().size() != 1) {
            return "MULTI_ITEM_UNSUPPORTED";
        }
        return null;
    }

    private String editBlockMessage(String reason) {
        return switch (reason) {
            case "STATUS_LOCKED" ->
                    "Only a synced lot can be edited. This lot is already in another status.";
            case "MULTI_ITEM_UNSUPPORTED" ->
                    "This lot has more than one material item and cannot be edited here.";
            default ->
                    "This lot can no longer be edited because it has recycler or financial activity.";
        };
    }

    private Map<String, Object> snapshot(LotItem item, Material material, BigDecimal weight,
                                         String city, String district, String state, String address,
                                         BigDecimal latitude, BigDecimal longitude, String notes) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("materialId", material.getId());
        values.put("materialCode", material.getCode());
        values.put("materialName", material.getName());
        values.put("estimatedWeightKg", weight);
        values.put("city", city);
        values.put("district", district);
        values.put("state", state);
        values.put("address", address);
        values.put("latitude", latitude);
        values.put("longitude", longitude);
        values.put("notes", notes);
        return values;
    }

    private String writeSnapshot(Map<String, Object> values) {
        try {
            return objectMapper.writeValueAsString(values);
        } catch (Exception ex) {
            throw new IllegalStateException("Could not store lot edit history", ex);
        }
    }

    private Map<String, Object> parseSnapshot(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<LinkedHashMap<String, Object>>() {
            });
        } catch (Exception ex) {
            throw new IllegalStateException("Could not read lot edit history", ex);
        }
    }

    private boolean sameSnapshotValue(Object stored, Object proposed) {
        if (stored == null || proposed == null) {
            return stored == null && proposed == null;
        }
        if (stored instanceof Number || proposed instanceof Number) {
            try {
                return new BigDecimal(String.valueOf(stored))
                        .compareTo(new BigDecimal(String.valueOf(proposed))) == 0;
            } catch (NumberFormatException ex) {
                return false;
            }
        }
        return String.valueOf(stored).equals(String.valueOf(proposed));
    }

    private List<String> changedFields(Map<String, Object> before, Map<String, Object> after) {
        List<String> changed = new ArrayList<>();
        for (String key : after.keySet()) {
            if (key.equals("materialName")) {
                continue;
            }
            if (!sameSnapshotValue(before.get(key), after.get(key))) {
                changed.add(key);
            }
        }
        return changed;
    }

    private LotDtos.EditHistoryView toEditHistoryView(LotEditHistory history) {
        return new LotDtos.EditHistoryView(
                history.getId(),
                history.getActorRole(),
                history.getActorPhone(),
                history.getReason(),
                parseSnapshot(history.getBeforeValues()),
                parseSnapshot(history.getAfterValues()),
                history.getCreatedAt());
    }

    // ------------------------------------------------------------------
    // recycler selection
    // ------------------------------------------------------------------

    @Transactional
    public LotDtos.LotDetail selectRecycler(Long lotId, Long recyclerId, Long collectorId) {
        Lot lot = lotRepository.findByIdForUpdate(lotId)
                .orElseThrow(() -> ApiException.notFound("Lot not found"));
        if (!lot.getCollector().getId().equals(collectorId)) {
            throw ApiException.notFound("Lot not found");
        }
        if (!lot.getStatus().canMoveTo(LotStatus.MATCHED)) {
            throw ApiException.conflict("This lot cannot select a recycler in status " + lot.getStatus() + ".");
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
        Lot lot = lotRepository.findByIdForUpdate(lotId)
                .orElseThrow(() -> ApiException.notFound("Lot not found"));
        if (!lot.getCollector().getId().equals(collectorId)) {
            throw ApiException.notFound("Lot not found");
        }
        if (!lot.getStatus().canMoveTo(LotStatus.SYNCED)) {
            throw ApiException.conflict("Only a lot waiting for the recycler can be changed.");
        }
        if (handoverRepository.findByLotId(lotId).isPresent()) {
            throw ApiException.conflict("This lot already has a handover record and cannot be changed.");
        }
        lot.setSelectedRecycler(null);
        lot.setStatus(LotStatus.SYNCED);
        Lot saved = lotRepository.save(lot);

        // An offer belongs to the cancelled selection. Close it so no stale
        // PENDING or ACCEPTED offer survives the cancellation.
        for (RecyclerOffer offer : offerRepository.findByLotIdOrderByCreatedAtDesc(lotId)) {
            if (offer.getStatus() != OfferStatus.REJECTED) {
                offer.setStatus(OfferStatus.REJECTED);
                offerRepository.save(offer);
            }
        }

        recordEvent(saved, LotStatus.SYNCED, "Collector changed the recycler", "COLLECTOR");
        return detail(saved);
    }

    // ------------------------------------------------------------------
    // mapping helpers
    // ------------------------------------------------------------------

    /**
     * Runs model inference after the creating transaction commits.
     *
     * <p>The model is a suggestion only. A failure is caught here, so a slow or
     * broken inference service can never fail lot creation. Offline lots take
     * the same path after they synchronise.</p>
     */
    private void scheduleInference(Lot lot) {
        if (lot.getItems().isEmpty()) {
            return;
        }
        LotItem item = lot.getItems().get(0);
        String path = item.getPhotoPath() != null ? item.getPhotoPath() : lot.getPhotoPath();
        if (path == null || item.getId() == null) {
            return;
        }
        Long itemId = item.getId();
        Runnable task = () -> {
            try {
                // Always call inferForItem: when inference is unavailable it
                // records AI_INFERENCE_FAILED, stores no prediction, and never
                // changes the lot creation result.
                aiPredictionService.inferForItem(itemId, path);
            } catch (RuntimeException ignored) {
                // Inference is optional. The lot stays valid.
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    task.run();
                }
            });
        } else {
            task.run();
        }
    }

    /**
     * Attaches the uploaded photo to the saved lot. The photo must be owned by
     * the authenticated account and must not be used by another lot.
     */
    private Lot attachPhoto(Long accountId, String requestedPath, Lot lot) {
        String photo = mediaService.attachToLot(accountId, requestedPath, lot);
        if (photo == null) {
            return lot;
        }
        lot.setPhotoPath(photo);
        for (LotItem item : lot.getItems()) {
            item.setPhotoPath(photo);
        }
        return lotRepository.save(lot);
    }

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
                mediaUrlService.sign(lot.getPhotoPath(), lot.getId()),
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
                        mediaUrlService.sign(
                                item.getPhotoPath() != null ? item.getPhotoPath() : lot.getPhotoPath(),
                                lot.getId()),
                        item.getEstimatedWeightKg(),
                        item.getPredictedLabel(),
                        item.getPredictedConfidence(),
                        item.isVerified()))
                .toList();

        LotDtos.RecyclerBrief recyclerBrief = null;
        if (lot.getSelectedRecycler() != null) {
            Recycler r = lot.getSelectedRecycler();
            recyclerBrief = new LotDtos.RecyclerBrief(
                    r.getId(), r.getName(), r.getCity(), r.getPhone(),
                    r.getAuthorizationNo(), r.getReliability());
        }

        LotDtos.HandoverView handoverView = handoverRepository.findByLotId(lot.getId())
                .map(handoverService::toHandoverView)
                .orElse(null);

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

        String blockReason = editBlockReason(lot);
        List<LotDtos.EditHistoryView> editHistory = editHistoryRepository
                .findByLotIdOrderByCreatedAtDescIdDesc(lot.getId()).stream()
                .map(this::toEditHistoryView)
                .toList();

        return new LotDtos.LotDetail(
                lot.getId(),
                lot.getClientUuid().toString(),
                lot.getStatus().name(),
                lot.getCollector().getName(),
                lot.getCollector().getPhone(),
                lot.getCity(),
                lot.getDistrict(),
                lot.getState(),
                lot.getAddress(),
                lot.getLatitude(),
                lot.getLongitude(),
                lot.getNotes(),
                lot.getEstimatedWeightKg(),
                mediaUrlService.sign(lot.getPhotoPath(), lot.getId()),
                lot.getCreatedAt(),
                lot.getUpdatedAt(),
                items,
                recyclerBrief,
                handoverView,
                offers,
                journeyOf(lot),
                priceEstimate,
                blockReason == null,
                blockReason,
                lot.getEditVersion(),
                editHistory);
    }

    public List<LotDtos.JourneyView> journeyOf(Lot lot) {
        return lotEventRepository.findByLotIdOrderByCreatedAtAsc(lot.getId()).stream()
                .map(event -> new LotDtos.JourneyView(
                        event.getId(), event.getStatus(), event.getNote(), event.getActorRole(),
                        event.getCreatedAt()))
                .toList();
    }

    public void recordEvent(Lot lot, LotStatus status, String note, String actorRole) {
        var event = new com.circularchain.entity.LotEvent();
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

    private String trim(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}

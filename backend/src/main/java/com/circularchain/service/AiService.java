package com.circularchain.service;

import com.circularchain.ai.InferenceResult;
import com.circularchain.ai.LotImageInference;
import com.circularchain.config.CircularChainProperties;
import com.circularchain.dto.AiDtos;
import com.circularchain.entity.AiPrediction;
import com.circularchain.entity.Lot;
import com.circularchain.entity.LotItem;
import com.circularchain.entity.Material;
import com.circularchain.exception.ApiException;
import com.circularchain.repository.AiPredictionRepository;
import com.circularchain.repository.AuditEventRepository;
import com.circularchain.repository.LotItemRepository;
import com.circularchain.repository.LotRepository;
import com.circularchain.repository.MaterialRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Read and preview operations for material intelligence.
 *
 * <p>The browser sends an image only. It never sends a label that is stored as
 * a server prediction. A preview is not saved; it disappears when the screen
 * closes. A human confirmation is still required before a lot exists.</p>
 */
@Service
public class AiService {

    private static final Set<String> ALLOWED_TYPES =
            Set.of("image/jpeg", "image/jpg", "image/png");

    private final LotImageInference inference;
    private final CircularChainProperties properties;
    private final MaterialRepository materialRepository;
    private final LotRepository lotRepository;
    private final LotItemRepository lotItemRepository;
    private final AiPredictionRepository predictionRepository;
    private final AiPredictionService predictionService;
    private final AuditEventRepository auditEventRepository;

    public AiService(LotImageInference inference,
                     CircularChainProperties properties,
                     MaterialRepository materialRepository,
                     LotRepository lotRepository,
                     LotItemRepository lotItemRepository,
                     AiPredictionRepository predictionRepository,
                     AiPredictionService predictionService,
                     AuditEventRepository auditEventRepository) {
        this.inference = inference;
        this.properties = properties;
        this.materialRepository = materialRepository;
        this.lotRepository = lotRepository;
        this.lotItemRepository = lotItemRepository;
        this.predictionRepository = predictionRepository;
        this.predictionService = predictionService;
        this.auditEventRepository = auditEventRepository;
    }

    // ------------------------------------------------------------------
    // status and preview
    // ------------------------------------------------------------------

    public AiDtos.AiStatusResponse status() {
        boolean available = inference.available();
        return new AiDtos.AiStatusResponse(
                available,
                properties.getAi().getModelName(),
                properties.getAi().getModelVersion(),
                available
                        ? "The material model is ready. Results are suggestions, not confirmations."
                        : "The material model is not available. Please choose the material yourself.");
    }

    public AiDtos.ClassifyResponse classify(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("Please choose a photo to classify.");
        }
        if (file.getSize() > properties.getUpload().getMaxBytes()) {
            throw ApiException.badRequest("The image is too large. Maximum size is 5 MB.");
        }
        String type = file.getContentType() == null
                ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        if (!ALLOWED_TYPES.contains(type)) {
            throw ApiException.badRequest("Only JPEG or PNG photos can be classified.");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw ApiException.badRequest("The photo could not be read.");
        }
        String filename = file.getOriginalFilename() == null ? "photo.jpg" : file.getOriginalFilename();
        InferenceResult result = inference.predictBytes(bytes, filename);

        Material material = result.label() == null ? null
                : materialRepository.findByCode(result.label()).filter(Material::isActive).orElse(null);

        List<AiDtos.Candidate> candidates = List.of();
        return new AiDtos.ClassifyResponse(
                inference.available(),
                result.status().name(),
                material == null ? null : material.getId(),
                result.label(),
                material == null ? null : material.getName(),
                result.confidence(),
                null,
                null,
                candidates,
                result.modelName(),
                result.modelVersion(),
                result.inferenceId(),
                humanMessage(result));
    }

    // ------------------------------------------------------------------
    // lot-level views
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public AiDtos.LotAiResponse lotAi(Long lotId, Long collectorId) {
        Lot lot = ownedLot(lotId, collectorId);
        List<AiDtos.ItemAiView> items = lot.getItems().stream()
                .map(this::itemView)
                .toList();
        return new AiDtos.LotAiResponse(lot.getId(), inference.available(),
                properties.getAi().getModelVersion(), items);
    }

    /**
     * Re-runs inference for one item on explicit request. The result is still a
     * suggestion. The confirmed material is never touched.
     */
    @Transactional
    public AiDtos.LotAiResponse trigger(Long lotId, Long itemId, Long collectorId) {
        Lot lot = ownedLot(lotId, collectorId);
        LotItem item = lot.getItems().stream()
                .filter(candidate -> candidate.getId().equals(itemId))
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("Lot item not found"));
        if (item.getPhotoPath() == null && lot.getPhotoPath() == null) {
            throw ApiException.badRequest("Add a photo to this lot before asking the model.");
        }
        String path = item.getPhotoPath() != null ? item.getPhotoPath() : lot.getPhotoPath();
        predictionService.inferForItem(itemId, path);
        return lotAi(lotId, collectorId);
    }

    /**
     * Evaluation-ready rows: original prediction beside the human-confirmed
     * material. No image is exported and no correction is labelled as truth.
     */
    @Transactional(readOnly = true)
    public AiDtos.EvaluationResponse evaluation(int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = size <= 0 ? 20 : Math.min(size, 100);
        var predictions = predictionRepository.findBySourceOrderByCreatedAtDesc(
                "SERVER_MODEL", PageRequest.of(safePage, safeSize));
        List<AiDtos.EvaluationRecord> records = predictions.getContent().stream()
                .map(prediction -> {
                    var item = prediction.getLotItemId() == null ? null
                            : lotItemRepository.findById(prediction.getLotItemId()).orElse(null);
                    Material material = item == null ? null : item.getMaterial();
                    return new AiDtos.EvaluationRecord(
                            prediction.getId(),
                            prediction.getLotItemId(),
                            prediction.getLabel(),
                            prediction.getConfidence(),
                            prediction.getModelVersion(),
                            prediction.getInferenceId(),
                            prediction.getStatus().name(),
                            material == null ? null : material.getCode(),
                            material == null ? null : material.getName(),
                            item != null && item.isVerified(),
                            item == null ? null : item.getVerifiedAt(),
                            prediction.getCreatedAt());
                })
                .toList();
        return new AiDtos.EvaluationResponse(
                safePage, safeSize, predictionRepository.countBySource("SERVER_MODEL"), records,
                List.of(
                        "Only stored rows are shown. No accuracy is calculated here.",
                        "A human correction is evidence, not a verified ground-truth label.",
                        "Production photos are not included in this report."));
    }

    // ------------------------------------------------------------------
    // admin overview
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public AiDtos.AdminAiOverview adminOverview() {
        long server = predictionRepository.countBySource("SERVER_MODEL");
        long client = predictionRepository.countBySource("CLIENT_SUGGESTION");
        long corrections = predictionRepository.countBySource("HUMAN_CORRECTION");
        long failures = auditEventRepository.countByActionIn(List.of(
                AiPredictionService.ACTION_FAILED,
                AiPredictionService.ACTION_TIMEOUT,
                AiPredictionService.ACTION_INVALID));
        long unsupported = auditEventRepository.countByAction(AiPredictionService.ACTION_UNSUPPORTED);

        List<AiDtos.ModelVersionCount> versions = predictionRepository.countByModelVersion()
                .stream()
                .map(row -> new AiDtos.ModelVersionCount(
                        row[0] == null ? "unknown" : row[0].toString(),
                        ((Number) row[1]).longValue()))
                .toList();
        List<AiDtos.LabelCount> labels = predictionRepository
                .countByLabel(com.circularchain.entity.PredictionStatus.CORRECTED)
                .stream()
                .map(row -> new AiDtos.LabelCount(
                        row[0] == null ? "unknown" : row[0].toString(),
                        ((Number) row[1]).longValue()))
                .toList();

        return new AiDtos.AdminAiOverview(
                server + client + corrections,
                server,
                client,
                corrections,
                predictionRepository.countByStatus(
                        com.circularchain.entity.PredictionStatus.NEEDS_REVIEW),
                predictionRepository.countByStatus(
                        com.circularchain.entity.PredictionStatus.ACCEPTED),
                predictionRepository.countByStatus(
                        com.circularchain.entity.PredictionStatus.REJECTED),
                predictionRepository.countByStatus(
                        com.circularchain.entity.PredictionStatus.CORRECTED),
                unsupported,
                failures,
                predictionRepository.countItemsWithServerPrediction(),
                predictionRepository.lastPredictionAt(),
                inference.available(),
                properties.getAi().getModelName(),
                properties.getAi().getModelVersion(),
                versions,
                labels,
                List.of(
                        "Counts come from stored rows and audit events only.",
                        "No accuracy or performance metric is shown because no evaluation was run here.",
                        "A human correction is evidence, not a verified ground-truth label."));
    }

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------

    private AiDtos.ItemAiView itemView(LotItem item) {
        Material confirmed = item.getMaterial();
        AiPrediction prediction = predictionRepository
                .findTopByLotItemIdAndSourceOrderByCreatedAtDesc(item.getId(), "SERVER_MODEL")
                .orElse(null);
        Material suggested = prediction == null || prediction.getLabel() == null ? null
                : materialRepository.findByCode(prediction.getLabel()).orElse(null);
        String status = prediction == null ? "NONE" : prediction.getStatus().name();
        return new AiDtos.ItemAiView(
                item.getId(),
                confirmed == null ? null : confirmed.getCode(),
                confirmed == null ? null : confirmed.getName(),
                item.isVerified(),
                status,
                prediction == null ? null : prediction.getLabel(),
                suggested == null ? null : suggested.getId(),
                suggested == null ? null : suggested.getName(),
                prediction == null ? null : prediction.getConfidence(),
                null,
                null,
                prediction == null ? null : prediction.getModelName(),
                prediction == null ? null : prediction.getModelVersion(),
                prediction == null ? null : prediction.getInferenceId(),
                prediction == null ? null : prediction.getCreatedAt(),
                predictionMessage(prediction));
    }

    private String predictionMessage(AiPrediction prediction) {
        if (prediction == null) {
            return "No suggestion was stored for this item yet.";
        }
        return switch (prediction.getStatus()) {
            case NEEDS_REVIEW -> prediction.getLabel() == null
                    ? "The model was not confident. Please choose the material yourself."
                    : "Please review this suggestion before you confirm it.";
            case ACCEPTED -> "A human confirmed this suggestion.";
            case REJECTED -> "A human rejected this suggestion.";
            case CORRECTED -> "A human corrected the suggestion.";
            case SUGGESTED -> "This is a suggestion only. Please confirm or correct it.";
        };
    }

    private String humanMessage(InferenceResult result) {
        return switch (result.status()) {
            case OK -> "Suggestion only. Please confirm or correct the material.";
            case UNCERTAIN -> result.message() == null
                    ? "The model is not confident. Please choose the material yourself."
                    : result.message();
            case UNSUPPORTED_CATEGORY -> result.message() == null
                    ? "This category is not supported by the model. Please choose it yourself."
                    : result.message();
            case UNAVAILABLE -> "The material model is not available. Please choose the material yourself.";
            case TIMEOUT -> "The model did not answer in time. Please choose the material yourself.";
            case INVALID -> "The model could not read this photo. Please choose the material yourself.";
        };
    }

    private Lot ownedLot(Long lotId, Long collectorId) {
        Lot lot = lotRepository.findById(lotId)
                .orElseThrow(() -> ApiException.notFound("Lot not found"));
        if (!lot.getCollector().getId().equals(collectorId)) {
            throw ApiException.notFound("Lot not found");
        }
        return lot;
    }
}

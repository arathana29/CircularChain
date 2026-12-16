package com.circularchain.service;

import com.circularchain.ai.InferenceResult;
import com.circularchain.ai.InferenceStatus;
import com.circularchain.ai.LotImageInference;
import com.circularchain.config.CircularChainProperties;
import com.circularchain.entity.AiPrediction;
import com.circularchain.entity.LotItem;
import com.circularchain.entity.PredictionStatus;
import com.circularchain.repository.AiPredictionRepository;
import com.circularchain.repository.LotItemRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Stores prediction history and human decisions.
 *
 * <p>Rules enforced here, not in the UI:</p>
 * <ul>
 *   <li>A label sent by the phone is stored as {@code CLIENT_SUGGESTION} and
 *       can never become an authoritative prediction.</li>
 *   <li>Only a {@link LotImageInference} result may be stored as
 *       {@code SERVER_MODEL}.</li>
 *   <li>History is append-only; a correction adds a row and changes a status,
 *       it never rewrites the original prediction.</li>
 *   <li>A deterministic inference id prevents a duplicate row when an upload
 *       or prediction request is retried.</li>
 *   <li>An unavailable or failed inference is audited but never blocks lot
 *       creation, and never creates a fake prediction.</li>
 * </ul>
 */
@Service
public class AiPredictionService {

    private static final Logger log = LoggerFactory.getLogger(AiPredictionService.class);

    public static final String ACTION_FAILED = "AI_INFERENCE_FAILED";
    public static final String ACTION_TIMEOUT = "AI_INFERENCE_TIMEOUT";
    public static final String ACTION_INVALID = "AI_INFERENCE_INVALID";
    public static final String ACTION_UNSUPPORTED = "AI_UNSUPPORTED_CATEGORY";

    private final AiPredictionRepository repository;
    private final LotItemRepository lotItemRepository;
    private final LotImageInference inference;
    private final CircularChainProperties properties;
    private final AuditService auditService;

    public AiPredictionService(AiPredictionRepository repository,
                               LotItemRepository lotItemRepository,
                               LotImageInference inference,
                               CircularChainProperties properties,
                               AuditService auditService) {
        this.repository = repository;
        this.lotItemRepository = lotItemRepository;
        this.inference = inference;
        this.properties = properties;
        this.auditService = auditService;
    }

    public boolean serverInferenceAvailable() {
        return inference.available();
    }

    /** Records a label supplied by the client app. Never authoritative. */
    @Transactional
    public void recordClientSuggestion(LotItem item, String label, BigDecimal confidence) {
        if (label == null || label.isBlank()) {
            return;
        }
        AiPrediction prediction = new AiPrediction();
        prediction.setLotItemId(item.getId());
        prediction.setLabel(label.length() > 40 ? label.substring(0, 40) : label);
        prediction.setConfidence(normaliseConfidence(confidence));
        prediction.setModelName("collector-app-heuristic");
        prediction.setModelVersion("client");
        prediction.setSource("CLIENT_SUGGESTION");
        prediction.setStatus(PredictionStatus.SUGGESTED);
        repository.save(prediction);
    }

    /**
     * Ask the configured model service. Returns an empty optional when no
     * usable label was produced.
     */
    @Transactional
    public Optional<AiPrediction> runServerInference(LotItem item, String imagePath) {
        if (!inference.available()) {
            // Record the failed attempt for the admin view, but never invent a
            // prediction and never throw: lot creation has already succeeded.
            auditService.record(ACTION_FAILED, "lot_item", item.getId(),
                    "lot=" + (item.getLot() == null ? null : item.getLot().getId())
                            + ";reason=inference_unavailable");
            return Optional.empty();
        }
        InferenceResult result = inference.predict(item, imagePath);

        if (result.inferenceId() != null) {
            Optional<AiPrediction> existing = repository.findByInferenceId(result.inferenceId());
            if (existing.isPresent()) {
                return existing.get().getStatus() == PredictionStatus.NEEDS_REVIEW
                        || existing.get().getLabel() == null
                        ? Optional.empty() : existing;
            }
        }

        if (result.status() == InferenceStatus.OK && result.hasPrediction()) {
            AiPrediction prediction = basePrediction(item, result);
            prediction.setLabel(result.label());
            prediction.setConfidence(normaliseConfidence(result.confidence()));
            prediction.setStatus(reviewStatus(result.confidence()));
            AiPrediction saved = repository.save(prediction);
            markSuggestionOnItem(item.getId(), result.label(), result.confidence());
            return Optional.of(saved);
        }

        switch (result.status()) {
            case UNCERTAIN -> {
                AiPrediction prediction = basePrediction(item, result);
                prediction.setStatus(PredictionStatus.NEEDS_REVIEW);
                repository.save(prediction);
            }
            case UNSUPPORTED_CATEGORY -> auditService.record(
                    ACTION_UNSUPPORTED, "lot_item", item.getId(),
                    "lot=" + (item.getLot() == null ? null : item.getLot().getId())
                            + ";model=" + (result.modelVersion() == null
                                    ? properties.getAi().getModelVersion() : result.modelVersion())
                            + ";reason=" + summarise(result.message()));
            case TIMEOUT -> auditService.record(ACTION_TIMEOUT, "lot_item", item.getId(), null);
            case INVALID -> auditService.record(ACTION_INVALID, "lot_item", item.getId(), null);
            default -> auditService.record(ACTION_FAILED, "lot_item", item.getId(), null);
        }
        return Optional.empty();
    }

    /**
     * Runs inference for one stored item in its own transaction. Called after
     * the creating transaction commits, so a slow model never delays or breaks
     * lot creation.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void inferForItem(Long itemId, String imagePath) {
        LotItem item = lotItemRepository.findById(itemId).orElse(null);
        if (item == null || item.isVerified() || imagePath == null) {
            return;
        }
        try {
            runServerInference(item, imagePath);
        } catch (RuntimeException ex) {
            log.warn("Inference failed for item {}: {}", itemId, ex.getClass().getSimpleName());
            try {
                auditService.record(ACTION_FAILED, "lot_item", itemId, null);
            } catch (RuntimeException ignored) {
                // Never let bookkeeping break the caller.
            }
        }
    }

    /** Short, non-personal audit text. Never includes image data. */
    private String summarise(String message) {
        if (message == null || message.isBlank()) {
            return "unsupported_material";
        }
        String single = message.replaceAll("[\\r\\n]+", " ").trim();
        return single.length() > 120 ? single.substring(0, 120) : single;
    }

    private AiPrediction basePrediction(LotItem item, InferenceResult result) {
        AiPrediction prediction = new AiPrediction();
        prediction.setLotItemId(item.getId());
        prediction.setModelName(result.modelName() == null
                ? properties.getAi().getModelName() : result.modelName());
        prediction.setModelVersion(result.modelVersion() == null
                ? properties.getAi().getModelVersion() : result.modelVersion());
        prediction.setInferenceId(result.inferenceId());
        prediction.setSource("SERVER_MODEL");
        return prediction;
    }

    /** Copies a successful label onto the item for the existing lot screens. */
    private void markSuggestionOnItem(Long itemId, String label, BigDecimal confidence) {
        lotItemRepository.findById(itemId).ifPresent(item -> {
            if (item.isVerified()) {
                return;
            }
            item.setPredictedLabel(label);
            item.setPredictedConfidence(normaliseConfidence(confidence));
            lotItemRepository.save(item);
        });
    }

    /**
     * Stores a human correction as a new history row.
     *
     * <p>The row is not a model output: it is the human decision that overrides
     * a suggestion, kept so a future model can be scored against real outcomes.
     * A human correction never comes from the client app.</p>
     */
    @Transactional
    public void recordHumanCorrection(LotItem item, String label, String reviewedBy) {
        AiPrediction correction = new AiPrediction();
        correction.setLotItemId(item.getId());
        correction.setLabel(label == null || label.length() <= 40 ? label
                : label.substring(0, 40));
        correction.setModelName("human-review");
        correction.setModelVersion("manual");
        correction.setSource("HUMAN_CORRECTION");
        correction.setStatus(PredictionStatus.CORRECTED);
        correction.setReviewedBy(reviewedBy);
        correction.setReviewedAt(Instant.now());
        repository.save(correction);
    }

    /** Records that a human accepted or rejected the latest prediction. */
    @Transactional
    public void recordHumanDecision(Long lotItemId, boolean accepted, String reviewedBy) {
        repository.findTopByLotItemIdAndSourceOrderByCreatedAtDesc(lotItemId, "SERVER_MODEL")
                .ifPresent(prediction -> {
                    prediction.setStatus(accepted ? PredictionStatus.ACCEPTED : PredictionStatus.REJECTED);
                    prediction.setReviewedBy(reviewedBy);
                    prediction.setReviewedAt(Instant.now());
                    repository.save(prediction);
                });
    }

    public List<AiPrediction> history(Long lotItemId) {
        return repository.findByLotItemIdOrderByCreatedAtDesc(lotItemId);
    }

    public Optional<AiPrediction> latest(Long lotItemId) {
        return repository.findTopByLotItemIdAndSourceOrderByCreatedAtDesc(lotItemId, "SERVER_MODEL");
    }

    /**
     * A high-confidence server prediction may skip manual review, but a human
     * confirmation is always recorded separately. Low confidence needs review.
     */
    private PredictionStatus reviewStatus(BigDecimal confidence) {
        if (confidence == null) {
            return PredictionStatus.NEEDS_REVIEW;
        }
        if (confidence.compareTo(properties.getAi().getAutoAcceptConfidence()) >= 0) {
            return PredictionStatus.SUGGESTED;
        }
        if (confidence.compareTo(properties.getAi().getReviewConfidenceThreshold()) < 0) {
            return PredictionStatus.NEEDS_REVIEW;
        }
        return PredictionStatus.SUGGESTED;
    }

    private BigDecimal normaliseConfidence(BigDecimal confidence) {
        if (confidence == null) {
            return null;
        }
        BigDecimal value = confidence;
        if (value.compareTo(BigDecimal.ONE) > 0 && value.compareTo(BigDecimal.valueOf(100)) <= 0) {
            value = value.divide(BigDecimal.valueOf(100), 4, java.math.RoundingMode.HALF_UP);
        }
        if (value.compareTo(BigDecimal.ZERO) < 0) {
            value = BigDecimal.ZERO;
        }
        if (value.compareTo(BigDecimal.ONE) > 0) {
            value = BigDecimal.ONE;
        }
        return value.setScale(4, java.math.RoundingMode.HALF_UP);
    }
}

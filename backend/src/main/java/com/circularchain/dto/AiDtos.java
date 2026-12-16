package com.circularchain.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class AiDtos {

    private AiDtos() {
    }

    public record Candidate(String materialCode, BigDecimal confidence) {
    }

    public record AiStatusResponse(
            boolean available,
            String modelName,
            String modelVersion,
            String message
    ) {
    }

    /** Result of a preview classification. Nothing is stored as history. */
    public record ClassifyResponse(
            boolean available,
            String status,
            Long materialId,
            String materialCode,
            String materialName,
            BigDecimal confidence,
            String candidateCode,
            BigDecimal candidateConfidence,
            List<Candidate> candidates,
            String modelName,
            String modelVersion,
            String inferenceId,
            String message
    ) {
    }

    public record ItemAiView(
            Long itemId,
            String confirmedMaterialCode,
            String confirmedMaterialName,
            boolean verified,
            String status,
            String suggestedMaterialCode,
            Long suggestedMaterialId,
            String suggestedMaterialName,
            BigDecimal confidence,
            String candidateCode,
            BigDecimal candidateConfidence,
            String modelName,
            String modelVersion,
            String inferenceId,
            Instant createdAt,
            String message
    ) {
    }

    public record LotAiResponse(
            Long lotId,
            boolean available,
            String modelVersion,
            List<ItemAiView> items
    ) {
    }

    /**
     * One evaluation row. The human-confirmed material is shown beside the
     * original prediction. A correction is evidence, not verified truth.
     */
    public record EvaluationRecord(
            Long predictionId,
            Long itemId,
            String predictedLabel,
            BigDecimal confidence,
            String modelVersion,
            String inferenceId,
            String status,
            String confirmedMaterialCode,
            String confirmedMaterialName,
            boolean humanVerified,
            Instant verifiedAt,
            Instant createdAt
    ) {
    }

    public record EvaluationResponse(
            int page,
            int size,
            long totalServerPredictions,
            List<EvaluationRecord> records,
            List<String> notes
    ) {
    }

    public record ModelVersionCount(String modelVersion, long count) {
    }

    public record LabelCount(String label, long count) {
    }

    public record AdminAiOverview(
            long totalPredictions,
            long serverModelPredictions,
            long clientSuggestions,
            long humanCorrections,
            long uncertainPredictions,
            long acceptedPredictions,
            long rejectedPredictions,
            long correctedPredictions,
            long unsupportedCategories,
            long inferenceFailures,
            long itemsWithServerPrediction,
            Instant lastPredictionAt,
            boolean serviceAvailable,
            String activeModelName,
            String activeModelVersion,
            List<ModelVersionCount> modelVersions,
            List<LabelCount> labelDistribution,
            List<String> notes
    ) {
    }
}

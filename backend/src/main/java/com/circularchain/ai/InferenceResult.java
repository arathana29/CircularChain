package com.circularchain.ai;

import java.math.BigDecimal;

/**
 * Result of one server-side model run.
 *
 * <p>A label is present only when {@link #status()} is {@link InferenceStatus#OK}.
 * Every other status explains why no authoritative suggestion exists. The
 * model name and version are recorded with the prediction so history stays
 * traceable after a model update or rollback.</p>
 */
public record InferenceResult(
        String label,
        BigDecimal confidence,
        String inferenceId,
        String modelName,
        String modelVersion,
        InferenceStatus status,
        String message
) {
    public static InferenceResult unavailable() {
        return of(InferenceStatus.UNAVAILABLE, "The material model is not available.");
    }

    public static InferenceResult of(InferenceStatus status, String message) {
        return new InferenceResult(null, null, null, null, null, status, message);
    }

    public boolean hasPrediction() {
        return status == InferenceStatus.OK && label != null && !label.isBlank();
    }

    public boolean isFailure() {
        return status == InferenceStatus.UNAVAILABLE
                || status == InferenceStatus.TIMEOUT
                || status == InferenceStatus.INVALID;
    }
}

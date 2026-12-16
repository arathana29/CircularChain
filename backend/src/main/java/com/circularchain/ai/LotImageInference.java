package com.circularchain.ai;

import com.circularchain.entity.LotItem;

/**
 * Boundary for server-side material identification.
 *
 * <p>Implementations never invent a result. When no model is configured the
 * application still creates lots and asks a human to choose the material.</p>
 */
public interface LotImageInference {

    /** @return true only when a real model is reachable and ready. */
    boolean available();

    /**
     * Runs inference for one lot item. Must never throw for a normal
     * "model unavailable" case; return an unavailable result instead.
     */
    InferenceResult predict(LotItem item, String imagePath);

    /**
     * Inference for an image that is not attached to a lot yet (preview).
     * Default: unavailable, so a third-party implementation stays valid.
     */
    default InferenceResult predictBytes(byte[] data, String filename) {
        return InferenceResult.unavailable();
    }
}

package com.circularchain.ai;

import com.circularchain.config.CircularChainProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Honest fallback: no model is configured.
 *
 * <p>The application keeps working. Every call reports "unavailable" and the
 * UI says so. No label or confidence is invented.</p>
 */
public class UnavailableLotImageInference implements LotImageInference {

    private static final Logger log = LoggerFactory.getLogger(UnavailableLotImageInference.class);

    public UnavailableLotImageInference(CircularChainProperties properties) {
        if (properties.getAi().isEnabled()) {
            log.warn("AI_ENABLED is true but the inference service URL or model is missing. "
                    + "Predictions stay disabled.");
        } else {
            log.info("Server-side material inference is not configured. Predictions are disabled.");
        }
    }

    @Override
    public boolean available() {
        return false;
    }

    @Override
    public InferenceResult predict(com.circularchain.entity.LotItem item, String imagePath) {
        return InferenceResult.unavailable();
    }
}

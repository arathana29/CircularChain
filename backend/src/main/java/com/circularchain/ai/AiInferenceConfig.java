package com.circularchain.ai;

import com.circularchain.config.CircularChainProperties;
import com.circularchain.storage.StorageService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Chooses exactly one {@link LotImageInference} implementation.
 *
 * <p>{@code AI_ENABLED=true} selects the HTTP adapter. Anything else selects the
 * unavailable fallback. Both are real beans, so the rest of the application
 * does not know which one is active.</p>
 */
@Configuration
public class AiInferenceConfig {

    @Bean
    @ConditionalOnProperty(prefix = "circularchain.ai", name = "enabled", havingValue = "true")
    public LotImageInference httpLotImageInference(CircularChainProperties properties,
                                                   StorageService storageService) {
        return new HttpLotImageInference(properties, storageService);
    }

    @Bean
    @ConditionalOnProperty(prefix = "circularchain.ai", name = "enabled",
            havingValue = "false", matchIfMissing = true)
    public LotImageInference unavailableLotImageInference(CircularChainProperties properties) {
        return new UnavailableLotImageInference(properties);
    }
}

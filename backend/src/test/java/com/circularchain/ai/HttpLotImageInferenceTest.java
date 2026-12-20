package com.circularchain.ai;

import com.circularchain.config.CircularChainProperties;
import com.circularchain.entity.LotItem;
import com.circularchain.storage.StorageService;
import org.junit.jupiter.api.Test;
import org.springframework.web.multipart.MultipartFile;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The adapter must reject anything the Python service did not explicitly
 * produce as a valid, supported, in-range result.
 */
class HttpLotImageInferenceTest {

    private final CircularChainProperties properties = new CircularChainProperties();
    private final StorageService noFiles = new StorageService() {
        @Override
        public StoredFile storeImage(MultipartFile file, String folder, Long ownerAccountId) {
            throw new UnsupportedOperationException("Not used in this unit test");
        }

        @Override
        public byte[] read(String path) {
            return null;
        }

        @Override
        public boolean exists(String path) {
            return false;
        }

        @Override
        public void delete(String path) {
            // no files in this unit test
        }
    };
    private final HttpLotImageInference inference = new HttpLotImageInference(properties, noFiles);

    @Test
    void acceptsAValidPrediction() {
        InferenceResult result = inference.parse(200, """
                {"status":"OK","materialCode":"CABLE","confidence":0.9123,
                 "modelName":"mobilenet_v3_small","modelVersion":"v1",
                 "inferenceId":"abc123","processedAt":"2026-12-10T10:00:00Z"}
                """, "fallback");
        assertThat(result.status()).isEqualTo(InferenceStatus.OK);
        assertThat(result.label()).isEqualTo("CABLE");
        assertThat(result.confidence()).isEqualByComparingTo("0.9123");
        assertThat(result.inferenceId()).isEqualTo("abc123");
        assertThat(result.modelVersion()).isEqualTo("v1");
        assertThat(result.hasPrediction()).isTrue();
    }

    @Test
    void rejectsAnUnknownMaterialCode() {
        InferenceResult result = inference.parse(200, """
                {"status":"OK","materialCode":"GOLD","confidence":0.9,
                 "modelName":"m","modelVersion":"v1","inferenceId":"id"}
                """, "fallback");
        assertThat(result.status()).isEqualTo(InferenceStatus.INVALID);
        assertThat(result.hasPrediction()).isFalse();
    }

    @Test
    void rejectsAnOutOfRangeConfidence() {
        InferenceResult result = inference.parse(200, """
                {"status":"OK","materialCode":"PCB","confidence":1.4,
                 "modelName":"m","modelVersion":"v1","inferenceId":"id"}
                """, "fallback");
        assertThat(result.status()).isEqualTo(InferenceStatus.INVALID);
    }

    @Test
    void rejectsAMissingModelVersion() {
        InferenceResult result = inference.parse(200, """
                {"status":"OK","materialCode":"PCB","confidence":0.9,
                 "modelName":"m","inferenceId":"id"}
                """, "fallback");
        assertThat(result.status()).isEqualTo(InferenceStatus.INVALID);
    }

    @Test
    void rejectsMalformedJson() {
        InferenceResult result = inference.parse(200, "not-json", "fallback");
        assertThat(result.status()).isEqualTo(InferenceStatus.INVALID);
        assertThat(result.inferenceId()).isEqualTo("fallback");
    }

    @Test
    void mapsUncertainWithoutALabel() {
        InferenceResult result = inference.parse(200, """
                {"status":"UNCERTAIN","materialCode":null,"confidence":null,
                 "modelName":"m","modelVersion":"v1","inferenceId":"id"}
                """, "fallback");
        assertThat(result.status()).isEqualTo(InferenceStatus.UNCERTAIN);
        assertThat(result.label()).isNull();
    }

    @Test
    void mapsUnsupportedCategoryWithoutALabel() {
        InferenceResult result = inference.parse(200, """
                {"status":"UNSUPPORTED_CATEGORY","materialCode":null,
                 "candidateCode":"PCB","modelName":"m","modelVersion":"v1",
                 "inferenceId":"id"}
                """, "fallback");
        assertThat(result.status()).isEqualTo(InferenceStatus.UNSUPPORTED_CATEGORY);
        assertThat(result.hasPrediction()).isFalse();
    }

    @Test
    void mapsServiceStatesToFailures() {
        assertThat(inference.parse(503, "{}", "id").status())
                .isEqualTo(InferenceStatus.UNAVAILABLE);
        assertThat(inference.parse(422, "{}", "id").status())
                .isEqualTo(InferenceStatus.INVALID);
        assertThat(inference.parse(500, "{}", "id").status())
                .isEqualTo(InferenceStatus.UNAVAILABLE);
    }

    @Test
    void requestIdIsDeterministicForTheSameItemPhotoAndModel() {
        properties.getAi().setModelVersion("v1");
        LotItem item = new LotItem();
        item.setId(42L);
        String first = inference.deterministicId(item, "lots/2026/12/a.jpg");
        String second = inference.deterministicId(item, "lots/2026/12/a.jpg");
        String other = inference.deterministicId(item, "lots/2026/12/b.jpg");
        assertThat(first).isEqualTo(second);
        assertThat(first).isNotEqualTo(other);
        assertThat(first).hasSize(40);
    }

    @Test
    void unavailableWhenDisabled() {
        properties.getAi().setEnabled(false);
        assertThat(inference.available()).isFalse();
        assertThat(inference.predict(new LotItem(), "lots/a.jpg").status())
                .isEqualTo(InferenceStatus.UNAVAILABLE);
    }
}

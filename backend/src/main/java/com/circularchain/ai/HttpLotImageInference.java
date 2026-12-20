package com.circularchain.ai;

import com.circularchain.config.CircularChainProperties;
import com.circularchain.entity.LotItem;
import com.circularchain.service.MediaUrlService;
import com.circularchain.storage.StorageService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Real adapter for the Python material inference service.
 *
 * <p>Security and correctness rules:</p>
 * <ul>
 *   <li>The stored photo is read on the server. The browser never supplies a
 *       label or a confidence.</li>
 *   <li>The request id is deterministic for one item, photo and model, so an
 *       upload retry cannot create a duplicate prediction row.</li>
 *   <li>Only the six known material codes, a confidence in 0..1 and a non-blank
 *       model version are accepted. Anything else is {@code INVALID}.</li>
 *   <li>Timeouts are short. A slow or broken service never blocks lot creation:
 *       the caller runs this after commit and catches every failure.</li>
 *   <li>Logs contain an inference id and a status only - no image bytes and no
 *       personal data.</li>
 * </ul>
 */
public class HttpLotImageInference implements LotImageInference {

    public static final Set<String> MATERIAL_CODES = Set.of(
            "PCB", "CABLE", "BATTERY", "MOTOR", "ALUMINIUM", "PLASTIC");

    private static final Logger log = LoggerFactory.getLogger(HttpLotImageInference.class);

    private final CircularChainProperties properties;
    private final StorageService storageService;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient client;

    private volatile boolean cachedAvailable = false;
    private volatile Instant cachedAt = Instant.EPOCH;

    public HttpLotImageInference(CircularChainProperties properties, StorageService storageService) {
        this.properties = properties;
        this.storageService = storageService;
        this.client = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofMillis(
                        Math.max(250, properties.getAi().getConnectTimeoutMs())))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @Override
    public boolean available() {
        CircularChainProperties.Ai cfg = properties.getAi();
        if (!cfg.isEnabled() || cfg.getServiceUrl() == null || cfg.getServiceUrl().isBlank()) {
            return false;
        }
        Instant now = Instant.now();
        if (now.isBefore(cachedAt.plusSeconds(Math.max(5, cfg.getHealthCacheSeconds())))) {
            return cachedAvailable;
        }
        boolean healthy = checkHealth(cfg);
        cachedAvailable = healthy;
        cachedAt = now;
        return healthy;
    }

    private boolean checkHealth(CircularChainProperties.Ai cfg) {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(trimSlash(cfg.getServiceUrl()) + "/health"))
                    .timeout(Duration.ofMillis(Math.max(250, cfg.getConnectTimeoutMs())))
                    .header("Accept", "application/json")
                    .GET()
                    .build();
            HttpResponse<String> response = client.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200) {
                return false;
            }
            JsonNode body = objectMapper.readTree(response.body());
            return body.path("modelLoaded").asBoolean(false);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception ex) {
            return false;
        }
    }

    @Override
    public InferenceResult predict(LotItem item, String imagePath) {
        CircularChainProperties.Ai cfg = properties.getAi();
        String inferenceId = deterministicId(item, imagePath);
        if (!cfg.isEnabled() || cfg.getServiceUrl() == null || cfg.getServiceUrl().isBlank()) {
            return InferenceResult.of(InferenceStatus.UNAVAILABLE,
                    "The material model is not configured.");
        }
        if (imagePath == null || imagePath.isBlank() || !MediaUrlService.isSafePath(imagePath)) {
            return InferenceResult.of(InferenceStatus.INVALID, "The photo reference is not valid.");
        }

        byte[] image;
        try {
            if (!storageService.exists(imagePath)) {
                return InferenceResult.of(InferenceStatus.INVALID, "The photo was not found.");
            }
            image = storageService.read(imagePath);
            if (image == null) {
                return InferenceResult.of(InferenceStatus.INVALID, "The photo could not be read.");
            }
            if (image.length > properties.getUpload().getMaxBytes()) {
                return InferenceResult.of(InferenceStatus.INVALID, "The photo is too large.");
            }
        } catch (Exception ex) {
            return InferenceResult.of(InferenceStatus.INVALID, "The photo could not be read.");
        }

        return sendImage(image, imagePath, inferenceId);
    }

    @Override
    public InferenceResult predictBytes(byte[] data, String filename) {
        CircularChainProperties.Ai cfg = properties.getAi();
        String inferenceId = UUID.randomUUID().toString().replace("-", "");
        if (!cfg.isEnabled() || cfg.getServiceUrl() == null || cfg.getServiceUrl().isBlank()) {
            return InferenceResult.of(InferenceStatus.UNAVAILABLE,
                    "The material model is not configured.");
        }
        if (data == null || data.length == 0) {
            return InferenceResult.of(InferenceStatus.INVALID, "The image is empty.");
        }
        if (data.length > properties.getUpload().getMaxBytes()) {
            return InferenceResult.of(InferenceStatus.INVALID, "The image is too large.");
        }
        String name = filename != null && filename.toLowerCase(Locale.ROOT).endsWith(".png")
                ? "preview.png" : "preview.jpg";
        return sendImage(data, name, inferenceId);
    }

    private InferenceResult sendImage(byte[] image, String imagePath, String inferenceId) {
        CircularChainProperties.Ai cfg = properties.getAi();
        String boundary = "----cc" + UUID.randomUUID().toString().replace("-", "");
        byte[] body = multipart(boundary, image, imagePath);
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(trimSlash(cfg.getServiceUrl()) + "/v1/predict"))
                    .timeout(Duration.ofMillis(Math.max(1000, cfg.getReadTimeoutMs())))
                    .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                    .header("X-Inference-Request-Id", inferenceId)
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(body))
                    .build();
            HttpResponse<String> response = client.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            return parse(response.statusCode(), response.body(), inferenceId);
        } catch (java.net.http.HttpTimeoutException ex) {
            log.warn("Inference timeout id={}", inferenceId);
            return new InferenceResult(null, null, inferenceId, null, null,
                    InferenceStatus.TIMEOUT, "The model did not answer in time.");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return new InferenceResult(null, null, inferenceId, null, null,
                    InferenceStatus.TIMEOUT, "The inference request was interrupted.");
        } catch (Exception ex) {
            log.warn("Inference unavailable id={}", inferenceId);
            return new InferenceResult(null, null, inferenceId, null, null,
                    InferenceStatus.UNAVAILABLE, "The model service is not reachable.");
        }
    }

    /** Visible for tests. Validates one JSON response body. */
    InferenceResult parse(int httpStatus, String body, String fallbackId) {
        if (httpStatus == 503) {
            return new InferenceResult(null, null, fallbackId, null, null,
                    InferenceStatus.UNAVAILABLE, "The model is not loaded.");
        }
        if (httpStatus == 413) {
            return new InferenceResult(null, null, fallbackId, null, null,
                    InferenceStatus.INVALID, "The image is too large.");
        }
        if (httpStatus == 400 || httpStatus == 422) {
            return new InferenceResult(null, null, fallbackId, null, null,
                    InferenceStatus.INVALID, "The image was rejected by the model service.");
        }
        if (httpStatus != 200) {
            return new InferenceResult(null, null, fallbackId, null, null,
                    InferenceStatus.UNAVAILABLE, "The model service returned an unexpected status.");
        }
        try {
            JsonNode node = objectMapper.readTree(body);
            String status = node.path("status").asText("");
            String serviceId = node.path("inferenceId").asText("");
            String inferenceId = serviceId.isBlank() ? fallbackId : serviceId;
            String modelName = node.path("modelName").asText("");
            String modelVersion = node.path("modelVersion").asText("");
            String message = node.path("message").asText(null);

            if ("UNSUPPORTED_CATEGORY".equals(status)) {
                return new InferenceResult(null, null, inferenceId, modelName, modelVersion,
                        InferenceStatus.UNSUPPORTED_CATEGORY,
                        message == null ? "The predicted class is not supported by this model."
                                : message);
            }
            if ("UNCERTAIN".equals(status)) {
                return new InferenceResult(null, null, inferenceId, modelName, modelVersion,
                        InferenceStatus.UNCERTAIN,
                        message == null ? "The model is not confident enough." : message);
            }
            if (!"OK".equals(status)) {
                return new InferenceResult(null, null, inferenceId, modelName, modelVersion,
                        InferenceStatus.INVALID, "The model returned an unknown status.");
            }

            String code = node.path("materialCode").asText("").toUpperCase(Locale.ROOT);
            if (!MATERIAL_CODES.contains(code)) {
                return new InferenceResult(null, null, inferenceId, modelName, modelVersion,
                        InferenceStatus.INVALID, "The model returned an unknown material code.");
            }
            JsonNode confidenceNode = node.get("confidence");
            if (confidenceNode == null || !confidenceNode.isNumber()) {
                return new InferenceResult(null, null, inferenceId, modelName, modelVersion,
                        InferenceStatus.INVALID, "The model returned no confidence.");
            }
            BigDecimal confidence = confidenceNode.decimalValue()
                    .setScale(4, RoundingMode.HALF_UP);
            if (confidence.compareTo(BigDecimal.ZERO) < 0
                    || confidence.compareTo(BigDecimal.ONE) > 0) {
                return new InferenceResult(null, null, inferenceId, modelName, modelVersion,
                        InferenceStatus.INVALID, "The model returned an invalid confidence.");
            }
            if (modelVersion == null || modelVersion.isBlank()) {
                return new InferenceResult(null, null, inferenceId, modelName, null,
                        InferenceStatus.INVALID, "The model returned no version.");
            }
            return new InferenceResult(code, confidence, inferenceId,
                    modelName.isBlank() ? "material-model" : modelName, modelVersion,
                    InferenceStatus.OK, message);
        } catch (Exception ex) {
            return new InferenceResult(null, null, fallbackId, null, null,
                    InferenceStatus.INVALID, "The model response could not be read.");
        }
    }

    /** Stable id for one item, photo and configured model version. */
    String deterministicId(LotItem item, String imagePath) {
        String seed = (item == null || item.getId() == null ? "preview" : item.getId().toString())
                + "|" + (imagePath == null ? "" : imagePath)
                + "|" + properties.getAi().getModelVersion();
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(seed.getBytes(StandardCharsets.UTF_8)))
                    .substring(0, 40);
        } catch (Exception ex) {
            return UUID.randomUUID().toString();
        }
    }

    private byte[] multipart(String boundary, byte[] image, String path) {
        String filename = path.endsWith(".png") ? "image.png" : "image.jpg";
        String contentType = path.endsWith(".png") ? "image/png" : "image/jpeg";
        ByteArrayOutputStream out = new ByteArrayOutputStream(image.length + 512);
        String head = "--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"file\"; filename=\"" + filename + "\"\r\n"
                + "Content-Type: " + contentType + "\r\n\r\n";
        out.writeBytes(head.getBytes(StandardCharsets.UTF_8));
        out.writeBytes(image);
        out.writeBytes(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        return out.toByteArray();
    }

    private String trimSlash(String value) {
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}

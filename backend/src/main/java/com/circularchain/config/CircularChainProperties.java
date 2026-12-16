package com.circularchain.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;
import java.util.List;

/**
 * All tunable business configuration in one place.
 * Every value can be overridden with an environment variable / application.yml.
 */
@ConfigurationProperties(prefix = "circularchain")
@Getter
@Setter
public class CircularChainProperties {

    private Jwt jwt = new Jwt();
    private Cors cors = new Cors();
    private Auth auth = new Auth();
    private Upload upload = new Upload();
    private Pricing pricing = new Pricing();
    private Matching matching = new Matching();
    private Storage storage = new Storage();
    private Ai ai = new Ai();
    private Privacy privacy = new Privacy();
    private Proxy proxy = new Proxy();
    private Seed seed = new Seed();

    @Getter
    @Setter
    public static class Jwt {
        private String secret;
        private long ttlMinutes = 60;
        private long maxTtlMinutes = 60;
        private long refreshDays = 14;
    }

    @Getter
    @Setter
    public static class Cors {
        private List<String> allowedOrigins = List.of("http://localhost:5173");
    }

    @Getter
    @Setter
    public static class Auth {
        private int maxFailedAttempts = 5;
        private int lockoutMinutes = 15;
        private int rateLimitPerMinute = 20;
        private int rateLimitWindowSeconds = 60;
        private int loginAttemptsPerAccountPerMinute = 8;
        private int loginRateLimitPerMinute = 10;
        private int registerRateLimitPerMinute = 5;
        private int pinChangeRateLimitPerMinute = 5;
    }

    @Getter
    @Setter
    public static class Upload {
        private int rateLimitPerMinute = 20;
        private long maxBytes = 5_242_880;
        private long maxPixels = 40_000_000;
        private int maxDimension = 8000;
        private long reencodeMaxPixels = 3_000_000;
        private long quotaBytesPerAccount = 524_288_000;
        /** Oldest allowed access token in minutes; media links are shorter than this. */
        private long maxSignedUrlMinutes = 60;
    }

    @Getter
    @Setter
    public static class Pricing {
        private int primaryWindowDays = 30;
        private int fallbackWindowDays = 90;
        private int minRecords = 5;
        private BigDecimal flatTolerancePercent = new BigDecimal("2.0");
        private BigDecimal lowOfferThresholdPercent = new BigDecimal("-7.0");
        private BigDecimal priceDeviationWarningPercent = new BigDecimal("10.0");
    }

    @Getter
    @Setter
    public static class Matching {
        private BigDecimal costPerKm = new BigDecimal("6.00");
        private BigDecimal roadFactor = new BigDecimal("1.3");
        private BigDecimal weightNetReturn = new BigDecimal("0.55");
        private BigDecimal weightReliability = new BigDecimal("0.25");
        private BigDecimal weightQuantityFit = new BigDecimal("0.20");
        private BigDecimal maxDistanceKm = new BigDecimal("150");
    }

    @Getter
    @Setter
    public static class Storage {
        private String directory = "./uploads";
        private long maxBytes = 5_242_880;
        private String publicPath = "/uploads";
        private long signedUrlMinutes = 30;
    }

    @Getter
    @Setter
    public static class Ai {
        private boolean enabled = false;
        /** Base URL of the Python inference service, for example http://inference:8090. */
        private String serviceUrl = "";
        private int connectTimeoutMs = 2000;
        private int readTimeoutMs = 8000;
        /** How long a health result is reused before the service is asked again. */
        private int healthCacheSeconds = 30;
        private String modelName = "not-configured";
        private String modelVersion = "none";
        private BigDecimal autoAcceptConfidence = new BigDecimal("0.95");
        private BigDecimal reviewConfidenceThreshold = new BigDecimal("0.70");
    }

    @Getter
    @Setter
    public static class Privacy {
        private String consentVersion = "2026-01";
        private int retentionAuditDays = 730;
        private int retentionMediaDays = 365;
        private int retentionDataRequestDays = 365;
        /** Hours before an upload that was never attached to a lot is removed. */
        private int retentionUnattachedMediaHours = 48;
    }

    /**
     * Reverse proxy trust. Empty by default: no forwarded header is believed.
     * List IP addresses or CIDR ranges of the proxies that face the internet.
     */
    @Getter
    @Setter
    public static class Proxy {
        private List<String> trustedProxies = List.of();
    }

    @Getter
    @Setter
    public static class Seed {
        private boolean enabled = false;
        private String adminPhone = "9000000000";
        private String adminPin = "432100";
        private String demoPassword = "123456";
    }
}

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
    private Pricing pricing = new Pricing();
    private Matching matching = new Matching();
    private Storage storage = new Storage();
    private Seed seed = new Seed();

    @Getter
    @Setter
    public static class Jwt {
        private String secret;
        private long ttlMinutes = 720;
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
    }

    @Getter
    @Setter
    public static class Pricing {
        private int primaryWindowDays = 30;
        private int fallbackWindowDays = 90;
        private int minRecords = 5;
        private BigDecimal flatTolerancePercent = new BigDecimal("2.0");
        private BigDecimal lowOfferThresholdPercent = new BigDecimal("-7.0");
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
    }

    @Getter
    @Setter
    public static class Seed {
        private boolean enabled = true;
        private String adminPhone = "9000000000";
        private String adminPin = "4321";
        private String demoPassword = "1234";
    }
}

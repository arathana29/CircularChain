package com.circularchain;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Entry point of the CircularChain backend.
 *
 * <p>Run locally with: {@code mvn spring-boot:run}
 * (or {@code ../.tools/apache-maven-3.9.9/bin/mvn spring-boot:run} in this workspace).</p>
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class CircularChainApplication {

    public static void main(String[] args) {
        SpringApplication.run(CircularChainApplication.class, args);
    }
}

package com.circularchain.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Path;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final CircularChainProperties properties;

    public WebConfig(CircularChainProperties properties) {
        this.properties = properties;
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        Path dir = Path.of(properties.getStorage().getDirectory()).toAbsolutePath().normalize();
        registry.addResourceHandler(properties.getStorage().getPublicPath() + "/**")
                .addResourceLocations(dir.toUri().toString())
                .setCachePeriod(3600);
    }
}

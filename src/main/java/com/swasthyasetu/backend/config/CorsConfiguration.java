package com.swasthyasetu.backend.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.Arrays;
import java.util.List;

@Configuration
public class CorsConfiguration implements WebMvcConfigurer {

    private final List<String> configuredOrigins;
    private final List<String> configuredOriginPatterns;

    public CorsConfiguration(
            @Value("${app.cors.allowed-origins}") String configuredOrigins,
            @Value("${app.cors.allowed-origin-patterns:}") String configuredOriginPatterns
    ) {
        this.configuredOrigins = parseValues(configuredOrigins);
        this.configuredOriginPatterns = parseValues(configuredOriginPatterns);
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOrigins(configuredOrigins.toArray(String[]::new))
                .allowedOriginPatterns(configuredOriginPatterns.toArray(String[]::new))
                .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
                .allowedHeaders("Authorization", "Content-Type", "Accept")
                .maxAge(3600);
    }

    private static List<String> parseValues(String values) {
        return Arrays.stream(values.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .toList();
    }
}

package com.blockverify.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * Configurable CORS settings for browser clients.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "app.cors")
public class CorsProperties {

    /** Allowed origin patterns (comma-separated via CORS_ALLOWED_ORIGINS). */
    private List<String> allowedOrigins = List.of("http://localhost:*", "http://127.0.0.1:*");
}

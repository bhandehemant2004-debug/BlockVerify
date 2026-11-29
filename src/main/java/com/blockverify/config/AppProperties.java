package com.blockverify.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Top-level application properties (e.g., public base URL embedded in verification QR codes).
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    /** Public base URL used to construct QR verification links. */
    private String baseUrl = "http://localhost:8080";
}

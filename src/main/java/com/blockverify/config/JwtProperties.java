package com.blockverify.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for JWT signing and expiration.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "app.jwt")
public class JwtProperties {

    /** Secret key (minimum 32 UTF-8 bytes or Base64-encoded 256-bit key) for HS256 signing. */
    private String secret = "";

    /** Token lifetime in minutes. */
    private long expiryMinutes = 60;
}

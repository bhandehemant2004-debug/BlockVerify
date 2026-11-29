package com.blockverify.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for AES encryption of institute private keys.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "app.crypto")
public class CryptoProperties {

    /** Base64-encoded 32-byte (256-bit) AES master key read from AES_MASTER_KEY. */
    private String aesMasterKey = "";
}

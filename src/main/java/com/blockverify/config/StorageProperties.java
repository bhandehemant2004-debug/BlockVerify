package com.blockverify.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for local file storage and upload validation.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "app.storage")
public class StorageProperties {

    /** Base directory where uploaded proofs, generated PDFs, and QR codes are stored. */
    private String uploadDir = "./uploads";

    /** Maximum size in bytes allowed per uploaded proof file (default 5 MB). */
    private long maxFileSizeBytes = 5L * 1024 * 1024;

    /** Maximum number of proof files allowed in a single student request. */
    private int maxFilesPerRequest = 5;
}

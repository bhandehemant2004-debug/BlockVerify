package com.blockverify.util;

import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Computes SHA-256 cryptographic digests formatted as 64-character lowercase hex strings.
 */
@Service
public class HashService {

    private static final HexFormat HEX = HexFormat.of();

    /**
     * Computes the SHA-256 hash of the given byte array and returns it as a 64-char hex string.
     */
    public String sha256Hex(byte[] data) {
        if (data == null) {
            throw new IllegalArgumentException("Input bytes must not be null");
        }
        MessageDigest digest = newSha256Digest();
        return HEX.formatHex(digest.digest(data));
    }

    /**
     * Streams data and computes the SHA-256 hash as a 64-char hex string without buffering all bytes.
     */
    public String sha256Hex(InputStream inputStream) throws IOException {
        if (inputStream == null) {
            throw new IllegalArgumentException("InputStream must not be null");
        }
        MessageDigest digest = newSha256Digest();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = inputStream.read(buffer)) != -1) {
            digest.update(buffer, 0, read);
        }
        return HEX.formatHex(digest.digest());
    }

    private MessageDigest newSha256Digest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm not available", ex);
        }
    }
}

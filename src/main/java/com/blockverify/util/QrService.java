package com.blockverify.util;

import com.blockverify.config.AppProperties;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Generates QR code PNG images encoding public credential verification URLs via ZXing.
 */
@Service
@RequiredArgsConstructor
public class QrService {

    private static final int DEFAULT_SIZE = 240;

    private final AppProperties appProperties;

    /**
     * Builds the public verification URL: {@code <baseUrl>/verify?uid=<credentialUid>}.
     */
    public String buildVerificationUrl(String credentialUid) {
        if (credentialUid == null || credentialUid.isBlank()) {
            throw new IllegalArgumentException("Credential UID must not be blank");
        }
        String base = appProperties.getBaseUrl() == null ? "" : appProperties.getBaseUrl().trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + "/verify?uid=" + credentialUid.trim();
    }

    /**
     * Generates a PNG QR code encoding the verification URL for the given credential UID.
     */
    public byte[] generateVerificationQrPng(String credentialUid) {
        return generateQrPng(buildVerificationUrl(credentialUid), DEFAULT_SIZE, DEFAULT_SIZE);
    }

    /**
     * Generates a PNG QR code encoding arbitrary text at the given dimensions.
     */
    public byte[] generateQrPng(String content, int width, int height) {
        if (content == null || content.isBlank()) {
            throw new IllegalArgumentException("QR content must not be blank");
        }
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("QR dimensions must be positive");
        }

        Map<EncodeHintType, Object> hints = Map.of(
                EncodeHintType.CHARACTER_SET, StandardCharsets.UTF_8.name(),
                EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN, 1
        );

        try {
            BitMatrix matrix = new QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, width, height, hints);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(matrix, "PNG", out);
            return out.toByteArray();
        } catch (WriterException | IOException ex) {
            throw new IllegalStateException("Failed to generate QR code PNG", ex);
        }
    }
}

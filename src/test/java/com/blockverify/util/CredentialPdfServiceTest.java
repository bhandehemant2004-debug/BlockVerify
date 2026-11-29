package com.blockverify.util;

import com.blockverify.config.AppProperties;
import com.blockverify.util.CredentialPdfService.CredentialPdfData;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class CredentialPdfServiceTest {

    private final HashService hashService = new HashService();
    private final CredentialPdfService pdfService = new CredentialPdfService();

    private QrService createQrService() {
        AppProperties props = new AppProperties();
        props.setBaseUrl("https://blockverify.example.com");
        return new QrService(props);
    }

    @Test
    void generatesPdfWithEmbeddedQrAndDetectsSingleByteTamperingInFinalPdf() throws Exception {
        QrService qrService = createQrService();
        String uid = UUID.randomUUID().toString();
        byte[] qrPng = qrService.generateVerificationQrPng(uid);

        CredentialPdfData data = new CredentialPdfData(
                uid,
                "Ramesh Kumar",
                "B.Tech Computer Science",
                "Nagpur University",
                "EN2026001",
                Instant.parse("2026-11-20T10:15:00Z")
        );

        byte[] finalPdfBytes = pdfService.generateCredentialPdf(data, qrPng);
        assertThat(finalPdfBytes).startsWith("%PDF-".getBytes());

        // Verify text metadata and embedded QR image inside the PDF
        try (PDDocument loaded = Loader.loadPDF(finalPdfBytes)) {
            assertThat(loaded.getNumberOfPages()).isEqualTo(1);
            String text = new PDFTextStripper().getText(loaded);
            assertThat(text)
                    .contains("Ramesh Kumar")
                    .contains("B.Tech Computer Science")
                    .contains("Nagpur University")
                    .contains("2026-11-20 10:15 UTC")
                    .contains(uid);

            PDPage page = loaded.getPage(0);
            PDResources resources = page.getResources();
            boolean hasEmbeddedImage = false;
            for (COSName name : resources.getXObjectNames()) {
                if (resources.getXObject(name) instanceof PDImageXObject) {
                    hasEmbeddedImage = true;
                    break;
                }
            }
            assertThat(hasEmbeddedImage).isTrue();
        }

        // Compute SHA-256 of final PDF bytes (QR already embedded)
        String originalHash = hashService.sha256Hex(finalPdfBytes);
        assertThat(originalHash).hasSize(64).matches("^[0-9a-f]{64}$");

        // Changing a single byte anywhere in the final PDF must change the SHA-256 hash
        byte[] tamperedPdf = finalPdfBytes.clone();
        tamperedPdf[tamperedPdf.length / 2] ^= 0x01;
        String tamperedHash = hashService.sha256Hex(tamperedPdf);

        assertThat(tamperedHash).hasSize(64).isNotEqualTo(originalHash);
    }
}

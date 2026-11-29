package com.blockverify.util;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/**
 * Generates verified academic credential PDFs with an embedded verification QR code
 * using Apache PDFBox. The QR code is embedded prior to SHA-256 hashing.
 */
@Service
public class CredentialPdfService {

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'").withZone(ZoneOffset.UTC);

    /**
     * Generates the final credential PDF with the verification QR code embedded inside.
     *
     * @param data       credential metadata rendered onto the certificate
     * @param qrPngBytes PNG bytes produced by {@link QrService}
     * @return final PDF document bytes ready for SHA-256 hashing and storage
     */
    public byte[] generateCredentialPdf(CredentialPdfData data, byte[] qrPngBytes) {
        if (data == null) {
            throw new IllegalArgumentException("Credential PDF data must not be null");
        }
        if (qrPngBytes == null || qrPngBytes.length == 0) {
            throw new IllegalArgumentException("QR code PNG bytes must not be empty");
        }

        try (PDDocument document = new PDDocument();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            PDRectangle pageSize = new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth());
            PDPage page = new PDPage(pageSize);
            document.addPage(page);

            PDFont boldFont = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
            PDFont regularFont = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            PDImageXObject qrImage = PDImageXObject.createFromByteArray(document, qrPngBytes, "credential-qr");

            float width = pageSize.getWidth();
            float height = pageSize.getHeight();

            try (PDPageContentStream cs = new PDPageContentStream(document, page)) {
                // Outer & inner decorative borders
                cs.setStrokingColor(new Color(24, 58, 108));
                cs.setLineWidth(3f);
                cs.addRect(28, 28, width - 56, height - 56);
                cs.stroke();

                cs.setStrokingColor(new Color(180, 145, 70));
                cs.setLineWidth(1f);
                cs.addRect(36, 36, width - 72, height - 72);
                cs.stroke();

                // Header
                drawCenteredText(cs, boldFont, 26, new Color(24, 58, 108),
                        width / 2f, height - 95, "BLOCKVERIFY VERIFIED CREDENTIAL");
                drawCenteredText(cs, regularFont, 12, new Color(90, 95, 105),
                        width / 2f, height - 120, "Tamper-Evident Academic Credential Anchored on Blockchain");

                // Divider line
                cs.setStrokingColor(new Color(210, 215, 225));
                cs.setLineWidth(1f);
                cs.moveTo(80, height - 140);
                cs.lineTo(width - 80, height - 140);
                cs.stroke();

                // Body
                drawCenteredText(cs, regularFont, 13, Color.DARK_GRAY,
                        width / 2f, height - 180, "This is to certify that");
                drawCenteredText(cs, boldFont, 24, Color.BLACK,
                        width / 2f, height - 215, sanitize(data.studentName()));
                drawCenteredText(cs, regularFont, 13, Color.DARK_GRAY,
                        width / 2f, height - 250, "has successfully been awarded the credential");
                drawCenteredText(cs, boldFont, 20, new Color(24, 58, 108),
                        width / 2f, height - 285, sanitize(data.degreeName()));
                drawCenteredText(cs, regularFont, 14, Color.BLACK,
                        width / 2f, height - 320, "Issued by: " + sanitize(data.instituteName()));

                // Footer metadata (left)
                float leftX = 72f;
                String formattedDate = DATE_FORMAT.format(
                        data.issuedAt() != null ? data.issuedAt() : Instant.now());
                drawText(cs, regularFont, 11, Color.DARK_GRAY, leftX, 145,
                        "Issued At: " + formattedDate);
                if (data.enrollmentNo() != null && !data.enrollmentNo().isBlank()) {
                    drawText(cs, regularFont, 11, Color.DARK_GRAY, leftX, 125,
                            "Enrollment No: " + sanitize(data.enrollmentNo()));
                }
                drawText(cs, regularFont, 10, new Color(80, 80, 80), leftX, 105,
                        "Credential UID: " + sanitize(data.credentialUid()));
                drawText(cs, regularFont, 9, new Color(110, 110, 110), leftX, 85,
                        "Scan QR code or upload this PDF on BlockVerify to verify authenticity.");

                // Embedded QR code (bottom right)
                float qrSize = 125f;
                float qrX = width - 72f - qrSize;
                float qrY = 78f;
                cs.drawImage(qrImage, qrX, qrY, qrSize, qrSize);
            }

            document.save(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to generate credential PDF", ex);
        }
    }

    private void drawText(
            PDPageContentStream cs, PDFont font, float size, Color color,
            float x, float y, String text) throws IOException {
        cs.beginText();
        cs.setFont(font, size);
        cs.setNonStrokingColor(color);
        cs.newLineAtOffset(x, y);
        cs.showText(text);
        cs.endText();
    }

    private void drawCenteredText(
            PDPageContentStream cs, PDFont font, float size, Color color,
            float centerX, float y, String text) throws IOException {
        float textWidth = font.getStringWidth(text) / 1000f * size;
        drawText(cs, font, size, color, centerX - (textWidth / 2f), y, text);
    }

    private String sanitize(String input) {
        if (input == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c >= 0x20 && c <= 0x7E) {
                sb.append(c);
            } else if (Character.isWhitespace(c)) {
                sb.append(' ');
            } else {
                sb.append('?');
            }
        }
        return sb.toString().trim();
    }

    /**
     * Metadata rendered onto a verified credential PDF.
     */
    public record CredentialPdfData(
            String credentialUid,
            String studentName,
            String degreeName,
            String instituteName,
            String enrollmentNo,
            Instant issuedAt
    ) {
    }
}

package com.blockverify.util;

import com.blockverify.config.AppProperties;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.Result;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class QrServiceTest {

    @Test
    void generatesQrPngEncodingVerificationUrl() throws Exception {
        AppProperties props = new AppProperties();
        props.setBaseUrl("https://verify.example.edu/");
        QrService qrService = new QrService(props);

        String uid = UUID.randomUUID().toString();
        byte[] png = qrService.generateVerificationQrPng(uid);

        assertThat(png).isNotEmpty();
        assertThat(png[0]).isEqualTo((byte) 0x89);
        assertThat(png[1]).isEqualTo((byte) 'P');

        BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
        BinaryBitmap bitmap = new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(image)));
        Result decoded = new MultiFormatReader().decode(bitmap);

        assertThat(decoded.getText()).isEqualTo("https://verify.example.edu/verify?uid=" + uid);
    }
}

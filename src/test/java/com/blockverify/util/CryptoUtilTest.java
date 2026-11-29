package com.blockverify.util;

import com.blockverify.config.CryptoProperties;
import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CryptoUtilTest {

    private CryptoUtil createCryptoUtil() {
        CryptoProperties props = new CryptoProperties();
        props.setAesMasterKey(Base64.getEncoder().encodeToString(new byte[32]));
        CryptoUtil util = new CryptoUtil(props);
        util.init();
        return util;
    }

    @Test
    void encryptAndDecryptRoundTripWithUniqueIv() {
        CryptoUtil util = createCryptoUtil();
        String rawPrivateKey = "4c0883a69102937d6231471b5dbb6204fe5129617082792ae468d01a3f362318";

        String encrypted1 = util.encrypt(rawPrivateKey);
        String encrypted2 = util.encrypt(rawPrivateKey);

        assertThat(encrypted1).isNotEqualTo(rawPrivateKey);
        assertThat(encrypted1).isNotEqualTo(encrypted2);
        assertThat(util.decrypt(encrypted1)).isEqualTo(rawPrivateKey);
        assertThat(util.decrypt(encrypted2)).isEqualTo(rawPrivateKey);
    }

    @Test
    void tamperedCiphertextFailsGcmAuthentication() {
        CryptoUtil util = createCryptoUtil();
        String encrypted = util.encrypt("secret-key");
        byte[] bytes = Base64.getDecoder().decode(encrypted);
        bytes[bytes.length - 1] ^= 0x01;
        String tampered = Base64.getEncoder().encodeToString(bytes);

        assertThatThrownBy(() -> util.decrypt(tampered))
                .isInstanceOf(IllegalStateException.class);
    }
}

package com.blockverify.util;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HashServiceTest {

    private final HashService hashService = new HashService();

    @Test
    void computesDeterministic64CharHexSha256() throws IOException {
        byte[] input = "blockverify-credential-bytes".getBytes(StandardCharsets.UTF_8);

        String hash1 = hashService.sha256Hex(input);
        String hash2 = hashService.sha256Hex(new ByteArrayInputStream(input));

        assertThat(hash1)
                .hasSize(64)
                .matches("^[0-9a-f]{64}$")
                .isEqualTo(hash2);
    }

    @Test
    void changingSingleByteProducesDifferentHash() {
        byte[] original = "blockverify-credential-bytes".getBytes(StandardCharsets.UTF_8);
        byte[] modified = original.clone();
        modified[modified.length / 2] ^= 0x01;

        String originalHash = hashService.sha256Hex(original);
        String modifiedHash = hashService.sha256Hex(modified);

        assertThat(modifiedHash).hasSize(64).isNotEqualTo(originalHash);
    }

    @Test
    void rejectsNullInput() {
        assertThatThrownBy(() -> hashService.sha256Hex((byte[]) null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}

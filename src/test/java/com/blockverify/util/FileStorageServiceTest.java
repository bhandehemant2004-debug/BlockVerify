package com.blockverify.util;

import com.blockverify.config.StorageProperties;
import com.blockverify.exception.BadRequestException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FileStorageServiceTest {

    @TempDir
    Path tempDir;

    private FileStorageService createService(long maxBytes) {
        StorageProperties props = new StorageProperties();
        props.setUploadDir(tempDir.toString());
        props.setMaxFileSizeBytes(maxBytes);
        props.setMaxFilesPerRequest(5);
        return new FileStorageService(props);
    }

    @Test
    void storesValidPdfAndJpgUnderStudentDirWithUuidNameIgnoringTraversal() {
        FileStorageService service = createService(1024 * 1024);

        MockMultipartFile pdf = new MockMultipartFile(
                "files", "../../etc/passwd.pdf", "application/pdf", "%PDF-1.4\ncontent".getBytes());
        MockMultipartFile jpg = new MockMultipartFile(
                "files", "photo.jpeg", "image/jpeg", new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00});

        List<String> stored = service.storeStudentProofs(42L, List.of(pdf, jpg));

        assertThat(stored).hasSize(2);
        assertThat(stored.get(0)).matches("^42/[0-9a-f\\-]{36}\\.pdf$");
        assertThat(stored.get(1)).matches("^42/[0-9a-f\\-]{36}\\.jpg$");
        assertThat(Files.exists(tempDir.resolve(stored.get(0)))).isTrue();
        assertThat(Files.exists(tempDir.resolve(stored.get(1)))).isTrue();
    }

    @Test
    void rejectsSpoofedExtensionAndOversizedFiles() {
        FileStorageService service = createService(100);

        MockMultipartFile fakePdf = new MockMultipartFile(
                "files", "evil.pdf", "application/pdf", "#!/bin/sh\nrm -rf /".getBytes());
        assertThatThrownBy(() -> service.storeStudentProofs(1L, List.of(fakePdf)))
                .isInstanceOf(BadRequestException.class);

        byte[] largePdf = new byte[200];
        System.arraycopy("%PDF-".getBytes(), 0, largePdf, 0, 5);
        MockMultipartFile oversized = new MockMultipartFile(
                "files", "big.pdf", "application/pdf", largePdf);
        assertThatThrownBy(() -> service.storeStudentProofs(1L, List.of(oversized)))
                .isInstanceOf(BadRequestException.class);
    }
}

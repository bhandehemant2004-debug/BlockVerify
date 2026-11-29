package com.blockverify.util;

import com.blockverify.config.StorageProperties;
import com.blockverify.exception.BadRequestException;
import com.blockverify.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Validates and persists uploaded student proof files under {@code uploads/{studentId}/}
 * using UUID-based filenames and strict type/size/magic-byte verification.
 */
@Component
@RequiredArgsConstructor
public class FileStorageService {

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("pdf", "jpg", "jpeg", "png");
    private static final Set<String> ALLOWED_MIME_TYPES = Set.of(
            "application/pdf", "image/jpeg", "image/jpg", "image/png");

    private static final byte[] PDF_MAGIC = new byte[]{'%', 'P', 'D', 'F', '-'};
    private static final byte[] PNG_MAGIC = new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};

    private final StorageProperties storageProperties;

    /**
     * Validates and stores all proof files for the given student, returning relative paths
     * rooted at {@code storageProperties.getUploadDir()}.
     */
    public List<String> storeStudentProofs(Long studentId, List<MultipartFile> files) {
        if (files == null || files.isEmpty()) {
            throw new BadRequestException("At least one proof file (PDF/JPG/PNG) is required");
        }
        if (files.size() > storageProperties.getMaxFilesPerRequest()) {
            throw new BadRequestException(
                    "Maximum " + storageProperties.getMaxFilesPerRequest() + " files allowed per request");
        }

        Path uploadRoot = Paths.get(storageProperties.getUploadDir()).toAbsolutePath().normalize();
        Path studentDir = uploadRoot.resolve(String.valueOf(studentId)).normalize();
        if (!studentDir.startsWith(uploadRoot)) {
            throw new BadRequestException("Invalid storage path");
        }

        try {
            Files.createDirectories(studentDir);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to initialize upload directory", ex);
        }

        List<String> storedRelativePaths = new ArrayList<>();
        try {
            for (MultipartFile file : files) {
                String verifiedExtension = validateAndDetectExtension(file);
                String safeFilename = UUID.randomUUID() + "." + verifiedExtension;
                Path target = studentDir.resolve(safeFilename).normalize();
                if (!target.startsWith(studentDir)) {
                    throw new BadRequestException("Invalid target file path");
                }
                try (InputStream in = file.getInputStream()) {
                    Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
                }
                storedRelativePaths.add(studentId + "/" + safeFilename);
            }
            return storedRelativePaths;
        } catch (RuntimeException | IOException ex) {
            deleteQuietly(storedRelativePaths);
            if (ex instanceof BadRequestException badReq) {
                throw badReq;
            }
            throw new IllegalStateException("Failed to store uploaded file", ex);
        }
    }

    /**
     * Persists generated credential PDF and verification QR PNG under {@code credentials/} and {@code qrs/}.
     */
    public StoredCredentialPaths storeCredentialFiles(
            String credentialUid, byte[] pdfBytes, byte[] qrPngBytes) {
        if (credentialUid == null || credentialUid.isBlank()) {
            throw new IllegalArgumentException("Credential UID must not be blank");
        }
        Path uploadRoot = Paths.get(storageProperties.getUploadDir()).toAbsolutePath().normalize();
        Path credentialsDir = uploadRoot.resolve("credentials").normalize();
        Path qrsDir = uploadRoot.resolve("qrs").normalize();
        if (!credentialsDir.startsWith(uploadRoot) || !qrsDir.startsWith(uploadRoot)) {
            throw new BadRequestException("Invalid credential storage path");
        }

        String pdfRel = "credentials/" + credentialUid + ".pdf";
        String qrRel = "qrs/" + credentialUid + ".png";
        Path pdfTarget = uploadRoot.resolve(pdfRel).normalize();
        Path qrTarget = uploadRoot.resolve(qrRel).normalize();
        if (!pdfTarget.startsWith(credentialsDir) || !qrTarget.startsWith(qrsDir)) {
            throw new BadRequestException("Invalid credential file target");
        }

        try {
            Files.createDirectories(credentialsDir);
            Files.createDirectories(qrsDir);
            Files.write(pdfTarget, pdfBytes);
            Files.write(qrTarget, qrPngBytes);
            return new StoredCredentialPaths(pdfRel, qrRel);
        } catch (IOException ex) {
            deleteQuietly(List.of(pdfRel, qrRel));
            throw new IllegalStateException("Failed to store generated credential files", ex);
        }
    }

    /**
     * Loads a previously stored file safely from {@code uploadDir}, preventing path traversal.
     */
    public StoredFile loadStoredFile(String relativePath) {
        if (relativePath == null || relativePath.isBlank()) {
            throw new ResourceNotFoundException("File not found");
        }
        Path uploadRoot = Paths.get(storageProperties.getUploadDir()).toAbsolutePath().normalize();
        Path target = uploadRoot.resolve(relativePath.trim()).normalize();
        if (!target.startsWith(uploadRoot) || !Files.exists(target) || !Files.isRegularFile(target)) {
            throw new ResourceNotFoundException("Stored document file not found");
        }
        try {
            Resource resource = new UrlResource(target.toUri());
            String filename = target.getFileName().toString();
            MediaType mediaType = mediaTypeForFilename(filename);
            return new StoredFile(resource, mediaType, filename);
        } catch (MalformedURLException ex) {
            throw new ResourceNotFoundException("Unable to read stored document file");
        }
    }

    /**
     * Deletes previously stored relative paths (best-effort rollback on transaction failure).
     */
    public void deleteQuietly(List<String> relativePaths) {
        if (relativePaths == null || relativePaths.isEmpty()) {
            return;
        }
        Path uploadRoot = Paths.get(storageProperties.getUploadDir()).toAbsolutePath().normalize();
        for (String relativePath : relativePaths) {
            try {
                Path target = uploadRoot.resolve(relativePath).normalize();
                if (target.startsWith(uploadRoot)) {
                    Files.deleteIfExists(target);
                }
            } catch (IOException ignored) {
                // Best-effort cleanup
            }
        }
    }

    private String validateAndDetectExtension(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() <= 0) {
            throw new BadRequestException("Uploaded file must not be empty");
        }
        if (file.getSize() > storageProperties.getMaxFileSizeBytes()) {
            throw new BadRequestException(
                    "File exceeds maximum allowed size of " + storageProperties.getMaxFileSizeBytes() + " bytes");
        }

        String originalName = file.getOriginalFilename();
        String declaredExt = extractSafeExtension(originalName);
        if (!ALLOWED_EXTENSIONS.contains(declaredExt)) {
            throw new BadRequestException("Unsupported file type. Only PDF, JPG, and PNG are allowed");
        }

        String contentType = file.getContentType();
        if (contentType != null && !contentType.isBlank()) {
            String normalizedMime = contentType.trim().toLowerCase(Locale.ROOT);
            if (!ALLOWED_MIME_TYPES.contains(normalizedMime)) {
                throw new BadRequestException("Unsupported content type: " + contentType);
            }
        }

        byte[] header = readHeaderBytes(file);
        String detectedExt = detectExtensionByMagic(header);
        if (detectedExt == null) {
            throw new BadRequestException("File content does not match PDF, JPG, or PNG signature");
        }

        String normalizedDeclared = "jpeg".equals(declaredExt) ? "jpg" : declaredExt;
        if (!normalizedDeclared.equals(detectedExt)) {
            throw new BadRequestException("File extension does not match actual file content");
        }
        return detectedExt;
    }

    private String extractSafeExtension(String filename) {
        if (filename == null) {
            return "";
        }
        int dotIdx = filename.lastIndexOf('.');
        if (dotIdx < 0 || dotIdx == filename.length() - 1) {
            return "";
        }
        return filename.substring(dotIdx + 1).trim().toLowerCase(Locale.ROOT);
    }

    private byte[] readHeaderBytes(MultipartFile file) {
        try (InputStream in = file.getInputStream()) {
            byte[] buf = new byte[8];
            int totalRead = 0;
            while (totalRead < buf.length) {
                int read = in.read(buf, totalRead, buf.length - totalRead);
                if (read == -1) {
                    break;
                }
                totalRead += read;
            }
            return Arrays.copyOf(buf, totalRead);
        } catch (IOException ex) {
            throw new BadRequestException("Unable to read uploaded file");
        }
    }

    private String detectExtensionByMagic(byte[] header) {
        if (header.length >= PDF_MAGIC.length
                && Arrays.equals(header, 0, PDF_MAGIC.length, PDF_MAGIC, 0, PDF_MAGIC.length)) {
            return "pdf";
        }
        if (header.length >= PNG_MAGIC.length
                && Arrays.equals(header, 0, PNG_MAGIC.length, PNG_MAGIC, 0, PNG_MAGIC.length)) {
            return "png";
        }
        if (header.length >= 3
                && (header[0] & 0xFF) == 0xFF
                && (header[1] & 0xFF) == 0xD8
                && (header[2] & 0xFF) == 0xFF) {
            return "jpg";
        }
        return null;
    }

    private MediaType mediaTypeForFilename(String filename) {
        String ext = extractSafeExtension(filename);
        return switch (ext) {
            case "pdf" -> MediaType.APPLICATION_PDF;
            case "png" -> MediaType.IMAGE_PNG;
            case "jpg", "jpeg" -> MediaType.IMAGE_JPEG;
            default -> MediaType.APPLICATION_OCTET_STREAM;
        };
    }

    public record StoredFile(Resource resource, MediaType mediaType, String filename) {
    }

    public record StoredCredentialPaths(String pdfPath, String qrPath) {
    }
}

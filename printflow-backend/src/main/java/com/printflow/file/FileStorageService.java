package com.printflow.file;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Private file storage service outside public webroot with path traversal protection and SHA-256 checksums.
 */
@Service
public class FileStorageService {

    private final Path rootDir;

    public FileStorageService(@Value("${printflow.storage.root-dir:./storage/private}") String rootDir) {
        this.rootDir = Path.of(rootDir).toAbsolutePath().normalize();
    }

    public record StoredFile(String storageKey, String sha256Checksum) {}

    public StoredFile store(Long shopId, Long jobId, String extension, byte[] content) {
        String key = shopId + "/" + jobId + "/" + UUID.randomUUID() + "." + extension;
        Path target = resolveSafe(key);
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, content, StandardOpenOption.CREATE_NEW);
            return new StoredFile(key, sha256(content));
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to persist document securely", ex);
        }
    }

    public byte[] read(String storageKey) {
        Path target = resolveSafe(storageKey);
        try {
            return Files.readAllBytes(target);
        } catch (IOException ex) {
            throw new IllegalStateException("Stored document could not be read", ex);
        }
    }

    public void deleteQuietly(String storageKey) {
        try {
            Files.deleteIfExists(resolveSafe(storageKey));
        } catch (IOException ignored) {
            // Logged in retention cleanup / audit flow if needed
        }
    }

    private Path resolveSafe(String storageKey) {
        Path resolved = rootDir.resolve(storageKey).normalize();
        if (!resolved.startsWith(rootDir)) {
            throw new SecurityException("Path traversal attempt detected");
        }
        return resolved;
    }

    private String sha256(byte[] content) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(content));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}

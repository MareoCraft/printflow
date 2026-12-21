package com.printflow.file;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class FileValidationService {

    public record ValidatedFile(
            String sanitizedFilename,
            String extension,
            String detectedMimeType,
            byte[] content,
            long sizeBytes,
            int pageCount
    ) {}

    public ValidatedFile validate(MultipartFile file, int maxUploadMb, String allowedFormatsCsv) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Uploaded file is empty");
        }
        long maxBytes = (long) maxUploadMb * 1024L * 1024L;
        if (file.getSize() > maxBytes) {
            throw new IllegalArgumentException("File exceeds maximum allowed size of " + maxUploadMb + " MB");
        }

        String originalName = file.getOriginalFilename() == null ? "document" : file.getOriginalFilename();
        // Strip any path components from client filename
        String sanitized = originalName.replace("\\", "/");
        int slash = sanitized.lastIndexOf('/');
        if (slash >= 0) {
            sanitized = sanitized.substring(slash + 1);
        }
        sanitized = sanitized.replaceAll("[^a-zA-Z0-9._-]", "_");
        if (sanitized.isBlank()) {
            sanitized = "document";
        }

        int dot = sanitized.lastIndexOf('.');
        if (dot < 0 || dot == sanitized.length() - 1) {
            throw new IllegalArgumentException("File must have a valid extension");
        }
        String ext = sanitized.substring(dot + 1).toUpperCase(Locale.ROOT);

        Set<String> allowed = Arrays.stream(allowedFormatsCsv.split(","))
                .map(s -> s.trim().toUpperCase(Locale.ROOT))
                .filter(s -> !s.isBlank())
                .collect(Collectors.toSet());
        if (!allowed.contains(ext)) {
            throw new IllegalArgumentException("File format ." + ext + " is not allowed by this shop");
        }

        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException ex) {
            throw new IllegalArgumentException("Unable to read uploaded file");
        }

        String detectedMime;
        int pageCount;
        switch (ext) {
            case "PDF" -> {
                if (!startsWith(content, new byte[]{'%', 'P', 'D', 'F', '-'})) {
                    throw new IllegalArgumentException("File content does not match PDF signature");
                }
                detectedMime = "application/pdf";
                pageCount = countPdfPages(content);
            }
            case "PNG" -> {
                if (!startsWith(content, new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A})) {
                    throw new IllegalArgumentException("File content does not match PNG signature");
                }
                verifyReadableImage(content, "PNG");
                detectedMime = "image/png";
                pageCount = 1;
            }
            case "JPG", "JPEG" -> {
                if (!startsWith(content, new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF})) {
                    throw new IllegalArgumentException("File content does not match JPEG signature");
                }
                verifyReadableImage(content, "JPEG");
                detectedMime = "image/jpeg";
                pageCount = 1;
            }
            default -> throw new IllegalArgumentException("Unsupported file format for automatic validation: ." + ext);
        }

        return new ValidatedFile(sanitized, ext.toLowerCase(Locale.ROOT), detectedMime, content, content.length, pageCount);
    }

    private int countPdfPages(byte[] content) {
        try (PDDocument doc = Loader.loadPDF(content)) {
            if (doc.isEncrypted()) {
                throw new IllegalArgumentException("Encrypted PDFs are not supported");
            }
            int pages = doc.getNumberOfPages();
            if (pages <= 0) {
                throw new IllegalArgumentException("PDF contains no printable pages");
            }
            return pages;
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new IllegalArgumentException("Invalid or corrupted PDF document");
        }
    }

    private void verifyReadableImage(byte[] content, String label) {
        try {
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(content));
            if (img == null || img.getWidth() <= 0 || img.getHeight() <= 0) {
                throw new IllegalArgumentException("Invalid or corrupted " + label + " image");
            }
        } catch (IOException ex) {
            throw new IllegalArgumentException("Invalid or corrupted " + label + " image");
        }
    }

    private boolean startsWith(byte[] data, byte[] signature) {
        if (data.length < signature.length) {
            return false;
        }
        for (int i = 0; i < signature.length; i++) {
            if (data[i] != signature[i]) {
                return false;
            }
        }
        return true;
    }
}

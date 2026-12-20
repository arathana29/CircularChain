package com.circularchain.storage;

import com.circularchain.config.CircularChainProperties;
import com.circularchain.entity.MediaRecord;
import com.circularchain.exception.ApiException;
import com.circularchain.repository.MediaRecordRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Stores images on the local filesystem, privately.
 *
 * <p>Security rules:</p>
 * <ul>
 *   <li>The real format is detected from the first bytes, never from the
 *       browser's Content-Type. A mismatch is rejected.</li>
 *   <li>The file is decoded with ImageIO. A file that is not a real image is
 *       rejected, even if its header looks valid.</li>
 *   <li>The image is re-encoded from pixels. That removes EXIF, GPS and any
 *       embedded script or payload.</li>
 *   <li>Pixel and dimension limits stop decompression bombs. Large photos are
 *       downscaled before storage.</li>
 *   <li>The name is generated, the path is confined to the storage root, and a
 *       per-account quota is enforced.</li>
 *   <li>Nothing is served from this directory: media is read through a signed
 *       URL handled by {@code MediaController}.</li>
 * </ul>
 *
 * <p>WebP is not accepted because the JVM has no built-in decoder for it.
 * Accepting a format the server cannot verify would defeat the checks above.</p>
 */
@Service
public class LocalFileStorageService implements StorageService {

    private static final Logger log = LoggerFactory.getLogger(LocalFileStorageService.class);
    private static final Set<String> DECLARED_TYPES = Set.of("image/jpeg", "image/jpg", "image/png");

    private final CircularChainProperties properties;
    private final MediaRecordRepository mediaRecordRepository;

    public LocalFileStorageService(CircularChainProperties properties,
                                   MediaRecordRepository mediaRecordRepository) {
        this.properties = properties;
        this.mediaRecordRepository = mediaRecordRepository;
    }

    @Override
    @Transactional
    public StoredFile storeImage(MultipartFile file, String folder, Long ownerAccountId) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("Please choose a photo to upload.");
        }
        long maxBytes = properties.getUpload().getMaxBytes();
        if (file.getSize() > maxBytes) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "FILE_TOO_LARGE",
                    "The image is too large. Maximum size is 5 MB.");
        }

        byte[] raw;
        try {
            raw = file.getBytes();
        } catch (IOException ex) {
            throw ApiException.badRequest("The photo could not be read. Please try again.");
        }

        String declared = file.getContentType() == null
                ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        if (!DECLARED_TYPES.contains(declared)) {
            throw ApiException.badRequest("Only JPEG or PNG photos can be uploaded.");
        }

        ImageFormat detected = detect(raw);
        if (detected == null) {
            throw ApiException.badRequest("This file is not a valid JPEG or PNG image.");
        }
        if (detected != declaredFormat(declared)) {
            throw ApiException.badRequest(
                    "The file content does not match its type. Please upload a JPEG or PNG photo.");
        }

        // Read only the header first. A decompression bomb is rejected before the
        // full image is decoded into memory.
        checkHeaderDimensions(raw);

        BufferedImage decoded;
        try {
            decoded = ImageIO.read(new ByteArrayInputStream(raw));
        } catch (IOException | RuntimeException ex) {
            decoded = null;
        }
        if (decoded == null) {
            throw ApiException.badRequest("This file is not a valid image.");
        }

        validateDimensions(decoded);

        // Re-encode from pixels: this is what strips EXIF, GPS and payloads.
        byte[] encoded = reEncode(decoded, detected);
        if (encoded.length > maxBytes) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "FILE_TOO_LARGE",
                    "The image is too large after processing. Please use a smaller photo.");
        }

        long used = mediaRecordRepository.totalBytesForAccount(ownerAccountId);
        if (used + encoded.length > properties.getUpload().getQuotaBytesPerAccount()) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "STORAGE_QUOTA_EXCEEDED",
                    "You have reached the photo storage limit for this account.");
        }

        String safeFolder = sanitiseFolder(folder);
        LocalDate today = LocalDate.now();
        String relativeDir = safeFolder + "/" + today.getYear() + "/"
                + String.format("%02d", today.getMonthValue());
        Path root = Path.of(properties.getStorage().getDirectory()).toAbsolutePath().normalize();
        Path targetDir = root.resolve(relativeDir).normalize();
        if (!targetDir.startsWith(root)) {
            throw ApiException.badRequest("Invalid upload destination.");
        }

        String filename = UUID.randomUUID().toString().replace("-", "") + detected.extension();
        Path target = targetDir.resolve(filename).normalize();
        if (!target.startsWith(root)) {
            throw ApiException.badRequest("Invalid upload destination.");
        }

        try {
            Files.createDirectories(targetDir);
            Files.write(target, encoded, java.nio.file.StandardOpenOption.CREATE_NEW,
                    java.nio.file.StandardOpenOption.WRITE);
            if (!Files.exists(target) || Files.size(target) == 0) {
                throw ApiException.badRequest("The photo could not be saved. Please try again.");
            }
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "STORAGE_ERROR",
                    "The photo could not be saved. Please try again.");
        }

        String path = relativeDir + "/" + filename;

        MediaRecord record = new MediaRecord();
        record.setStoragePath(path);
        record.setOwnerAccountId(ownerAccountId);
        record.setFolder(safeFolder);
        record.setContentType(detected.contentType());
        record.setByteSize(encoded.length);
        record.setWidth(decoded.getWidth());
        record.setHeight(decoded.getHeight());
        record.setContentHash(sha256(raw));
        mediaRecordRepository.save(record);

        return new StoredFile(path, encoded.length, detected.contentType(),
                decoded.getWidth(), decoded.getHeight(), record.getContentHash());
    }

    @Override
    public byte[] read(String path) {
        Path target = resolve(path);
        if (target == null || !Files.isRegularFile(target)) {
            return null;
        }
        try {
            return Files.readAllBytes(target);
        } catch (IOException ex) {
            log.warn("Could not read stored file {}", path, ex);
            return null;
        }
    }

    @Override
    public boolean exists(String path) {
        Path target = resolve(path);
        return target != null && Files.isRegularFile(target);
    }

    @Override
    public void delete(String path) {
        Path target = resolve(path);
        if (target == null) {
            return;
        }
        try {
            Files.deleteIfExists(target);
        } catch (IOException ex) {
            log.warn("Could not delete stored file {}", path, ex);
        }
    }

    /** Resolves a relative key inside the storage root, or null when unsafe. */
    private Path resolve(String path) {
        if (path == null || path.isBlank()) {
            return null;
        }
        Path root = Path.of(properties.getStorage().getDirectory()).toAbsolutePath().normalize();
        Path target;
        try {
            target = root.resolve(path).normalize();
        } catch (RuntimeException ex) {
            return null;
        }
        return target.startsWith(root) && !target.equals(root) ? target : null;
    }

    // ------------------------------------------------------------------
    // validation
    // ------------------------------------------------------------------

    private enum ImageFormat {
        JPEG(".jpg", "image/jpeg"), PNG(".png", "image/png");

        private final String extension;
        private final String contentType;

        ImageFormat(String extension, String contentType) {
            this.extension = extension;
            this.contentType = contentType;
        }

        String extension() {
            return extension;
        }

        String contentType() {
            return contentType;
        }
    }

    /** The declared MIME type must name the same format as the magic bytes. */
    private ImageFormat declaredFormat(String declared) {
        if (declared == null) {
            return null;
        }
        return switch (declared.toLowerCase(Locale.ROOT)) {
            case "image/png" -> ImageFormat.PNG;
            case "image/jpeg", "image/jpg" -> ImageFormat.JPEG;
            default -> null;
        };
    }

    /**
     * Reads only the image header and rejects an oversized image before the
     * pixels are decoded. Without this check a small file could expand into
     * gigabytes of heap memory (a decompression bomb).
     */
    private void checkHeaderDimensions(byte[] raw) {
        try (javax.imageio.stream.ImageInputStream stream =
                     ImageIO.createImageInputStream(new ByteArrayInputStream(raw))) {
            if (stream == null) {
                throw ApiException.badRequest("This file is not a valid image.");
            }
            var readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) {
                throw ApiException.badRequest("This file is not a valid image.");
            }
            var reader = readers.next();
            try {
                reader.setInput(stream, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                long pixels = (long) width * height;
                if (width <= 0 || height <= 0
                        || width > properties.getUpload().getMaxDimension()
                        || height > properties.getUpload().getMaxDimension()
                        || pixels > properties.getUpload().getMaxPixels()) {
                    throw ApiException.badRequest(
                            "The image is too large. Please use a photo under 8000 pixels on each side.");
                }
            } finally {
                reader.dispose();
            }
        } catch (ApiException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            throw ApiException.badRequest("This file is not a valid image.");
        }
    }

    /** Magic-byte detection. The first bytes decide, not the declared type. */
    private ImageFormat detect(byte[] bytes) {
        if (bytes.length < 12) {
            return null;
        }
        if ((bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF) {
            return ImageFormat.JPEG;
        }
        if ((bytes[0] & 0xFF) == 0x89 && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G'
                && (bytes[4] & 0xFF) == 0x0D && (bytes[5] & 0xFF) == 0x0A) {
            return ImageFormat.PNG;
        }
        return null;
    }

    private void validateDimensions(BufferedImage image) {
        long pixels = (long) image.getWidth() * image.getHeight();
        if (image.getWidth() <= 0 || image.getHeight() <= 0) {
            throw ApiException.badRequest("The image has no usable size.");
        }
        if (image.getWidth() > properties.getUpload().getMaxDimension()
                || image.getHeight() > properties.getUpload().getMaxDimension()
                || pixels > properties.getUpload().getMaxPixels()) {
            throw ApiException.badRequest(
                    "The image is too large. Please use a photo under 8000 pixels on each side.");
        }
    }

    private byte[] reEncode(BufferedImage source, ImageFormat format) {
        BufferedImage working = source;
        long pixels = (long) source.getWidth() * source.getHeight();
        long limit = properties.getUpload().getReencodeMaxPixels();
        if (pixels > limit) {
            double scale = Math.sqrt((double) limit / pixels);
            int width = Math.max(1, (int) Math.round(source.getWidth() * scale));
            int height = Math.max(1, (int) Math.round(source.getHeight() * scale));
            BufferedImage scaled = new BufferedImage(width, height,
                    format == ImageFormat.PNG ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
            Graphics2D graphics = scaled.createGraphics();
            try {
                graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                        RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                graphics.drawImage(source, 0, 0, width, height, null);
            } finally {
                graphics.dispose();
            }
            working = scaled;
        }

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            if (format == ImageFormat.PNG) {
                ImageIO.write(working, "png", out);
            } else {
                BufferedImage rgb = new BufferedImage(working.getWidth(), working.getHeight(),
                        BufferedImage.TYPE_INT_RGB);
                Graphics2D graphics = rgb.createGraphics();
                try {
                    graphics.setColor(java.awt.Color.WHITE);
                    graphics.fillRect(0, 0, rgb.getWidth(), rgb.getHeight());
                    graphics.drawImage(working, 0, 0, null);
                } finally {
                    graphics.dispose();
                }
                ImageIO.write(rgb, "jpg", out);
            }
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "STORAGE_ERROR",
                    "The photo could not be processed. Please try another photo.");
        }
        return out.toByteArray();
    }

    private String sanitiseFolder(String folder) {
        if (folder == null || folder.isBlank()) {
            return "misc";
        }
        String cleaned = folder.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9-]", "");
        return cleaned.isEmpty() ? "misc" : cleaned.substring(0, Math.min(cleaned.length(), 40));
    }

    private String sha256(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (Exception ex) {
            throw new IllegalStateException("Cannot hash image", ex);
        }
    }

    @SuppressWarnings("unused")
    private void copyFallback(Path source, Path target) throws IOException {
        Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
    }
}

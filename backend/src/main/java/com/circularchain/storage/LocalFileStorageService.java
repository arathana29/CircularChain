package com.circularchain.storage;

import com.circularchain.config.CircularChainProperties;
import com.circularchain.exception.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Stores images on the local filesystem.
 *
 * <p>Safety rules: only JPEG/PNG/WebP, only up to the configured size, the
 * filename is generated (never taken from the client), the path is confined to
 * the storage root, and the file is verified after writing.</p>
 */
@Service
public class LocalFileStorageService implements StorageService {

    private static final Map<String, String> ALLOWED = Map.of(
            "image/jpeg", ".jpg",
            "image/jpg", ".jpg",
            "image/png", ".png",
            "image/webp", ".webp");

    private final CircularChainProperties properties;

    public LocalFileStorageService(CircularChainProperties properties) {
        this.properties = properties;
    }

    @Override
    public StoredFile storeImage(MultipartFile file, String folder) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("Please choose a photo to upload.");
        }
        if (file.getSize() > properties.getStorage().getMaxBytes()) {
            throw new ApiException(org.springframework.http.HttpStatus.PAYLOAD_TOO_LARGE,
                    "FILE_TOO_LARGE", "The image is too large. Maximum size is 5 MB.");
        }
        String contentType = file.getContentType() == null
                ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        String extension = ALLOWED.get(contentType);
        if (extension == null) {
            throw ApiException.badRequest("Only JPEG, PNG or WebP images can be uploaded.");
        }

        String safeFolder = sanitiseFolder(folder);
        LocalDate today = LocalDate.now();
        String relativeDir = safeFolder + "/" + today.getYear() + "/" + String.format("%02d", today.getMonthValue());
        Path root = Path.of(properties.getStorage().getDirectory()).toAbsolutePath().normalize();
        Path targetDir = root.resolve(relativeDir).normalize();
        if (!targetDir.startsWith(root)) {
            throw ApiException.badRequest("Invalid upload destination.");
        }

        String filename = UUID.randomUUID().toString().replace("-", "") + extension;
        Path target = targetDir.resolve(filename);

        try {
            Files.createDirectories(targetDir);
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }
            // Verify the write actually happened before reporting success.
            if (!Files.exists(target) || Files.size(target) == 0) {
                throw ApiException.badRequest("The photo could not be saved. Please try again.");
            }
        } catch (IOException ex) {
            throw new ApiException(org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR,
                    "STORAGE_ERROR", "The photo could not be saved. Please try again.");
        }

        String path = relativeDir + "/" + filename;
        return new StoredFile(path, properties.getStorage().getPublicPath() + "/" + path, file.getSize(), contentType);
    }

    private String sanitiseFolder(String folder) {
        if (folder == null || folder.isBlank()) {
            return "misc";
        }
        String cleaned = folder.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9-]", "");
        return cleaned.isEmpty() ? "misc" : cleaned;
    }
}

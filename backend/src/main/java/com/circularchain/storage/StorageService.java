package com.circularchain.storage;

import org.springframework.web.multipart.MultipartFile;

/**
 * Storage abstraction. The application stores only the returned path in
 * PostgreSQL, so replacing local disk with S3/R2 later means writing one more
 * implementation and nothing else.
 *
 * <p>Every reader, deletion and existence check goes through this interface.
 * The path is always the relative key kept in the database, for example
 * {@code lots/2026/12/<random>.jpg}. Implementations must reject path
 * traversal and any key outside the configured store.</p>
 */
public interface StorageService {

    /**
     * Validates, decodes and re-encodes an image, then stores it privately.
     *
     * @param ownerAccountId the uploading account, used for the quota
     * @return the stored file's path (relative, never public)
     */
    StoredFile storeImage(MultipartFile file, String folder, Long ownerAccountId);

    /**
     * Reads the stored bytes for a relative path.
     *
     * @return the file bytes, or {@code null} when the path is invalid or the
     *         file does not exist
     */
    byte[] read(String path);

    /** True when a regular file exists for this relative path. */
    boolean exists(String path);

    /** Deletes the stored file if it exists. Missing files are ignored. */
    void delete(String path);

    record StoredFile(String path, long size, String contentType, int width, int height, String contentHash) {
    }
}

package com.circularchain.storage;

import org.springframework.web.multipart.MultipartFile;

/**
 * Storage abstraction. The application stores only the returned path in
 * PostgreSQL, so replacing local disk with S3/R2 later means writing one more
 * implementation and nothing else.
 */
public interface StorageService {

    /**
     * Validates, decodes and re-encodes an image, then stores it privately.
     *
     * @param ownerAccountId the uploading account, used for the quota
     * @return the stored file's path (relative, never public)
     */
    StoredFile storeImage(MultipartFile file, String folder, Long ownerAccountId);

    record StoredFile(String path, long size, String contentType, int width, int height, String contentHash) {
    }
}

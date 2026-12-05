package com.circularchain.storage;

import org.springframework.web.multipart.MultipartFile;

/**
 * Storage abstraction. The application stores only the returned path in
 * PostgreSQL, so replacing local disk with S3/R2 later means writing one more
 * implementation and nothing else.
 */
public interface StorageService {

    /**
     * Validates and stores an image.
     *
     * @return the stored file's path (relative, web-safe) and public URL
     */
    StoredFile storeImage(MultipartFile file, String folder);

    record StoredFile(String path, String url, long size, String contentType) {
    }
}

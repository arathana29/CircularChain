package com.circularchain.service;

import com.circularchain.config.CircularChainProperties;
import com.circularchain.entity.Lot;
import com.circularchain.entity.LotItem;
import com.circularchain.entity.MediaRecord;
import com.circularchain.exception.ApiException;
import com.circularchain.repository.MediaRecordRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

/**
 * Ownership rules for uploaded photos.
 *
 * <ul>
 *   <li>A photo can be attached only by the account that uploaded it.</li>
 *   <li>A photo can be attached to one lot only. A storage path taken from
 *       another user, guessed, or reused is rejected.</li>
 *   <li>The path is checked against the safe pattern before it touches the
 *       filesystem, so traversal and arbitrary access are impossible.</li>
 *   <li>Erasure removes the files and leaves a tombstone row, so an old signed
 *       link returns "not found" instead of an image.</li>
 * </ul>
 */
@Service
public class MediaService {

    private static final Logger log = LoggerFactory.getLogger(MediaService.class);

    private final MediaRecordRepository mediaRecordRepository;
    private final CircularChainProperties properties;

    public MediaService(MediaRecordRepository mediaRecordRepository,
                        CircularChainProperties properties) {
        this.mediaRecordRepository = mediaRecordRepository;
        this.properties = properties;
    }

    /**
     * Binds a client-supplied storage path to this lot.
     *
     * @return the path to store on the lot, or null when no photo was sent
     * @throws ApiException when the path is malformed, unknown, deleted, owned
     *                      by another account, or already used by another lot
     */
    @Transactional
    public String attachToLot(Long accountId, String storagePath, Lot lot) {
        if (storagePath == null || storagePath.isBlank()) {
            return null;
        }
        String path = storagePath.trim();
        if (!MediaUrlService.isSafePath(path)) {
            throw ApiException.badRequest("The photo reference is not valid. Please upload the photo again.");
        }
        MediaRecord record = mediaRecordRepository.findByStoragePath(path)
                .orElseThrow(() -> ApiException.badRequest(
                        "The photo is not on the server. Please upload the photo again."));
        if (record.isDeleted()) {
            throw ApiException.badRequest("The photo has been removed. Please upload the photo again.");
        }
        if (accountId == null || !accountId.equals(record.getOwnerAccountId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "MEDIA_NOT_OWNED",
                    "This photo belongs to another account and cannot be attached.");
        }
        if (record.getLotId() != null && !record.getLotId().equals(lot.getId())) {
            throw new ApiException(HttpStatus.CONFLICT, "MEDIA_ALREADY_USED",
                    "This photo is already attached to another lot.");
        }
        record.setLotId(lot.getId());
        record.setAttachedAt(Instant.now());
        mediaRecordRepository.save(record);
        return path;
    }

    /** True when the stored photo belongs to this lot. */
    public boolean isAttachedToLot(String storagePath, Long lotId) {
        if (storagePath == null || lotId == null) {
            return false;
        }
        return mediaRecordRepository.findByStoragePath(storagePath)
                .map(record -> !record.isDeleted() && lotId.equals(record.getLotId()))
                .orElse(false);
    }

    /**
     * Removes every photo of one account: files first, then tombstone rows.
     * Called by erasure, so a former user's photos are really gone.
     */
    @Transactional
    public int deleteForAccount(Long accountId) {
        if (accountId == null) {
            return 0;
        }
        List<MediaRecord> records = mediaRecordRepository.findByOwnerAccountId(accountId);
        Path root = storageRoot();
        int removed = 0;
        for (MediaRecord record : records) {
            deleteFile(root, record.getStoragePath());
            record.setDeletedAt(Instant.now());
            record.setLotId(null);
            mediaRecordRepository.save(record);
            removed++;
        }
        return removed;
    }

    /** Deletes one stored file, confined to the storage root. */
    public void deleteFile(String storagePath) {
        deleteFile(storageRoot(), storagePath);
    }

    public void deleteFile(Path root, String storagePath) {
        if (storagePath == null || storagePath.isBlank()) {
            return;
        }
        try {
            Path target = root.resolve(storagePath).normalize();
            if (target.startsWith(root)) {
                Files.deleteIfExists(target);
            }
        } catch (Exception ex) {
            log.warn("Could not delete stored file {}", storagePath, ex);
        }
    }

    public Path storageRoot() {
        return Path.of(properties.getStorage().getDirectory()).toAbsolutePath().normalize();
    }

    /** Clears the photo references of one lot before its files are removed. */
    public void clearLotPhotos(Lot lot) {
        lot.setPhotoPath(null);
        for (LotItem item : lot.getItems()) {
            item.setPhotoPath(null);
        }
    }
}

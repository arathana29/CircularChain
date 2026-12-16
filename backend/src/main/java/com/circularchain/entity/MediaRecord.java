package com.circularchain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * Metadata for one stored image. The file itself is on disk, never public.
 *
 * <p>{@code lotId} is set when the owner attaches the photo to a lot. A photo
 * can belong to one lot only, so a storage path taken from another account can
 * never be reused. {@code deletedAt} is a tombstone: the file is gone, the row
 * stays so an old signed link cannot resolve to anything.</p>
 */
@Entity
@Table(name = "media_record")
@Getter
@Setter
@NoArgsConstructor
public class MediaRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "storage_path", nullable = false, unique = true, length = 300)
    private String storagePath;

    @Column(name = "owner_account_id")
    private Long ownerAccountId;

    @Column(name = "lot_id")
    private Long lotId;

    @Column(name = "attached_at")
    private Instant attachedAt;

    @Column(name = "folder", nullable = false, length = 40)
    private String folder;

    @Column(name = "content_type", nullable = false, length = 60)
    private String contentType;

    @Column(name = "byte_size", nullable = false)
    private long byteSize;

    @Column(name = "width")
    private Integer width;

    @Column(name = "height")
    private Integer height;

    @Column(name = "content_hash", nullable = false, length = 64)
    private String contentHash;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }
}

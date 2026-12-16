package com.circularchain.repository;

import com.circularchain.entity.MediaRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface MediaRecordRepository extends JpaRepository<MediaRecord, Long> {

    Optional<MediaRecord> findByStoragePath(String storagePath);

    @Query("select coalesce(sum(m.byteSize), 0) from MediaRecord m "
            + "where m.ownerAccountId = :accountId and m.deletedAt is null")
    long totalBytesForAccount(@Param("accountId") Long accountId);

    List<MediaRecord> findTop200ByCreatedAtBeforeOrderByCreatedAtAsc(Instant before);

    /** Uploads that were never attached to a lot and are older than the cutoff. */
    List<MediaRecord> findTop200ByLotIdIsNullAndDeletedAtIsNullAndCreatedAtBeforeOrderByCreatedAtAsc(
            Instant before);

    List<MediaRecord> findByOwnerAccountId(Long ownerAccountId);

    Page<MediaRecord> findByOwnerAccountIdAndDeletedAtIsNullOrderByCreatedAtDesc(
            Long ownerAccountId, Pageable pageable);

    long countByOwnerAccountIdAndDeletedAtIsNull(Long ownerAccountId);

    boolean existsByContentHashAndOwnerAccountId(String contentHash, Long ownerAccountId);
}

package com.circularchain.repository;

import com.circularchain.entity.Lot;
import com.circularchain.entity.LotStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LotRepository extends JpaRepository<Lot, Long> {

    /**
     * SELECT ... FOR UPDATE. Two confirmations of the same lot at the same
     * time are serialised here: the second transaction waits until the first
     * commits, then sees the new status and is rejected.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from Lot l where l.id = :id")
    Optional<Lot> findByIdForUpdate(@Param("id") Long id);

    List<Lot> findByCollectorIdOrderByCreatedAtDesc(Long collectorId);

    Page<Lot> findByCollectorIdOrderByCreatedAtDesc(Long collectorId, Pageable pageable);

    Optional<Lot> findByCollectorIdAndClientUuid(Long collectorId, UUID clientUuid);

    @EntityGraph(attributePaths = {"items", "items.material", "selectedRecycler"})
    List<Lot> findBySelectedRecyclerIdAndStatusInOrderByCreatedAtDesc(
            Long recyclerId, Collection<LotStatus> statuses);

    @EntityGraph(attributePaths = {"items", "items.material", "collector", "selectedRecycler"})
    Page<Lot> findAllByOrderByCreatedAtDesc(Pageable pageable);

    boolean existsByPhotoPath(String photoPath);

    long countByStatus(LotStatus status);

    long countByStatusIn(Collection<LotStatus> statuses);

    @Query("select count(l) from Lot l where l.collector.id = :collectorId and l.status in :statuses")
    long countByCollectorAndStatusIn(@Param("collectorId") Long collectorId,
                                     @Param("statuses") Collection<LotStatus> statuses);
}

package com.circularchain.repository;

import com.circularchain.entity.Handover;
import com.circularchain.entity.HandoverStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface HandoverRepository extends JpaRepository<Handover, Long> {

    Optional<Handover> findByLotId(Long lotId);

    boolean existsByLotId(Long lotId);

    @EntityGraph(attributePaths = {"lot", "lot.collector", "recycler"})
    List<Handover> findAllByOrderByConfirmedAtDesc();

    @EntityGraph(attributePaths = {"lot", "lot.collector", "recycler"})
    Page<Handover> findAllByOrderBySubmittedAtDesc(Pageable pageable);

    List<Handover> findByRecyclerIdOrderByConfirmedAtDesc(Long recyclerId);

    @EntityGraph(attributePaths = {"lot", "lot.items", "lot.items.material", "lot.collector", "recycler"})
    List<Handover> findByRecyclerIdOrderBySubmittedAtDesc(Long recyclerId);

    /** Paged history for a complete data export. */
    @EntityGraph(attributePaths = {"lot", "lot.collector", "recycler"})
    Page<Handover> findByLotCollectorIdOrderBySubmittedAtDesc(Long collectorId, Pageable pageable);

    @Query("select coalesce(count(h), 0) from Handover h where h.lot.collector.id = :collectorId")
    long countByLotCollectorId(@Param("collectorId") Long collectorId);

    @EntityGraph(attributePaths = {"lot", "lot.collector", "recycler"})
    List<Handover> findByStatusOrderBySubmittedAtAsc(HandoverStatus status);

    @Query("select coalesce(sum(h.totalAmount), 0) from Handover h where h.recycler.id = :recyclerId")
    BigDecimal totalForRecycler(@Param("recyclerId") Long recyclerId);

    @Query("""
            select coalesce(sum(h.totalAmount), 0) from Handover h
            where h.lot.collector.id = :collectorId and h.status = :status
            """)
    BigDecimal totalForCollectorByStatus(@Param("collectorId") Long collectorId,
                                         @Param("status") HandoverStatus status);

    long countByLotCollectorIdAndStatus(Long collectorId, HandoverStatus status);

    long countByStatus(HandoverStatus status);

    @Query("select coalesce(sum(h.totalAmount), 0) from Handover h where h.status = :status")
    BigDecimal totalByStatus(@Param("status") HandoverStatus status);

    /**
     * Agreed per-kg prices of completed single-material lots. Used only for
     * the explainable price estimate. A multi-material lot is excluded because
     * one per-kg price cannot describe it safely.
     */
    @Query("""
            select h.finalPricePerKg, h.confirmedAt from Handover h
            where h.status = :status
              and h.confirmedAt >= :from
              and (select count(i) from LotItem i where i.lot = h.lot) = 1
              and exists (select i.id from LotItem i
                          where i.lot = h.lot and i.material.id = :materialId)
            order by h.confirmedAt asc
            """)
    List<Object[]> findCompletedPricesForMaterial(@Param("materialId") Long materialId,
                                                  @Param("status") HandoverStatus status,
                                                  @Param("from") java.time.Instant from);

    @Query("select coalesce(sum(h.totalAmount), 0) from Handover h")
    BigDecimal totalRecordedValue();
}

package com.circularchain.repository;

import com.circularchain.entity.PriceKind;
import com.circularchain.entity.PriceRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface PriceRecordRepository extends JpaRepository<PriceRecord, Long> {

    /**
     * Sourced prices for one material since a date, oldest first.
     * SIMULATED rows can never enter this query because kind is a parameter
     * that the service always sets to SOURCED for market intelligence.
     */
    @Query("""
            select p from PriceRecord p
            where p.material.id = :materialId
              and p.kind = :kind
              and p.sourceDate >= :from
            order by p.sourceDate asc, p.id asc
            """)
    List<PriceRecord> findInWindow(@Param("materialId") Long materialId,
                                   @Param("kind") PriceKind kind,
                                   @Param("from") LocalDate from);

    @Query("""
            select p from PriceRecord p
            where p.material.id = :materialId
              and p.kind = :kind
              and p.sourceDate >= :from
              and lower(p.location) = lower(:location)
            order by p.sourceDate asc, p.id asc
            """)
    List<PriceRecord> findInWindowAtLocation(@Param("materialId") Long materialId,
                                             @Param("kind") PriceKind kind,
                                             @Param("from") LocalDate from,
                                             @Param("location") String location);

    @Query("""
            select p from PriceRecord p
            where p.material.id = :materialId
              and p.sourceDate >= :from
            order by p.sourceDate desc, p.id desc
            """)
    List<PriceRecord> findRecentAllKinds(@Param("materialId") Long materialId,
                                         @Param("from") LocalDate from);

    @Query("select p.source from PriceRecord p where p.material.id = :materialId order by p.sourceDate desc")
    List<String> findSources(@Param("materialId") Long materialId);

    @EntityGraph(attributePaths = {"material"})
    Page<PriceRecord> findAllByOrderBySourceDateDescCreatedAtDesc(Pageable pageable);
}

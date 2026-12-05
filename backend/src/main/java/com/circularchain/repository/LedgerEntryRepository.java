package com.circularchain.repository;

import com.circularchain.entity.LedgerEntry;
import com.circularchain.entity.LedgerEntryType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, Long> {

    List<LedgerEntry> findByCollectorIdOrderByCreatedAtDesc(Long collectorId);

    List<LedgerEntry> findAllByOrderByCreatedAtDesc();

    List<LedgerEntry> findByLotIdOrderByCreatedAtAsc(Long lotId);

    boolean existsByHandoverId(Long handoverId);

    @Query("""
            select coalesce(sum(l.amount), 0) from LedgerEntry l
            where l.collector.id = :collectorId and l.entryType = :type
            """)
    BigDecimal sumForCollector(@Param("collectorId") Long collectorId,
                               @Param("type") LedgerEntryType type);

    @Query("select coalesce(sum(l.amount), 0) from LedgerEntry l where l.entryType = :type")
    BigDecimal sumAll(@Param("type") LedgerEntryType type);
}

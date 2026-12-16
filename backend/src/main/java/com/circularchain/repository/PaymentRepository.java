package com.circularchain.repository;

import com.circularchain.entity.Payment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findByHandoverId(Long handoverId);

    boolean existsByHandoverId(Long handoverId);

    @org.springframework.data.jpa.repository.Query("""
            select count(p) > 0 from Payment p where p.handover.lot.id = :lotId
            """)
    boolean existsForLot(@org.springframework.data.repository.query.Param("lotId") Long lotId);

    /** Every payment recorded on a collector's handovers, for a complete export. */
    @org.springframework.data.jpa.repository.Query("""
            select p from Payment p
            where p.handover.lot.collector.id = :collectorId
            order by p.createdAt desc
            """)
    List<Payment> findAllForCollector(@org.springframework.data.repository.query.Param("collectorId")
                                      Long collectorId);

    @org.springframework.data.jpa.repository.Query("""
            select coalesce(count(p), 0) from Payment p
            where p.handover.lot.collector.id = :collectorId
            """)
    long countForCollector(@org.springframework.data.repository.query.Param("collectorId")
                           Long collectorId);
}

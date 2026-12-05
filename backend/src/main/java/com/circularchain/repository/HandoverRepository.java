package com.circularchain.repository;

import com.circularchain.entity.Handover;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface HandoverRepository extends JpaRepository<Handover, Long> {

    Optional<Handover> findByLotId(Long lotId);

    boolean existsByLotId(Long lotId);

    List<Handover> findAllByOrderByConfirmedAtDesc();

    List<Handover> findByRecyclerIdOrderByConfirmedAtDesc(Long recyclerId);

    @Query("select coalesce(sum(h.totalAmount), 0) from Handover h where h.recycler.id = :recyclerId")
    BigDecimal totalForRecycler(@Param("recyclerId") Long recyclerId);

    @Query("select coalesce(sum(h.totalAmount), 0) from Handover h")
    BigDecimal totalRecordedValue();
}

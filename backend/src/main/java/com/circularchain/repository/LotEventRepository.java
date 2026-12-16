package com.circularchain.repository;

import com.circularchain.entity.LotEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LotEventRepository extends JpaRepository<LotEvent, Long> {

    List<LotEvent> findByLotIdOrderByCreatedAtAsc(Long lotId);

    @EntityGraph(attributePaths = {"lot"})
    List<LotEvent> findTop12ByOrderByCreatedAtDesc();

    @EntityGraph(attributePaths = {"lot"})
    List<LotEvent> findAllByOrderByCreatedAtDesc();

    Page<LotEvent> findAllByOrderByCreatedAtDesc(Pageable pageable);

    boolean existsByLotIdAndStatusNot(Long lotId, String status);
}

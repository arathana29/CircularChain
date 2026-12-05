package com.circularchain.repository;

import com.circularchain.entity.LotEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LotEventRepository extends JpaRepository<LotEvent, Long> {

    List<LotEvent> findByLotIdOrderByCreatedAtAsc(Long lotId);

    List<LotEvent> findAllByOrderByCreatedAtDesc();
}

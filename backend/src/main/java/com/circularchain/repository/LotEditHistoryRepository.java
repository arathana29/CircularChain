package com.circularchain.repository;

import com.circularchain.entity.LotEditHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LotEditHistoryRepository extends JpaRepository<LotEditHistory, Long> {

    List<LotEditHistory> findByLotIdOrderByCreatedAtDescIdDesc(Long lotId);

    Optional<LotEditHistory> findByRequestId(UUID requestId);
}

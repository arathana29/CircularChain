package com.circularchain.repository;

import com.circularchain.entity.LotItem;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LotItemRepository extends JpaRepository<LotItem, Long> {

    @EntityGraph(attributePaths = {"material"})
    List<LotItem> findByLotId(Long lotId);
}

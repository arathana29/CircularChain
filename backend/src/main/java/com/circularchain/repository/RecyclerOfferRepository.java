package com.circularchain.repository;

import com.circularchain.entity.RecyclerOffer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RecyclerOfferRepository extends JpaRepository<RecyclerOffer, Long> {

    List<RecyclerOffer> findByLotIdOrderByCreatedAtDesc(Long lotId);

    Optional<RecyclerOffer> findTopByLotIdAndRecyclerIdOrderByCreatedAtDesc(Long lotId, Long recyclerId);

    long countByRecyclerId(Long recyclerId);

    boolean existsByLotId(Long lotId);
}

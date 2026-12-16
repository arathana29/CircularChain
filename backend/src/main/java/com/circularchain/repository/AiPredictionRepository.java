package com.circularchain.repository;

import com.circularchain.entity.AiPrediction;
import com.circularchain.entity.PredictionStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface AiPredictionRepository extends JpaRepository<AiPrediction, Long> {

    List<AiPrediction> findByLotItemIdOrderByCreatedAtDesc(Long lotItemId);

    Optional<AiPrediction> findTopByLotItemIdOrderByCreatedAtDesc(Long lotItemId);

    Optional<AiPrediction> findTopByLotItemIdAndSourceOrderByCreatedAtDesc(
            Long lotItemId, String source);

    Optional<AiPrediction> findByInferenceId(String inferenceId);

    Page<AiPrediction> findBySourceOrderByCreatedAtDesc(String source, Pageable pageable);

    long countBySource(String source);

    long countByStatus(PredictionStatus status);

    long countBySourceAndStatus(String source, PredictionStatus status);

    @Query("select max(p.createdAt) from AiPrediction p")
    Instant lastPredictionAt();

    @Query("""
            select p.modelVersion, count(p) from AiPrediction p
            where p.source = 'SERVER_MODEL' and p.modelVersion is not null
            group by p.modelVersion order by count(p) desc
            """)
    List<Object[]> countByModelVersion();

    @Query("""
            select p.label, count(p) from AiPrediction p
            where p.source = 'SERVER_MODEL' and p.label is not null and p.status <> :excluded
            group by p.label order by count(p) desc
            """)
    List<Object[]> countByLabel(@Param("excluded") PredictionStatus excluded);

    @Query("select count(distinct p.lotItemId) from AiPrediction p where p.source = 'SERVER_MODEL'")
    long countItemsWithServerPrediction();
}

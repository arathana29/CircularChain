package com.circularchain.repository;

import com.circularchain.entity.DataRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface DataRequestRepository extends JpaRepository<DataRequest, Long> {

    List<DataRequest> findByAccountIdOrderByCreatedAtDesc(Long accountId);

    /** Retention only: completed requests older than the documented window. */
    @Modifying
    @Query("delete from DataRequest r where r.status = 'COMPLETED' and r.completedAt is not null "
            + "and r.completedAt < :before")
    int deleteCompletedBefore(@Param("before") Instant before);
}

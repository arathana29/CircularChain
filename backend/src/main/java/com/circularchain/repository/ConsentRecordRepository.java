package com.circularchain.repository;

import com.circularchain.entity.ConsentRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ConsentRecordRepository extends JpaRepository<ConsentRecord, Long> {

    List<ConsentRecord> findByAccountIdOrderByAcceptedAtDesc(Long accountId);

    Optional<ConsentRecord> findTopByAccountIdAndConsentTypeOrderByAcceptedAtDesc(
            Long accountId, String consentType);
}

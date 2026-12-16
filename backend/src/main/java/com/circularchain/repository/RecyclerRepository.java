package com.circularchain.repository;

import com.circularchain.entity.Recycler;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface RecyclerRepository extends JpaRepository<Recycler, Long> {

    Optional<Recycler> findByPhone(String phone);

    List<Recycler> findAllByOrderByCreatedAtDesc();

    List<Recycler> findByActiveTrueAndAuthorizedTrue();

    @Query("""
            select distinct r from Recycler r
            join r.materials rm
            where r.active = true and r.authorized = true
              and rm.material.id = :materialId
              and rm.pricePerKg is not null
            """)
    List<Recycler> findEligibleForMaterial(@Param("materialId") Long materialId);

    long countByAuthorizedTrue();

    long countByAuthorizedFalse();
}

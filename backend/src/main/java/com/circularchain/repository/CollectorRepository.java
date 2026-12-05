package com.circularchain.repository;

import com.circularchain.entity.Collector;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CollectorRepository extends JpaRepository<Collector, Long> {

    Optional<Collector> findByPhone(String phone);

    List<Collector> findAllByOrderByCreatedAtDesc();
}

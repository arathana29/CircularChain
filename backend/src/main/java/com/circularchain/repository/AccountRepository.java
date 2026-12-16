package com.circularchain.repository;

import com.circularchain.entity.Account;
import com.circularchain.entity.Role;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface AccountRepository extends JpaRepository<Account, Long> {

    /**
     * The profile links are fetched in the same query, so a caller can build
     * the response after the read transaction has closed.
     */
    @EntityGraph(attributePaths = {"collector", "recycler"})
    Optional<Account> findByPhone(String phone);

    boolean existsByPhone(String phone);

    long countByRole(Role role);

    /**
     * Row lock used by the login attempt counter. Concurrent failed logins wait
     * for this lock, so two requests can never both read the same counter and
     * skip the lockout threshold.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.id = :id")
    Optional<Account> findByIdForUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = {"collector", "recycler"})
    Page<Account> findAllByOrderByCreatedAtDesc(Pageable pageable);
}

package com.circularchain.repository;

import com.circularchain.entity.Account;
import com.circularchain.entity.Role;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AccountRepository extends JpaRepository<Account, Long> {

    Optional<Account> findByPhone(String phone);

    boolean existsByPhone(String phone);

    long countByRole(Role role);
}

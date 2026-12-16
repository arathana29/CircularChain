package com.circularchain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * Login identity. PINs are stored only as BCrypt hashes.
 * A collector account points at its collector profile, a recycler account at
 * its recycler profile, and an admin account at neither.
 */
@Entity
@Table(name = "account")
@Getter
@Setter
@NoArgsConstructor
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "phone", nullable = false, unique = true, length = 15)
    private String phone;

    @Column(name = "pin_hash", nullable = false, length = 100)
    private String pinHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 20)
    private Role role;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "collector_id")
    private Collector collector;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recycler_id")
    private Recycler recycler;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    @Column(name = "failed_attempts", nullable = false)
    private int failedAttempts = 0;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    /** Bumped to revoke every issued access token for this account. */
    @Column(name = "token_version", nullable = false)
    private int tokenVersion = 0;

    /** Seeded administrators must choose a personal PIN before normal use. */
    @Column(name = "must_change_pin", nullable = false)
    private boolean mustChangePin = false;

    @Column(name = "pin_changed_at")
    private Instant pinChangedAt;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @Column(name = "anonymised_at")
    private Instant anonymisedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public boolean isLocked() {
        return lockedUntil != null && lockedUntil.isAfter(Instant.now());
    }

    /** True once the personal details of this account were pseudonymised. */
    public boolean isAnonymised() {
        return anonymisedAt != null;
    }

    public void revokeTokens() {
        this.tokenVersion = this.tokenVersion + 1;
    }
}

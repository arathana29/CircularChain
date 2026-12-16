package com.circularchain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** Evidence that a user accepted a specific version of a specific notice. */
@Entity
@Table(name = "consent_record")
@Getter
@Setter
@NoArgsConstructor
public class ConsentRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "account_id", nullable = false)
    private Long accountId;

    @Column(name = "consent_type", nullable = false, length = 40)
    private String consentType;

    @Column(name = "version", nullable = false, length = 20)
    private String version;

    @Column(name = "accepted", nullable = false)
    private boolean accepted;

    @Column(name = "accepted_at", nullable = false)
    private Instant acceptedAt;

    @Column(name = "locale", length = 10)
    private String locale;

    @Column(name = "ip_hash", length = 64)
    private String ipHash;

    @PrePersist
    void onCreate() {
        if (acceptedAt == null) {
            acceptedAt = Instant.now();
        }
    }
}

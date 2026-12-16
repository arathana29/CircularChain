package com.circularchain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/** Append-only record of one collector edit, with the previous and new values. */
@Entity
@Table(name = "lot_edit_history")
@Getter
@Setter
@NoArgsConstructor
public class LotEditHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lot_id", nullable = false)
    private Lot lot;

    @Column(name = "actor_account_id")
    private Long actorAccountId;

    @Column(name = "actor_phone", length = 15)
    private String actorPhone;

    @Column(name = "actor_role", length = 20)
    private String actorRole;

    @Column(name = "reason", length = 300)
    private String reason;

    @Column(name = "before_values", nullable = false)
    private String beforeValues;

    @Column(name = "after_values", nullable = false)
    private String afterValues;

    @Column(name = "request_id", nullable = false, unique = true)
    private UUID requestId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}

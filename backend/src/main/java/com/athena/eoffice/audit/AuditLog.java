package com.athena.eoffice.audit;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Immutable;

import java.time.Instant;

/**
 * One link of the tamper-evident audit chain. Rows are never updated (Hibernate {@code @Immutable}) and
 * each carries {@code hash = SHA-256(seq | prevHash | timestamp | actor | action | entityType | entityId | details)}.
 */
@Entity
@Immutable
@Table(name = "audit_logs")
@Getter @NoArgsConstructor @AllArgsConstructor @Builder
public class AuditLog {

    /** Gap-free sequence assigned under the chain-head lock (not a DB sequence). */
    @Id
    private Long seq;

    @Column(name = "event_time", nullable = false)
    private Instant timestamp;

    @Column(name = "actor_id")
    private Long actorId;

    @Column(nullable = false, length = 20)
    private String action;

    @Column(name = "entity_type", nullable = false, length = 50)
    private String entityType;

    @Column(name = "entity_id")
    private Long entityId;

    /** Canonical JSON (sorted keys) of the change details. */
    @Column(length = 4000)
    private String details;

    @Column(name = "prev_hash", nullable = false, length = 64)
    private String prevHash;

    @Column(nullable = false, length = 64)
    private String hash;
}

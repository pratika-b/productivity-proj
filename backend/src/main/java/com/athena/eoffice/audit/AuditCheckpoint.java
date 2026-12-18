package com.athena.eoffice.audit;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/** A signed statement "at {@code seq} the audit chain head hash was {@code headHash}", exportable and verifiable off-system. */
@Entity
@Table(name = "audit_checkpoints", uniqueConstraints = @UniqueConstraint(name = "uk_ckpt_seq", columnNames = "seq"))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class AuditCheckpoint {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false) private long seq;
    @Column(name = "head_hash", nullable = false, length = 64) private String headHash;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    /** First 16 hex chars of SHA-256 of the signing public key. */
    @Column(name = "key_id", nullable = false, length = 16) private String keyId;
    /** Ed25519 signature (base64) over {@link AuditSigner#message}. */
    @Column(nullable = false, length = 200) private String signature;
}

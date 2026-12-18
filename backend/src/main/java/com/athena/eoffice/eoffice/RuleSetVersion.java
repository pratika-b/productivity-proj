package com.athena.eoffice.eoffice;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/** Immutable, content-addressed snapshot of the active linking rules (version = id). */
@Entity
@Table(name = "rule_set_versions", uniqueConstraints = @UniqueConstraint(name = "uk_ruleset_hash", columnNames = "hash"))
@Getter @NoArgsConstructor @AllArgsConstructor @Builder
public class RuleSetVersion {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 64) private String hash;
    @Column(name = "rules_json", nullable = false, columnDefinition = "text") private String rulesJson;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
}

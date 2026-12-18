package com.athena.eoffice.audit;

import jakarta.persistence.*;
import lombok.*;

/** Single-row table holding the chain tip; locked ({@code FOR UPDATE}) to serialise appends. */
@Entity
@Table(name = "audit_chain_head")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
public class AuditChainHead {
    @Id
    private Long id;
    @Column(name = "last_seq", nullable = false)
    private long lastSeq;
    @Column(name = "last_hash", nullable = false, length = 64)
    private String lastHash;
}

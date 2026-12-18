package com.athena.eoffice.engagement;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "surveys")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Survey {
    public enum Status { OPEN, CLOSED }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 300) private String title;
    @Column(name = "created_by", nullable = false) private Long createdBy;
    /** Minimum respondents in a group before any aggregate for it is shown (never below the system floor). */
    @Column(name = "min_group_size", nullable = false) private int minGroupSize;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 10) private Status status;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
}

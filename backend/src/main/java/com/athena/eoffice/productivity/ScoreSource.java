package com.athena.eoffice.productivity;

import jakarta.persistence.*;
import lombok.*;

/** Links a stored score component back to the record that produced it (event, work item, task or goal). */
@Entity
@Table(name = "score_sources", indexes = @Index(name = "ix_src_score", columnList = "score_id"))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ScoreSource {
    public static final String EVENT = "EVENT", WORK_ITEM = "WORK_ITEM", TASK = "TASK", GOAL = "GOAL";

    @Id @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "src_seq")
    @SequenceGenerator(name = "src_seq", sequenceName = "src_seq", allocationSize = 500)
    private Long id;
    @Column(name = "score_id", nullable = false) private Long scoreId;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) private Component component;
    @Column(name = "source_type", nullable = false, length = 12) private String sourceType;
    @Column(name = "source_id", nullable = false) private Long sourceId;
    @Column(length = 160) private String note;
}

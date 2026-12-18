package com.athena.eoffice.productivity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * One employee's score for one period. Every component is stored (null = no data in the period) together with the
 * weights actually applied (configured weights renormalised over the components that had data).
 */
@Entity
@Table(name = "productivity_scores",
       uniqueConstraints = @UniqueConstraint(name = "uk_score_user_period", columnNames = {"user_id", "period_start", "period_end"}),
       indexes = @Index(name = "ix_score_user_end", columnList = "user_id,period_end"))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ProductivityScore {
    @Id @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "score_seq")
    @SequenceGenerator(name = "score_seq", sequenceName = "score_seq", allocationSize = 200)
    private Long id;

    @Column(name = "user_id", nullable = false) private Long userId;
    @Column(name = "period_start", nullable = false) private Instant periodStart;
    @Column(name = "period_end", nullable = false) private Instant periodEnd;
    @Column(length = 80) private String cycle;

    @Column(name = "goal_achievement") private Double goalAchievement;
    private Double timeliness;
    private Double quality;
    private Double workload;
    @Column(nullable = false) private double overall;

    /** Weights applied after renormalisation (0 for components without data). */
    @Column(name = "w_goal", nullable = false) private double wGoal;
    @Column(name = "w_timeliness", nullable = false) private double wTimeliness;
    @Column(name = "w_quality", nullable = false) private double wQuality;
    @Column(name = "w_workload", nullable = false) private double wWorkload;
    @Column(name = "weight_set_id", nullable = false) private Long weightSetId;
    @Column(name = "computed_at", nullable = false) private Instant computedAt;

    /** Provenance: everything needed to recompute this score as a pure function (see ScoreCalculator). */
    @Column(name = "rule_set_version") private Long ruleSetVersion;
    /** Transaction-time cutoff: only events ingested at or before this instant were visible to the computation. */
    @Column(name = "ingest_cutoff") private Instant ingestCutoff;
    @Column(name = "inputs_hash", length = 64) private String inputsHash;
    @Column(name = "events_hash", length = 64) private String eventsHash;
    @Column(name = "result_hash", length = 64) private String resultHash;
    /** Canonical mutable inputs (goal progress, tasks) plus the event leaf digests used. */
    @Column(name = "snapshot", columnDefinition = "text") private String snapshotJson;

    public Double component(Component c) {
        return switch (c) { case GOAL_ACHIEVEMENT -> goalAchievement; case TIMELINESS -> timeliness;
            case QUALITY -> quality; case WORKLOAD -> workload; };
    }
}

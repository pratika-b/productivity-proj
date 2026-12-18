package com.athena.eoffice.productivity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/** An immutable, versioned weight configuration (id = version). The latest row is the active configuration. */
@Entity
@Table(name = "score_weight_sets")
@Getter @NoArgsConstructor @AllArgsConstructor @Builder
public class ScoreWeightSet {
    public static final double W_GOAL = 0.40, W_TIMELINESS = 0.25, W_QUALITY = 0.20, W_WORKLOAD = 0.15;

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "w_goal", nullable = false) private double goalAchievement;
    @Column(name = "w_timeliness", nullable = false) private double timeliness;
    @Column(name = "w_quality", nullable = false) private double quality;
    @Column(name = "w_workload", nullable = false) private double workload;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "created_by") private Long createdBy;

    public double of(Component c) {
        return switch (c) { case GOAL_ACHIEVEMENT -> goalAchievement; case TIMELINESS -> timeliness;
            case QUALITY -> quality; case WORKLOAD -> workload; };
    }
}

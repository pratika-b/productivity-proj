package com.athena.eoffice.goal;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "key_results", indexes = @Index(name = "ix_kr_goal", columnList = "goal_id"))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class KeyResult {
    @Id @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "kr_seq")
    @SequenceGenerator(name = "kr_seq", sequenceName = "kr_seq", allocationSize = 100)
    private Long id;

    @Column(name = "goal_id", nullable = false)
    private Long goalId;

    @Column(nullable = false, length = 300)
    private String title;

    @Enumerated(EnumType.STRING) @Column(name = "metric_type", nullable = false, length = 20)
    private MetricType metricType;

    @Column(name = "target_value", nullable = false)
    private double targetValue;
    @Column(name = "current_value", nullable = false)
    private double currentValue;

    @Column(length = 50)
    private String unit;

    /** Relative weight inside the parent goal's weighted average. */
    @Column(nullable = false)
    private double weight;

    /** Server-computed 0..100. */
    @Column(nullable = false)
    private double progress;

    /** Derives progress from current/target; BOOLEAN is all-or-nothing. */
    public static double computeProgress(MetricType type, double current, double target) {
        if (target <= 0) return 0;
        if (type == MetricType.BOOLEAN) return current >= target ? 100 : 0;
        return Math.max(0, Math.min(100, current / target * 100));
    }
}

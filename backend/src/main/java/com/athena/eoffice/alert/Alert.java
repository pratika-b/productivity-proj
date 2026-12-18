package com.athena.eoffice.alert;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * An advisory alert. {@code advisory} is always true: alerts never change scores, goals, tasks or assignments —
 * they only prompt a human to look, and carry the explanation of why they fired.
 */
@Entity
@Table(name = "alerts",
       uniqueConstraints = @UniqueConstraint(name = "uk_alert_score_rule", columnNames = {"score_id", "rule_code"}),
       indexes = {@Index(name = "ix_alert_user", columnList = "user_id"), @Index(name = "ix_alert_score", columnList = "score_id")})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Alert {
    public enum Status { OPEN, ACKNOWLEDGED }
    public enum Severity { INFO, WARN, HIGH }

    @Id @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "alert_seq")
    @SequenceGenerator(name = "alert_seq", sequenceName = "alert_seq", allocationSize = 100)
    private Long id;
    @Column(name = "user_id", nullable = false) private Long userId;
    @Column(name = "score_id", nullable = false) private Long scoreId;
    @Column(name = "rule_code", nullable = false, length = 30) private String ruleCode;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 10) private Severity severity;
    @Column(nullable = false, length = 1000) private String explanation;
    @Builder.Default @Column(nullable = false) private boolean advisory = true;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 14) private Status status;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "acknowledged_by") private Long acknowledgedBy;
    @Column(name = "acknowledged_at") private Instant acknowledgedAt;
}

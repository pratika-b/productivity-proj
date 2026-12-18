package com.athena.eoffice.goal;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "goals", indexes = {
        @Index(name = "ix_goal_parent", columnList = "parent_goal_id"),
        @Index(name = "ix_goal_owner", columnList = "owner_id"),
        @Index(name = "ix_goal_team", columnList = "team_id"),
        @Index(name = "ix_goal_dept", columnList = "department_id")})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Goal {
    @Id @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "goal_seq")
    @SequenceGenerator(name = "goal_seq", sequenceName = "goal_seq", allocationSize = 100)
    private Long id;

    @Column(nullable = false, length = 300)
    private String title;

    @Column(length = 2000)
    private String description;

    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20)
    private GoalLevel level;

    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20)
    private GoalStatus status;

    /** Server-computed 0..100. Never accepted from clients. */
    @Column(nullable = false)
    private double progress;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;
    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Column(name = "parent_goal_id")
    private Long parentGoalId;
    @Column(name = "owner_id", nullable = false)
    private Long ownerId;
    @Column(name = "department_id")
    private Long departmentId;
    @Column(name = "team_id")
    private Long teamId;

    @Column(length = 20)
    private String cycle;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;
    @Column(name = "cancelled_by")
    private Long cancelledBy;
    @Column(name = "cancel_reason", length = 500)
    private String cancelReason;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
}

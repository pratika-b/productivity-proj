package com.athena.eoffice.goal;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "tasks", indexes = {
        @Index(name = "ix_task_kr", columnList = "key_result_id"),
        @Index(name = "ix_task_assignee", columnList = "assignee_id")})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Task {
    @Id @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "task_seq")
    @SequenceGenerator(name = "task_seq", sequenceName = "task_seq", allocationSize = 100)
    private Long id;

    @Column(name = "key_result_id", nullable = false)
    private Long keyResultId;

    @Column(nullable = false, length = 300)
    private String title;

    @Column(name = "assignee_id")
    private Long assigneeId;

    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20)
    private TaskStatus status;

    @Column(name = "due_date")
    private LocalDate dueDate;

    /** Set by the server when status becomes DONE. */
    @Column(name = "completed_at")
    private Instant completedAt;
}

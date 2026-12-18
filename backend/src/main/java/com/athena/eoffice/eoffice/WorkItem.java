package com.athena.eoffice.eoffice;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/** One e-Office file as a unit of work, assembled from its events. */
@Entity
@Table(name = "work_items",
       uniqueConstraints = @UniqueConstraint(name = "uk_workitem_file", columnNames = "file_number"),
       indexes = {@Index(name = "ix_wi_assignee_status", columnList = "assignee_id,status"),
                  @Index(name = "ix_wi_disposed_by", columnList = "disposed_by_id,disposed_at")})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class WorkItem {
    @Id @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "wi_seq")
    @SequenceGenerator(name = "wi_seq", sequenceName = "wi_seq", allocationSize = 200)
    private Long id;

    @Column(name = "file_number", nullable = false, length = 100)
    private String fileNumber;
    @Column(length = 500)
    private String subject;
    @Column(length = 100)
    private String category;

    @Column(name = "assignee_id")
    private Long assigneeId;
    @Column(name = "received_at")
    private Instant receivedAt;
    @Column(name = "due_at")
    private Instant dueAt;
    @Column(name = "disposed_at")
    private Instant disposedAt;
    @Column(name = "disposed_by_id")
    private Long disposedById;
    @Column(name = "disposal_event_id")
    private Long disposalEventId;
    @Column(name = "last_event_at")
    private Instant lastEventAt;

    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 10)
    private WorkItemStatus status;

    @Column(name = "noted_count", nullable = false)
    private int notedCount;
    @Column(name = "forward_count", nullable = false)
    private int forwardCount;

    @Column(name = "key_result_id")
    private Long keyResultId;
    @Column(name = "rule_id")
    private Long ruleId;
}

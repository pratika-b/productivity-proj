package com.athena.eoffice.eoffice;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/** An ingested event with its resolved links to employee, work item and key result (and the rule that decided the latter). */
@Entity
@Table(name = "eoffice_events",
       uniqueConstraints = @UniqueConstraint(name = "uk_eoffice_event_ext", columnNames = "external_id"),
       indexes = {@Index(name = "ix_evt_employee", columnList = "employee_id,occurred_at"),
                  @Index(name = "ix_evt_workitem", columnList = "work_item_id"),
                  @Index(name = "ix_evt_target", columnList = "target_employee_id"),
                  @Index(name = "ix_evt_ingested", columnList = "ingested_at")})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class EOfficeEvent {
    @Id @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "evt_seq")
    @SequenceGenerator(name = "evt_seq", sequenceName = "evt_seq", allocationSize = 500)
    private Long id;

    @Column(name = "external_id", nullable = false, length = 100)
    private String externalId;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20)
    private EventType type;
    @Column(name = "file_number", nullable = false, length = 100)
    private String fileNumber;
    @Column(name = "employee_code", nullable = false, length = 50)
    private String employeeCode;
    /** Valid time: when the movement happened in e-Office. */
    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;
    /** Transaction time: when this system first learned of it (millisecond precision). */
    @Column(name = "ingested_at", nullable = false)
    private Instant ingestedAt;

    @Column(name = "target_employee_code", length = 50)
    private String targetEmployeeCode;
    @Column(name = "target_employee_id")
    private Long targetEmployeeId;
    @Column(length = 500)
    private String subject;
    @Column(length = 100)
    private String category;

    @Column(name = "employee_id")
    private Long employeeId;
    @Column(name = "work_item_id")
    private Long workItemId;
    @Column(name = "key_result_id")
    private Long keyResultId;
    @Column(name = "rule_id")
    private Long ruleId;

    @Enumerated(EnumType.STRING) @Column(name = "link_status", nullable = false, length = 10)
    private LinkStatus linkStatus;
}

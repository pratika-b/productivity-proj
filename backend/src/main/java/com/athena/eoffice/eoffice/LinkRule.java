package com.athena.eoffice.eoffice;

import jakarta.persistence.*;
import lombok.*;

/**
 * Linking rule: maps files (by category and/or subject regex) to a key result. Lowest {@code priority} wins;
 * every non-null condition must match.
 */
@Entity
@Table(name = "link_rules")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class LinkRule {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 200)
    private String name;
    @Column(nullable = false)
    private int priority;
    @Column(length = 100)
    private String category;
    @Column(name = "subject_regex", length = 300)
    private String subjectRegex;
    @Column(name = "key_result_id", nullable = false)
    private Long keyResultId;
    /** When true, disposing a linked file adds 1 to the key result's current value. */
    @Column(name = "increment_on_dispose", nullable = false)
    private boolean incrementOnDispose;
    @Column(name = "sla_days")
    private Integer slaDays;
    @Column(nullable = false)
    private boolean active;
}

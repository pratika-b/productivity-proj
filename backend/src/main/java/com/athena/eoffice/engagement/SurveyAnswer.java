package com.athena.eoffice.engagement;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "survey_answers", indexes = @Index(name = "ix_sa_submission", columnList = "submission_id"))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class SurveyAnswer {
    @Id @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "sa_seq")
    @SequenceGenerator(name = "sa_seq", sequenceName = "sa_seq", allocationSize = 100)
    private Long id;
    @Column(name = "submission_id", nullable = false, length = 36) private String submissionId;
    @Column(name = "question_id", nullable = false) private Long questionId;
    @Column(name = "likert_value", nullable = false) private int value;
}

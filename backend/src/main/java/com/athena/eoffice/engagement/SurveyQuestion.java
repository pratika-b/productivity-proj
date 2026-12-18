package com.athena.eoffice.engagement;

import jakarta.persistence.*;
import lombok.*;

/** Likert-5 question (1 = strongly disagree … 5 = strongly agree). Free text is intentionally unsupported. */
@Entity
@Table(name = "survey_questions", indexes = @Index(name = "ix_sq_survey", columnList = "survey_id"))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class SurveyQuestion {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "survey_id", nullable = false) private Long surveyId;
    @Column(nullable = false, length = 500) private String text;
    @Column(name = "order_index", nullable = false) private int orderIndex;
}

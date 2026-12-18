package com.athena.eoffice.engagement;

import jakarta.persistence.*;
import lombok.*;

/** Who has responded (for one-response-per-user). Deliberately holds no answers, group, or timestamp. */
@Entity
@Table(name = "survey_participations",
       uniqueConstraints = @UniqueConstraint(name = "uk_participation", columnNames = {"survey_id", "user_id"}))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class SurveyParticipation {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "survey_id", nullable = false) private Long surveyId;
    @Column(name = "user_id", nullable = false) private Long userId;
}

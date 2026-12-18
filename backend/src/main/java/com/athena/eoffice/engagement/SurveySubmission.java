package com.athena.eoffice.engagement;

import jakarta.persistence.*;
import lombok.*;

/**
 * One anonymous response: random UUID id, the respondent's department/team at response time, and no user reference,
 * no timestamp. It cannot be joined to {@link SurveyParticipation} by any column.
 */
@Entity
@Table(name = "survey_submissions", indexes = @Index(name = "ix_ss_survey", columnList = "survey_id"))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class SurveySubmission {
    @Id @Column(length = 36) private String id;
    @Column(name = "survey_id", nullable = false) private Long surveyId;
    @Column(name = "department_id") private Long departmentId;
    @Column(name = "team_id") private Long teamId;
}

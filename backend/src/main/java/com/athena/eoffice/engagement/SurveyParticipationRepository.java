package com.athena.eoffice.engagement;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SurveyParticipationRepository extends JpaRepository<SurveyParticipation, Long> {
    boolean existsBySurveyIdAndUserId(Long surveyId, Long userId);
}

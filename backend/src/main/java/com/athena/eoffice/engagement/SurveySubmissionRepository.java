package com.athena.eoffice.engagement;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface SurveySubmissionRepository extends JpaRepository<SurveySubmission, String> {

    /** [departmentId, teamId, respondents] */
    @Query("select s.departmentId, s.teamId, count(s.id) from SurveySubmission s where s.surveyId = :sid group by s.departmentId, s.teamId")
    List<Object[]> countByGroup(@Param("sid") Long surveyId);

    /** [departmentId, teamId, questionId, sum(value), count(value)] */
    @Query("select s.departmentId, s.teamId, a.questionId, sum(a.value), count(a.id) from SurveyAnswer a, SurveySubmission s " +
           "where a.submissionId = s.id and s.surveyId = :sid group by s.departmentId, s.teamId, a.questionId")
    List<Object[]> sumsByGroup(@Param("sid") Long surveyId);
}

package com.athena.eoffice.goal;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface GoalRepository extends JpaRepository<Goal, Long> {
    List<Goal> findByParentGoalId(Long parentId);

    @Query("select g from Goal g where g.level = com.athena.eoffice.goal.GoalLevel.INDIVIDUAL " +
           "and g.status <> com.athena.eoffice.goal.GoalStatus.CANCELLED and g.ownerId in :ids " +
           "and g.startDate <= :to and g.dueDate >= :from")
    List<Goal> findActiveIndividualGoals(@Param("ids") Collection<Long> ids,
                                         @Param("from") LocalDate from, @Param("to") LocalDate to);

    @Query("select g from Goal g where (:level is null or g.level = :level) and (:status is null or g.status = :status) " +
           "and (:owner is null or g.ownerId = :owner) and (:dept is null or g.departmentId = :dept) " +
           "and (:team is null or g.teamId = :team) order by g.id")
    List<Goal> search(@Param("level") GoalLevel level, @Param("status") GoalStatus status, @Param("owner") Long owner,
                      @Param("dept") Long dept, @Param("team") Long team, org.springframework.data.domain.Pageable p);
}

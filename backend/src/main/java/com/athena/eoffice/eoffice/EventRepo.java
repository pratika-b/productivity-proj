package com.athena.eoffice.eoffice;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface EventRepo extends JpaRepository<EOfficeEvent, Long> {
    @Query("select e.externalId from EOfficeEvent e where e.externalId in :ids")
    List<String> findExistingExternalIds(@Param("ids") Collection<String> ids);

    List<EOfficeEvent> findByEmployeeIdOrderByOccurredAtDesc(Long employeeId, Pageable p);

    List<EOfficeEvent> findByIdIn(Collection<Long> ids);

    /** Files with any event (as actor or as forward target) for these employees, as known at {@code cutoff}. */
    @Query("select distinct e.workItemId from EOfficeEvent e where e.workItemId is not null and e.ingestedAt <= :cutoff "
         + "and (e.employeeId in :ids or e.targetEmployeeId in :ids)")
    List<Long> findTouchedWorkItems(@Param("ids") Collection<Long> ids, @Param("cutoff") Instant cutoff);

    /** Events of the given files visible to a score: transaction time up to the cutoff, valid time before period end. */
    @Query("select e from EOfficeEvent e where e.workItemId in :items and e.ingestedAt <= :cutoff and e.occurredAt < :to")
    List<EOfficeEvent> findForScoring(@Param("items") Collection<Long> items, @Param("cutoff") Instant cutoff, @Param("to") Instant to);

    @Query("select count(e) from EOfficeEvent e where e.workItemId in :items and e.ingestedAt > :cutoff and e.occurredAt < :to")
    long countLateForScoring(@Param("items") Collection<Long> items, @Param("cutoff") Instant cutoff, @Param("to") Instant to);

    List<EOfficeEvent> findByWorkItemIdOrderByOccurredAtAscIdAsc(Long workItemId);

    /** (workItemId, employeeId, targetEmployeeId) of the events of the given files - who is involved in which file. */
    @Query("select distinct e.workItemId, e.employeeId, e.targetEmployeeId from EOfficeEvent e where e.workItemId in :items")
    List<Object[]> findInvolvement(@Param("items") Collection<Long> items);

    List<EOfficeEvent> findByFileNumberStartingWith(String prefix);
}

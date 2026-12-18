package com.athena.eoffice.eoffice;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface EventRepo extends JpaRepository<EOfficeEvent, Long> {
    @Query("select e.externalId from EOfficeEvent e where e.externalId in :ids")
    List<String> findExistingExternalIds(@Param("ids") Collection<String> ids);

    List<EOfficeEvent> findByEmployeeIdOrderByOccurredAtDesc(Long employeeId, Pageable p);

    List<EOfficeEvent> findByIdIn(Collection<Long> ids);
}

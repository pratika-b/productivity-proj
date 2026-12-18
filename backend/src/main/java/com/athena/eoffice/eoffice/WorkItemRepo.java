package com.athena.eoffice.eoffice;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface WorkItemRepo extends JpaRepository<WorkItem, Long> {
    List<WorkItem> findByFileNumberIn(Collection<String> fileNumbers);

    List<WorkItem> findByAssigneeIdOrderByIdDesc(Long assigneeId, Pageable p);

    @Query("select w from WorkItem w where w.disposedById in :ids and w.status = com.athena.eoffice.eoffice.WorkItemStatus.DISPOSED " +
           "and w.disposedAt >= :from and w.disposedAt < :to")
    List<WorkItem> findDisposedBetween(@Param("ids") Collection<Long> ids, @Param("from") java.time.Instant from,
                                       @Param("to") java.time.Instant to);

    /** Items an employee holds at instant {@code to}: received before it and not disposed before it. */
    @Query("select w from WorkItem w where w.assigneeId in :ids and w.receivedAt < :to " +
           "and (w.disposedAt is null or w.disposedAt >= :to)")
    List<WorkItem> findHeldAt(@Param("ids") Collection<Long> ids, @Param("to") java.time.Instant to);
}

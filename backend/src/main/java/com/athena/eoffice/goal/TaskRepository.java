package com.athena.eoffice.goal;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

public interface TaskRepository extends JpaRepository<Task, Long> {
    List<Task> findByKeyResultId(Long keyResultId);
    List<Task> findByAssigneeIdIn(Collection<Long> assigneeIds);
}

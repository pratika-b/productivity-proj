package com.athena.eoffice.eoffice;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface RuleRepo extends JpaRepository<LinkRule, Long> {
    List<LinkRule> findByActiveTrueOrderByPriorityAscIdAsc();
}

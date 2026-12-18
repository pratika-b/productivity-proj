package com.athena.eoffice.productivity;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface ScoreRepository extends JpaRepository<ProductivityScore, Long> {
    List<ProductivityScore> findByUserIdInAndPeriodStartAndPeriodEnd(Collection<Long> userIds, Instant start, Instant end);

    List<ProductivityScore> findByUserIdOrderByPeriodEndDesc(Long userId, Pageable p);

    @Query("select s from ProductivityScore s where s.userId in :ids and s.periodEnd <= :start order by s.periodEnd desc")
    List<ProductivityScore> findEarlier(@Param("ids") Collection<Long> ids, @Param("start") Instant start);

    @Query("select s from ProductivityScore s where s.userId in :ids and s.periodEnd > :after")
    List<ProductivityScore> findAffectedBy(@Param("ids") Collection<Long> ids, @Param("after") Instant after);
}

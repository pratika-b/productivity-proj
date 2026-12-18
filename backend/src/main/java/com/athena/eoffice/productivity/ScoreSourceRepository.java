package com.athena.eoffice.productivity;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface ScoreSourceRepository extends JpaRepository<ScoreSource, Long> {
    List<ScoreSource> findByScoreIdOrderByComponentAscIdAsc(Long scoreId);

    @Modifying
    @Query("delete from ScoreSource s where s.scoreId in :ids")
    void deleteByScoreIds(@Param("ids") Collection<Long> ids);
}

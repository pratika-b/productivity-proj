package com.athena.eoffice.alert;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface AlertRepository extends JpaRepository<Alert, Long> {
    @Query("select a from Alert a where (:user is null or a.userId = :user) and (:status is null or a.status = :status) order by a.id desc")
    List<Alert> search(@Param("user") Long user, @Param("status") Alert.Status status, Pageable p);

    List<Alert> findByScoreIdIn(Collection<Long> scoreIds);

    @Modifying
    @Query("delete from Alert a where a.scoreId in :ids")
    void deleteByScoreIds(@Param("ids") Collection<Long> ids);
}

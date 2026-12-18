package com.athena.eoffice.audit;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {
    List<AuditLog> findBySeqGreaterThanOrderBySeqAsc(long seq, Pageable pageable);
    java.util.Optional<AuditLog> findBySeq(long seq);
}

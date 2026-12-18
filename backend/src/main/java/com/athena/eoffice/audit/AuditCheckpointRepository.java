package com.athena.eoffice.audit;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AuditCheckpointRepository extends JpaRepository<AuditCheckpoint, Long> {
    List<AuditCheckpoint> findAllByOrderBySeqAsc();
    Optional<AuditCheckpoint> findFirstByOrderBySeqDesc();
}

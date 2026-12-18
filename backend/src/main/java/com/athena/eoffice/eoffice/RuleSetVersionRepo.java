package com.athena.eoffice.eoffice;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface RuleSetVersionRepo extends JpaRepository<RuleSetVersion, Long> {
    Optional<RuleSetVersion> findByHash(String hash);
}

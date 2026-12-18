package com.athena.eoffice.productivity;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface WeightSetRepository extends JpaRepository<ScoreWeightSet, Long> {
    Optional<ScoreWeightSet> findFirstByOrderByIdDesc();
}

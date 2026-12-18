package com.athena.eoffice.bench;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Small seeded stack on H2: the harness runs and incremental == full recompute for every score. */
@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(properties = "app.bench.enabled=true")
class LateEventExperimentTest {
    @Autowired BenchSeeder seeder;
    @Autowired LateEventExperiment experiment;

    @SuppressWarnings("unchecked")
    @Test
    void incrementalRescoringEqualsFullRecomputeAndTouchesFewerScores() {
        seeder.seed(200, 4, 5L);
        Map<String, Object> r = experiment.run(List.of(1, 20), 3L);
        List<Map<String, Object>> rounds = (List<Map<String, Object>>) r.get("rounds");
        assertEquals(2, rounds.size());
        for (Map<String, Object> round : rounds) {
            assertEquals(0L, ((Number) round.get("incrementalVsFullMismatches")).longValue());
            assertTrue(((Number) round.get("scoresRecomputedIncrementally")).longValue() < ((Number) round.get("totalScores")).longValue());
            assertTrue(((Number) round.get("lateEvents")).intValue() > 0);
        }
    }
}

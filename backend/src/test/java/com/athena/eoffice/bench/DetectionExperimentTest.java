package com.athena.eoffice.bench;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Small-scale run of the detection experiment on H2: checks the harness is internally consistent. */
@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(properties = "app.bench.enabled=true")
class DetectionExperimentTest {

    @Autowired DetectionExperiment experiment;
    @Autowired ObjectMapper json;

    @SuppressWarnings("unchecked")
    @Test
    void confusionMatricesAreConsistentAndLargeDropsAreFoundMoreOftenThanSmallOnes() throws Exception {
        Map<String, Object> r = experiment.run(150, 4, 0.2, List.of(0.1, 0.5), 7L);
        System.out.println("DETECTION-RESULT " + json.writeValueAsString(r));
        List<Map<String, Object>> cohorts = (List<Map<String, Object>>) r.get("cohorts");
        assertEquals(3, cohorts.size());   // control + 2 magnitudes
        for (Map<String, Object> c : cohorts) {
            for (String det : List.of("scoreDropDetector", "anyDropDetector")) {
                Map<String, Object> m = (Map<String, Object>) c.get(det);
                int tp = (int) m.get("tp"), fp = (int) m.get("fp"), fn = (int) m.get("fn"), tn = (int) m.get("tn");
                assertEquals((int) c.get("cohortSize"), tp + fp + fn + tn);
                assertEquals((int) c.get("injectedCount"), tp + fn);
            }
        }
        assertEquals(0, (int) cohorts.get(0).get("injectedCount"), "control cohort has no injected drops");
        double recallSmall = (double) ((Map<String, Object>) cohorts.get(1).get("scoreDropDetector")).get("recall");
        double recallLarge = (double) ((Map<String, Object>) cohorts.get(2).get("scoreDropDetector")).get("recall");
        assertTrue(recallLarge >= recallSmall, "recall should not fall as the injected drop grows");
    }
}

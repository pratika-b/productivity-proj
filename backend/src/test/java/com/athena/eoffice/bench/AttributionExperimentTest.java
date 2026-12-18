package com.athena.eoffice.bench;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(properties = "app.bench.enabled=true")
class AttributionExperimentTest {
    @Autowired AttributionExperiment experiment;

    @SuppressWarnings("unchecked")
    @Test
    void replayIsExactOnACleanLogAndNeverWorseThanCurrentAssigneeThere() {
        Map<String, Object> r = experiment.run(60, 300, List.of(0.4), 11L);
        for (Map<String, Object> row : (List<Map<String, Object>>) r.get("results")) {
            Map<String, Object> replay = (Map<String, Object>) row.get("replay"), cur = (Map<String, Object>) row.get("currentAssignee");
            if (row.get("scenario").equals("clean") || row.get("scenario").equals("out_of_order")) {
                assertEquals(0.0, ((Number) replay.get("l1ErrorShareOfDwell")).doubleValue(), 1e-9, row.toString());
                assertTrue(((Number) cur.get("l1ErrorShareOfDwell")).doubleValue() > 0.0, "baseline must be wrong when files are forwarded: " + row);
            }
        }
    }
}

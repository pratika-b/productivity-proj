package com.athena.eoffice.productivity;

import com.athena.eoffice.support.ScoringFixture;
import com.athena.eoffice.user.User;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ProductivityScoreTest extends ScoringFixture {

    @Autowired ScoreRepository scoreRepo;
    @Autowired ScoreSourceRepository sourceRepo;
    @Autowired WeightSetRepository weightRepo;

    @BeforeEach void setUp() { baseSetup(); }

    /** 4 files disposed in P1: 3 on time, 1 late; 3 noted, 1 not noted; goal progress 50. */
    private User knownEmployee() {
        User u = employee();
        individualGoal(u, 50.0);
        Instant r = Instant.parse("2026-06-02T08:00:00Z");
        file(u, r, 24, true);
        file(u, r.plusSeconds(86400), 48, true);
        file(u, r.plusSeconds(2 * 86400), 72, true);
        file(u, r.plusSeconds(3 * 86400), 24 * 10, false);   // late (> 7 days) and not noted
        return u;
    }

    private ProductivityScore computeOne(User u) {
        scoreService.compute(P1_START, P1_END, "2026-06", List.of(u.getId()), admin.getId());
        return scoreRepo.findByUserIdInAndPeriodStartAndPeriodEnd(List.of(u.getId()), P1_START, P1_END).get(0);
    }

    @Test
    void defaultWeightsAreFortyTwentyFiveTwentyFifteen() {
        var w = scoreService.activeWeights();
        assertEquals(0.40, w.getGoalAchievement(), 1e-12);
        assertEquals(0.25, w.getTimeliness(), 1e-12);
        assertEquals(0.20, w.getQuality(), 1e-12);
        assertEquals(0.15, w.getWorkload(), 1e-12);
    }

    @Test
    void scoreMatchesHandComputedValueAndAllComponentsAreStored() {
        User u = knownEmployee();
        ProductivityScore s = computeOne(u);
        assertEquals(50.0, s.getGoalAchievement(), 1e-9);
        assertEquals(75.0, s.getTimeliness(), 1e-9);     // 3 of 4 on time
        assertEquals(75.0, s.getQuality(), 1e-9);        // 3 of 4 noted
        assertEquals(100.0, s.getWorkload(), 1e-9);      // nothing open
        assertEquals(0.40 * 50 + 0.25 * 75 + 0.20 * 75 + 0.15 * 100, s.getOverall(), 1e-9);   // 68.75
        assertEquals(68.75, s.getOverall(), 1e-9);
        assertEquals(0.40, s.getWGoal(), 1e-12);
        assertEquals(scoreService.activeWeights().getId(), s.getWeightSetId());
    }

    @Test
    void weightsAreConfigurableAndRecomputeReplacesTheScore() {
        User u = knownEmployee();
        computeOne(u);
        scoreService.setWeights(0.1, 0.2, 0.3, 0.4, admin.getId());
        ProductivityScore s = computeOne(u);
        assertEquals(0.1 * 50 + 0.2 * 75 + 0.3 * 75 + 0.4 * 100, s.getOverall(), 1e-9);    // 82.5
        assertEquals(1, scoreRepo.findByUserIdInAndPeriodStartAndPeriodEnd(List.of(u.getId()), P1_START, P1_END).size());
        long srcCount = sourceRepo.findByScoreIdOrderByComponentAscIdAsc(s.getId()).size();
        computeOne(u);
        assertEquals(srcCount, sourceRepo.findByScoreIdOrderByComponentAscIdAsc(s.getId()).size(), "recompute must not duplicate sources");
        scoreService.setWeights(0.40, 0.25, 0.20, 0.15, admin.getId());
    }

    @Test
    void componentsWithoutDataAreRenormalisedAndRecorded() {
        User u = employee();           // no goal, no files -> only WORKLOAD has data
        ProductivityScore s = computeOne(u);
        assertNull(s.getGoalAchievement());
        assertNull(s.getTimeliness());
        assertNull(s.getQuality());
        assertEquals(1.0, s.getWWorkload(), 1e-12);
        assertEquals(0.0, s.getWGoal(), 1e-12);
        assertEquals(100.0, s.getOverall(), 1e-9);
    }

    @Test
    void workloadDropsWhenOpenItemsExceedCapacity() {
        User u = employee();
        for (int i = 0; i < 20; i++) file(u, Instant.parse("2026-06-10T08:00:00Z"), -1, true);   // 20 open items, capacity 15
        ProductivityScore s = computeOne(u);
        assertEquals(100.0 * 15 / 20, s.getWorkload(), 1e-9);
    }

    @Test
    void invalidWeightsAreRejected() throws Exception {
        var bad = Map.of("goalAchievement", 0.5, "timeliness", 0.5, "quality", 0.5, "workload", 0.5);
        mvc.perform(authed(put("/productivity/weights"), admin, bad)).andExpect(status().isBadRequest());
        var neg = Map.of("goalAchievement", -0.1, "timeliness", 0.6, "quality", 0.3, "workload", 0.2);
        mvc.perform(authed(put("/productivity/weights"), admin, neg)).andExpect(status().isBadRequest());
        mvc.perform(authed(put("/productivity/weights"), employee(), Map.of("goalAchievement", 0.25, "timeliness", 0.25,
                "quality", 0.25, "workload", 0.25))).andExpect(status().isForbidden());
        var ok = Map.of("goalAchievement", 0.25, "timeliness", 0.25, "quality", 0.25, "workload", 0.25);
        mvc.perform(authed(put("/productivity/weights"), admin, ok)).andExpect(status().isOk());
        assertEquals(0.25, weightRepo.findFirstByOrderByIdDesc().orElseThrow().getQuality(), 1e-12);
        scoreService.setWeights(0.40, 0.25, 0.20, 0.15, admin.getId());
    }

    @Test
    void everyScoreIsTraceableToItsSourceEvents() throws Exception {
        User u = knownEmployee();
        ProductivityScore s = computeOne(u);
        var res = mvc.perform(authed(get("/productivity/scores/" + s.getId() + "/trace"), u)).andExpect(status().isOk()).andReturn();
        JsonNode comps = data(res).get("components");
        assertEquals(1, comps.get("GOAL_ACHIEVEMENT").get("sourceCount").asInt());
        assertEquals(4, comps.get("TIMELINESS").get("sourceCount").asInt());
        assertEquals(4, comps.get("QUALITY").get("sourceCount").asInt());
        assertEquals(0.25, comps.get("TIMELINESS").get("appliedWeight").asDouble(), 1e-12);
        for (JsonNode src : comps.get("TIMELINESS").get("sources")) {
            assertEquals("EVENT", src.get("type").asText());
            JsonNode rec = src.get("record");
            assertEquals("FILE_DISPOSED", rec.get("type").asText());
            assertEquals(u.getId(), rec.get("employeeId").asLong());
            assertFalse(rec.get("occurredAt").isNull());
            assertTrue(Instant.parse(rec.get("occurredAt").asText()).isBefore(P1_END));
        }
        // exactly one late disposal appears in the timeliness trace
        long late = 0;
        for (JsonNode src : comps.get("TIMELINESS").get("sources")) if (src.get("note").asText().startsWith("disposed late")) late++;
        assertEquals(1, late);

        // access control on the trace
        mvc.perform(authed(get("/productivity/scores/" + s.getId() + "/trace"), employee())).andExpect(status().isForbidden());
        mvc.perform(authed(get("/productivity/scores/" + s.getId() + "/trace"), admin)).andExpect(status().isOk());
    }

    @Test
    void computeEndpointIsAdminOnly() throws Exception {
        User u = employee();
        var body = Map.of("from", P1_START.toString(), "to", P1_END.toString(), "userIds", List.of(u.getId()));
        mvc.perform(authed(post("/productivity/scores/compute"), u, body)).andExpect(status().isForbidden());
        var r = mvc.perform(authed(post("/productivity/scores/compute"), admin, body)).andExpect(status().isOk()).andReturn();
        assertEquals(1, data(r).get("scoresComputed").asInt());
    }
}

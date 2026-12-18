package com.athena.eoffice.productivity;

import com.athena.eoffice.eoffice.*;
import com.athena.eoffice.eoffice.replay.MovementReplay.Ev;
import com.athena.eoffice.support.ScoringFixture;
import com.athena.eoffice.user.User;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.util.List;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class VerifiableScoreTest extends ScoringFixture {
    @Autowired ScoreRepository scoreRepo;
    @Autowired ScoreVerifier verifier;
    @Autowired RuleRepo ruleRepo;

    @BeforeEach void setUp() { baseSetup(); }

    private static final Instant R = Instant.parse("2026-06-02T08:00:00Z");

    private User scored() {
        User u = employee();
        individualGoal(u, 40.0);
        file(u, R, 24, true);
        file(u, R.plusSeconds(86400), 48, true);
        file(u, R.plusSeconds(2 * 86400), 24 * 10, false);
        return u;
    }

    private ProductivityScore compute(User u) {
        scoreService.compute(P1_START, P1_END, "t", List.of(u.getId()), admin.getId());
        return scoreRepo.findByUserIdInAndPeriodStartAndPeriodEnd(List.of(u.getId()), P1_START, P1_END).get(0);
    }

    private ScoreVerifier.Verification verify(ProductivityScore s) { return verifier.verify(s.getId()); }

    private boolean has(ScoreVerifier.Verification v, String code) { return v.findings().stream().anyMatch(f -> f.code().equals(code)); }

    @Test
    void untouchedScoreVerifiesAndRecomputationIsDeterministic() {
        User u = scored();
        ProductivityScore a = compute(u);
        var v = verify(a);
        assertEquals("VERIFIED", v.verdict(), v.findings().toString());
        assertEquals(v.storedResultHash(), v.recomputedResultHash());
        assertEquals(a.getInputsHash(), v.recomputedInputsHash());
        ProductivityScore b = compute(u);          // recompute -> identical hashes (pure function of unchanged inputs)
        assertEquals(a.getInputsHash(), b.getInputsHash());
        assertEquals(a.getResultHash(), b.getResultHash());
        assertEquals(a.getRuleSetVersion(), b.getRuleSetVersion());
    }

    @Test
    void modifiedEventIsDetected() {
        User u = scored();
        ProductivityScore s = compute(u);
        Long evId = jdbc.queryForObject("select min(id) from eoffice_events where employee_id = ? and type = 'FILE_DISPOSED'", Long.class, u.getId());
        jdbc.update("update eoffice_events set occurred_at = occurred_at - interval '1' day where id = ?", evId);
        var v = verify(s);
        assertTrue(v.tamperDetected());
        assertEquals("TAMPERED", v.verdict());
        assertTrue(has(v, "EVENT_MODIFIED"), v.findings().toString());
    }

    @Test
    void deletedEventIsDetected() {
        User u = scored();
        ProductivityScore s = compute(u);
        Long evId = jdbc.queryForObject("select min(id) from eoffice_events where employee_id = ? and type = 'FILE_NOTED'", Long.class, u.getId());
        jdbc.update("delete from eoffice_events where id = ?", evId);
        var v = verify(s);
        assertTrue(has(v, "EVENT_DELETED"), v.findings().toString());
        assertTrue(v.tamperDetected());
    }

    @Test
    void backdatedInsertedEventIsDetected() {
        User u = scored();
        ProductivityScore s = compute(u);
        ingestion.ingest(List.of(new EOfficeEventDto("late-x", EventType.FILE_RECEIVED, "F-late-x", u.getEmployeeId(), null,
                R.plusSeconds(5 * 86400), "s", "NOCAT")), admin.getId(), "test");
        // legitimate late arrival first: stale, not tampering
        var stale = verify(s);
        assertEquals("VERIFIED_STALE", stale.verdict(), stale.findings().toString());
        assertEquals(1, stale.staleEvents());
        assertFalse(stale.tamperDetected());
        // now someone rewrites its ingest time to look as though it was always there
        jdbc.update("update eoffice_events set ingested_at = ? where external_id = 'late-x'", java.sql.Timestamp.from(s.getIngestCutoff().minusSeconds(60)));
        var v = verify(s);
        assertTrue(has(v, "EVENT_BACKDATED_INSERT"), v.findings().toString());
    }

    @Test
    void editedScoreRowIsDetected() {
        User u = scored();
        ProductivityScore s = compute(u);
        jdbc.update("update productivity_scores set overall = 99.5 where id = ?", s.getId());
        var v = verify(s);
        assertEquals("TAMPERED", v.verdict());
        assertTrue(has(v, "SCORE_ROW_ALTERED"));
        // a more careful forger also rewrites the stored result hash to match the forged row: still caught by recomputation
        String forged = ScoreProvenance.resultHash(s.getGoalAchievement(), s.getTimeliness(), s.getQuality(), s.getWorkload(), 99.5,
                s.getWGoal(), s.getWTimeliness(), s.getWQuality(), s.getWWorkload());
        jdbc.update("update productivity_scores set result_hash = ? where id = ?", forged, s.getId());
        v = verify(s);
        assertFalse(has(v, "SCORE_ROW_ALTERED"));
        assertTrue(has(v, "RESULT_MISMATCH"), v.findings().toString());
        assertTrue(v.tamperDetected());
    }

    @Test
    void editedWeightRowIsDetected() {
        User u = scored();
        ProductivityScore s = compute(u);
        jdbc.update("update score_weight_sets set w_goal = 0.10, w_workload = 0.45 where id = ?", s.getWeightSetId());
        var v = verify(s);
        assertEquals("TAMPERED", v.verdict());
        assertTrue(has(v, "INPUTS_HASH_MISMATCH") || has(v, "RESULT_MISMATCH"), v.findings().toString());
        jdbc.update("update score_weight_sets set w_goal = 0.40, w_workload = 0.15 where id = ?", s.getWeightSetId());
        assertEquals("VERIFIED", verify(s).verdict());
    }

    @Test
    void editedRuleSnapshotIsDetected() {
        User u = employee();
        var g = individualGoal(u, 10.0);
        var kr = krRepo.save(com.athena.eoffice.goal.KeyResult.builder().goalId(g.getId()).title("k").metricType(com.athena.eoffice.goal.MetricType.NUMBER)
                .targetValue(10).weight(1).build());
        ruleRepo.save(LinkRule.builder().name("sla2-" + next()).priority(1).category("SLA2").keyResultId(kr.getId()).incrementOnDispose(false).slaDays(2).active(true).build());
        String id = "T" + next();
        ingestion.ingest(List.of(
                new EOfficeEventDto(id + "r", EventType.FILE_RECEIVED, "F" + id, u.getEmployeeId(), null, R, "s", "SLA2"),
                new EOfficeEventDto(id + "d", EventType.FILE_DISPOSED, "F" + id, u.getEmployeeId(), null, R.plusSeconds(100 * 3600), null, null)), admin.getId(), "t");
        ProductivityScore s = compute(u);
        assertEquals(0.0, s.getTimeliness(), 1e-9);          // 100h > 2 days under the rule
        assertEquals("VERIFIED", verify(s).verdict());
        String original = jdbc.queryForObject("select rules_json from rule_set_versions where id = ?", String.class, s.getRuleSetVersion());
        try {
            jdbc.update("update rule_set_versions set rules_json = replace(rules_json, '\"slaDays\":2', '\"slaDays\":30') where id = ?", s.getRuleSetVersion());
            var v = verify(s);
            assertTrue(has(v, "RULESET_ALTERED"), v.findings().toString());
        } finally {   // the DB is shared by the test classes: undo the forgery
            jdbc.update("update rule_set_versions set rules_json = ? where id = ?", original, s.getRuleSetVersion());
        }
        assertEquals("VERIFIED", verify(s).verdict());
    }

    @Test
    void verifyEndpointReportsVerdictAndEnforcesAccess() throws Exception {
        User u = scored();
        ProductivityScore s = compute(u);
        JsonNode d = data(mvc.perform(authed(get("/productivity/scores/" + s.getId() + "/verify"), u)).andExpect(status().isOk()).andReturn());
        assertEquals("VERIFIED", d.get("verdict").asText());
        assertFalse(d.get("tamperDetected").asBoolean());
        mvc.perform(authed(get("/productivity/scores/" + s.getId() + "/verify"), employee())).andExpect(status().isForbidden());
        jdbc.update("update productivity_scores set overall = 1 where id = ?", s.getId());
        d = data(mvc.perform(authed(get("/productivity/scores/" + s.getId() + "/verify"), u)).andReturn());
        assertTrue(d.get("tamperDetected").asBoolean());
    }

    // ── replay attribution at score level ──────────────────────────────

    @Test
    void forwardedFileCreditsDwellToEachHolderNotJustTheLastOne() {
        User a = employee(), b = employee();
        String id = "T" + next();
        // A holds 10 days (SLA 7 days -> late), forwards to B who disposes 1 day later.
        ingestion.ingest(List.of(
                new EOfficeEventDto(id + "r", EventType.FILE_RECEIVED, "F" + id, a.getEmployeeId(), null, R, "s", "NOCAT"),
                new EOfficeEventDto(id + "f", EventType.FILE_FORWARDED, "F" + id, a.getEmployeeId(), b.getEmployeeId(), R.plusSeconds(240 * 3600), null, null),
                new EOfficeEventDto(id + "d", EventType.FILE_DISPOSED, "F" + id, b.getEmployeeId(), null, R.plusSeconds(264 * 3600), null, null)), admin.getId(), "t");
        scoreService.compute(P1_START, P1_END, "t", List.of(a.getId(), b.getId()), admin.getId());
        var sa = scoreRepo.findByUserIdInAndPeriodStartAndPeriodEnd(List.of(a.getId()), P1_START, P1_END).get(0);
        var sb = scoreRepo.findByUserIdInAndPeriodStartAndPeriodEnd(List.of(b.getId()), P1_START, P1_END).get(0);
        // file is late (11 days > 7). A held 240h of 264h (90.9%), B 24h (9.1%): both get a late-weighted denominator
        assertEquals(0.0, sa.getTimeliness(), 1e-9);
        assertEquals(0.0, sb.getTimeliness(), 1e-9);
        assertNotNull(sa.getTimeliness(), "the forwarder is now credited (previously invisible: only the disposer was scored)");
        assertNull(sa.getQuality(), "quality stays disposer-based");
        assertEquals("VERIFIED", verify(sa).verdict());
    }
}

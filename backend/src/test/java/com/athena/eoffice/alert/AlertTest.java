package com.athena.eoffice.alert;

import com.athena.eoffice.productivity.ProductivityScore;
import com.athena.eoffice.productivity.ScoreRepository;
import com.athena.eoffice.support.ScoringFixture;
import com.athena.eoffice.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AlertTest extends ScoringFixture {

    @Autowired AlertRepository alertRepo;
    @Autowired ScoreRepository scoreRepo;

    @BeforeEach void setUp() { baseSetup(); }

    /** P1: 6 files all on time + noted. P2: {@code onTimeInP2} of 6 on time. */
    private User employeeWith(int onTimeInP2) {
        User u = employee();
        for (int i = 0; i < 6; i++) file(u, Instant.parse("2026-06-02T08:00:00Z").plusSeconds(i * 3600), 24, true);
        for (int i = 0; i < 6; i++) file(u, Instant.parse("2026-07-02T08:00:00Z").plusSeconds(i * 3600), i < onTimeInP2 ? 24 : 24 * 12, true);
        scoreService.compute(P1_START, P1_END, "P1", List.of(u.getId()), admin.getId());
        scoreService.compute(P2_START, P2_END, "P2", List.of(u.getId()), admin.getId());
        return u;
    }

    private List<Alert> alertsOf(User u) { return alertRepo.search(u.getId(), null, org.springframework.data.domain.PageRequest.of(0, 50)); }

    @Test
    void scoreDropRaisesAnExplainedAdvisoryAlert() {
        User u = employeeWith(0);                     // timeliness falls 100 -> 0
        var p1 = scoreRepo.findByUserIdInAndPeriodStartAndPeriodEnd(List.of(u.getId()), P1_START, P1_END).get(0);
        var p2 = scoreRepo.findByUserIdInAndPeriodStartAndPeriodEnd(List.of(u.getId()), P2_START, P2_END).get(0);
        double drop = p1.getOverall() - p2.getOverall();
        assertTrue(drop >= 15.0, "fixture must produce a drop above the threshold, got " + drop);

        Alert a = alertsOf(u).stream().filter(x -> x.getRuleCode().equals(AlertService.SCORE_DROP)).findFirst().orElseThrow();
        assertTrue(a.isAdvisory());
        assertEquals(p2.getId(), a.getScoreId());
        assertTrue(a.getExplanation().contains(String.format(java.util.Locale.ROOT, "%.1f", p1.getOverall())), a.getExplanation());
        assertTrue(a.getExplanation().contains(String.format(java.util.Locale.ROOT, "%.1f", p2.getOverall())), a.getExplanation());
        assertTrue(a.getExplanation().contains("TIMELINESS"), "explanation must name the driving component: " + a.getExplanation());
        assertTrue(a.getExplanation().contains("Advisory only"));
        assertTrue(alertsOf(u).stream().anyMatch(x -> x.getRuleCode().startsWith("COMPONENT_DROP_TIM")));
    }

    @Test
    void stableEmployeeGetsNoDropAlert() {
        User u = employeeWith(6);
        assertTrue(alertsOf(u).stream().noneMatch(x -> x.getRuleCode().contains("DROP")), alertsOf(u).toString());
    }

    @Test
    void recomputingDoesNotDuplicateAlerts() {
        User u = employeeWith(0);
        int before = alertsOf(u).size();
        scoreService.compute(P2_START, P2_END, "P2", List.of(u.getId()), admin.getId());
        assertEquals(before, alertsOf(u).size());
    }

    @Test
    void alertsAreAdvisoryAndChangeNothingElse() throws Exception {
        User u = employeeWith(0);
        Alert a = alertsOf(u).get(0);
        long goals = jdbc.queryForObject("select count(*) from goals", Long.class);
        long tasks = jdbc.queryForObject("select count(*) from tasks", Long.class);
        long items = jdbc.queryForObject("select count(*) from work_items", Long.class);
        String scoresBefore = jdbc.queryForObject("select sum(overall) from productivity_scores", String.class);

        mvc.perform(authed(get("/alerts?userId=" + u.getId()), admin)).andExpect(status().isOk());
        mvc.perform(authed(post("/alerts/" + a.getId() + "/acknowledge"), admin)).andExpect(status().isOk());
        // there is no endpoint to act on an alert beyond acknowledging it
        mvc.perform(authed(put("/alerts/" + a.getId()), admin, java.util.Map.of("status", "OPEN"))).andExpect(status().is4xxClientError());
        mvc.perform(authed(delete("/alerts/" + a.getId()), admin)).andExpect(status().is4xxClientError());

        assertEquals(goals, jdbc.queryForObject("select count(*) from goals", Long.class));
        assertEquals(tasks, jdbc.queryForObject("select count(*) from tasks", Long.class));
        assertEquals(items, jdbc.queryForObject("select count(*) from work_items", Long.class));
        assertEquals(scoresBefore, jdbc.queryForObject("select sum(overall) from productivity_scores", String.class));
        assertEquals(Alert.Status.ACKNOWLEDGED, alertRepo.findById(a.getId()).orElseThrow().getStatus());
        assertTrue(alertRepo.findById(a.getId()).orElseThrow().isAdvisory());
    }

    @Test
    void employeesSeeOnlyTheirOwnAlerts() throws Exception {
        User u = employeeWith(0);
        User other = employee();
        mvc.perform(authed(get("/alerts?userId=" + u.getId()), other)).andExpect(status().isForbidden());
        mvc.perform(authed(get("/alerts?userId=" + u.getId()), u)).andExpect(status().isOk());
        mvc.perform(authed(post("/alerts/" + alertsOf(u).get(0).getId() + "/acknowledge"), other)).andExpect(status().isForbidden());
    }

    @Test
    void lowScoreAndOverloadRulesFire() {
        User u = employee();
        for (int i = 0; i < 40; i++) file(u, Instant.parse("2026-06-10T08:00:00Z"), -1, false);   // 40 open items
        scoreService.compute(P1_START, P1_END, "P1", List.of(u.getId()), admin.getId());
        var codes = alertsOf(u).stream().map(Alert::getRuleCode).toList();
        assertTrue(codes.contains(AlertService.OVERLOAD), codes.toString());
        Alert o = alertsOf(u).stream().filter(x -> x.getRuleCode().equals(AlertService.OVERLOAD)).findFirst().orElseThrow();
        assertTrue(o.getExplanation().contains("37.5"), o.getExplanation());     // 100 * 15 / 40
    }

    // ── per-employee baseline rule ──────────────────────────────────────

    @Autowired AlertService alertService;

    private ProductivityScore sc(int month, double overall) {
        Instant from = Instant.parse("2026-01-01T00:00:00Z").atZone(java.time.ZoneOffset.UTC).plusMonths(month).toInstant();
        return ProductivityScore.builder().id((long) month).userId(1L).periodStart(from)
                .periodEnd(from.atZone(java.time.ZoneOffset.UTC).plusMonths(1).toInstant()).overall(overall).workload(100.0).build();
    }

    private List<ProductivityScore> hist(double... v) {
        List<ProductivityScore> l = new java.util.ArrayList<>();
        for (int i = 0; i < v.length; i++) l.add(sc(i, v[i]));
        return l;
    }

    private boolean baseline(List<Alert> a) { return a.stream().anyMatch(x -> x.getRuleCode().equals("BASELINE_DEVIATION")); }

    @Test
    void baselineRuleFiresOnAFallBelowTheEmployeesOwnHistoryEvenWhenFixedThresholdsStaySilent() {
        List<ProductivityScore> h = hist(90, 92, 88, 91, 89);      // mean 90, sd ~1.6 -> floored at 3.0
        ProductivityScore cur = sc(5, 80);                          // -10: below the 15-point fixed threshold, z = 3.3
        List<Alert> a = alertService.evaluate(cur, h.get(4), h);
        assertTrue(baseline(a), a.toString());
        assertFalse(a.stream().anyMatch(x -> x.getRuleCode().equals("SCORE_DROP")));
        String why = a.stream().filter(x -> x.getRuleCode().equals("BASELINE_DEVIATION")).findFirst().orElseThrow().getExplanation();
        assertTrue(why.contains("80.0") && why.contains("90.0") && why.contains("own average") && why.contains("Advisory only"), why);
    }

    @Test
    void baselineRuleIsQuietForNormalVariationNeedsEnoughHistoryAndSuppressesSteadyLowScorers() {
        List<ProductivityScore> noisy = hist(60, 75, 55, 80, 65);   // mean 67, sd ~10
        assertFalse(baseline(alertService.evaluate(sc(5, 58), noisy.get(4), noisy)), "within this person's usual range");
        assertFalse(baseline(alertService.evaluate(sc(2, 50), null, hist(90, 91))), "needs min history of 3");
        List<ProductivityScore> steadyLow = hist(40, 41, 39, 40, 42);
        assertFalse(baseline(alertService.evaluate(sc(5, 40), steadyLow.get(4), steadyLow)), "a steady low scorer is not a deviation");
    }
}

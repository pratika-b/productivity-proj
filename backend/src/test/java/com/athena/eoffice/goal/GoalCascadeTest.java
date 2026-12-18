package com.athena.eoffice.goal;

import com.athena.eoffice.organization.Department;
import com.athena.eoffice.organization.Team;
import com.athena.eoffice.support.IntegrationTest;
import com.athena.eoffice.user.Role;
import com.athena.eoffice.user.User;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GoalCascadeTest extends IntegrationTest {

    @Autowired GoalRepository goalRepo;

    User admin, deptHead, teamHead, emp, otherDeptHead, otherTeamEmp;
    Department d1, d2;
    Team t1, t1b, t2;

    @BeforeEach
    void setUp() {
        d1 = dept(); d2 = dept();
        t1 = team(d1); t1b = team(d1); t2 = team(d2);
        admin = user(Role.ADMIN, null, null);
        deptHead = user(Role.DEPARTMENT_HEAD, d1.getId(), null);
        otherDeptHead = user(Role.DEPARTMENT_HEAD, d2.getId(), null);
        teamHead = user(Role.TEAM_HEAD, d1.getId(), t1.getId());
        emp = user(Role.EMPLOYEE, d1.getId(), t1.getId());
        otherTeamEmp = user(Role.EMPLOYEE, d1.getId(), t1b.getId());
    }

    private Map<String, Object> g(String level, Long parent, Long dept, Long team) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("level", level); m.put("title", level + " goal"); m.put("startDate", "2026-07-01");
        m.put("dueDate", "2026-09-30"); m.put("cycle", "Q3-2026");
        if (parent != null) m.put("parentGoalId", parent);
        if (dept != null) m.put("departmentId", dept);
        if (team != null) m.put("teamId", team);
        return m;
    }

    private long create(User actor, Map<String, Object> body, int expectedStatus) throws Exception {
        var r = mvc.perform(authed(post("/goals"), actor, body)).andExpect(status().is(expectedStatus)).andReturn();
        return expectedStatus == 201 ? data(r).get("id").asLong() : -1;
    }

    private long chain() throws Exception {
        long org = create(admin, g("ORGANIZATION", null, null, null), 201);
        long dg = create(deptHead, g("DEPARTMENT", org, d1.getId(), null), 201);
        long tg = create(teamHead, g("TEAM", dg, null, t1.getId()), 201);
        return create(emp, g("INDIVIDUAL", tg, null, null), 201);
    }

    @Test
    void fullCascadeBuildsAndLevelsAreStored() throws Exception {
        long ind = chain();
        Goal i = goalRepo.findById(ind).orElseThrow();
        assertEquals(GoalLevel.INDIVIDUAL, i.getLevel());
        assertEquals(t1.getId(), i.getTeamId());
        assertEquals(d1.getId(), i.getDepartmentId());
        assertEquals(emp.getId(), i.getOwnerId());
    }

    @Test
    void parentMustBeExactlyOneLevelUp() throws Exception {
        long org = create(admin, g("ORGANIZATION", null, null, null), 201);
        long dg = create(admin, g("DEPARTMENT", org, d1.getId(), null), 201);
        create(admin, g("TEAM", org, null, t1.getId()), 400);          // team under org: skips a level
        create(admin, g("INDIVIDUAL", dg, null, null), 400);           // individual under dept
        create(admin, g("DEPARTMENT", dg, d1.getId(), null), 400);     // dept under dept
        create(admin, g("ORGANIZATION", org, null, null), 400);        // org with parent
        create(admin, g("DEPARTMENT", null, d1.getId(), null), 400);   // missing parent
    }

    @Test
    void parentMustBeInsideEnclosingScope() throws Exception {
        long org = create(admin, g("ORGANIZATION", null, null, null), 201);
        long dg1 = create(admin, g("DEPARTMENT", org, d1.getId(), null), 201);
        // team t2 belongs to department d2, parent dept goal is for d1
        create(admin, g("TEAM", dg1, null, t2.getId()), 400);
        long tg1 = create(admin, g("TEAM", dg1, null, t1.getId()), 201);
        // employee of team t1b cannot hang a goal under team t1's goal
        create(otherTeamEmp, g("INDIVIDUAL", tg1, null, null), 400);
        var body = g("INDIVIDUAL", tg1, null, null);
        body.put("ownerId", otherTeamEmp.getId());
        create(admin, body, 400);
    }

    @Test
    void rolesAreLimitedToTheirOwnScope() throws Exception {
        long org = create(admin, g("ORGANIZATION", null, null, null), 201);
        create(deptHead, g("ORGANIZATION", null, null, null), 403);
        create(otherDeptHead, g("DEPARTMENT", org, d1.getId(), null), 403);   // other department's head
        long dg1 = create(deptHead, g("DEPARTMENT", org, d1.getId(), null), 201);
        create(emp, g("TEAM", dg1, null, t1.getId()), 403);
        long tg1 = create(teamHead, g("TEAM", dg1, null, t1.getId()), 201);
        create(otherTeamEmp, g("INDIVIDUAL", tg1, null, null), 400); // not in that team
        var forOther = g("INDIVIDUAL", tg1, null, null);
        forOther.put("ownerId", user(Role.EMPLOYEE, d1.getId(), t1.getId()).getId());
        create(emp, forOther, 403);                                     // employee cannot create for a colleague
        create(teamHead, forOther, 201);                                // team head can
    }

    @Test
    void progressIsComputedServerSideAndRollsUp() throws Exception {
        long org = create(admin, g("ORGANIZATION", null, null, null), 201);
        long dg = create(admin, g("DEPARTMENT", org, d1.getId(), null), 201);
        long tg = create(admin, g("TEAM", dg, null, t1.getId()), 201);
        var bodyA = g("INDIVIDUAL", tg, null, null); bodyA.put("progress", 99); // must be ignored
        long a = create(emp, bodyA, 201);
        long b = create(teamHead, indiv(tg, teamHead), 201);
        assertEquals(0.0, goalRepo.findById(a).get().getProgress());

        long kr1 = kr(emp, a, "NUMBER", 10, 1.0);
        long kr2 = kr(emp, a, "NUMBER", 100, 3.0);
        // KR1 4/10 = 40 %, KR2 50/100 = 50 %  → weighted (40*1 + 50*3)/4 = 47.5
        value(emp, kr1, 4); value(emp, kr2, 50);
        assertEquals(47.5, goalRepo.findById(a).get().getProgress(), 1e-9);

        long krb = kr(teamHead, b, "BOOLEAN", 1, 1.0);
        value(teamHead, krb, 1);
        assertEquals(100.0, goalRepo.findById(b).get().getProgress(), 1e-9);

        assertEquals((47.5 + 100.0) / 2, goalRepo.findById(tg).get().getProgress(), 1e-9);
        assertEquals((47.5 + 100.0) / 2, goalRepo.findById(dg).get().getProgress(), 1e-9);
        assertEquals((47.5 + 100.0) / 2, goalRepo.findById(org).get().getProgress(), 1e-9);

        // overshoot is clamped at 100
        value(emp, kr1, 50);
        assertEquals(100.0, keyResultProgress(kr1), 1e-9);
    }

    private double keyResultProgress(long kr) throws Exception {
        return jdbc.queryForObject("select progress from key_results where id = ?", Double.class, kr);
    }

    private Map<String, Object> indiv(long parent, User owner) {
        var m = g("INDIVIDUAL", parent, null, null);
        m.put("ownerId", owner.getId());
        return m;
    }

    private long kr(User actor, long goal, String type, double target, double weight) throws Exception {
        var r = mvc.perform(authed(post("/goals/" + goal + "/key-results"), actor,
                Map.of("title", "KR", "metricType", type, "targetValue", target, "weight", weight, "progress", 77)))
                .andExpect(status().isCreated()).andReturn();
        return data(r).get("id").asLong();
    }

    private void value(User actor, long kr, double v) throws Exception {
        mvc.perform(authed(put("/key-results/" + kr + "/value"), actor, Map.of("currentValue", v))).andExpect(status().isOk());
    }

    @Test
    void goalsAreCancelledNeverDeleted() throws Exception {
        long org = create(admin, g("ORGANIZATION", null, null, null), 201);
        long dg = create(admin, g("DEPARTMENT", org, d1.getId(), null), 201);
        long tg = create(admin, g("TEAM", dg, null, t1.getId()), 201);
        long a = create(emp, g("INDIVIDUAL", tg, null, null), 201);
        long b = create(teamHead, indiv(tg, teamHead), 201);
        long kra = kr(emp, a, "NUMBER", 10, 1); value(emp, kra, 10);
        long krb = kr(teamHead, b, "NUMBER", 10, 1); value(teamHead, krb, 0);
        assertEquals(50.0, goalRepo.findById(tg).get().getProgress(), 1e-9);

        // no DELETE endpoint exists
        mvc.perform(authed(delete("/goals/" + a), admin)).andExpect(status().isMethodNotAllowed());
        mvc.perform(authed(delete("/goals/" + a), emp)).andExpect(status().isMethodNotAllowed());
        assertTrue(goalRepo.existsById(a));

        // an employee cannot cancel someone else's goal
        mvc.perform(authed(post("/goals/" + b + "/cancel"), emp, Map.of("reason", "x"))).andExpect(status().isForbidden());
        // reason required
        mvc.perform(authed(post("/goals/" + b + "/cancel"), teamHead, Map.of("reason", " "))).andExpect(status().isBadRequest());

        mvc.perform(authed(post("/goals/" + b + "/cancel"), teamHead, Map.of("reason", "descoped"))).andExpect(status().isOk());
        Goal cancelled = goalRepo.findById(b).orElseThrow();
        assertEquals(GoalStatus.CANCELLED, cancelled.getStatus());
        assertEquals(teamHead.getId(), cancelled.getCancelledBy());
        assertNotNull(cancelled.getCancelledAt());
        // cancelled goal drops out of the roll-up: parent now equals the only remaining child (100 %)
        assertEquals(100.0, goalRepo.findById(tg).get().getProgress(), 1e-9);
        // cancelled goals are read-only
        mvc.perform(authed(put("/key-results/" + krb + "/value"), teamHead, Map.of("currentValue", 5))).andExpect(status().isBadRequest());

        // cancelling a parent cascades down and nothing is removed
        long before = goalRepo.count();
        mvc.perform(authed(post("/goals/" + dg + "/cancel"), admin, Map.of("reason", "reorg"))).andExpect(status().isOk());
        assertEquals(before, goalRepo.count());
        assertEquals(GoalStatus.CANCELLED, goalRepo.findById(tg).get().getStatus());
        assertEquals(GoalStatus.CANCELLED, goalRepo.findById(a).get().getStatus());
        // cannot attach new children to a cancelled parent
        create(admin, g("TEAM", dg, null, t1b.getId()), 400);
        // the cancellation is in the audit chain
        assertTrue(jdbc.queryForObject("select count(*) from audit_logs where action='CANCEL' and entity_id = ?", Long.class, dg) >= 1);
    }

    @Test
    void taskCompletionTimestampIsServerSide() throws Exception {
        long ind = chain();
        long k = kr(emp, ind, "PERCENTAGE", 100, 1);
        var t = mvc.perform(authed(post("/key-results/" + k + "/tasks"), emp,
                Map.of("title", "T", "assigneeId", emp.getId(), "dueDate", "2026-08-01"))).andExpect(status().isCreated()).andReturn();
        long tid = data(t).get("id").asLong();
        assertTrue(data(t).path("completedAt").isMissingNode());
        var done = mvc.perform(authed(put("/tasks/" + tid + "/status"), emp, Map.of("status", "DONE", "completedAt", "2000-01-01T00:00:00Z")))
                .andExpect(status().isOk()).andReturn();
        JsonNode d = data(done);
        assertEquals("DONE", d.get("status").asText());
        assertFalse(d.get("completedAt").asText().startsWith("2000"));
        // another employee cannot touch the task
        mvc.perform(authed(put("/tasks/" + tid + "/status"), otherTeamEmp, Map.of("status", "TODO"))).andExpect(status().isForbidden());
    }

    @Test
    void treeEndpointShowsCascade() throws Exception {
        long org = create(admin, g("ORGANIZATION", null, null, null), 201);
        long dg = create(admin, g("DEPARTMENT", org, d1.getId(), null), 201);
        create(admin, g("TEAM", dg, null, t1.getId()), 201);
        var r = mvc.perform(authed(get("/goals/" + org + "/tree"), emp)).andExpect(status().isOk()).andReturn();
        JsonNode n = data(r);
        assertEquals("ORGANIZATION", n.get("level").asText());
        assertEquals("DEPARTMENT", n.get("children").get(0).get("level").asText());
        assertEquals("TEAM", n.get("children").get(0).get("children").get(0).get("level").asText());
    }
}

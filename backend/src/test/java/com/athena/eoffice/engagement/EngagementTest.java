package com.athena.eoffice.engagement;

import com.athena.eoffice.organization.Department;
import com.athena.eoffice.organization.Team;
import com.athena.eoffice.support.IntegrationTest;
import com.athena.eoffice.user.Role;
import com.athena.eoffice.user.User;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class EngagementTest extends IntegrationTest {

    Department d; Team tA, tB, tC;
    User admin, deptHead;

    @BeforeEach
    void setUp() {
        d = dept(); tA = team(d); tB = team(d); tC = team(d);
        admin = user(Role.ADMIN, null, null);
        deptHead = user(Role.DEPARTMENT_HEAD, d.getId(), null);
    }

    private long survey(int questions, Integer min) throws Exception {
        List<Map<String, String>> qs = new ArrayList<>();
        for (int i = 0; i < questions; i++) qs.add(Map.of("text", "Q" + i));
        Map<String, Object> body = new HashMap<>(Map.of("title", "Pulse " + next(), "questions", qs));
        if (min != null) body.put("minGroupSize", min);
        var r = mvc.perform(authed(post("/surveys"), admin, body)).andExpect(status().isCreated()).andReturn();
        return data(r).get("id").asLong();
    }

    private List<Long> qids(long survey) throws Exception {
        var r = mvc.perform(authed(get("/surveys/" + survey + "/questions"), admin)).andExpect(status().isOk()).andReturn();
        List<Long> ids = new ArrayList<>();
        data(r).forEach(n -> ids.add(n.get("id").asLong()));
        return ids;
    }

    private void respond(long survey, User u, int... values) throws Exception {
        List<Long> ids = qids(survey);
        List<Map<String, Object>> answers = new ArrayList<>();
        for (int i = 0; i < ids.size(); i++) answers.add(Map.of("questionId", ids.get(i), "value", values[i]));
        mvc.perform(authed(post("/surveys/" + survey + "/responses"), u, Map.of("answers", answers))).andExpect(status().isCreated());
    }

    private void respondN(long survey, Team t, int n, int... values) throws Exception {
        for (int i = 0; i < n; i++) respond(survey, user(Role.EMPLOYEE, d.getId(), t.getId()), values);
    }

    private JsonNode results(long survey, String groupBy, User viewer) throws Exception {
        return data(mvc.perform(authed(get("/surveys/" + survey + "/results?groupBy=" + groupBy), viewer)).andExpect(status().isOk()).andReturn());
    }

    private JsonNode find(JsonNode arr, long id) {
        for (JsonNode n : arr) if (n.get("groupId").asLong() == id) return n;
        fail("group " + id + " not in result");
        return null;
    }

    @Test
    void groupBelowMinimumIsSuppressedWithNoNumbers() throws Exception {
        long s = survey(2, null);
        respondN(s, tA, 4, 5, 3);
        JsonNode g = find(results(s, "TEAM", admin), tA.getId());
        assertTrue(g.get("suppressed").asBoolean());
        assertFalse(g.has("respondents"), "respondent count must be withheld");
        assertFalse(g.has("engagementPercent"));
        assertFalse(g.has("questionAverages"));
        // raw payload carries no numeric aggregate
        assertFalse(g.toString().matches(".*\\d+\\.\\d+.*"), g.toString());
    }

    @Test
    void groupAtMinimumIsReleasedWithCorrectAverages() throws Exception {
        long s = survey(2, null);
        respondN(s, tA, 4, 5, 3);
        respond(s, user(Role.EMPLOYEE, d.getId(), tA.getId()), 1, 3);          // 5th respondent
        JsonNode g = find(results(s, "TEAM", admin), tA.getId());
        assertFalse(g.get("suppressed").asBoolean());
        assertEquals(5, g.get("respondents").asInt());
        List<Long> q = qids(s);
        assertEquals((4 * 5 + 1) / 5.0, g.get("questionAverages").get(q.get(0).toString()).asDouble(), 1e-9);   // 4.2
        assertEquals(3.0, g.get("questionAverages").get(q.get(1).toString()).asDouble(), 1e-9);
        // engagement % = ((mean of question means) - 1) / 4 * 100
        assertEquals(((4.2 + 3.0) / 2 - 1) / 4 * 100, g.get("engagementPercent").asDouble(), 1e-9);   // 65.0
    }

    @Test
    void minimumCannotBeLoweredBelowSystemFloorButCanBeRaised() throws Exception {
        mvc.perform(authed(post("/surveys"), admin, Map.of("title", "x", "minGroupSize", 3, "questions", List.of(Map.of("text", "q")))))
                .andExpect(status().isBadRequest());
        long s = survey(1, 8);
        respondN(s, tA, 7, 4);
        assertTrue(find(results(s, "TEAM", admin), tA.getId()).get("suppressed").asBoolean(), "7 < survey minimum of 8");
        respondN(s, tA, 1, 4);
        assertFalse(find(results(s, "TEAM", admin), tA.getId()).get("suppressed").asBoolean());
    }

    @Test
    void complementaryGroupIsAlsoSuppressedSoNeighbourCannotBeDerivedBySubtraction() throws Exception {
        long s = survey(1, null);
        respondN(s, tA, 3, 2);     // below minimum
        respondN(s, tB, 6, 4);     // smallest releasable sibling
        respondN(s, tC, 9, 5);
        JsonNode deptLevel = results(s, "DEPARTMENT", admin);
        assertFalse(find(deptLevel, d.getId()).get("suppressed").asBoolean(), "department total (18) is releasable");
        JsonNode teams = results(s, "TEAM", admin);
        assertTrue(find(teams, tA.getId()).get("suppressed").asBoolean());
        JsonNode b = find(teams, tB.getId());
        assertTrue(b.get("suppressed").asBoolean(), "B hidden too, otherwise A = dept total - B - C");
        assertTrue(b.get("note").asText().length() > 0);
        assertFalse(find(teams, tC.getId()).get("suppressed").asBoolean());
    }

    @Test
    void organisationTotalBelowMinimumIsSuppressed() throws Exception {
        long s = survey(1, null);
        respondN(s, tA, 2, 3);
        JsonNode org = results(s, "ORGANIZATION", admin);
        assertTrue(org.get(0).get("suppressed").asBoolean());
    }

    @Test
    void respondentsCannotBeLinkedToAnswersAndCannotRespondTwice() throws Exception {
        long s = survey(1, null);
        User u = user(Role.EMPLOYEE, d.getId(), tA.getId());
        respond(s, u, 4);
        var dup = mvc.perform(authed(post("/surveys/" + s + "/responses"), u,
                Map.of("answers", List.of(Map.of("questionId", qids(s).get(0), "value", 1))))).andReturn();
        assertEquals(409, dup.getResponse().getStatus());
        assertEquals(1L, jdbc.queryForObject("select count(*) from survey_submissions where survey_id = ?", Long.class, s));

        // schema check: answer + submission tables have no column that could identify a user
        List<String> cols = jdbc.queryForList("select lower(column_name) from information_schema.columns " +
                "where lower(table_name) in ('survey_answers','survey_submissions')", String.class);
        assertFalse(cols.isEmpty());
        assertTrue(cols.stream().noneMatch(c -> c.contains("user") || c.contains("respondent") || c.contains("employee") || c.contains("time") || c.contains("created")), cols.toString());
        // the audit chain records that a response happened, but not who
        assertTrue(jdbc.queryForObject("select count(*) from audit_logs where action='RESPOND' and entity_id = ? and actor_id is null", Long.class, s) >= 1);
        assertEquals(0L, jdbc.queryForObject("select count(*) from audit_logs where action='RESPOND' and entity_id = ? and actor_id is not null", Long.class, s));
    }

    @Test
    void answersMustBeCompleteAndInRange() throws Exception {
        long s = survey(2, null);
        User u = user(Role.EMPLOYEE, d.getId(), tA.getId());
        List<Long> q = qids(s);
        mvc.perform(authed(post("/surveys/" + s + "/responses"), u, Map.of("answers", List.of(Map.of("questionId", q.get(0), "value", 4)))))
                .andExpect(status().isBadRequest());
        mvc.perform(authed(post("/surveys/" + s + "/responses"), u, Map.of("answers", List.of(
                Map.of("questionId", q.get(0), "value", 6), Map.of("questionId", q.get(1), "value", 3))))).andExpect(status().isBadRequest());
        respond(s, u, 4, 4);   // a rejected attempt must not consume the user's one response
    }

    @Test
    void resultAccessIsScopedByRole() throws Exception {
        long s = survey(1, null);
        respondN(s, tA, 5, 4);
        respondN(s, tB, 5, 4);
        User emp = user(Role.EMPLOYEE, d.getId(), tA.getId());
        User headA = user(Role.TEAM_HEAD, d.getId(), tA.getId());
        Department other = dept(); Team otherTeam = team(other);
        User otherHead = user(Role.DEPARTMENT_HEAD, other.getId(), null);

        mvc.perform(authed(get("/surveys/" + s + "/results"), emp)).andExpect(status().isForbidden());
        mvc.perform(authed(get("/surveys/" + s + "/results?groupBy=ORGANIZATION"), deptHead)).andExpect(status().isForbidden());
        JsonNode mine = results(s, "TEAM", headA);
        assertEquals(1, mine.size());
        assertEquals(tA.getId(), mine.get(0).get("groupId").asLong());
        JsonNode deptView = results(s, "TEAM", deptHead);
        assertTrue(deptView.size() >= 2);
        for (JsonNode n : deptView) assertNotEquals(otherTeam.getId().longValue(), n.get("groupId").asLong());
        assertEquals(0, results(s, "DEPARTMENT", otherHead).size());
        // employees may not create surveys
        mvc.perform(authed(post("/surveys"), emp, Map.of("title", "x", "questions", List.of(Map.of("text", "q"))))).andExpect(status().isForbidden());
    }
}

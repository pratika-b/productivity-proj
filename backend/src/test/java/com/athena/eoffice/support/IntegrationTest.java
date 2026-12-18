package com.athena.eoffice.support;

import com.athena.eoffice.common.security.JwtTokenProvider;
import com.athena.eoffice.organization.Department;
import com.athena.eoffice.organization.DepartmentRepository;
import com.athena.eoffice.organization.Team;
import com.athena.eoffice.organization.TeamRepository;
import com.athena.eoffice.user.Role;
import com.athena.eoffice.user.User;
import com.athena.eoffice.user.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.concurrent.atomic.AtomicInteger;

/** Base for API-level tests: real Spring context + H2, JWTs minted directly (no bcrypt cost). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class IntegrationTest {

    private static final AtomicInteger SEQ = new AtomicInteger();

    @Autowired protected MockMvc mvc;
    @Autowired protected ObjectMapper json;
    @Autowired protected UserRepository users;
    @Autowired protected DepartmentRepository departments;
    @Autowired protected TeamRepository teams;
    @Autowired protected JwtTokenProvider jwt;
    @Autowired protected JdbcTemplate jdbc;

    protected static int next() { return SEQ.incrementAndGet(); }

    protected User user(Role role, Long deptId, Long teamId) {
        int n = next();
        return users.save(User.builder().email("u" + n + "@test.dev").fullName("User " + n)
                .employeeId("EMP-" + n).passwordHash("x").role(role).active(true)
                .departmentId(deptId).teamId(teamId).build());
    }

    protected Department dept() { return departments.save(Department.builder().name("Dept " + next()).build()); }

    protected Team team(Department d) { return teams.save(Team.builder().name("Team " + next()).departmentId(d.getId()).build()); }

    protected String token(User u) { return "Bearer " + jwt.generateAccessToken(u); }

    protected MockHttpServletRequestBuilder authed(MockHttpServletRequestBuilder b, User u) {
        return b.header("Authorization", token(u)).contentType(MediaType.APPLICATION_JSON);
    }

    protected MockHttpServletRequestBuilder authed(MockHttpServletRequestBuilder b, User u, Object body) throws Exception {
        return authed(b, u).content(json.writeValueAsString(body));
    }

    protected JsonNode body(MvcResult r) throws Exception {
        return json.readTree(r.getResponse().getContentAsString());
    }

    protected JsonNode data(MvcResult r) throws Exception {
        return body(r).get("data");
    }
}

package com.athena.eoffice.common.config;

import com.athena.eoffice.eoffice.LinkRule;
import com.athena.eoffice.eoffice.RuleRepo;
import com.athena.eoffice.goal.*;
import com.athena.eoffice.organization.*;
import com.athena.eoffice.user.User;
import com.athena.eoffice.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;

import java.time.LocalDate;

/**
 * Dev-only demo organisation so the bundled mock e-Office fixture links end-to-end:
 * one department/team, the four seed users assigned to it, a goal cascade, and linking rules.
 */
@Slf4j
@Configuration
@Profile("dev")
@RequiredArgsConstructor
public class DemoDataInitializer {

    @Bean
    @Order(10)
    CommandLineRunner seedDemoOrganisation(DepartmentRepository depts, TeamRepository teams, UserRepository users,
                                           GoalService goals, KeyResultRepository krs, RuleRepo rules) {
        return args -> {
            if (depts.count() > 0) return;   // already seeded (or bench data present)
            User admin = users.findByEmail("admin@athena.dev").orElse(null);
            if (admin == null) return;
            Department d = depts.save(Department.builder().name("Demo Department").build());
            Team t = teams.save(Team.builder().name("Demo Team").departmentId(d.getId()).build());
            for (String email : new String[]{"depthead@athena.dev", "teamhead@athena.dev", "employee@athena.dev"}) {
                users.findByEmail(email).ifPresent(u -> { u.setDepartmentId(d.getId()); u.setTeamId(t.getId()); users.save(u); });
            }
            User emp = users.findByEmail("employee@athena.dev").orElseThrow();
            LocalDate s = LocalDate.of(2026, 7, 1), e = LocalDate.of(2026, 12, 31);
            Goal org = goals.create(new GoalService.CreateGoal(GoalLevel.ORGANIZATION, "Improve citizen service delivery", null, s, e, null, null, null, null, "H2-2026"), admin);
            Goal dg = goals.create(new GoalService.CreateGoal(GoalLevel.DEPARTMENT, "Reduce file pendency", null, s, e, org.getId(), d.getId(), null, null, "H2-2026"), admin);
            Goal tg = goals.create(new GoalService.CreateGoal(GoalLevel.TEAM, "Dispose 200 files", null, s, e, dg.getId(), null, t.getId(), null, "H2-2026"), admin);
            Goal ig = goals.create(new GoalService.CreateGoal(GoalLevel.INDIVIDUAL, "Dispose 50 files", null, s, e, tg.getId(), null, null, emp.getId(), "H2-2026"), admin);
            KeyResult kr = goals.addKeyResult(ig.getId(), new GoalService.CreateKeyResult("Files disposed", MetricType.NUMBER, 50.0, 0.0, "files", 1.0), admin);
            rules.save(LinkRule.builder().name("Pension files").priority(10).category("PENSION").keyResultId(kr.getId()).incrementOnDispose(true).slaDays(7).active(true).build());
            rules.save(LinkRule.builder().name("Leave files").priority(20).category("LEAVE").keyResultId(kr.getId()).incrementOnDispose(true).slaDays(5).active(true).build());
            log.info("Demo organisation seeded: department {}, team {}, goal cascade {}→{}→{}→{}, 2 linking rules",
                    d.getId(), t.getId(), org.getId(), dg.getId(), tg.getId(), ig.getId());
        };
    }
}

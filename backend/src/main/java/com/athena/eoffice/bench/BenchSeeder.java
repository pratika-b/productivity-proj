package com.athena.eoffice.bench;

import com.athena.eoffice.eoffice.*;
import com.athena.eoffice.engagement.EngagementService;
import com.athena.eoffice.engagement.SurveyQuestionRepository;
import com.athena.eoffice.goal.*;
import com.athena.eoffice.organization.*;
import com.athena.eoffice.productivity.ScoreService;
import com.athena.eoffice.user.Role;
import com.athena.eoffice.user.User;
import com.athena.eoffice.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

/**
 * Benchmark-only seeding (enabled with {@code app.bench.enabled=true}). Builds an organisation of N employees
 * (100 per department, 10 per team) with goals, key results, e-Office history (through the real ingestion
 * pipeline), computed scores and a survey, so API latency can be measured on a populated database.
 * Users/goals/KRs are written directly through repositories for speed; events, scores and survey responses go
 * through the production services.
 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "app.bench", name = "enabled", havingValue = "true")
public class BenchSeeder {

    public static final Instant PERIOD_START = Instant.parse("2026-06-01T00:00:00Z");
    public static final Instant PERIOD_END = Instant.parse("2026-07-01T00:00:00Z");

    private final UserRepository users;
    private final DepartmentRepository departments;
    private final TeamRepository teams;
    private final GoalRepository goals;
    private final KeyResultRepository keyResults;
    private final RuleRepo rules;
    private final IngestionService ingestion;
    private final ScoreService scoreService;
    private final EngagementService engagement;
    private final SurveyQuestionRepository surveyQuestions;
    private final PasswordEncoder encoder;
    private final TransactionTemplate tx;

    public Map<String, Object> seed(int employees, int filesPerEmployee, long rngSeed) {
        if (employees < 10 || employees > 100_000) throw new IllegalArgumentException("employees must be 10..100000");
        if (users.existsByEmail("bench1@bench.dev")) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Benchmark data already present; recreate the database (docker compose down -v)");
        }
        Random rnd = new Random(rngSeed);
        Map<String, Object> out = new LinkedHashMap<>();
        Map<String, Double> stageSeconds = new LinkedHashMap<>();
        long t = System.nanoTime();

        User admin = users.findByEmail("admin@athena.dev").orElseGet(() -> users.save(User.builder().email("bench-admin@bench.dev")
                .fullName("Bench Admin").employeeId("BENCH-ADMIN").passwordHash(encoder.encode("x")).role(Role.ADMIN).active(true).build()));

        // ── organisation + users ──
        int nDept = (int) Math.ceil(employees / 100.0);
        int nTeam = (int) Math.ceil(employees / 10.0);
        String hash = encoder.encode("Bench@123");
        List<Department> depts = new ArrayList<>();
        for (int i = 1; i <= nDept; i++) depts.add(Department.builder().name("Bench Dept " + i).build());
        departments.saveAll(depts);
        List<Team> tms = new ArrayList<>();
        for (int i = 0; i < nTeam; i++) tms.add(Team.builder().name("Bench Team " + (i + 1)).departmentId(depts.get(i / 10).getId()).build());
        teams.saveAll(tms);
        List<User> emps = new ArrayList<>(employees);
        for (int i = 1; i <= employees; i++) {
            Team tm = tms.get((i - 1) / 10);
            emps.add(User.builder().email("bench" + i + "@bench.dev").fullName("Bench " + i).employeeId("B" + i)
                    .passwordHash(hash).role(Role.EMPLOYEE).active(true).departmentId(tm.getDepartmentId()).teamId(tm.getId()).build());
        }
        for (int i = 0; i < emps.size(); i += 500) {
            List<User> chunk = emps.subList(i, Math.min(emps.size(), i + 500));
            tx.executeWithoutResult(s -> users.saveAll(chunk));
        }
        stageSeconds.put("org_and_users", secs(t)); t = System.nanoTime();

        // ── goal cascade ──
        LocalDate gs = LocalDate.of(2026, 1, 1), ge = LocalDate.of(2026, 12, 31);
        Goal org = goals.save(goal(GoalLevel.ORGANIZATION, null, admin.getId(), null, null, gs, ge));
        Map<Long, Goal> deptGoal = new HashMap<>();
        for (Department d : depts) deptGoal.put(d.getId(), goals.save(goal(GoalLevel.DEPARTMENT, org.getId(), admin.getId(), d.getId(), null, gs, ge)));
        Map<Long, Goal> teamGoal = new HashMap<>();
        for (Team tm : tms) teamGoal.put(tm.getId(), goals.save(goal(GoalLevel.TEAM, deptGoal.get(tm.getDepartmentId()).getId(), admin.getId(), tm.getDepartmentId(), tm.getId(), gs, ge)));
        Map<Long, List<Double>> teamProgress = new HashMap<>();
        Long sampleGoalId = null;
        for (int i = 0; i < emps.size(); i += 500) {
            List<User> chunk = emps.subList(i, Math.min(emps.size(), i + 500));
            List<Goal> gl = new ArrayList<>();
            for (User u : chunk) gl.add(goal(GoalLevel.INDIVIDUAL, teamGoal.get(u.getTeamId()).getId(), u.getId(), u.getDepartmentId(), u.getTeamId(), gs, ge));
            List<KeyResult> krs = new ArrayList<>();
            tx.executeWithoutResult(s -> {
                goals.saveAll(gl);
                for (Goal g : gl) {
                    double c1 = rnd.nextInt(101), c2 = rnd.nextInt(11);
                    KeyResult a = kr(g.getId(), "Dispose files", 100, c1), b = kr(g.getId(), "Close audits", 10, c2);
                    krs.add(a); krs.add(b);
                    g.setProgress((a.getProgress() + b.getProgress()) / 2);
                    teamProgress.computeIfAbsent(g.getTeamId(), k -> new ArrayList<>()).add(g.getProgress());
                }
                keyResults.saveAll(krs);
                goals.saveAll(gl);
            });
            if (sampleGoalId == null) sampleGoalId = gl.get(0).getId();
        }
        Map<Long, List<Double>> deptProgress = new HashMap<>();
        for (Team tm : tms) {
            double avg = teamProgress.get(tm.getId()).stream().mapToDouble(Double::doubleValue).average().orElse(0);
            Goal g = teamGoal.get(tm.getId()); g.setProgress(avg); goals.save(g);
            deptProgress.computeIfAbsent(tm.getDepartmentId(), k -> new ArrayList<>()).add(avg);
        }
        double orgSum = 0;
        for (Department d : depts) {
            double avg = deptProgress.get(d.getId()).stream().mapToDouble(Double::doubleValue).average().orElse(0);
            Goal g = deptGoal.get(d.getId()); g.setProgress(avg); goals.save(g); orgSum += avg;
        }
        org.setProgress(orgSum / depts.size()); goals.save(org);
        KeyResult ruleKr = keyResults.findByGoalId(sampleGoalId).get(0);
        rules.save(LinkRule.builder().name("bench-files").priority(1).category("BENCH").keyResultId(ruleKr.getId())
                .incrementOnDispose(false).active(true).build());
        stageSeconds.put("goals_and_key_results", secs(t)); t = System.nanoTime();

        // ── e-Office history through the real ingestion pipeline ──
        long events = 0;
        List<EOfficeEventDto> batch = new ArrayList<>(2500);
        for (int k = 1; k <= employees; k++) {
            for (int f = 0; f < filesPerEmployee; f++) {
                events += fileEvents(batch, "B" + k, "BF-" + k + "-" + f, rnd);
                if (batch.size() >= 2000) { ingestion.ingest(batch, admin.getId(), "bench"); batch = new ArrayList<>(2500); }
            }
        }
        if (!batch.isEmpty()) ingestion.ingest(batch, admin.getId(), "bench");
        stageSeconds.put("ingest_events", secs(t)); t = System.nanoTime();

        // ── scores ──
        var comp = scoreService.compute(PERIOD_START, PERIOD_END, "2026-06", null, admin.getId());
        stageSeconds.put("compute_scores", secs(t)); t = System.nanoTime();

        // ── survey ──
        var survey = engagement.create(new EngagementService.CreateSurvey("Bench pulse", null,
                List.of(new EngagementService.QuestionInput("I understand my goals"),
                        new EngagementService.QuestionInput("I have the resources I need"),
                        new EngagementService.QuestionInput("I would recommend this workplace"))), admin);
        var qs = surveyQuestions.findBySurveyIdOrderByOrderIndexAsc(survey.getId());
        long responses = 0;
        for (User u : emps) {
            if (rnd.nextDouble() > 0.7) continue;
            List<EngagementService.AnswerInput> ans = new ArrayList<>();
            for (var q : qs) ans.add(new EngagementService.AnswerInput(q.getId(), 1 + rnd.nextInt(5)));
            engagement.respond(survey.getId(), ans, u);
            responses++;
        }
        stageSeconds.put("survey_responses", secs(t));

        out.put("employees", employees);
        out.put("departments", nDept);
        out.put("teams", nTeam);
        out.put("filesPerEmployee", filesPerEmployee);
        out.put("eventsGenerated", events);
        out.put("scoresComputed", comp.scoresComputed());
        out.put("alertsRaised", comp.alertsRaised());
        out.put("surveyResponses", responses);
        out.put("stageSeconds", stageSeconds);
        out.put("firstUserId", emps.get(0).getId());
        out.put("lastUserId", emps.get(emps.size() - 1).getId());
        out.put("firstUserTeamId", emps.get(0).getTeamId());
        out.put("firstUserDepartmentId", emps.get(0).getDepartmentId());
        out.put("orgGoalId", org.getId());
        out.put("sampleGoalId", sampleGoalId);
        out.put("surveyId", survey.getId());
        out.put("periodStart", PERIOD_START.toString());
        out.put("periodEnd", PERIOD_END.toString());
        return out;
    }

    /** Appends the events of one file; returns how many. */
    private long fileEvents(List<EOfficeEventDto> out, String emp, String file, Random rnd) {
        Instant rec = PERIOD_START.plusSeconds((long) (rnd.nextInt(14 * 24)) * 3600 + rnd.nextInt(3600));
        int n = 0;
        out.add(new EOfficeEventDto(file + "-r", EventType.FILE_RECEIVED, file, emp, null, rec, "Bench file " + file, "BENCH")); n++;
        if (rnd.nextDouble() < 0.8) { out.add(new EOfficeEventDto(file + "-n", EventType.FILE_NOTED, file, emp, null, rec.plusSeconds(3600 * 5), null, null)); n++; }
        if (rnd.nextDouble() < 0.1) { out.add(new EOfficeEventDto(file + "-f", EventType.FILE_FORWARDED, file, emp, emp, rec.plusSeconds(3600 * 30), null, null)); n++; }
        if (rnd.nextDouble() < 0.85) {
            long hours = rnd.nextDouble() < 0.8 ? 12 + rnd.nextInt(150) : 180 + rnd.nextInt(120);
            out.add(new EOfficeEventDto(file + "-d", EventType.FILE_DISPOSED, file, emp, null, rec.plusSeconds(hours * 3600), null, null)); n++;
        }
        return n;
    }

    private static Goal goal(GoalLevel level, Long parent, Long owner, Long dept, Long team, LocalDate s, LocalDate e) {
        return Goal.builder().level(level).title(level + " goal").status(GoalStatus.ACTIVE).progress(0).startDate(s).dueDate(e)
                .parentGoalId(parent).ownerId(owner).departmentId(dept).teamId(team).cycle("2026").createdAt(Instant.now()).build();
    }

    private static KeyResult kr(Long goalId, String title, double target, double current) {
        return KeyResult.builder().goalId(goalId).title(title).metricType(MetricType.NUMBER).targetValue(target).currentValue(current)
                .weight(1).progress(KeyResult.computeProgress(MetricType.NUMBER, current, target)).build();
    }

    private static double secs(long t0) { return Math.round((System.nanoTime() - t0) / 1e6) / 1000.0; }
}

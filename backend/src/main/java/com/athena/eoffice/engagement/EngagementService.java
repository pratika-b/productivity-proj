package com.athena.eoffice.engagement;

import com.athena.eoffice.audit.AuditService;
import com.athena.eoffice.common.exception.BusinessException;
import com.athena.eoffice.common.exception.ForbiddenException;
import com.athena.eoffice.common.exception.ResourceNotFoundException;
import com.athena.eoffice.organization.Department;
import com.athena.eoffice.organization.DepartmentRepository;
import com.athena.eoffice.organization.Team;
import com.athena.eoffice.organization.TeamRepository;
import com.athena.eoffice.user.Role;
import com.athena.eoffice.user.User;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Engagement surveys with small-group suppression.
 *
 * <ul>
 *   <li>Responses are stored without any link to the respondent (see {@link SurveySubmission}).</li>
 *   <li><b>Primary suppression</b>: a group with fewer than {@code minGroupSize} respondents returns no aggregate
 *       and no respondent count.</li>
 *   <li><b>Complementary suppression</b>: if exactly one sibling group is suppressed while the parent total is
 *       released, the smallest remaining sibling is suppressed too, so the hidden group cannot be recovered by
 *       subtraction.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class EngagementService {

    public record QuestionInput(String text) { }
    public record CreateSurvey(String title, Integer minGroupSize, List<QuestionInput> questions) { }
    public record AnswerInput(Long questionId, Integer value) { }

    public enum GroupBy { ORGANIZATION, DEPARTMENT, TEAM }

    private final SurveyRepository surveys;
    private final SurveyQuestionRepository questions;
    private final SurveyParticipationRepository participations;
    private final SurveySubmissionRepository submissions;
    private final SurveyAnswerRepository answers;
    private final DepartmentRepository departments;
    private final TeamRepository teams;
    private final AuditService audit;

    @Value("${app.engagement.min-group-size:5}") private int floor;

    // ── authoring ─────────────────────────────────────────────────────

    @Transactional
    public Survey create(CreateSurvey r, User actor) {
        if (actor.getRole() != Role.ADMIN && actor.getRole() != Role.DEPARTMENT_HEAD) throw new ForbiddenException("Not allowed to create surveys");
        if (r.title() == null || r.title().isBlank()) throw new BusinessException("title is required");
        if (r.questions() == null || r.questions().isEmpty()) throw new BusinessException("At least one question is required");
        int min = r.minGroupSize() == null ? floor : r.minGroupSize();
        if (min < floor) throw new BusinessException("minGroupSize cannot be below the system minimum of " + floor);
        Survey s = surveys.save(Survey.builder().title(r.title()).createdBy(actor.getId()).minGroupSize(min)
                .status(Survey.Status.OPEN).createdAt(Instant.now()).build());
        int i = 0;
        for (QuestionInput q : r.questions()) {
            if (q.text() == null || q.text().isBlank()) throw new BusinessException("Question text is required");
            questions.save(SurveyQuestion.builder().surveyId(s.getId()).text(q.text()).orderIndex(i++).build());
        }
        audit.append(actor.getId(), "CREATE", "SURVEY", s.getId(), Map.of("title", s.getTitle(), "minGroupSize", min, "questions", i));
        return s;
    }

    @Transactional
    public Survey close(Long id, User actor) {
        Survey s = get(id);
        if (actor.getRole() != Role.ADMIN && !actor.getId().equals(s.getCreatedBy())) throw new ForbiddenException("Not allowed");
        s.setStatus(Survey.Status.CLOSED);
        audit.append(actor.getId(), "UPDATE", "SURVEY", id, Map.of("status", "CLOSED"));
        return surveys.save(s);
    }

    // ── responding ────────────────────────────────────────────────────

    @Transactional
    public void respond(Long surveyId, List<AnswerInput> input, User actor) {
        Survey s = get(surveyId);
        if (s.getStatus() != Survey.Status.OPEN) throw new BusinessException("Survey is closed");
        List<SurveyQuestion> qs = questions.findBySurveyIdOrderByOrderIndexAsc(surveyId);
        Map<Long, Integer> byQ = new HashMap<>();
        if (input != null) for (AnswerInput a : input) {
            if (a.questionId() == null || a.value() == null || a.value() < 1 || a.value() > 5) throw new BusinessException("Each answer needs a questionId and a value from 1 to 5");
            if (byQ.put(a.questionId(), a.value()) != null) throw new BusinessException("Duplicate answer for question " + a.questionId());
        }
        if (byQ.size() != qs.size() || !qs.stream().allMatch(q -> byQ.containsKey(q.getId()))) {
            throw new BusinessException("All " + qs.size() + " questions must be answered");
        }
        if (participations.existsBySurveyIdAndUserId(surveyId, actor.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You have already responded to this survey");
        }
        try {
            participations.saveAndFlush(SurveyParticipation.builder().surveyId(surveyId).userId(actor.getId()).build());
        } catch (DataIntegrityViolationException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You have already responded to this survey");
        }
        String subId = UUID.randomUUID().toString();
        submissions.save(SurveySubmission.builder().id(subId).surveyId(surveyId)
                .departmentId(actor.getDepartmentId()).teamId(actor.getTeamId()).build());
        answers.saveAll(qs.stream().map(q -> SurveyAnswer.builder().submissionId(subId).questionId(q.getId()).value(byQ.get(q.getId())).build()).toList());
        // The audit entry records THAT a response happened, never who answered what or from which group.
        audit.append(null, "RESPOND", "SURVEY", surveyId, Map.of());
    }

    // ── results ───────────────────────────────────────────────────────

    /** Aggregated group result; suppressed groups carry no numbers at all. */
    public record GroupResult(String groupType, Long groupId, String name, boolean suppressed, String note,
                              Integer respondents, Double engagementPercent, Map<Long, Double> questionAverages) { }

    private static final class Acc {
        long n;
        final Map<Long, long[]> q = new HashMap<>();   // questionId -> [sum, count]
        void add(Acc o) { n += o.n; o.q.forEach((k, v) -> { long[] t = q.computeIfAbsent(k, x -> new long[2]); t[0] += v[0]; t[1] += v[1]; }); }
    }

    @Transactional(readOnly = true)
    public List<GroupResult> results(Long surveyId, GroupBy by, User actor) {
        Survey s = get(surveyId);
        int min = Math.max(s.getMinGroupSize(), floor);
        if (actor.getRole() == Role.EMPLOYEE) throw new ForbiddenException("Survey results are not available to employees");

        // team-level accumulators keyed by (dept, team)
        Map<List<Long>, Acc> leaf = new HashMap<>();
        for (Object[] row : submissions.countByGroup(surveyId)) {
            leaf.computeIfAbsent(key(row[0], row[1]), k -> new Acc()).n += ((Number) row[2]).longValue();
        }
        for (Object[] row : submissions.sumsByGroup(surveyId)) {
            long[] t = leaf.computeIfAbsent(key(row[0], row[1]), k -> new Acc()).q.computeIfAbsent(((Number) row[2]).longValue(), x -> new long[2]);
            t[0] += ((Number) row[3]).longValue();
            t[1] += ((Number) row[4]).longValue();
        }
        int nQuestions = questions.findBySurveyIdOrderByOrderIndexAsc(surveyId).size();

        Acc org = new Acc();
        Map<Long, Acc> byDept = new LinkedHashMap<>();
        Map<List<Long>, Acc> byTeam = new LinkedHashMap<>();
        leaf.forEach((k, a) -> {
            org.add(a);
            byDept.computeIfAbsent(k.get(0), x -> new Acc()).add(a);
            byTeam.put(k, a);
        });

        List<GroupResult> out = new ArrayList<>();
        switch (by) {
            case ORGANIZATION -> {
                if (actor.getRole() != Role.ADMIN) throw new ForbiddenException("Organisation-wide results are restricted to admins");
                out.add(render("ORGANIZATION", 0L, "Organization", org, min, nQuestions, false, null));
            }
            case DEPARTMENT -> {
                if (actor.getRole() == Role.TEAM_HEAD) throw new ForbiddenException("Not allowed");
                List<Long> ids = new ArrayList<>(byDept.keySet());
                boolean parentReleased = org.n >= min;
                Map<Long, String> sup = suppressionPlan(ids, id -> byDept.get(id).n, parentReleased, min);
                Map<Long, Department> names = departments.findAllById(ids.stream().filter(Objects::nonNull).toList()).stream()
                        .collect(Collectors.toMap(Department::getId, d -> d));
                for (Long id : ids) {
                    if (actor.getRole() == Role.DEPARTMENT_HEAD && !Objects.equals(id, actor.getDepartmentId())) continue;
                    out.add(render("DEPARTMENT", id, id == null ? "(no department)" : names.containsKey(id) ? names.get(id).getName() : "Department " + id,
                            byDept.get(id), min, nQuestions, true, sup.get(id)));
                }
            }
            case TEAM -> {
                Map<Long, List<List<Long>>> teamsByDept = new LinkedHashMap<>();
                for (List<Long> k : byTeam.keySet()) teamsByDept.computeIfAbsent(k.get(0), x -> new ArrayList<>()).add(k);
                Map<Long, Team> names = teams.findAllById(byTeam.keySet().stream().map(k -> k.get(1)).filter(Objects::nonNull).toList()).stream()
                        .collect(Collectors.toMap(Team::getId, t -> t));
                for (var e : teamsByDept.entrySet()) {
                    boolean parentReleased = byDept.get(e.getKey()).n >= min;
                    Map<List<Long>, String> sup = suppressionPlan(e.getValue(), k -> byTeam.get(k).n, parentReleased, min);
                    for (List<Long> k : e.getValue()) {
                        Long tid = k.get(1);
                        boolean visible = switch (actor.getRole()) {
                            case ADMIN -> true;
                            case DEPARTMENT_HEAD -> Objects.equals(k.get(0), actor.getDepartmentId());
                            default -> tid != null && tid.equals(actor.getTeamId());
                        };
                        if (!visible) continue;
                        out.add(render("TEAM", tid, tid == null ? "(no team)" : names.containsKey(tid) ? names.get(tid).getName() : "Team " + tid,
                                byTeam.get(k), min, nQuestions, true, sup.get(k)));
                    }
                }
            }
        }
        return out;
    }

    /** Returns, per suppressed sibling, the reason; absent key = release. */
    private <K> Map<K, String> suppressionPlan(List<K> siblings, java.util.function.ToLongFunction<K> size, boolean parentReleased, int min) {
        Map<K, String> res = new HashMap<>();
        List<K> primary = siblings.stream().filter(k -> size.applyAsLong(k) < min).toList();
        primary.forEach(k -> res.put(k, "small-group"));
        if (parentReleased && primary.size() == 1 && siblings.size() >= 2) {
            siblings.stream().filter(k -> !res.containsKey(k)).min(Comparator.comparingLong(size))
                    .ifPresent(k -> res.put(k, "complementary"));
        }
        return res;
    }

    private GroupResult render(String type, Long id, String name, Acc a, int min, int nQuestions, boolean hasParent, String suppression) {
        boolean suppressed = suppression != null || a.n < min;
        if (suppressed) {
            return new GroupResult(type, id, name, true,
                    "Withheld: fewer than " + min + " responses in this group (or hidden to prevent disclosure of a neighbouring group)",
                    null, null, null);
        }
        Map<Long, Double> avgs = new TreeMap<>();
        a.q.forEach((qid, t) -> avgs.put(qid, t[1] == 0 ? null : (double) t[0] / t[1]));
        double mean = avgs.values().stream().filter(Objects::nonNull).mapToDouble(Double::doubleValue).average().orElse(Double.NaN);
        Double pct = Double.isNaN(mean) ? null : (mean - 1) / 4 * 100;
        return new GroupResult(type, id, name, false, null, (int) a.n, pct, avgs);
    }

    private static List<Long> key(Object dept, Object team) {
        List<Long> k = new ArrayList<>(2);
        k.add(dept == null ? null : ((Number) dept).longValue());
        k.add(team == null ? null : ((Number) team).longValue());
        return k;
    }

    public Survey get(Long id) {
        return surveys.findById(id).orElseThrow(() -> new ResourceNotFoundException("Survey " + id + " not found"));
    }
}

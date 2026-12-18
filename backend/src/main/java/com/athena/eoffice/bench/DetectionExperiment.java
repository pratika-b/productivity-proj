package com.athena.eoffice.bench;

import com.athena.eoffice.alert.Alert;
import com.athena.eoffice.alert.AlertRepository;
import com.athena.eoffice.eoffice.*;
import com.athena.eoffice.productivity.ProductivityScore;
import com.athena.eoffice.productivity.ScoreRepository;
import com.athena.eoffice.productivity.ScoreService;
import com.athena.eoffice.user.Role;
import com.athena.eoffice.user.User;
import com.athena.eoffice.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Injects KNOWN productivity drops into synthetic employee histories and measures how well the alert rules find them.
 *
 * <p>Data-generating process (all synthetic, seeded): each employee has a stable baseline probability of disposing a
 * file on time (p ~ U(0.70, 0.95)) and of noting it before disposal (q ~ U(0.70, 0.95)); each month they receive
 * 8-12 files. In the LAST period, a random {@code dropFraction} of a cohort has both probabilities reduced by
 * {@code magnitude}. One cohort per magnitude plus an uninjected control cohort. A positive prediction is a
 * SCORE_DROP alert on the last-period score; ground truth is the injected set.
 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "app.bench", name = "enabled", havingValue = "true")
public class DetectionExperiment {

    private final UserRepository users;
    private final IngestionService ingestion;
    private final ScoreService scoreService;
    private final ScoreRepository scores;
    private final AlertRepository alerts;
    private final PasswordEncoder encoder;
    private final TransactionTemplate tx;

    @Value("${app.alerts.score-drop-points:15.0}") private double scoreDropThreshold;
    @Value("${app.alerts.component-drop-points:25.0}") private double componentDropThreshold;

    public Map<String, Object> run(int cohortSize, int periods, double dropFraction, List<Double> magnitudes, long seed) {
        Random rnd = new Random(seed);
        String run = Long.toString(seed, 36) + Long.toString(System.currentTimeMillis() % 100000, 36);
        String hash = encoder.encode("x");
        Long adminId = users.findByEmail("admin@athena.dev").map(User::getId).orElse(null);

        List<Instant> bounds = new ArrayList<>();
        for (int i = 0; i <= periods; i++) bounds.add(Instant.parse("2026-01-01T00:00:00Z").atZone(ZoneOffset.UTC).plusMonths(i).toInstant());

        List<Double> mags = new ArrayList<>(); mags.add(0.0); mags.addAll(magnitudes);   // 0.0 = control cohort
        List<Map<String, Object>> cohorts = new ArrayList<>();
        int tp0 = 0, fp0 = 0, fn0 = 0;
        int tpA = 0, fpA = 0, fnA = 0;

        for (double m : mags) {
            List<User> cohort = new ArrayList<>();
            for (int i = 0; i < cohortSize; i++) {
                cohort.add(User.builder().email("det-" + run + "-" + Math.round(m * 100) + "-" + i + "@bench.dev").fullName("Det " + i)
                        .employeeId("DET-" + run + "-" + Math.round(m * 100) + "-" + i).passwordHash(hash).role(Role.EMPLOYEE).active(true).build());
            }
            tx.executeWithoutResult(s -> users.saveAll(cohort));

            Set<Long> injected = new HashSet<>();
            double[] p = new double[cohortSize], q = new double[cohortSize];
            for (int i = 0; i < cohortSize; i++) { p[i] = 0.70 + rnd.nextDouble() * 0.25; q[i] = 0.70 + rnd.nextDouble() * 0.25; }
            if (m > 0) {
                List<Integer> idx = new ArrayList<>();
                for (int i = 0; i < cohortSize; i++) idx.add(i);
                Collections.shuffle(idx, rnd);
                int k = (int) Math.round(cohortSize * dropFraction);
                for (int j = 0; j < k; j++) injected.add(cohort.get(idx.get(j)).getId());
            }

            List<EOfficeEventDto> batch = new ArrayList<>(2500);
            for (int per = 0; per < periods; per++) {
                for (int i = 0; i < cohortSize; i++) {
                    User u = cohort.get(i);
                    boolean hit = per == periods - 1 && injected.contains(u.getId());
                    double pp = Math.max(0, p[i] - (hit ? m : 0)), qq = Math.max(0, q[i] - (hit ? m : 0));
                    int files = 8 + rnd.nextInt(5);
                    for (int f = 0; f < files; f++) {
                        String file = "DF-" + run + "-" + Math.round(m * 100) + "-" + i + "-" + per + "-" + f;
                        Instant rec = bounds.get(per).plusSeconds((long) rnd.nextInt(12 * 24) * 3600);
                        batch.add(new EOfficeEventDto(file + "-r", EventType.FILE_RECEIVED, file, u.getEmployeeId(), null, rec, "s", "DET"));
                        if (rnd.nextDouble() < qq) batch.add(new EOfficeEventDto(file + "-n", EventType.FILE_NOTED, file, u.getEmployeeId(), null, rec.plusSeconds(7200), null, null));
                        long hours = rnd.nextDouble() < pp ? 12 + rnd.nextInt(150) : 8 * 24 + rnd.nextInt(6 * 24);
                        batch.add(new EOfficeEventDto(file + "-d", EventType.FILE_DISPOSED, file, u.getEmployeeId(), null, rec.plusSeconds(hours * 3600), null, null));
                        if (batch.size() >= 2000) { ingestion.ingest(batch, adminId, "detection"); batch = new ArrayList<>(2500); }
                    }
                }
            }
            if (!batch.isEmpty()) ingestion.ingest(batch, adminId, "detection");

            List<Long> ids = cohort.stream().map(User::getId).toList();
            for (int per = 0; per < periods; per++) scoreService.compute(bounds.get(per), bounds.get(per + 1), "P" + (per + 1), ids, adminId);

            // evaluate the last period
            Instant ls = bounds.get(periods - 1), le = bounds.get(periods);
            List<ProductivityScore> last = scores.findByUserIdInAndPeriodStartAndPeriodEnd(ids, ls, le);
            Map<Long, ProductivityScore> lastByScore = last.stream().collect(Collectors.toMap(ProductivityScore::getId, x -> x));
            Set<Long> flaggedScoreDrop = new HashSet<>(), flaggedAny = new HashSet<>(), flaggedBaseline = new HashSet<>(), flaggedEither = new HashSet<>();
            for (Alert a : alerts.findByScoreIdIn(lastByScore.keySet())) {
                Long uid = lastByScore.get(a.getScoreId()).getUserId();
                if (a.getRuleCode().equals("SCORE_DROP")) flaggedScoreDrop.add(uid);
                if (a.getRuleCode().equals("SCORE_DROP") || a.getRuleCode().startsWith("COMPONENT_DROP")) flaggedAny.add(uid);
                if (a.getRuleCode().equals("BASELINE_DEVIATION")) flaggedBaseline.add(uid);
                if (a.getRuleCode().equals("SCORE_DROP") || a.getRuleCode().equals("BASELINE_DEVIATION")) flaggedEither.add(uid);
            }
            // actual measured score change for context
            Map<Long, ProductivityScore> prevByUser = new HashMap<>();
            for (ProductivityScore s : scores.findEarlier(ids, ls)) prevByUser.putIfAbsent(s.getUserId(), s);
            double dropInj = 0, dropClean = 0; int ni = 0, nc = 0;
            for (ProductivityScore s : last) {
                ProductivityScore pv = prevByUser.get(s.getUserId());
                if (pv == null) continue;
                double d = pv.getOverall() - s.getOverall();
                if (injected.contains(s.getUserId())) { dropInj += d; ni++; } else { dropClean += d; nc++; }
            }

            Map<String, Object> c = new LinkedHashMap<>();
            c.put("injectedMagnitude", m);
            c.put("cohortSize", cohortSize);
            c.put("injectedCount", injected.size());
            c.put("meanOverallScoreDropInjected", ni == 0 ? null : round(dropInj / ni));
            c.put("meanOverallScoreDropNotInjected", nc == 0 ? null : round(dropClean / nc));
            c.put("scoreDropDetector", confusion(ids, injected, flaggedScoreDrop));
            c.put("anyDropDetector", confusion(ids, injected, flaggedAny));
            c.put("baselineDeviationDetector", confusion(ids, injected, flaggedBaseline));
            c.put("scoreDropOrBaselineDetector", confusion(ids, injected, flaggedEither));
            cohorts.add(c);
        }

        // pooled over all cohorts (control included)
        int[] pooled = new int[3], pooledAny = new int[3];
        for (var c : cohorts) {
            @SuppressWarnings("unchecked") Map<String, Object> a = (Map<String, Object>) c.get("scoreDropDetector");
            @SuppressWarnings("unchecked") Map<String, Object> b = (Map<String, Object>) c.get("anyDropDetector");
            pooled[0] += (int) a.get("tp"); pooled[1] += (int) a.get("fp"); pooled[2] += (int) a.get("fn");
            pooledAny[0] += (int) b.get("tp"); pooledAny[1] += (int) b.get("fp"); pooledAny[2] += (int) b.get("fn");
        }
        Map<String, Object> out = new LinkedHashMap<>();
        for (String det : List.of("scoreDropDetector", "anyDropDetector", "baselineDeviationDetector", "scoreDropOrBaselineDetector")) {
            int tp = 0, fp = 0, fn = 0, tn = 0;
            for (var c : cohorts) {
                @SuppressWarnings("unchecked") Map<String, Object> a = (Map<String, Object>) c.get(det);
                tp += (int) a.get("tp"); fp += (int) a.get("fp"); fn += (int) a.get("fn"); tn += (int) a.get("tn");
            }
            Map<String, Object> m = metrics(tp, fp, fn);
            m.put("tn", tn);
            m.put("falsePositiveRate", fp + tn == 0 ? null : round((double) fp / (fp + tn)));
            out.put("pooled_" + det, m);
        }
        out.put("seed", seed);
        out.put("cohortSize", cohortSize);
        out.put("periods", periods);
        out.put("dropFraction", dropFraction);
        out.put("magnitudes", magnitudes);
        out.put("thresholds", Map.of("scoreDropPoints", scoreDropThreshold, "componentDropPoints", componentDropThreshold));
        out.put("cohorts", cohorts);
        out.put("pooledScoreDrop", metrics(pooled[0], pooled[1], pooled[2]));
        out.put("pooledAnyDrop", metrics(pooledAny[0], pooledAny[1], pooledAny[2]));
        return out;
    }

    private Map<String, Object> confusion(List<Long> ids, Set<Long> truth, Set<Long> flagged) {
        int tp = 0, fp = 0, fn = 0, tn = 0;
        for (Long id : ids) {
            boolean t = truth.contains(id), f = flagged.contains(id);
            if (t && f) tp++; else if (!t && f) fp++; else if (t) fn++; else tn++;
        }
        Map<String, Object> m = metrics(tp, fp, fn);
        m.put("tn", tn);
        m.put("falsePositiveRate", fp + tn == 0 ? null : round((double) fp / (fp + tn)));
        return m;
    }

    private Map<String, Object> metrics(int tp, int fp, int fn) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("tp", tp); m.put("fp", fp); m.put("fn", fn);
        m.put("precision", tp + fp == 0 ? null : round((double) tp / (tp + fp)));
        m.put("recall", tp + fn == 0 ? null : round((double) tp / (tp + fn)));
        return m;
    }

    private static double round(double d) { return Math.round(d * 10000.0) / 10000.0; }
}

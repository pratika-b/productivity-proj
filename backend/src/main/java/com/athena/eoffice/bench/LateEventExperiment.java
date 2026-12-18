package com.athena.eoffice.bench;

import com.athena.eoffice.eoffice.*;
import com.athena.eoffice.productivity.ScoreService;
import com.athena.eoffice.user.User;
import com.athena.eoffice.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;

/**
 * Late / out-of-order event handling on an already-seeded and scored database: for each round, a batch of LATE events
 * (valid time inside the already-scored period, arriving now) is ingested, then
 * (a) only the affected scores are recomputed incrementally, (b) every score is recomputed from scratch.
 * Reports wall-clock time of each and verifies the incremental result is bit-identical to the full recompute
 * (compared by result hash, which covers all components, the overall score and the applied weights).
 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "app.bench", name = "enabled", havingValue = "true")
public class LateEventExperiment {

    private final IngestionService ingestion;
    private final ScoreService scoreService;
    private final UserRepository users;
    private final JdbcTemplate jdbc;

    public Map<String, Object> run(List<Integer> batchSizes, long seed) {
        Random rnd = new Random(seed);
        Long adminId = users.findByEmail("admin@athena.dev").map(User::getId).orElse(null);
        long nEmployees = jdbc.queryForObject("select count(*) from users where employee_id like 'B%' and email like 'bench%'", Long.class);
        long totalScores = jdbc.queryForObject("select count(*) from productivity_scores", Long.class);
        // only files received inside the scored period are eligible (later benchmark traffic such as latency-test files
        // lies after the period and cannot affect those scores)
        List<Long> candidates = jdbc.queryForList("select id from work_items where received_at >= ? and received_at < ? and assignee_id is not null order by id",
                Long.class, java.sql.Timestamp.from(BenchSeeder.PERIOD_START), java.sql.Timestamp.from(BenchSeeder.PERIOD_END));
        long nItems = candidates.size();
        List<Map<String, Object>> rounds = new ArrayList<>();
        int roundNo = 0;
        for (int batch : batchSizes) {
            roundNo++;
            // choose `batch` distinct files; each gets a late FORWARDED to another employee and a late NOTED
            Set<Long> pick = new LinkedHashSet<>();
            while (pick.size() < batch && pick.size() < nItems) pick.add(candidates.get(rnd.nextInt(candidates.size())));
            List<EOfficeEventDto> evs = new ArrayList<>();
            int k = 0;
            for (Long id : pick) {
                List<Map<String, Object>> row = jdbc.queryForList("select w.file_number, w.received_at, u.employee_id from work_items w left join users u on u.id = w.assignee_id where w.id = ?", id);
                if (row.isEmpty() || row.get(0).get("received_at") == null || row.get(0).get("employee_id") == null) continue;
                String file = (String) row.get(0).get("file_number");
                String owner = (String) row.get(0).get("employee_id");
                Instant rec = toInstant(row.get(0).get("received_at"));
                String target = "B" + (1 + rnd.nextInt((int) nEmployees));
                evs.add(new EOfficeEventDto("late-" + seed + "-" + roundNo + "-" + k + "f", EventType.FILE_FORWARDED, file, owner, target, rec.plusSeconds(3600), null, null));
                evs.add(new EOfficeEventDto("late-" + seed + "-" + roundNo + "-" + k + "n", EventType.FILE_NOTED, file, target, null, rec.plusSeconds(7200), null, null));
                k++;
            }
            long t0 = System.nanoTime();
            var outcome = ingestion.ingestDetailed(evs, adminId, "bench-late");
            double ingestMs = (System.nanoTime() - t0) / 1e6;

            Map<Long, Object[]> before = snapshot();
            t0 = System.nanoTime();
            var inc = scoreService.rescoreAffected(outcome.touchedWorkItems(), adminId);
            double incMs = (System.nanoTime() - t0) / 1e6;
            Map<Long, Object[]> afterInc = snapshot();

            long changedByIncremental = 0, rowsTouched = 0;
            for (var e : afterInc.entrySet()) {
                Object[] b = before.get(e.getKey());
                if (b == null || !Objects.equals(b[1], e.getValue()[1])) rowsTouched++;           // computed_at moved
                if (b != null && !Objects.equals(b[0], e.getValue()[0])) changedByIncremental++;  // result actually changed
            }

            t0 = System.nanoTime();
            scoreService.compute(BenchSeeder.PERIOD_START, BenchSeeder.PERIOD_END, "2026-06", null, adminId);
            double fullMs = (System.nanoTime() - t0) / 1e6;
            Map<Long, Object[]> afterFull = snapshot();
            long mismatches = 0;
            for (var e : afterFull.entrySet()) {
                Object[] inc1 = afterInc.get(e.getKey());
                if (inc1 == null || !Objects.equals(inc1[0], e.getValue()[0])) mismatches++;
            }

            Map<String, Object> r = new LinkedHashMap<>();
            r.put("lateEvents", evs.size());
            r.put("ingested", outcome.result().accepted());
            r.put("filesTouched", inc.touchedFiles());
            r.put("affectedEmployees", inc.affectedEmployees());
            r.put("scoresRecomputedIncrementally", inc.scoresRecomputed());
            r.put("scoresWhoseValueChanged", changedByIncremental);
            r.put("totalScores", afterFull.size());
            r.put("ingestMs", Math.round(ingestMs * 10) / 10.0);
            r.put("incrementalMs", Math.round(incMs * 10) / 10.0);
            r.put("fullRecomputeMs", Math.round(fullMs * 10) / 10.0);
            r.put("speedup", incMs > 0 ? Math.round(fullMs / incMs * 10) / 10.0 : null);
            r.put("incrementalVsFullMismatches", mismatches);
            r.put("rowsTouchedByIncremental", rowsTouched);
            rounds.add(r);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("employees", nEmployees);
        out.put("scoresBefore", totalScores);
        out.put("eligibleWorkItems", nItems);
        out.put("seed", seed);
        out.put("rounds", rounds);
        return out;
    }

    private static Instant toInstant(Object o) {
        if (o instanceof java.sql.Timestamp t) return t.toInstant();
        if (o instanceof java.time.OffsetDateTime t) return t.toInstant();
        if (o instanceof java.time.LocalDateTime t) return t.toInstant(java.time.ZoneOffset.UTC);
        return (Instant) o;
    }

    /** user_id -> [result_hash, computed_at] for every stored score. */
    private Map<Long, Object[]> snapshot() {
        Map<Long, Object[]> m = new HashMap<>();
        jdbc.query("select id, result_hash, computed_at from productivity_scores", rs -> {
            m.put(rs.getLong(1), new Object[]{rs.getString(2), rs.getTimestamp(3)});
        });
        return m;
    }
}

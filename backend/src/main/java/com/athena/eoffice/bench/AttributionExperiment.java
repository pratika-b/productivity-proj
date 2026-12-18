package com.athena.eoffice.bench;

import com.athena.eoffice.eoffice.*;
import com.athena.eoffice.eoffice.replay.MovementReplay;
import com.athena.eoffice.productivity.ScoreService;
import com.athena.eoffice.user.Role;
import com.athena.eoffice.user.User;
import com.athena.eoffice.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Attribution error of two ways to credit time spent on a file, against synthetic ground truth.
 *
 * <p>Ground truth: each simulated file has a known chain of holders and known hold times. Both methods see only what
 * the events pipeline stored:
 * <ul>
 *   <li><b>current-assignee</b> (the round-1 method): all of the file's dwell (received -> disposed) is credited to the
 *       work item's {@code assigneeId} as the ingestion pipeline left it;</li>
 *   <li><b>replay</b>: the file's movement history is rebuilt from the stored events and each holder is credited
 *       with the time they held it.</li>
 * </ul>
 * Under a complete event log replay reproduces the truth by construction, so its zero error there is a consistency
 * check, not a finding; the informative numbers are (a) how large the current-assignee error is for a given forwarding
 * rate and (b) how both methods degrade when events are missing. Metric: L1 error = sum over employees of
 * |attributed - true| dwell hours, divided by total true dwell hours ("share of dwell credited to the wrong person").
 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "app.bench", name = "enabled", havingValue = "true")
public class AttributionExperiment {

    private static final Instant T0 = Instant.parse("2026-06-01T00:00:00Z");

    private final UserRepository users;
    private final IngestionService ingestion;
    private final WorkItemRepo workItems;
    private final EventRepo events;
    private final PasswordEncoder encoder;
    private final TransactionTemplate tx;

    private record Sim(List<EOfficeEventDto> events, Map<String, Map<String, Double>> truth /* file -> code -> hours */) { }

    public Map<String, Object> run(int employees, int files, List<Double> forwardProbs, long seed) {
        String run = Long.toString(seed, 36) + Long.toString(System.currentTimeMillis() % 100000, 36);
        Long adminId = users.findByEmail("admin@athena.dev").map(User::getId).orElse(null);
        String hash = encoder.encode("x");
        List<User> emps = new ArrayList<>();
        for (int i = 0; i < employees; i++)
            emps.add(User.builder().email("att-" + run + "-" + i + "@bench.dev").fullName("Att " + i).employeeId("AT-" + run + "-" + i)
                    .passwordHash(hash).role(Role.EMPLOYEE).active(true).build());
        tx.executeWithoutResult(s -> users.saveAll(emps));
        Map<Long, String> codeById = emps.stream().collect(Collectors.toMap(User::getId, User::getEmployeeId));

        List<Map<String, Object>> results = new ArrayList<>();
        for (double fp : forwardProbs) {
            for (String scenario : List.of("clean", "out_of_order", "drop_5pct_forwards", "drop_10pct_forwards", "drop_20pct_forwards")) {
                Random rnd = new Random(seed * 1_000_003L + Math.round(fp * 100) * 31 + scenario.hashCode());
                String prefix = "AF-" + run + "-" + Math.round(fp * 100) + "-" + scenario + "-";
                Sim sim = simulate(prefix, emps, files, fp, rnd);
                List<EOfficeEventDto> delivered = new ArrayList<>();
                double dropP = scenario.startsWith("drop_") ? Integer.parseInt(scenario.split("_")[1].replace("pct", "")) / 100.0 : 0;
                for (EOfficeEventDto e : sim.events()) {
                    if (e.type() == EventType.FILE_FORWARDED && rnd.nextDouble() < dropP) continue;
                    delivered.add(e);
                }
                if (scenario.equals("out_of_order")) Collections.shuffle(delivered, rnd);
                for (int i = 0; i < delivered.size(); i += 2000) ingestion.ingest(delivered.subList(i, Math.min(delivered.size(), i + 2000)), adminId, "attribution");

                // what the pipeline stored
                Map<String, String> assignee = new HashMap<>();
                Map<String, Instant> disposedAt = new HashMap<>();
                List<String> fileNos = sim.truth().keySet().stream().toList();
                for (int i = 0; i < fileNos.size(); i += 5000)
                    for (WorkItem w : workItems.findByFileNumberIn(fileNos.subList(i, Math.min(fileNos.size(), i + 5000)))) {
                        assignee.put(w.getFileNumber(), w.getAssigneeId() == null ? null : codeById.get(w.getAssigneeId()));
                        disposedAt.put(w.getFileNumber(), w.getDisposedAt());
                    }
                Map<String, List<MovementReplay.Ev>> byFile = new HashMap<>();
                for (EOfficeEvent e : events.findByFileNumberStartingWith(prefix))
                    byFile.computeIfAbsent(e.getFileNumber(), k -> new ArrayList<>()).add(ScoreService.toEv(e));

                Map<String, Double> trueH = new HashMap<>(), assignH = new HashMap<>(), replayH = new HashMap<>();
                int fwdFiles = 0, assignWrongFiles = 0, replayWrongFiles = 0;
                for (var f : sim.truth().entrySet()) {
                    String file = f.getKey();
                    boolean multi = f.getValue().size() > 1;
                    if (multi) fwdFiles++;
                    f.getValue().forEach((c, h) -> trueH.merge(c, h, Double::sum));
                    double total = f.getValue().values().stream().mapToDouble(Double::doubleValue).sum();
                    String a = assignee.get(file);
                    if (a != null) assignH.merge(a, total, Double::sum);
                    Map<String, Double> rp = new HashMap<>();
                    var mv = MovementReplay.replay(byFile.getOrDefault(file, List.of()));
                    for (var sg : mv.segments()) rp.merge(codeById.get(sg.employeeId()), sg.hours(null), Double::sum);
                    rp.forEach((c, h) -> replayH.merge(c, h, Double::sum));
                    if (!sameHolders(f.getValue(), a == null ? Map.of() : Map.of(a, total), 1e-6)) assignWrongFiles++;
                    if (!sameHolders(f.getValue(), rp, 1e-6)) replayWrongFiles++;
                }
                double totalTrue = trueH.values().stream().mapToDouble(Double::doubleValue).sum();
                Map<String, Object> r = new LinkedHashMap<>();
                r.put("forwardProbability", fp);
                r.put("scenario", scenario);
                r.put("files", sim.truth().size());
                r.put("filesWithForwardsInTruth", fwdFiles);
                r.put("eventsDelivered", delivered.size());
                r.put("totalTrueDwellHours", round(totalTrue));
                r.put("currentAssignee", metrics(trueH, assignH, totalTrue, assignWrongFiles, sim.truth().size()));
                r.put("replay", metrics(trueH, replayH, totalTrue, replayWrongFiles, sim.truth().size()));
                results.add(r);
            }
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("employees", employees);
        out.put("filesPerScenario", files);
        out.put("seed", seed);
        out.put("results", results);
        return out;
    }

    private static boolean sameHolders(Map<String, Double> a, Map<String, Double> b, double eps) {
        Set<String> keys = new HashSet<>(a.keySet()); keys.addAll(b.keySet());
        for (String k : keys) if (Math.abs(a.getOrDefault(k, 0.0) - b.getOrDefault(k, 0.0)) > eps) return false;
        return true;
    }

    private static Map<String, Object> metrics(Map<String, Double> truth, Map<String, Double> got, double totalTrue, int wrongFiles, int files) {
        Set<String> keys = new HashSet<>(truth.keySet()); keys.addAll(got.keySet());
        double l1 = 0, maxAbs = 0;
        for (String k : keys) {
            double d = Math.abs(truth.getOrDefault(k, 0.0) - got.getOrDefault(k, 0.0));
            l1 += d; maxAbs = Math.max(maxAbs, d);
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("l1ErrorShareOfDwell", totalTrue == 0 ? null : round4(l1 / totalTrue));
        m.put("meanAbsErrorHoursPerEmployee", keys.isEmpty() ? null : round(l1 / keys.size()));
        m.put("maxAbsErrorHours", round(maxAbs));
        m.put("filesMisattributed", wrongFiles);
        m.put("filesMisattributedShare", files == 0 ? null : round4((double) wrongFiles / files));
        return m;
    }

    /** One synthetic population of files with known movement. Hold times ~ 4..100 h per holder; some files stay open. */
    private Sim simulate(String prefix, List<User> emps, int files, double fwdProb, Random rnd) {
        List<EOfficeEventDto> evs = new ArrayList<>();
        Map<String, Map<String, Double>> truth = new LinkedHashMap<>();
        for (int i = 0; i < files; i++) {
            String file = prefix + i;
            Instant t = T0.plusSeconds((long) rnd.nextInt(10 * 24) * 3600 + rnd.nextInt(3600));
            String holder = emps.get(rnd.nextInt(emps.size())).getEmployeeId();
            evs.add(new EOfficeEventDto(file + "-r", EventType.FILE_RECEIVED, file, holder, null, t, "s", "ATT"));
            Map<String, Double> dwell = new LinkedHashMap<>();
            int hops = 0;
            while (hops < 4 && rnd.nextDouble() < fwdProb) {
                long hold = 4 + rnd.nextInt(97);
                String next;
                do { next = emps.get(rnd.nextInt(emps.size())).getEmployeeId(); } while (next.equals(holder));
                t = t.plusSeconds(hold * 3600);
                evs.add(new EOfficeEventDto(file + "-f" + hops, EventType.FILE_FORWARDED, file, holder, next, t, null, null));
                dwell.merge(holder, (double) hold, Double::sum);
                holder = next; hops++;
            }
            long last = 4 + rnd.nextInt(97);
            evs.add(new EOfficeEventDto(file + "-d", EventType.FILE_DISPOSED, file, holder, null, t.plusSeconds(last * 3600), null, null));
            dwell.merge(holder, (double) last, Double::sum);
            truth.put(file, dwell);
        }
        return new Sim(evs, truth);
    }

    private static double round(double d) { return Math.round(d * 10) / 10.0; }
    private static double round4(double d) { return Math.round(d * 10000) / 10000.0; }
}

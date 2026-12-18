package com.athena.eoffice.productivity;

import com.athena.eoffice.common.exception.ResourceNotFoundException;
import com.athena.eoffice.eoffice.EOfficeEvent;
import com.athena.eoffice.eoffice.EventRepo;
import com.athena.eoffice.eoffice.RuleSetService;
import com.athena.eoffice.eoffice.replay.MovementReplay.Ev;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Recomputes a stored score from first principles and compares. Tamper findings (any of these means the stored
 * value cannot be trusted): the event log, the rule snapshot, the weight row, the stored input snapshot or the score
 * row itself differ from what was hashed at computation time. Events ingested <i>after</i> the score's cutoff are
 * reported separately as {@code staleEvents}: they are legitimate (late arrivals) and mean the score is out of date,
 * not forged.
 */
@Service
@RequiredArgsConstructor
public class ScoreVerifier {

    public record Finding(String code, String detail) { }
    public record Verification(Long scoreId, String verdict, boolean tamperDetected, long staleEvents,
                               List<Finding> findings, Double storedOverall, Double recomputedOverall,
                               String storedResultHash, String recomputedResultHash, String storedInputsHash, String recomputedInputsHash) { }

    private final ScoreRepository scores;
    private final EventRepo events;
    private final RuleSetService ruleSets;
    private final WeightSetRepository weightSets;
    private final ScoreService scoreService;

    @Transactional(readOnly = true)
    public Verification verify(Long scoreId) {
        ProductivityScore s = scores.findById(scoreId).orElseThrow(() -> new ResourceNotFoundException("Score " + scoreId + " not found"));
        List<Finding> f = new ArrayList<>();
        if (s.getInputsHash() == null || s.getSnapshotJson() == null || s.getRuleSetVersion() == null || s.getIngestCutoff() == null) {
            return new Verification(scoreId, "NOT_VERIFIABLE", false, 0, List.of(new Finding("NO_PROVENANCE", "score was computed before provenance was stored")),
                    s.getOverall(), null, s.getResultHash(), null, s.getInputsHash(), null);
        }

        // 1. stored row vs its own result hash
        String rowHash = ScoreProvenance.resultHash(s.getGoalAchievement(), s.getTimeliness(), s.getQuality(), s.getWorkload(), s.getOverall(),
                s.getWGoal(), s.getWTimeliness(), s.getWQuality(), s.getWWorkload());
        if (!rowHash.equals(s.getResultHash())) f.add(new Finding("SCORE_ROW_ALTERED", "stored components/overall do not match the stored result hash"));

        // 2. snapshot self-consistency
        ScoreProvenance.Snapshot snap = ScoreProvenance.parse(s.getSnapshotJson());
        String snapEvHash = ScoreProvenance.eventsHash(snap.leaves());
        if (!snapEvHash.equals(s.getEventsHash())) f.add(new Finding("SNAPSHOT_ALTERED", "stored event digests do not match the stored events hash"));

        // 3. rule set and weights
        RuleSetService.RuleSet rs;
        try { rs = ruleSets.load(s.getRuleSetVersion()); }
        catch (NoSuchElementException e) { return finish(s, f, "RULESET_MISSING", "rule set version " + s.getRuleSetVersion() + " no longer exists", null, null, 0); }
        if (!rs.intact()) f.add(new Finding("RULESET_ALTERED", "rule set version " + rs.version() + " no longer matches its content hash"));
        ScoreWeightSet w = weightSets.findById(s.getWeightSetId()).orElse(null);
        if (w == null) return finish(s, f, "WEIGHTS_MISSING", "weight set " + s.getWeightSetId() + " no longer exists", null, null, 0);

        // 4. events as they are in the DB now, at the score's ingest cutoff, against the stored leaf digests
        List<Long> files = events.findTouchedWorkItems(List.of(s.getUserId()), s.getIngestCutoff());
        List<EOfficeEvent> now = files.isEmpty() ? List.of() : events.findForScoring(files, s.getIngestCutoff(), s.getPeriodEnd());
        Set<Long> uid = Set.of(s.getUserId());
        Map<Long, List<EOfficeEvent>> byFile = now.stream().collect(Collectors.groupingBy(EOfficeEvent::getWorkItemId));
        List<Ev> evs = new ArrayList<>();
        for (List<EOfficeEvent> fe : byFile.values()) {
            boolean mine = fe.stream().anyMatch(e -> uid.contains(e.getEmployeeId()) || uid.contains(e.getTargetEmployeeId()));
            if (mine) fe.forEach(e -> evs.add(ScoreService.toEv(e)));
        }
        Map<Long, String> stored = snap.leaves().stream().collect(Collectors.toMap(ScoreProvenance.Leaf::id, ScoreProvenance.Leaf::digest));
        Map<Long, String> current = ScoreProvenance.leaves(evs).stream().collect(Collectors.toMap(ScoreProvenance.Leaf::id, ScoreProvenance.Leaf::digest));
        for (var e : stored.entrySet()) {
            String c = current.get(e.getKey());
            if (c == null) f.add(new Finding("EVENT_DELETED", "event " + e.getKey() + " used by this score is no longer in the log"));
            else if (!c.equals(e.getValue())) f.add(new Finding("EVENT_MODIFIED", "event " + e.getKey() + " differs from what the score was computed from"));
        }
        for (Long id : current.keySet()) {
            if (!stored.containsKey(id)) f.add(new Finding("EVENT_BACKDATED_INSERT", "event " + id + " is in the log with ingest time before the score's cutoff but was not used"));
        }
        // late arrivals: any event ingested after the cutoff on a file this employee touches today (incl. files first seen late)
        List<Long> filesNow = events.findTouchedWorkItems(List.of(s.getUserId()), java.time.Instant.now().plus(1, java.time.temporal.ChronoUnit.DAYS));
        long stale = filesNow.isEmpty() ? 0 : events.countLateForScoring(filesNow, s.getIngestCutoff(), s.getPeriodEnd());

        // 5. pure recomputation from the stored (hash-covered) inputs + the DB's events
        ScoreCalculator.Inputs in = new ScoreCalculator.Inputs(s.getUserId(), s.getPeriodStart(), s.getPeriodEnd(), scoreService.params(),
                ScoreService.toWeights(w), rs.version(), rs.hash(), rs.rules(), snap.goals(), snap.tasks(), evs);
        ScoreCalculator.Result r = ScoreCalculator.calculate(in);
        String evHash = ScoreProvenance.eventsHash(ScoreProvenance.leaves(evs));
        String inputsHash = ScoreProvenance.inputsHash(in, ScoreProvenance.mutableJson(in), evHash);
        String resHash = ScoreProvenance.resultHash(r);
        if (!inputsHash.equals(s.getInputsHash())) f.add(new Finding("INPUTS_HASH_MISMATCH", "hash of rebuilt inputs differs from the stored inputs hash"));
        if (!resHash.equals(s.getResultHash())) f.add(new Finding("RESULT_MISMATCH", "recomputed score " + r.overall() + " differs from stored " + s.getOverall()));

        String verdict = !f.isEmpty() ? "TAMPERED" : stale > 0 ? "VERIFIED_STALE" : "VERIFIED";
        return new Verification(scoreId, verdict, !f.isEmpty(), stale, f, s.getOverall(), r.overall(), s.getResultHash(), resHash, s.getInputsHash(), inputsHash);
    }

    private Verification finish(ProductivityScore s, List<Finding> f, String code, String detail, Double re, String rh, long stale) {
        f.add(new Finding(code, detail));
        return new Verification(s.getId(), "TAMPERED", true, stale, f, s.getOverall(), re, s.getResultHash(), rh, s.getInputsHash(), null);
    }
}

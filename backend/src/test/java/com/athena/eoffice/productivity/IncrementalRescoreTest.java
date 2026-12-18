package com.athena.eoffice.productivity;

import com.athena.eoffice.eoffice.*;
import com.athena.eoffice.support.ScoringFixture;
import com.athena.eoffice.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class IncrementalRescoreTest extends ScoringFixture {
    @Autowired ScoreRepository scoreRepo;
    @Autowired EventRepo eventRepo;

    @BeforeEach void setUp() { baseSetup(); }

    private static final Instant R = Instant.parse("2026-06-02T08:00:00Z");

    private ProductivityScore score(User u, Instant from, Instant to) {
        return scoreRepo.findByUserIdInAndPeriodStartAndPeriodEnd(List.of(u.getId()), from, to).get(0);
    }

    private void same(ProductivityScore a, ProductivityScore b) {
        assertEquals(a.getOverall(), b.getOverall(), 0.0);
        assertEquals(a.getTimeliness(), b.getTimeliness());
        assertEquals(a.getQuality(), b.getQuality());
        assertEquals(a.getWorkload(), b.getWorkload());
        assertEquals(a.getResultHash(), b.getResultHash());
    }

    @Test
    void lateEventRescoresOnlyAffectedScoresAndEqualsFullRecompute() {
        User a = employee(), b = employee(), c = employee();
        file(a, R, 24, true);
        file(b, R, 24, true);
        file(c, R, 24 * 10, true);
        // a file A received in June and never disposed (open), plus an open one for B
        String open = "T" + next();
        ingestion.ingest(List.of(new EOfficeEventDto(open + "r", EventType.FILE_RECEIVED, "F" + open, a.getEmployeeId(), null, R, "s", "NOCAT")), admin.getId(), "t");
        List<Long> all = List.of(a.getId(), b.getId(), c.getId());
        scoreService.compute(P1_START, P1_END, "p1", all, admin.getId());
        scoreService.compute(P2_START, P2_END, "p2", all, admin.getId());
        Instant bComputed = score(b, P1_START, P1_END).getComputedAt(), cComputed = score(c, P2_START, P2_END).getComputedAt();
        assertEquals(100.0 * 15 / 15, score(a, P1_START, P1_END).getWorkload(), 1e-9);

        // late arrival: A's open file was in fact forwarded to B on 2026-06-03 and disposed by B on 2026-06-20
        var out = ingestion.ingestDetailed(List.of(
                new EOfficeEventDto(open + "f", EventType.FILE_FORWARDED, "F" + open, a.getEmployeeId(), b.getEmployeeId(), Instant.parse("2026-06-03T08:00:00Z"), null, null),
                new EOfficeEventDto(open + "d", EventType.FILE_DISPOSED, "F" + open, b.getEmployeeId(), null, Instant.parse("2026-06-20T08:00:00Z"), null, null)),
                admin.getId(), "late");
        var inc = scoreService.rescoreAffected(out.touchedWorkItems(), admin.getId());

        assertEquals(1, inc.touchedFiles());
        assertEquals(2, inc.affectedEmployees());                 // A and B, not C
        assertEquals(4, inc.scoresRecomputed());                  // A,B x (P1,P2)
        assertEquals(cComputed, score(c, P2_START, P2_END).getComputedAt(), "C's score must be untouched");
        assertTrue(score(b, P1_START, P1_END).getComputedAt().isAfter(bComputed));

        // snapshot the incremental result, then recompute EVERYTHING and compare
        Map<String, ProductivityScore> inc1 = new HashMap<>();
        for (User u : List.of(a, b, c)) { inc1.put(u.getId() + "p1", score(u, P1_START, P1_END)); inc1.put(u.getId() + "p2", score(u, P2_START, P2_END)); }
        Map<String, ProductivityScore> copy = new HashMap<>();
        inc1.forEach((k, v) -> copy.put(k, ProductivityScore.builder().overall(v.getOverall()).timeliness(v.getTimeliness())
                .quality(v.getQuality()).workload(v.getWorkload()).resultHash(v.getResultHash()).build()));
        scoreService.compute(P1_START, P1_END, "p1", all, admin.getId());
        scoreService.compute(P2_START, P2_END, "p2", all, admin.getId());
        for (User u : List.of(a, b, c)) {
            same(copy.get(u.getId() + "p1"), score(u, P1_START, P1_END));
            same(copy.get(u.getId() + "p2"), score(u, P2_START, P2_END));
        }
        // the late history changed A's and B's June scores (B now also credited with the file it disposed)
        assertNotNull(score(b, P1_START, P1_END).getQuality());
    }

    @Test
    void eventOutsideAnyScoredPeriodTriggersNoRescoring() {
        User a = employee();
        file(a, R, 24, true);
        scoreService.compute(P1_START, P1_END, "p1", List.of(a.getId()), admin.getId());
        var out = ingestion.ingestDetailed(List.of(new EOfficeEventDto("x" + next(), EventType.FILE_RECEIVED, "Fx" + next(), a.getEmployeeId(), null,
                Instant.parse("2026-09-01T00:00:00Z"), "s", "NOCAT")), admin.getId(), "t");
        assertEquals(0, scoreService.rescoreAffected(out.touchedWorkItems(), admin.getId()).scoresRecomputed());
    }

    @Test
    void scoreDoesNotDependOnEventArrivalOrder() {
        User inOrder = employee(), reversed = employee(), helperA = employee(), helperB = employee();
        List<EOfficeEventDto> e1 = chain("o" + next(), inOrder, helperA), e2 = chain("r" + next(), reversed, helperB);
        ingestion.ingest(e1, admin.getId(), "t");
        List<EOfficeEventDto> rev = new ArrayList<>(e2);
        Collections.reverse(rev);
        for (EOfficeEventDto d : rev) ingestion.ingest(List.of(d), admin.getId(), "t");     // one by one, newest first
        scoreService.compute(P1_START, P1_END, "p1", List.of(inOrder.getId(), reversed.getId(), helperA.getId(), helperB.getId()), admin.getId());
        ProductivityScore x = score(inOrder, P1_START, P1_END), y = score(reversed, P1_START, P1_END);
        assertEquals(x.getOverall(), y.getOverall(), 0.0);
        assertEquals(x.getTimeliness(), y.getTimeliness());
        assertEquals(x.getQuality(), y.getQuality());
        assertEquals(score(helperA, P1_START, P1_END).getOverall(), score(helperB, P1_START, P1_END).getOverall(), 0.0);
    }

    private List<EOfficeEventDto> chain(String id, User first, User second) {
        return List.of(
                new EOfficeEventDto(id + "r", EventType.FILE_RECEIVED, "F" + id, first.getEmployeeId(), null, R, "s", "NOCAT"),
                new EOfficeEventDto(id + "n", EventType.FILE_NOTED, "F" + id, first.getEmployeeId(), null, R.plusSeconds(3600), null, null),
                new EOfficeEventDto(id + "f", EventType.FILE_FORWARDED, "F" + id, first.getEmployeeId(), second.getEmployeeId(), R.plusSeconds(48 * 3600), null, null),
                new EOfficeEventDto(id + "d", EventType.FILE_DISPOSED, "F" + id, second.getEmployeeId(), null, R.plusSeconds(60 * 3600), null, null));
    }
}

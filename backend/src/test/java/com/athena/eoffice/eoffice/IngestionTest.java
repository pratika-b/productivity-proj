package com.athena.eoffice.eoffice;

import com.athena.eoffice.goal.*;
import com.athena.eoffice.organization.Department;
import com.athena.eoffice.organization.Team;
import com.athena.eoffice.support.IntegrationTest;
import com.athena.eoffice.user.Role;
import com.athena.eoffice.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class IngestionTest extends IntegrationTest {

    @Autowired IngestionService ingestion;
    @Autowired EventRepo eventRepo;
    @Autowired WorkItemRepo itemRepo;
    @Autowired RuleRepo ruleRepo;
    @Autowired GoalRepository goalRepo;
    @Autowired KeyResultRepository krRepo;
    @Autowired GoalService goalService;
    @Autowired MockEOfficeAdapter mockAdapter;

    User admin, emp, colleague;
    Long krId;
    String category;
    LinkRule rule;

    @BeforeEach
    void setUp() {
        Department d = dept(); Team t = team(d);
        admin = user(Role.ADMIN, null, null);
        emp = user(Role.EMPLOYEE, d.getId(), t.getId());
        colleague = user(Role.EMPLOYEE, d.getId(), t.getId());
        Goal g = goalRepo.save(Goal.builder().level(GoalLevel.INDIVIDUAL).title("g").status(GoalStatus.ACTIVE)
                .startDate(java.time.LocalDate.of(2026, 7, 1)).dueDate(java.time.LocalDate.of(2026, 9, 30))
                .ownerId(emp.getId()).teamId(t.getId()).departmentId(d.getId()).createdAt(Instant.now()).build());
        KeyResult kr = krRepo.save(KeyResult.builder().goalId(g.getId()).title("dispose files").metricType(MetricType.NUMBER)
                .targetValue(10).weight(1).build());
        krId = kr.getId();
        category = "CAT-" + next();
        rule = ruleRepo.save(LinkRule.builder().name("rule-" + category).priority(1).category(category).keyResultId(krId)
                .incrementOnDispose(true).slaDays(5).active(true).build());
    }

    private EOfficeEventDto ev(String id, EventType type, String file, User by, String at, String target) {
        return new EOfficeEventDto(id, type, file, by.getEmployeeId(), target, Instant.parse(at), "Subject of " + file, category);
    }

    private List<EOfficeEventDto> lifecycle(String prefix, String file) {
        return List.of(
                ev(prefix + "-1", EventType.FILE_RECEIVED, file, emp, "2026-08-01T04:00:00Z", null),
                ev(prefix + "-2", EventType.FILE_NOTED, file, emp, "2026-08-02T04:00:00Z", null),
                ev(prefix + "-3", EventType.FILE_FORWARDED, file, emp, "2026-08-03T04:00:00Z", colleague.getEmployeeId()),
                ev(prefix + "-4", EventType.FILE_DISPOSED, file, colleague, "2026-08-04T04:00:00Z", null));
    }

    @Test
    void eventsAreLinkedToEmployeeWorkItemAndKeyResultByRule() {
        String p = "L" + next();
        var res = ingestion.ingest(lifecycle(p, "FILE-" + p), admin.getId(), "test");
        assertEquals(4, res.accepted());
        assertEquals(4, res.fullyLinked());

        var e1 = eventRepo.findAll().stream().filter(e -> e.getExternalId().equals(p + "-1")).findFirst().orElseThrow();
        assertEquals(emp.getId(), e1.getEmployeeId());
        assertEquals(krId, e1.getKeyResultId());
        assertEquals(rule.getId(), e1.getRuleId());
        assertEquals(LinkStatus.FULL, e1.getLinkStatus());
        var e4 = eventRepo.findAll().stream().filter(e -> e.getExternalId().equals(p + "-4")).findFirst().orElseThrow();
        assertEquals(colleague.getId(), e4.getEmployeeId());
        assertEquals(e1.getWorkItemId(), e4.getWorkItemId());   // same work item across the lifecycle

        WorkItem wi = itemRepo.findById(e1.getWorkItemId()).orElseThrow();
        assertEquals(WorkItemStatus.DISPOSED, wi.getStatus());
        assertEquals(1, wi.getNotedCount());
        assertEquals(1, wi.getForwardCount());
        assertEquals(colleague.getId(), wi.getDisposedById());
        assertEquals(e4.getId(), wi.getDisposalEventId());
        assertEquals(Instant.parse("2026-08-06T04:00:00Z"), wi.getDueAt());   // received + rule SLA of 5 days
        assertEquals(1.0, krRepo.findById(krId).orElseThrow().getCurrentValue());   // one disposal -> +1
    }

    @Test
    void duplicateEventsAreIgnored() {
        String p = "D" + next();
        var batch = lifecycle(p, "FILE-" + p);
        long eventsBefore = eventRepo.count();
        var first = ingestion.ingest(batch, admin.getId(), "test");
        assertEquals(4, first.accepted());
        assertEquals(0, first.duplicates());
        double krAfterFirst = krRepo.findById(krId).orElseThrow().getCurrentValue();

        var second = ingestion.ingest(batch, admin.getId(), "test");
        assertEquals(0, second.accepted());
        assertEquals(4, second.duplicates());
        assertEquals(eventsBefore + 4, eventRepo.count());
        assertEquals(krAfterFirst, krRepo.findById(krId).orElseThrow().getCurrentValue(), "KR must not be double counted");
        WorkItem wi = itemRepo.findByFileNumberIn(List.of("FILE-" + p)).get(0);
        assertEquals(1, wi.getNotedCount());
        assertEquals(1, wi.getForwardCount());

        // duplicates inside one batch, and a redelivered disposal under a NEW event id for an already disposed file
        String q = "E" + next();
        var withDup = new ArrayList<>(lifecycle(q, "FILE-" + q));
        withDup.add(withDup.get(1));
        var r = ingestion.ingest(withDup, admin.getId(), "test");
        assertEquals(4, r.accepted());
        assertEquals(1, r.duplicates());
        double kr = krRepo.findById(krId).orElseThrow().getCurrentValue();
        ingestion.ingest(List.of(ev(q + "-4b", EventType.FILE_DISPOSED, "FILE-" + q, colleague, "2026-08-04T04:00:00Z", null)), admin.getId(), "test");
        assertEquals(kr, krRepo.findById(krId).orElseThrow().getCurrentValue(), "second disposal of the same file must not add progress");
    }

    @Test
    void concurrentIdenticalBatchesInsertEachEventOnce() throws Exception {
        String p = "C" + next();
        var batch = lifecycle(p, "FILE-" + p);
        long before = eventRepo.count();
        ExecutorService pool = Executors.newFixedThreadPool(6);
        List<Future<IngestionService.IngestResult>> fs = new ArrayList<>();
        for (int i = 0; i < 6; i++) fs.add(pool.submit(() -> ingestion.ingest(batch, admin.getId(), "race")));
        int accepted = 0;
        for (var f : fs) accepted += f.get().accepted();
        pool.shutdown();
        assertEquals(4, accepted, "exactly one of the racing batches may accept the events");
        assertEquals(before + 4, eventRepo.count());
        assertEquals(1, itemRepo.findByFileNumberIn(List.of("FILE-" + p)).size());
    }

    @Test
    void unknownEmployeeIsUnlinkedAndNoRuleIsPartial() {
        String p = "U" + next();
        var unknown = new EOfficeEventDto(p + "-1", EventType.FILE_RECEIVED, "FILE-" + p, "NOBODY-" + p,
                null, Instant.parse("2026-08-01T00:00:00Z"), "s", category);
        var noRule = new EOfficeEventDto(p + "-2", EventType.FILE_RECEIVED, "FILE2-" + p, emp.getEmployeeId(),
                null, Instant.parse("2026-08-01T00:00:00Z"), "s", "NO-SUCH-CATEGORY-" + p);
        var bad = new EOfficeEventDto(null, EventType.FILE_NOTED, "x", "y", null, Instant.now(), null, null);
        var res = ingestion.ingest(List.of(unknown, noRule, bad), admin.getId(), "test");
        assertEquals(2, res.accepted());
        assertEquals(1, res.unlinked());
        assertEquals(1, res.partiallyLinked());
        assertEquals(1, res.rejected());
    }

    @Test
    void outOfOrderDeliveryConvergesToTheSameState() {
        String p = "O" + next();
        var evs = new ArrayList<>(lifecycle(p, "FILE-" + p));
        Collections.reverse(evs);                       // disposal arrives first
        ingestion.ingest(evs.subList(0, 2), admin.getId(), "test");
        ingestion.ingest(evs.subList(2, 4), admin.getId(), "test");
        WorkItem wi = itemRepo.findByFileNumberIn(List.of("FILE-" + p)).get(0);
        assertEquals(WorkItemStatus.DISPOSED, wi.getStatus());
        assertEquals(Instant.parse("2026-08-01T04:00:00Z"), wi.getReceivedAt());
        assertEquals(Instant.parse("2026-08-06T04:00:00Z"), wi.getDueAt());
        assertEquals(1, wi.getNotedCount());
        assertEquals(krId, wi.getKeyResultId());
    }

    @Test
    void pushEndpointIsAdminOnly() throws Exception {
        String p = "P" + next();
        mvc.perform(authed(post("/eoffice/events"), emp, Map.of("events", lifecycle(p, "FILE-" + p)))).andExpect(status().isForbidden());
        var r = mvc.perform(authed(post("/eoffice/events"), admin, Map.of("events", lifecycle(p, "FILE-" + p)))).andExpect(status().isOk()).andReturn();
        assertEquals(4, data(r).get("accepted").asInt());
    }

    @Test
    void mockAdapterFixtureSyncIsIdempotent() throws Exception {
        // fixture employees
        for (String code : List.of("GOV/EMP/001", "GOV/TH/001")) {
            if (!users.existsByEmployeeId(code)) {
                users.save(User.builder().email(code.replace('/', '.') + "@fixture.dev").fullName(code).employeeId(code)
                        .passwordHash("x").role(Role.EMPLOYEE).active(true).build());
            }
        }
        ruleRepo.save(LinkRule.builder().name("fixture-pension").priority(1).category("PENSION").keyResultId(krId)
                .incrementOnDispose(false).active(true).build());

        var first = mvc.perform(authed(post("/eoffice/sync"), admin)).andExpect(status().isOk()).andReturn();
        var d = data(first);
        assertEquals(11, d.get("received").asInt());     // 9 distinct events + 2 redeliveries in the fixture
        assertEquals(9, d.get("accepted").asInt());
        assertEquals(2, d.get("duplicates").asInt());
        assertEquals(1, d.get("unlinked").asInt());      // GOV/UNKNOWN/999
        long count = eventRepo.count();

        var second = mvc.perform(authed(post("/eoffice/sync"), admin)).andExpect(status().isOk()).andReturn();
        assertEquals(0, data(second).get("accepted").asInt());
        assertEquals(count, eventRepo.count());
    }
}

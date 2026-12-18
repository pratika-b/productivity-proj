package com.athena.eoffice.eoffice;

import com.athena.eoffice.audit.AuditService;
import com.athena.eoffice.common.exception.BusinessException;
import com.athena.eoffice.goal.GoalService;
import com.athena.eoffice.user.User;
import com.athena.eoffice.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Idempotent ingestion of e-Office events.
 *
 * <p>Idempotency key: the source {@code eventId}, enforced both by a pre-check and a unique constraint
 * (a concurrent duplicate loses the race, the batch is retried once and the duplicate is then skipped).
 * Each accepted event is linked to the employee (by employee code), the work item (by file number) and the
 * key result (first matching {@link LinkRule}); the matching rule id is stored for traceability.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IngestionService {

    public static final int MAX_BATCH = 5000;

    private final RuleSetService ruleSets;
    private final EventRepo events;
    private final WorkItemRepo workItems;
    private final RuleRepo rules;
    private final UserRepository users;
    private final GoalService goalService;
    private final AuditService audit;
    private final TransactionTemplate tx;

    @Value("${app.productivity.default-sla-days:7}")
    private int defaultSlaDays;

    public record IngestResult(int received, int accepted, int duplicates, int rejected,
                               int fullyLinked, int partiallyLinked, int unlinked, List<String> errors) { }

    /** Result plus, per work item touched by newly accepted events, the earliest event time (valid time). */
    public record Outcome(IngestResult result, Map<Long, Instant> touchedWorkItems) { }

    public IngestResult ingest(List<EOfficeEventDto> batch, Long actorId, String source) {
        return ingestDetailed(batch, actorId, source).result();
    }

    public Outcome ingestDetailed(List<EOfficeEventDto> batch, Long actorId, String source) {
        if (batch == null) throw new BusinessException("events are required");
        if (batch.size() > MAX_BATCH) throw new BusinessException("Batch too large (max " + MAX_BATCH + ")");
        try {
            return tx.execute(s -> doIngest(batch, actorId, source));
        } catch (DataIntegrityViolationException race) {
            log.info("Concurrent ingestion conflict, retrying once");
            return tx.execute(s -> doIngest(batch, actorId, source));
        }
    }

    private Outcome doIngest(List<EOfficeEventDto> batch, Long actorId, String source) {
        List<String> errors = new ArrayList<>();
        int rejected = 0, duplicates = 0;

        // 1. validate + de-duplicate inside the batch
        Map<String, EOfficeEventDto> unique = new LinkedHashMap<>();
        for (EOfficeEventDto e : batch) {
            String err = validate(e);
            if (err != null) {
                rejected++;
                if (errors.size() < 20) errors.add((e == null ? "null" : e.eventId()) + ": " + err);
            } else if (unique.putIfAbsent(e.eventId(), e) != null) {
                duplicates++;
            }
        }
        // 2. drop events already stored
        if (!unique.isEmpty()) {
            for (String id : events.findExistingExternalIds(unique.keySet())) {
                if (unique.remove(id) != null) duplicates++;
            }
        }
        List<EOfficeEventDto> fresh = new ArrayList<>(unique.values());
        fresh.sort(Comparator.comparing(EOfficeEventDto::occurredAt).thenComparing(EOfficeEventDto::type));

        // 3. preload lookups
        Set<String> codes = new HashSet<>();
        Set<String> files = new HashSet<>();
        for (EOfficeEventDto e : fresh) {
            codes.add(e.employeeCode());
            if (e.targetEmployeeCode() != null) codes.add(e.targetEmployeeCode());
            files.add(e.fileNumber());
        }
        Map<String, User> byCode = codes.isEmpty() ? Map.of()
                : users.findByEmployeeIdIn(codes).stream().collect(Collectors.toMap(User::getEmployeeId, Function.identity(), (a, b) -> a));
        Map<String, WorkItem> items = files.isEmpty() ? new HashMap<>()
                : workItems.findByFileNumberIn(files).stream().collect(Collectors.toMap(WorkItem::getFileNumber, Function.identity()));
        List<LinkRule> activeRules = ruleSets.current().rules();
        Map<Long, LinkRule> rulesById = activeRules.stream().collect(Collectors.toMap(LinkRule::getId, Function.identity()));

        // 4. link + apply
        Map<Long, Integer> krIncrements = new HashMap<>();
        List<EOfficeEvent> toSave = new ArrayList<>(fresh.size());
        List<Object[]> disposals = new ArrayList<>(); // [event, workItem]
        int full = 0, partial = 0, unlinked = 0;
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);

        for (EOfficeEventDto d : fresh) {
            User emp = byCode.get(d.employeeCode());
            WorkItem wi = items.get(d.fileNumber());
            boolean newItem = wi == null;
            if (newItem) {
                wi = WorkItem.builder().fileNumber(d.fileNumber()).status(WorkItemStatus.OPEN).build();
                items.put(d.fileNumber(), wi);
            }
            if (wi.getKeyResultId() == null) {
                Optional<LinkRule> m = LinkingRuleEngine.match(activeRules, d.category(), d.subject());
                if (m.isPresent()) {
                    wi.setKeyResultId(m.get().getKeyResultId());
                    wi.setRuleId(m.get().getId());
                }
            }
            if (wi.getSubject() == null) wi.setSubject(d.subject());
            if (wi.getCategory() == null) wi.setCategory(d.category());
            if (emp != null && wi.getAssigneeId() == null) wi.setAssigneeId(emp.getId());

            EOfficeEvent ev = EOfficeEvent.builder().externalId(d.eventId()).type(d.type()).fileNumber(d.fileNumber())
                    .employeeCode(d.employeeCode()).occurredAt(d.occurredAt()).ingestedAt(now)
                    .targetEmployeeCode(d.targetEmployeeCode()).subject(d.subject()).category(d.category())
                    .targetEmployeeId(d.targetEmployeeCode() == null || byCode.get(d.targetEmployeeCode()) == null ? null : byCode.get(d.targetEmployeeCode()).getId())
                    .employeeId(emp == null ? null : emp.getId()).keyResultId(wi.getKeyResultId()).ruleId(wi.getRuleId()).build();
            ev.setLinkStatus(emp == null ? LinkStatus.UNLINKED : wi.getKeyResultId() == null ? LinkStatus.PARTIAL : LinkStatus.FULL);
            switch (ev.getLinkStatus()) { case FULL -> full++; case PARTIAL -> partial++; default -> unlinked++; }

            applyToWorkItem(wi, d, emp, byCode, rulesById);
            if (wi.getId() == null) workItems.save(wi);       // assigns the id (sequence) so events can reference it
            ev.setWorkItemId(wi.getId());
            toSave.add(ev);
            if (d.type() == EventType.FILE_DISPOSED && wi.getStatus() == WorkItemStatus.DISPOSED && wi.getDisposalEventId() == null) {
                disposals.add(new Object[]{ev, wi});
            }
        }
        events.saveAll(toSave);
        for (Object[] p : disposals) {
            EOfficeEvent ev = (EOfficeEvent) p[0];
            WorkItem wi = (WorkItem) p[1];
            if (wi.getDisposedAt().equals(ev.getOccurredAt()) && wi.getDisposalEventId() == null) {
                wi.setDisposalEventId(ev.getId());
                LinkRule r = wi.getRuleId() == null ? null : rulesById.get(wi.getRuleId());
                if (r != null && r.isIncrementOnDispose() && wi.getKeyResultId() != null) {
                    krIncrements.merge(wi.getKeyResultId(), 1, Integer::sum);
                }
            }
        }
        workItems.saveAll(items.values());
        krIncrements.forEach(goalService::incrementKeyResult);

        IngestResult res = new IngestResult(batch.size(), fresh.size(), duplicates, rejected, full, partial, unlinked, errors);
        audit.append(actorId, "INGEST", "EOFFICE_BATCH", null, Map.of("source", source, "received", res.received(),
                "accepted", res.accepted(), "duplicates", res.duplicates(), "rejected", res.rejected()));
        Map<Long, Instant> touched = new HashMap<>();
        for (EOfficeEvent e : toSave) touched.merge(e.getWorkItemId(), e.getOccurredAt(), (a, b) -> a.isBefore(b) ? a : b);
        return new Outcome(res, touched);
    }

    private void applyToWorkItem(WorkItem wi, EOfficeEventDto d, User emp, Map<String, User> byCode, Map<Long, LinkRule> rulesById) {
        Instant t = d.occurredAt();
        if (wi.getLastEventAt() == null || t.isAfter(wi.getLastEventAt())) wi.setLastEventAt(t);
        switch (d.type()) {
            case FILE_RECEIVED -> {
                if (wi.getReceivedAt() == null || t.isBefore(wi.getReceivedAt())) {
                    wi.setReceivedAt(t);
                    LinkRule r = wi.getRuleId() == null ? null : rulesById.get(wi.getRuleId());
                    int sla = r != null && r.getSlaDays() != null ? r.getSlaDays() : defaultSlaDays;
                    wi.setDueAt(t.plus(sla, ChronoUnit.DAYS));
                }
            }
            case FILE_NOTED -> wi.setNotedCount(wi.getNotedCount() + 1);
            case FILE_FORWARDED -> {
                wi.setForwardCount(wi.getForwardCount() + 1);
                User target = d.targetEmployeeCode() == null ? null : byCode.get(d.targetEmployeeCode());
                if (target != null && wi.getStatus() == WorkItemStatus.OPEN && !t.isBefore(wi.getLastEventAt())) {
                    wi.setAssigneeId(target.getId());
                }
            }
            case FILE_DISPOSED -> {
                if (wi.getStatus() == WorkItemStatus.OPEN) {
                    wi.setStatus(WorkItemStatus.DISPOSED);
                    wi.setDisposedAt(t);
                    wi.setDisposedById(emp == null ? null : emp.getId());
                }
            }
        }
    }

    private static String validate(EOfficeEventDto e) {
        if (e == null) return "null event";
        if (e.eventId() == null || e.eventId().isBlank()) return "eventId missing";
        if (e.type() == null) return "type missing";
        if (e.fileNumber() == null || e.fileNumber().isBlank()) return "fileNumber missing";
        if (e.employeeCode() == null || e.employeeCode().isBlank()) return "employeeCode missing";
        if (e.occurredAt() == null) return "occurredAt missing";
        return null;
    }
}

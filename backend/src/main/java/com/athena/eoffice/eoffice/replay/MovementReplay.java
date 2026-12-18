package com.athena.eoffice.eoffice.replay;

import com.athena.eoffice.eoffice.EventType;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Rebuilds a file's movement history from its events: a pure, order-independent function of the event set.
 *
 * <p>The holder timeline starts when the file is first RECEIVED (by the receiving officer), moves to the target at
 * every FORWARDED event, and ends at the first DISPOSED event. Each holder is credited the time they actually held
 * the file (a "segment"), instead of crediting everything to whoever holds it last.
 */
public final class MovementReplay {
    private MovementReplay() { }

    /** Event as seen by the replay (identity + the fields that matter). */
    public record Ev(long id, Long workItemId, EventType type, Long employeeId, Long targetEmployeeId,
                     Instant occurredAt, String subject, String category) { }

    /** A holding interval; {@code to == null} means still held. */
    public record Segment(Long employeeId, Instant from, Instant to) {
        public double hours(Instant openEnd) {
            Instant end = to != null ? to : openEnd;
            return end == null ? 0 : Math.max(0, (end.toEpochMilli() - from.toEpochMilli()) / 3_600_000.0);
        }
    }

    public record Movement(Long workItemId, Instant receivedAt, String subject, String category,
                           Instant disposedAt, Long disposedBy, Long disposalEventId,
                           int noted, int forwarded, List<Segment> segments) {
        public boolean disposed() { return disposedAt != null; }

        /** The segment holding the file at instant {@code t} (receivedAt < t <= segment end), or null. */
        public Segment holderAt(Instant t) {
            if (receivedAt == null || !receivedAt.isBefore(t)) return null;
            for (Segment s : segments) {
                if (s.from().isBefore(t) && (s.to() == null || !s.to().isBefore(t))) return s;
            }
            return null;
        }
    }

    static final Comparator<Ev> ORDER = Comparator.comparing(Ev::occurredAt)
            .thenComparing(Ev::type).thenComparingLong(Ev::id);

    public static Movement replay(List<Ev> events) {
        List<Ev> evs = new ArrayList<>(events);
        evs.sort(ORDER);
        Long workItemId = null;
        Instant received = null;
        String subject = null, category = null;
        Instant disposedAt = null; Long disposedBy = null; Long disposalEvent = null;
        int noted = 0, forwarded = 0;
        List<Segment> segs = new ArrayList<>();
        Long holder = null; Instant holderFrom = null;     // open segment

        for (Ev e : evs) {
            if (workItemId == null) workItemId = e.workItemId();
            if (subject == null && e.subject() != null) subject = e.subject();
            if (category == null && e.category() != null) category = e.category();
            switch (e.type()) {
                case FILE_RECEIVED -> {
                    if (received == null) {
                        received = e.occurredAt();
                        if (holder == null && disposedAt == null && e.employeeId() != null) { holder = e.employeeId(); holderFrom = e.occurredAt(); }
                    }
                }
                case FILE_NOTED -> noted++;
                case FILE_FORWARDED -> {
                    forwarded++;
                    if (disposedAt == null && e.targetEmployeeId() != null && !e.targetEmployeeId().equals(holder)) {
                        if (holder != null) segs.add(new Segment(holder, holderFrom, e.occurredAt()));
                        holder = e.targetEmployeeId(); holderFrom = e.occurredAt();
                    }
                }
                case FILE_DISPOSED -> {
                    if (disposedAt == null) {
                        disposedAt = e.occurredAt(); disposedBy = e.employeeId(); disposalEvent = e.id();
                        if (holder != null) { segs.add(new Segment(holder, holderFrom, e.occurredAt())); holder = null; holderFrom = null; }
                    }
                }
            }
        }
        if (holder != null) segs.add(new Segment(holder, holderFrom, null));
        return new Movement(workItemId, received, subject, category, disposedAt, disposedBy, disposalEvent, noted, forwarded, segs);
    }
}

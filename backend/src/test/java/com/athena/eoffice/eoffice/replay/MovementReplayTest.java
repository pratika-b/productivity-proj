package com.athena.eoffice.eoffice.replay;

import com.athena.eoffice.eoffice.EventType;
import com.athena.eoffice.eoffice.replay.MovementReplay.Ev;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class MovementReplayTest {
    static final Instant T0 = Instant.parse("2026-06-01T00:00:00Z");
    static long seq = 0;

    static Ev ev(EventType t, long emp, Long target, long hour) {
        return new Ev(++seq, 1L, t, emp, target, T0.plusSeconds(hour * 3600), "subj", "cat");
    }

    static List<Ev> chain() {
        return List.of(ev(EventType.FILE_RECEIVED, 10, null, 0), ev(EventType.FILE_FORWARDED, 10, 20L, 24),
                ev(EventType.FILE_NOTED, 20, null, 30), ev(EventType.FILE_FORWARDED, 20, 30L, 100),
                ev(EventType.FILE_DISPOSED, 30, null, 110));
    }

    @Test
    void creditsEachHolderTheirOwnDwell() {
        var m = MovementReplay.replay(chain());
        assertEquals(3, m.segments().size());
        assertEquals(24.0, m.segments().get(0).hours(null), 1e-9);
        assertEquals(76.0, m.segments().get(1).hours(null), 1e-9);
        assertEquals(10.0, m.segments().get(2).hours(null), 1e-9);
        assertEquals(30L, m.disposedBy());
        assertEquals(1, m.noted());
        assertEquals(2, m.forwarded());
    }

    @Test
    void resultIsIndependentOfDeliveryOrder() {
        var base = MovementReplay.replay(chain());
        Random r = new Random(7);
        for (int i = 0; i < 50; i++) {
            List<Ev> shuffled = new ArrayList<>(chain());
            Collections.shuffle(shuffled, r);
            assertEquals(base.segments(), MovementReplay.replay(shuffled).segments());
        }
    }

    @Test
    void forwardingAfterDisposalDoesNotReopenTheFile() {
        List<Ev> evs = new ArrayList<>(chain());
        evs.add(ev(EventType.FILE_FORWARDED, 30, 40L, 200));
        var m = MovementReplay.replay(evs);
        assertEquals(3, m.segments().size());
        assertTrue(m.disposed());
    }

    @Test
    void holderAtReturnsTheSegmentOfThatInstant() {
        var m = MovementReplay.replay(chain());
        assertEquals(10L, m.holderAt(T0.plusSeconds(10 * 3600)).employeeId());
        assertEquals(20L, m.holderAt(T0.plusSeconds(50 * 3600)).employeeId());
        assertNull(m.holderAt(T0));
    }
}

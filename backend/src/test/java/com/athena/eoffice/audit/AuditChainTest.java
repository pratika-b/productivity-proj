package com.athena.eoffice.audit;

import com.athena.eoffice.support.IntegrationTest;
import com.athena.eoffice.user.Role;
import com.athena.eoffice.user.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuditChainTest extends IntegrationTest {

    @Autowired AuditService audit;
    @Autowired TransactionTemplate tx;

    private void append(int n) {
        for (int i = 0; i < n; i++) {
            tx.executeWithoutResult(s -> audit.append(1L, "UPDATE", "TEST", 7L, Map.of("k", "v" + System.nanoTime())));
        }
    }

    @Test
    void chainVerifiesAfterAppends() {
        append(5);
        var r = audit.verify();
        assertTrue(r.valid(), r.reason());
        assertTrue(r.entriesChecked() >= 5);
    }

    @Test
    void alteredRowIsDetectedAndLocated() {
        append(4);
        Long seq = jdbc.queryForObject("select max(seq) - 2 from audit_logs", Long.class);
        String original = jdbc.queryForObject("select details from audit_logs where seq = ?", String.class, seq);
        try {
            jdbc.update("update audit_logs set details = ? where seq = ?", "{\"k\":\"forged\"}", seq);
            var r = audit.verify();
            assertFalse(r.valid());
            assertEquals(seq, r.firstInvalidSeq());
            assertTrue(r.reason().contains("altered"), r.reason());
        } finally {
            jdbc.update("update audit_logs set details = ? where seq = ?", original, seq);
        }
        assertTrue(audit.verify().valid());
    }

    @Test
    void deletedRowIsDetected() {
        append(4);
        Long seq = jdbc.queryForObject("select max(seq) - 1 from audit_logs", Long.class);
        Map<String, Object> row = jdbc.queryForMap("select * from audit_logs where seq = ?", seq);
        try {
            jdbc.update("delete from audit_logs where seq = ?", seq);
            var r = audit.verify();
            assertFalse(r.valid());
            assertEquals(seq, r.firstInvalidSeq());
        } finally {
            jdbc.update("insert into audit_logs(seq,event_time,actor_id,action,entity_type,entity_id,details,prev_hash,hash) values (?,?,?,?,?,?,?,?,?)",
                    row.get("seq"), row.get("event_time"), row.get("actor_id"), row.get("action"), row.get("entity_type"),
                    row.get("entity_id"), row.get("details"), row.get("prev_hash"), row.get("hash"));
        }
        assertTrue(audit.verify().valid());
    }

    @Test
    void truncatedTailIsDetected() {
        append(3);
        Map<String, Object> last = jdbc.queryForMap("select * from audit_logs where seq = (select max(seq) from audit_logs)");
        try {
            jdbc.update("delete from audit_logs where seq = ?", last.get("seq"));
            var r = audit.verify();
            assertFalse(r.valid());
            assertTrue(r.reason().contains("tip"), r.reason());
        } finally {
            jdbc.update("insert into audit_logs(seq,event_time,actor_id,action,entity_type,entity_id,details,prev_hash,hash) values (?,?,?,?,?,?,?,?,?)",
                    last.get("seq"), last.get("event_time"), last.get("actor_id"), last.get("action"), last.get("entity_type"),
                    last.get("entity_id"), last.get("details"), last.get("prev_hash"), last.get("hash"));
        }
        assertTrue(audit.verify().valid());
    }

    @Test
    void concurrentAppendsKeepASingleLinearChain() throws Exception {
        long before = jdbc.queryForObject("select count(*) from audit_logs", Long.class);
        ExecutorService pool = Executors.newFixedThreadPool(8);
        List<Future<?>> fs = new ArrayList<>();
        for (int t = 0; t < 8; t++) fs.add(pool.submit(() -> append(15)));
        for (Future<?> f : fs) f.get();
        pool.shutdown();
        long after = jdbc.queryForObject("select count(*) from audit_logs", Long.class);
        assertEquals(before + 120, after);
        assertTrue(audit.verify().valid());
    }

    @Test
    void verifyEndpointIsAdminOnlyAndReportsValid() throws Exception {
        User admin = user(Role.ADMIN, null, null);
        User emp = user(Role.EMPLOYEE, null, null);
        mvc.perform(authed(get("/audit/verify"), emp)).andExpect(status().isForbidden());
        var res = mvc.perform(authed(get("/audit/verify"), admin)).andExpect(status().isOk()).andReturn();
        assertTrue(data(res).get("valid").asBoolean());
    }
}

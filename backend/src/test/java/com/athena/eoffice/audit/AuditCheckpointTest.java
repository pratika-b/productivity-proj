package com.athena.eoffice.audit;

import com.athena.eoffice.support.IntegrationTest;
import com.athena.eoffice.user.Role;
import com.athena.eoffice.user.User;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuditCheckpointTest extends IntegrationTest {
    @Autowired AuditService audit;
    @Autowired AuditCheckpointService checkpoints;
    @Autowired AuditLogRepository logs;
    @Autowired TransactionTemplate tx;

    private void appendSome(int n) {
        for (int i = 0; i < n; i++) tx.executeWithoutResult(s -> audit.append(1L, "UPDATE", "CKPT_TEST", 9L, Map.of("k", "v" + System.nanoTime())));
    }

    private boolean has(AuditCheckpointService.Verification v, String code) { return v.findings().stream().anyMatch(f -> f.code().equals(code)); }

    /** What a database-level attacker with full write access does: edit an old entry, then recompute every later hash and the head. */
    private void rewriteHistoryConsistently(long fromSeq) {
        long max = jdbc.queryForObject("select max(seq) from audit_logs", Long.class);
        String prev = logs.findBySeq(fromSeq - 1).map(AuditLog::getHash).orElse(AuditService.GENESIS);
        for (long seq = fromSeq; seq <= max; seq++) {
            AuditLog r = logs.findBySeq(seq).orElseThrow();
            String details = seq == fromSeq ? "{\"k\":\"forged\"}" : r.getDetails();
            String h = AuditService.computeHash(seq, prev, r.getTimestamp(), r.getActorId(), r.getAction(), r.getEntityType(), r.getEntityId(), details);
            jdbc.update("update audit_logs set details = ?, prev_hash = ?, hash = ? where seq = ?", details, prev, h, seq);
            prev = h;
        }
        jdbc.update("update audit_chain_head set last_hash = ? where id = 1", prev);
    }

    private List<Map<String, Object>> snapshotFrom(long seq) { return jdbc.queryForList("select * from audit_logs where seq >= ? order by seq", seq); }

    private void restore(List<Map<String, Object>> rows, String headHash, long headSeq) {
        jdbc.update("delete from audit_logs where seq >= ?", rows.isEmpty() ? Long.MAX_VALUE : (Long) rows.get(0).get("seq"));
        for (var r : rows)
            jdbc.update("insert into audit_logs(seq,event_time,actor_id,action,entity_type,entity_id,details,prev_hash,hash) values (?,?,?,?,?,?,?,?,?)",
                    r.get("seq"), r.get("event_time"), r.get("actor_id"), r.get("action"), r.get("entity_type"), r.get("entity_id"), r.get("details"), r.get("prev_hash"), r.get("hash"));
        jdbc.update("update audit_chain_head set last_seq = ?, last_hash = ? where id = 1", headSeq, headHash);
    }

    @Test
    void checkpointIsSignedIdempotentAndVerifies() {
        appendSome(3);
        var c = checkpoints.create();
        assertNotNull(c);
        assertEquals(c.seq(), checkpoints.create().seq(), "no new checkpoint while the head has not moved");
        var v = checkpoints.verify(null);
        assertTrue(v.ok(), v.findings().toString());
        assertTrue(AuditSigner.verify(checkpoints.export().publicKey(), AuditSigner.message(c.seq(), c.headHash(), c.createdAt().toEpochMilli(), c.keyId()), c.signature()));
        appendSome(2);                                     // the chain moving on does not invalidate older checkpoints
        assertTrue(checkpoints.verify(null).ok());
    }

    @Test
    void consistentlyRecomputedChainPassesInternalVerifyButIsCaughtByCheckpoint() {
        appendSome(6);
        var c = checkpoints.create();
        var externalCopy = checkpoints.export();           // what an operator keeps outside the database
        long attackFrom = c.seq() - 3;
        List<Map<String, Object>> saved = snapshotFrom(attackFrom);
        String headHash = jdbc.queryForObject("select last_hash from audit_chain_head where id = 1", String.class);
        long headSeq = jdbc.queryForObject("select last_seq from audit_chain_head where id = 1", Long.class);
        try {
            rewriteHistoryConsistently(attackFrom);
            assertTrue(audit.verify().valid(), "the attacker recomputed every hash and the head: the internal check cannot see it");
            var v = checkpoints.verify(null);
            assertFalse(v.ok());
            assertTrue(v.internalChainValid());
            assertTrue(has(v, "CHAIN_REWRITTEN"), v.findings().toString());
            assertFalse(checkpoints.verify(externalCopy).ok(), "an externally held bundle detects it too");
        } finally {
            restore(saved, headHash, headSeq);
        }
        assertTrue(audit.verify().valid());
        assertTrue(checkpoints.verify(null).ok());
    }

    @Test
    void truncationAfterACheckpointIsDetected() {
        appendSome(5);
        var c = checkpoints.create();
        List<Map<String, Object>> saved = snapshotFrom(c.seq() - 1);
        String headHash = jdbc.queryForObject("select last_hash from audit_chain_head where id = 1", String.class);
        long headSeq = jdbc.queryForObject("select last_seq from audit_chain_head where id = 1", Long.class);
        try {
            jdbc.update("delete from audit_logs where seq >= ?", c.seq() - 1);
            String tipHash = logs.findBySeq(c.seq() - 2).orElseThrow().getHash();
            jdbc.update("update audit_chain_head set last_seq = ?, last_hash = ? where id = 1", c.seq() - 2, tipHash);
            assertTrue(audit.verify().valid(), "truncation with a matching head is internally consistent");
            var v = checkpoints.verify(null);
            assertTrue(has(v, "CHAIN_TRUNCATED"), v.findings().toString());
        } finally {
            restore(saved, headHash, headSeq);
        }
        assertTrue(checkpoints.verify(null).ok());
    }

    @Test
    void forgedOrEditedCheckpointsFailSignatureVerification() {
        appendSome(2);
        var c = checkpoints.create();
        var bundle = checkpoints.export();
        // someone rewrites the stored checkpoint to match a rewritten chain
        jdbc.update("update audit_checkpoints set head_hash = ? where seq = ?", "f".repeat(64), c.seq());
        try {
            var v = checkpoints.verify(null);
            assertTrue(has(v, "CHECKPOINT_SIGNATURE_INVALID"), v.findings().toString());
        } finally {
            jdbc.update("update audit_checkpoints set head_hash = ? where seq = ?", c.headHash(), c.seq());
        }
        // a bundle verified under somebody else's public key
        var other = new AuditCheckpointService.Bundle(Base64.getEncoder().encodeToString(otherPublicKey()), bundle.keyId(), bundle.checkpoints());
        assertFalse(checkpoints.verify(other).ok());
    }

    private static byte[] otherPublicKey() {
        try { return java.security.KeyPairGenerator.getInstance("Ed25519").generateKeyPair().getPublic().getEncoded(); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }

    @Test
    void endpointsAreAdminOnlyAndReturnAVerifiableBundle() throws Exception {
        appendSome(1);
        User admin = user(Role.ADMIN, null, null), emp = user(Role.EMPLOYEE, null, null);
        mvc.perform(authed(post("/audit/checkpoints"), emp)).andExpect(status().isForbidden());
        mvc.perform(authed(post("/audit/checkpoints"), admin)).andExpect(status().isOk());
        JsonNode bundle = data(mvc.perform(authed(get("/audit/checkpoints/export"), admin)).andExpect(status().isOk()).andReturn());
        assertTrue(bundle.get("checkpoints").size() >= 1);
        JsonNode res = data(mvc.perform(authed(post("/audit/checkpoints/verify"), admin).content(bundle.toString())).andExpect(status().isOk()).andReturn());
        assertTrue(res.get("ok").asBoolean(), res.toString());
    }
}

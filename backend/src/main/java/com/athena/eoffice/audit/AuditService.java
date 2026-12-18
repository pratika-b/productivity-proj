package com.athena.eoffice.audit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

/**
 * Hash-chained, append-only audit log.
 *
 * <p>Appends join the caller's transaction (so an audited change and its audit row commit or roll back
 * together) and serialise on the chain-head row lock, which makes the sequence gap-free and the chain linear.
 */
@Service
@RequiredArgsConstructor
public class AuditService {

    public static final String GENESIS = "0".repeat(64);
    private static final int PAGE = 5000;

    private final AuditLogRepository logs;
    private final AuditChainHeadRepository heads;
    private final EntityManager em;
    private final ObjectMapper baseMapper;

    public record VerifyResult(boolean valid, long entriesChecked, long headSeq, String headHash,
                               Long firstInvalidSeq, String reason) { }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void ensureHead() {
        if (!heads.existsById(1L)) heads.save(new AuditChainHead(1L, 0, GENESIS));
    }

    @Transactional(propagation = Propagation.REQUIRED)
    public AuditLog append(Long actorId, String action, String entityType, Long entityId, Map<String, ?> details) {
        AuditChainHead head = heads.lockHead().orElseGet(() -> {
            heads.saveAndFlush(new AuditChainHead(1L, 0, GENESIS));
            return heads.lockHead().orElseThrow();
        });
        long seq = head.getLastSeq() + 1;
        Instant ts = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        String json = canonical(details);
        String hash = computeHash(seq, head.getLastHash(), ts, actorId, action, entityType, entityId, json);
        AuditLog row = AuditLog.builder().seq(seq).timestamp(ts).actorId(actorId).action(action)
                .entityType(entityType).entityId(entityId).details(json)
                .prevHash(head.getLastHash()).hash(hash).build();
        em.persist(row);
        head.setLastSeq(seq);
        head.setLastHash(hash);
        heads.save(head);
        return row;
    }

    /** Re-walks the whole chain recomputing every hash. */
    @Transactional(readOnly = true)
    public VerifyResult verify() {
        AuditChainHead head = heads.findById(1L).orElse(new AuditChainHead(1L, 0, GENESIS));
        long expectedSeq = 1;
        String prev = GENESIS;
        long checked = 0;
        long after = 0;
        while (true) {
            List<AuditLog> page = logs.findBySeqGreaterThanOrderBySeqAsc(after, PageRequest.of(0, PAGE));
            if (page.isEmpty()) break;
            for (AuditLog r : page) {
                if (r.getSeq() != expectedSeq) {
                    return fail(checked, head, expectedSeq, "sequence gap: expected " + expectedSeq + " found " + r.getSeq()
                            + " (row deleted or inserted)");
                }
                if (!r.getPrevHash().equals(prev)) {
                    return fail(checked, head, r.getSeq(), "prev_hash does not match the previous entry's hash");
                }
                String h = computeHash(r.getSeq(), r.getPrevHash(), r.getTimestamp(), r.getActorId(), r.getAction(),
                        r.getEntityType(), r.getEntityId(), r.getDetails());
                if (!h.equals(r.getHash())) {
                    return fail(checked, head, r.getSeq(), "stored hash does not match recomputed hash (row altered)");
                }
                prev = r.getHash();
                expectedSeq++;
                checked++;
                after = r.getSeq();
            }
            em.clear();
        }
        if (head.getLastSeq() != checked || !head.getLastHash().equals(prev)) {
            return fail(checked, head, checked + 1, "chain tip does not match head record (tail truncated or head altered)");
        }
        return new VerifyResult(true, checked, head.getLastSeq(), head.getLastHash(), null, null);
    }

    private VerifyResult fail(long checked, AuditChainHead head, long seq, String reason) {
        return new VerifyResult(false, checked, head.getLastSeq(), head.getLastHash(), seq, reason);
    }

    static String computeHash(long seq, String prevHash, Instant ts, Long actorId, String action,
                              String entityType, Long entityId, String details) {
        String payload = String.join("\u001f", String.valueOf(seq), prevHash, String.valueOf(ts.toEpochMilli()),
                actorId == null ? "-" : actorId.toString(), action, entityType,
                entityId == null ? "-" : entityId.toString(), details == null ? "" : details);
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private String canonical(Map<String, ?> details) {
        if (details == null) return "{}";
        try {
            ObjectMapper m = baseMapper.copy().configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true);
            String s = m.writeValueAsString(details);
            return s.length() > 4000 ? s.substring(0, 3990) + "…\"}" : s;
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}

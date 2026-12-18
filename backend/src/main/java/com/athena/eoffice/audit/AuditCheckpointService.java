package com.athena.eoffice.audit;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Signed head checkpoints. A checkpoint pins (seq, head hash) with an Ed25519 signature. A later full rewrite of the
 * chain - even one whose hashes are all recomputed consistently, which {@link AuditService#verify()} cannot detect - no
 * longer matches a checkpoint taken before the rewrite.
 */
@Service
@RequiredArgsConstructor
public class AuditCheckpointService {
    private static final Logger log = LoggerFactory.getLogger(AuditCheckpointService.class);

    public record CheckpointDto(long seq, String headHash, Instant createdAt, String keyId, String signature) { }
    public record Bundle(String publicKey, String keyId, List<CheckpointDto> checkpoints) { }
    public record Finding(String code, long seq, String detail) { }
    public record Verification(boolean ok, int checkpointsChecked, boolean internalChainValid, List<Finding> findings) { }

    private final AuditService audit;
    private final AuditChainHeadRepository heads;
    private final AuditLogRepository logs;
    private final AuditCheckpointRepository checkpoints;
    private final AuditSigner signer;
    private final TransactionTemplate tx;

    @Value("${app.audit.checkpoint-interval-seconds:0}") private long intervalSeconds;
    @Value("${app.audit.export-dir:}") private String exportDir;
    private volatile Instant lastScheduled = Instant.EPOCH;

    /** Signs the current head. Returns the existing checkpoint if the head has not moved since the last one. */
    public CheckpointDto create() {
        AuditCheckpoint c = tx.execute(s -> {
            AuditChainHead head = heads.lockHead().orElse(null);      // lock: (seq, hash) must be a consistent pair
            if (head == null || head.getLastSeq() == 0) return null;
            var last = checkpoints.findFirstByOrderBySeqDesc();
            if (last.isPresent() && last.get().getSeq() == head.getLastSeq()) return last.get();
            Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
            String keyId = signer.keyId();
            String sig = signer.sign(AuditSigner.message(head.getLastSeq(), head.getLastHash(), now.toEpochMilli(), keyId));
            return checkpoints.save(AuditCheckpoint.builder().seq(head.getLastSeq()).headHash(head.getLastHash())
                    .createdAt(now).keyId(keyId).signature(sig).build());
        });
        if (c == null) return null;
        CheckpointDto dto = toDto(c);
        appendToExportFile(dto);
        return dto;
    }

    public Bundle export() {
        List<CheckpointDto> all = checkpoints.findAllByOrderBySeqAsc().stream().map(AuditCheckpointService::toDto).toList();
        return new Bundle(signer.publicKeyBase64(), signer.keyId(), all);
    }

    /** Verifies checkpoints (stored ones if {@code bundle} is null) against the chain as it is now. */
    public Verification verify(Bundle bundle) {
        Bundle b = bundle != null ? bundle : export();
        List<Finding> f = new ArrayList<>();
        AuditService.VerifyResult internal = audit.verify();
        for (CheckpointDto c : b.checkpoints()) {
            String msg = AuditSigner.message(c.seq(), c.headHash(), c.createdAt().toEpochMilli(), c.keyId());
            if (!AuditSigner.keyId(b.publicKey()).equals(c.keyId()) || !AuditSigner.verify(b.publicKey(), msg, c.signature())) {
                f.add(new Finding("CHECKPOINT_SIGNATURE_INVALID", c.seq(), "signature does not verify under the given public key"));
                continue;
            }
            Optional<AuditLog> row = logs.findBySeq(c.seq());
            if (row.isEmpty()) f.add(new Finding("CHAIN_TRUNCATED", c.seq(), "no audit entry at checkpointed sequence number"));
            else if (!row.get().getHash().equals(c.headHash()))
                f.add(new Finding("CHAIN_REWRITTEN", c.seq(), "entry hash at this sequence differs from the signed checkpoint: history changed after the checkpoint"));
        }
        if (!internal.valid()) f.add(new Finding("CHAIN_INTERNALLY_INVALID", internal.firstInvalidSeq() == null ? 0 : internal.firstInvalidSeq(), internal.reason()));
        return new Verification(f.isEmpty(), b.checkpoints().size(), internal.valid(), f);
    }

    @Scheduled(fixedDelay = 30_000, initialDelay = 30_000)
    void scheduled() {
        if (intervalSeconds <= 0) return;
        Instant now = Instant.now();
        if (now.isBefore(lastScheduled.plusSeconds(intervalSeconds))) return;
        lastScheduled = now;
        try {
            CheckpointDto c = create();
            if (c != null) log.info("audit checkpoint at seq {}", c.seq());
        } catch (RuntimeException e) {
            log.error("audit checkpoint failed", e);
        }
    }

    private void appendToExportFile(CheckpointDto dto) {
        if (exportDir == null || exportDir.isBlank()) return;
        try {
            Path dir = Path.of(exportDir);
            Files.createDirectories(dir);
            String line = String.format("{\"seq\":%d,\"headHash\":\"%s\",\"createdAt\":\"%s\",\"keyId\":\"%s\",\"signature\":\"%s\"}%n",
                    dto.seq(), dto.headHash(), dto.createdAt(), dto.keyId(), dto.signature());
            Files.writeString(dir.resolve("audit-checkpoints.jsonl"), line, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            log.error("could not export checkpoint", e);
        }
    }

    private static CheckpointDto toDto(AuditCheckpoint c) {
        return new CheckpointDto(c.getSeq(), c.getHeadHash(), c.getCreatedAt(), c.getKeyId(), c.getSignature());
    }
}

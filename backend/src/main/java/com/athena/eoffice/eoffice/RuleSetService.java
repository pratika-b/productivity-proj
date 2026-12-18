package com.athena.eoffice.eoffice;

import com.athena.eoffice.common.util.Digest;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.*;

/**
 * Versions the linking rules by content: whenever the set of active rules differs from the latest snapshot, a new
 * {@link RuleSetVersion} is stored. Scores record the version they were computed under, so the rule input of a
 * score can be reproduced exactly even after rules change.
 */
@Service
@RequiredArgsConstructor
public class RuleSetService {

    /** A resolved rule set. {@code intact} is false when the stored snapshot no longer matches its hash. */
    public record RuleSet(Long version, String hash, List<LinkRule> rules, boolean intact) { }

    private final RuleRepo rules;
    private final RuleSetVersionRepo versions;
    private final ObjectMapper mapper;
    private final TransactionTemplate tx;

    /** Insert in its own transaction so a lost race cannot poison the caller's transaction/session. */
    private TransactionTemplate newTx() {
        TransactionTemplate t = new TransactionTemplate(tx.getTransactionManager());
        t.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return t;
    }

    public RuleSet current() {
        List<LinkRule> active = rules.findByActiveTrueOrderByPriorityAscIdAsc();
        String json = canonical(active);
        String hash = Digest.sha256(json);
        RuleSetVersion v = versions.findByHash(hash).orElse(null);
        if (v == null) {
            try {
                v = newTx().execute(s -> versions.save(RuleSetVersion.builder().hash(hash).rulesJson(json).createdAt(Instant.now()).build()));
            } catch (DataIntegrityViolationException race) {
                v = versions.findByHash(hash).orElseThrow();
            }
        }
        return new RuleSet(v.getId(), hash, active, true);
    }

    public RuleSet load(Long version) {
        RuleSetVersion v = versions.findById(version).orElseThrow(() -> new NoSuchElementException("Rule set version " + version + " not found"));
        boolean intact = Digest.sha256(v.getRulesJson()).equals(v.getHash());
        try {
            List<Map<String, Object>> raw = mapper.readValue(v.getRulesJson(), new TypeReference<>() { });
            List<LinkRule> out = new ArrayList<>();
            for (Map<String, Object> m : raw) {
                out.add(LinkRule.builder().id(((Number) m.get("id")).longValue()).priority(((Number) m.get("priority")).intValue())
                        .category((String) m.get("category")).subjectRegex((String) m.get("subjectRegex"))
                        .keyResultId(((Number) m.get("keyResultId")).longValue()).incrementOnDispose((Boolean) m.get("incrementOnDispose"))
                        .slaDays(m.get("slaDays") == null ? null : ((Number) m.get("slaDays")).intValue()).active(true).build());
            }
            return new RuleSet(v.getId(), v.getHash(), out, intact);
        } catch (JsonProcessingException e) {
            return new RuleSet(v.getId(), v.getHash(), List.of(), false);
        }
    }

    private String canonical(List<LinkRule> list) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (LinkRule r : list) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.getId()); m.put("priority", r.getPriority()); m.put("category", r.getCategory());
            m.put("subjectRegex", r.getSubjectRegex()); m.put("keyResultId", r.getKeyResultId());
            m.put("incrementOnDispose", r.isIncrementOnDispose()); m.put("slaDays", r.getSlaDays());
            out.add(m);
        }
        try {
            ObjectMapper m = mapper.copy().setSerializationInclusion(com.fasterxml.jackson.annotation.JsonInclude.Include.ALWAYS);
            return m.writeValueAsString(out);
        } catch (JsonProcessingException e) { throw new IllegalStateException(e); }
    }
}

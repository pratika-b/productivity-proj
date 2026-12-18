package com.athena.eoffice.eoffice;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LinkingRuleEngineTest {

    private LinkRule rule(long id, int prio, String cat, String rx, long kr) {
        return LinkRule.builder().id(id).name("r" + id).priority(prio).category(cat).subjectRegex(rx).keyResultId(kr).active(true).build();
    }

    @Test
    void firstMatchInPriorityOrderWins() {
        var rules = List.of(rule(1, 1, "LEGAL", null, 10), rule(2, 2, null, "court", 20), rule(3, 3, "LEGAL", null, 30));
        assertEquals(10L, LinkingRuleEngine.match(rules, "legal", "Court case").orElseThrow().getKeyResultId());
        assertEquals(20L, LinkingRuleEngine.match(rules, "OTHER", "COURT matter").orElseThrow().getKeyResultId());
    }

    @Test
    void allConditionsOfARuleMustMatch() {
        var rules = List.of(rule(1, 1, "PENSION", "revision", 10));
        assertTrue(LinkingRuleEngine.match(rules, "PENSION", "Pension revision request").isPresent());
        assertTrue(LinkingRuleEngine.match(rules, "PENSION", "Pension arrears").isEmpty());
        assertTrue(LinkingRuleEngine.match(rules, "LEAVE", "revision").isEmpty());
        assertTrue(LinkingRuleEngine.match(rules, null, "revision").isEmpty());
    }

    @Test
    void unconstrainedRuleNeverMatches() {
        assertTrue(LinkingRuleEngine.match(List.of(rule(1, 1, null, null, 10)), "X", "Y").isEmpty());
    }
}

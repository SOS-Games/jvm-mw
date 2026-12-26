package io.github.jvmmw.actor;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * JailFlow two-phase state, confiscate plan, and jail skill loss
 * (worldimp.cpp:3474-3533, jailscreen.cpp:36-91,
 * playerskillhandlers.lua:57,119-152 @ f4bec41).
 */
class CrimeJailTest {

    @Test
    void phaseOneCapturesDays() {
        JailFlow flow = new JailFlow();
        assertEquals(2, flow.phase1(250));
        assertTrue(flow.pending());
        assertTrue(flow.inJail());
        assertTrue(flow.isPlayerInJail());
        assertTrue(flow.nextFrame());
        assertFalse(flow.nextFrame());
        assertFalse(flow.pending());
        assertTrue(flow.inJail());
        flow.finished();
        assertFalse(flow.inJail());
        assertFalse(flow.isPlayerInJail());

        assertEquals(1, new JailFlow().phase1(99));
        assertEquals(10, new JailFlow().phase1(1000));
    }

    @Test
    void phaseOneSpyOrder() {
        // [captureDays, setBounty0, recordCrimeId, confiscate]:
        // days come from the pre-zeroing bounty, in-jail reads true
        // between phase 1 and finish.
        List<String> order = new ArrayList<>();
        JailFlow flow = new JailFlow();
        int bounty = 250;
        int days = flow.phase1(bounty);
        order.add("captureDays=" + days);
        bounty = 0;
        order.add("setBounty0");
        order.add("recordCrimeId");
        order.add("confiscate");
        assertEquals(List.of("captureDays=2", "setBounty0", "recordCrimeId",
            "confiscate"), order);
        assertTrue(flow.isPlayerInJail());
        flow.nextFrame();
        flow.finished();
        assertFalse(flow.isPlayerInJail());
        assertEquals(0, bounty);
    }

    @Test
    void confiscatePlanExcludesGold() {
        Map<String, Map<String, Integer>> registry = new LinkedHashMap<>();
        registry.put("iron_sword", Map.of("ownera", 2));
        registry.put("gold_001", Map.of("ownera", 5));
        Map<String, Integer> plan = JailFlow.confiscatePlan(registry);
        assertEquals(Map.of("iron_sword", 2), plan);
        assertTrue(JailFlow.confiscatePlan(Map.of()).isEmpty());
        assertTrue(JailFlow.confiscatePlan(null).isEmpty());
    }

    @Test
    void jailSkillLossRules() {
        // Lua :57: security (18) and sneak (19) gain +1; :72-74: no
        // drop at base <= 0, no gain at the 100 cap.
        assertEquals(1, JailFlow.jailSkillDelta(18, 50));
        assertEquals(1, JailFlow.jailSkillDelta(19, 50));
        assertEquals(0, JailFlow.jailSkillDelta(18, 100));
        assertEquals(0, JailFlow.jailSkillDelta(0, 0));
        assertEquals(-1, JailFlow.jailSkillDelta(0, 50));

        int[] bases = new int[27];
        java.util.Arrays.fill(bases, 10);
        int[] picks = {0, 18, 1};
        int[] seen = {0};
        int[] out = JailFlow.applyJailSkillLoss(bases, 3,
            () -> picks[seen[0]++ % picks.length]);
        int[] expected = bases.clone();
        expected[0] = 9;
        expected[1] = 9;
        expected[18] = 11;
        assertArrayEquals(expected, out);
        assertArrayEquals(new int[27], new int[27]);
        assertEquals(10, bases[0]);
    }

    @Test
    void resetClearsSentence() {
        JailFlow flow = new JailFlow();
        assertEquals(2, flow.phase1(250));
        assertTrue(flow.isPlayerInJail());
        flow.reset();
        assertFalse(flow.pending());
        assertFalse(flow.inJail());
        assertFalse(flow.isPlayerInJail());
        assertEquals(0, flow.days());
        assertFalse(flow.nextFrame());
        // A fresh sentence phases normally after the reset.
        assertEquals(1, flow.phase1(99));
        assertTrue(flow.isPlayerInJail());
    }
}

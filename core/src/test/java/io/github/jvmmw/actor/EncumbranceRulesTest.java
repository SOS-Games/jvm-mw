package io.github.jvmmw.actor;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** EncumbranceRules: capacity, store weight (worn included), strict carry check, upstream-default pickup. */
class EncumbranceRulesTest {

    private static final Map<String, Float> WEIGHTS = Map.of(
        "iron cuirass", 30f,
        "steel sword", 10f,
        "gold_001", 0f,
        "paper note", 0f);

    private static float weightOf(String itemId) {
        return WEIGHTS.getOrDefault(itemId == null ? "" : itemId.toLowerCase(), 0f);
    }

    // npc.cpp:1057-1065 @ f4bec41: capacity is modified Strength x fEncumbranceStrMult.
    @Test
    void capacityIsStrengthTimesMult() {
        assertEquals(200f, EncumbranceRules.capacity(40, 5f), 1e-9);
        assertEquals(400f, EncumbranceRules.capacity(40, 10f), 1e-9);
        assertEquals(0f, EncumbranceRules.capacity(0, 5f), 1e-9);
    }

    // containerstore.cpp:860-883 @ f4bec41: held units sum at unit weight x count;
    // worn gear stays in the counts, so a worn cuirass counts like any held unit.
    @Test
    void currentWeightSumsCountsIncludingWorn() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        counts.put("iron cuirass", 1); // worn
        counts.put("steel sword", 2);
        counts.put("gold_001", 500);
        assertEquals(50f, EncumbranceRules.currentWeight(counts, EncumbranceRulesTest::weightOf), 1e-9);
    }

    @Test
    void currentWeightSkipsZeroAndNegativeEntries() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        counts.put("steel sword", 0);
        counts.put("iron cuirass", -1);
        assertEquals(0f, EncumbranceRules.currentWeight(counts, EncumbranceRulesTest::weightOf), 1e-9);
        assertEquals(0f, EncumbranceRules.currentWeight(null, EncumbranceRulesTest::weightOf), 1e-9);
    }

    // actor.cpp:50-58 @ f4bec41: minus Feather plus Burden, floored at zero.
    @Test
    void adjustedWeightAppliesFeatherAndBurden() {
        assertEquals(80f, EncumbranceRules.adjustedWeight(100f, 30f, 10f), 1e-9);
        assertEquals(0f, EncumbranceRules.adjustedWeight(100f, 150f, 0f), 1e-9);
    }

    // containeritemmodel.cpp:243-246 @ f4bec41: an exact fit within capacity passes.
    @Test
    void exactFitPasses() {
        assertTrue(EncumbranceRules.canCarry(190f, 200f, 10f, false));
        assertTrue(EncumbranceRules.canCarryStack(190f, 200f, 5f, 2, false));
    }

    // Over capacity by one unit weight refuses under the strict check.
    @Test
    void overByOneRefuses() {
        assertFalse(EncumbranceRules.canCarry(191f, 200f, 10f, false));
        assertFalse(EncumbranceRules.canCarryStack(200f, 200f, 1f, 1, false));
        assertFalse(EncumbranceRules.canCarryStack(190f, 200f, 5f, 3, false));
    }

    // Zero-weight adds pass even when already over capacity; empty adds pass.
    @Test
    void zeroWeightPassesWhenOverCapacity() {
        assertTrue(EncumbranceRules.canCarry(250f, 200f, 0f, false));
        assertTrue(EncumbranceRules.canCarryStack(250f, 200f, 0f, 10, false));
        assertTrue(EncumbranceRules.canCarryStack(250f, 200f, 5f, 0, false));
    }

    // npc.cpp:1068-1073 @ f4bec41: werewolf inventory weight is ignored.
    @Test
    void werewolfPassesAnyWeight() {
        assertTrue(EncumbranceRules.canCarry(0f, 200f, 9999f, true));
        assertTrue(EncumbranceRules.canCarryStack(0f, 200f, 9999f, 5, true));
    }

    // Counts-map overload: worn cuirass in the map leaves room for exactly one sword.
    @Test
    void canCarryOverCountsMapCountsWorn() {
        Map<String, Integer> counts = Map.of("iron cuirass", 1, "steel sword", 18); // 30 + 180
        assertEquals(210f, EncumbranceRules.currentWeight(counts, EncumbranceRulesTest::weightOf), 1e-9);
        assertFalse(EncumbranceRules.canCarry(counts, EncumbranceRulesTest::weightOf, 200f,
            "steel sword", 1, false));
        Map<String, Integer> roomy = Map.of("iron cuirass", 1, "steel sword", 16); // 30 + 160
        assertTrue(EncumbranceRules.canCarry(roomy, EncumbranceRulesTest::weightOf, 200f,
            "steel sword", 1, false));
        assertTrue(EncumbranceRules.canCarry(roomy, EncumbranceRulesTest::weightOf, 200f,
            "paper note", 1, false)); // zero-weight record passes
    }

    @Test
    void maxAddableFitsRemainingCapacity() {
        assertEquals(2, EncumbranceRules.maxAddable(180f, 200f, 10f, false));
        assertEquals(0, EncumbranceRules.maxAddable(200f, 200f, 10f, false));
        assertEquals(0, EncumbranceRules.maxAddable(250f, 200f, 10f, false));
        assertEquals(Integer.MAX_VALUE, EncumbranceRules.maxAddable(250f, 200f, 0f, false));
        assertEquals(Integer.MAX_VALUE, EncumbranceRules.maxAddable(250f, 200f, 10f, true));
    }

    // Upstream @ f4bec41: no pickup refusal (actiontake.cpp:37-39); the
    // default gate lets every add land, strict mode refuses over capacity.
    @Test
    void allowsPickupDefaultsToUpstreamNeverRefuses() {
        assertTrue(EncumbranceRules.allowsPickup(250f, 200f, 500f, false, false));
        assertFalse(EncumbranceRules.allowsPickup(250f, 200f, 500f, false, true));
        assertTrue(EncumbranceRules.allowsPickup(190f, 200f, 10f, false, true));
    }
}

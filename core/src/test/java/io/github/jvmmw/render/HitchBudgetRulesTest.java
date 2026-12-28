package io.github.jvmmw.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * BI W1 headless rows for lever 3 (hitch smoothing): pure
 * budget/admission rules only. No GL, timing, or fps claims; the
 * integrator seam and shot-mode measurement stay owed.
 *
 * <p>Gate-off identity: with the gate absent/off, {@code admitUnit}
 * is true for every input below, so today's post-unit budget checks
 * in {@code CellSceneBuilder.step} remain the only stops and
 * behavior is byte-identical.
 */
class HitchBudgetRulesTest {

    @Test
    void gateOffUnlessExplicitOneOrTrue() {
        assertFalse(HitchBudgetRules.parseGate(null));
        assertFalse(HitchBudgetRules.parseGate(""));
        assertFalse(HitchBudgetRules.parseGate("0"));
        assertFalse(HitchBudgetRules.parseGate("false"));
        assertFalse(HitchBudgetRules.parseGate("2"));
        assertFalse(HitchBudgetRules.parseGate("yes"));
        assertTrue(HitchBudgetRules.parseGate("1"));
        assertTrue(HitchBudgetRules.parseGate("true"));
        assertTrue(HitchBudgetRules.parseGate("TRUE"));
    }

    @Test
    void budgetsMatchTodaysCallSites() {
        // JvmMwApp LOAD_BUDGET_BOOT_NS / LOAD_BUDGET_PLAY_NS.
        assertEquals(40_000_000L, HitchBudgetRules.BOOT_BUDGET_NS);
        assertEquals(3_000_000L, HitchBudgetRules.PLAY_BUDGET_NS);
        assertEquals(HitchBudgetRules.BOOT_BUDGET_NS, HitchBudgetRules.budgetNs(true));
        assertEquals(HitchBudgetRules.PLAY_BUDGET_NS, HitchBudgetRules.budgetNs(false));
        // Hardcoded side budgets in CellSceneBuilder today.
        assertEquals(3_000_000L, HitchBudgetRules.ADOPT_BUDGET_NS);
        assertEquals(4_000_000L, HitchBudgetRules.COLLISION_PUMP_BUDGET_NS);
        assertEquals(4_000_000L, HitchBudgetRules.NAV_DRAIN_BUDGET_NS);
    }

    @Test
    void gateOffAdmitsEverything() {
        long[][] cases = {
            // elapsedNs, budgetNs, predictedNs
            {0L, HitchBudgetRules.PLAY_BUDGET_NS, 0L},
            {2_000_000L, HitchBudgetRules.PLAY_BUDGET_NS, 5_000_000L},
            {99_000_000L, HitchBudgetRules.PLAY_BUDGET_NS, 99_000_000L},
            {Long.MAX_VALUE, HitchBudgetRules.PLAY_BUDGET_NS, Long.MAX_VALUE},
            {0L, 0L, 0L},
            {5L, -1L, -7L},
        };
        for (long[] c : cases) {
            assertTrue(HitchBudgetRules.admitUnit(false, true, c[0], c[1], c[2]));
            assertTrue(HitchBudgetRules.admitUnit(false, false, c[0], c[1], c[2]));
        }
    }

    @Test
    void firstUnitOfSliceAlwaysAdmits() {
        // Progress guarantee: one unit costlier than the budget, or a
        // zero/negative budget, still admits exactly the first unit.
        assertTrue(HitchBudgetRules.admitUnit(true, false,
            0L, HitchBudgetRules.PLAY_BUDGET_NS, 174_000_000L));
        assertTrue(HitchBudgetRules.admitUnit(true, false,
            99_000_000L, HitchBudgetRules.PLAY_BUDGET_NS, 5_000_000L));
        assertTrue(HitchBudgetRules.admitUnit(true, false, 0L, 0L, 0L));
        assertTrue(HitchBudgetRules.admitUnit(true, false, 0L, -1L, -1L));
    }

    @Test
    void predictedFitBoundaryAdmitsExactFit() {
        long budget = HitchBudgetRules.PLAY_BUDGET_NS; // 3 ms
        // Exact fit: elapsed + predicted == budget admits.
        assertTrue(HitchBudgetRules.admitUnit(true, true, 2_000_000L, budget, 1_000_000L));
        assertTrue(HitchBudgetRules.admitUnit(true, true, 0L, budget, budget));
        // One nanosecond over the remaining budget refuses.
        assertFalse(HitchBudgetRules.admitUnit(true, true, 2_000_000L, budget, 1_000_001L));
        assertFalse(HitchBudgetRules.admitUnit(true, true, 0L, budget, budget + 1));
        // Already spent slice refuses any positive prediction.
        assertFalse(HitchBudgetRules.admitUnit(true, true, budget, budget, 1L));
        assertFalse(HitchBudgetRules.admitUnit(true, true, budget + 1, budget, 1L));
        // Extreme prediction refuses without overflow.
        assertFalse(HitchBudgetRules.admitUnit(true, true, 0L, budget, Long.MAX_VALUE));
    }

    @Test
    void unknownCostAdmitsOnlyWhileUnderBudget() {
        long budget = HitchBudgetRules.PLAY_BUDGET_NS;
        assertTrue(HitchBudgetRules.admitUnit(true, true, 0L, budget, 0L));
        assertTrue(HitchBudgetRules.admitUnit(true, true, budget - 1, budget, 0L));
        assertFalse(HitchBudgetRules.admitUnit(true, true, budget, budget, 0L));
        assertFalse(HitchBudgetRules.admitUnit(true, true, budget + 1, budget, 0L));
        // Negative prediction is unknown cost, same row.
        assertTrue(HitchBudgetRules.admitUnit(true, true, 1L, budget, -5L));
        assertFalse(HitchBudgetRules.admitUnit(true, true, budget, budget, -5L));
        // Degenerate budget after progress: stop (next slice re-admits one).
        assertFalse(HitchBudgetRules.admitUnit(true, true, 0L, 0L, 1L));
        assertFalse(HitchBudgetRules.admitUnit(true, true, 0L, 0L, 0L));
    }

    @Test
    void remainingClampsAtZero() {
        assertEquals(3_000_000L, HitchBudgetRules.remainingNs(0L, 3_000_000L));
        assertEquals(1_000_000L, HitchBudgetRules.remainingNs(2_000_000L, 3_000_000L));
        assertEquals(0L, HitchBudgetRules.remainingNs(3_000_000L, 3_000_000L));
        assertEquals(0L, HitchBudgetRules.remainingNs(4_000_000L, 3_000_000L));
        assertEquals(0L, HitchBudgetRules.remainingNs(Long.MAX_VALUE, 3_000_000L));
        // Negative elapsed counts as 0.
        assertEquals(3_000_000L, HitchBudgetRules.remainingNs(-9L, 3_000_000L));
    }
}

package io.github.jvmmw.actor;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** DetectionRules: processing/leash gates, AIDT defaults, aggro range. */
class DetectionRulesTest {

    @Test
    void processingRangeBoundaryIsInclusive() {
        float range = DetectionRules.PROCESSING_RANGE;
        assertTrue(DetectionRules.withinProcessingRange(0f));
        assertTrue(DetectionRules.withinProcessingRange(range * range));
        // +100 not +1: float ulp at 7168^2 is 4, so +1 would round back.
        assertFalse(DetectionRules.withinProcessingRange(range * range + 100f));
        assertFalse(DetectionRules.withinProcessingRange((range + 1f) * (range + 1f)));
    }

    @Test
    void processingRangeFromSettingNullDefaultsAndClamps() {
        // game.hpp:30-31 @ f4bec41: clamp 3584..7168, default 7168.
        assertEquals(7168f, DetectionRules.processingRangeFromSetting((Float) null), 0f);
        assertEquals(7168f, DetectionRules.processingRangeFromSetting((Integer) null), 0f);
        assertEquals(7168f, DetectionRules.processingRangeFromSetting(Float.NaN), 0f);
        assertEquals(3584f, DetectionRules.processingRangeFromSetting(0f), 0f);
        assertEquals(3584f, DetectionRules.processingRangeFromSetting(3583), 0f);
        assertEquals(5000f, DetectionRules.processingRangeFromSetting(5000f), 0f);
        assertEquals(5000f, DetectionRules.processingRangeFromSetting(5000), 0f);
        assertEquals(7168f, DetectionRules.processingRangeFromSetting(7169f), 0f);
        assertEquals(7168f, DetectionRules.processingRangeFromSetting(99999), 0f);
    }

    @Test
    void processingRangeGateUsesLiveRange() {
        float range = 5000f;
        assertTrue(DetectionRules.withinProcessingRange(range * range, range));
        assertFalse(DetectionRules.withinProcessingRange(range * range + 100f, range));
        // The same distance the default 7168 gate still admits.
        assertTrue(DetectionRules.withinProcessingRange(range * range + 100f));
    }

    @Test
    void maxAggressiveDistanceCapsAtLiveClampedRange() {
        // Bias +100 keeps isAggressiveAt true past any cap, so the cap binds.
        assertEquals(4000f, DetectionRules.maxAggressiveDistance(100, 100f, 4000f), 0f);
        assertEquals(7168f, DetectionRules.maxAggressiveDistance(100, 100f, 99999f), 0f);
        assertEquals(3584f, DetectionRules.maxAggressiveDistance(100, 100f, 100f), 0f);
    }

    @Test
    void leashFallbackEqualsTodays4096() {
        assertEquals(4096f, DetectionRules.LEASH_RANGE, 0f);
        float leash = DetectionRules.LEASH_RANGE;
        assertTrue(DetectionRules.withinLeash(leash * leash));
        // +100 not +1: float ulp at 4096^2 is 2, so +1 would round back.
        assertFalse(DetectionRules.withinLeash(leash * leash + 100f));
    }

    @Test
    void absentAidDataReadsUpstreamBlankDefaults() {
        // loadnpc.cpp:44 @ f4bec41: hello/fight/flee 30.
        assertEquals(30, DetectionRules.effectiveNpcFight(-1));
        assertEquals(30, DetectionRules.effectiveNpcHello(-1));
        assertEquals(30, DetectionRules.effectiveNpcFlee(-1));
        assertEquals(77, DetectionRules.effectiveNpcFight(77));
        assertEquals(0, DetectionRules.effectiveNpcFight(0));
        // loadcrea.cpp:30-31 @ f4bec41: fight 90, flee 20.
        assertEquals(90, DetectionRules.effectiveCreatureFight(0, false));
        assertEquals(55, DetectionRules.effectiveCreatureFight(55, true));
        assertEquals(20, DetectionRules.effectiveCreatureFlee(-1, false));
        assertEquals(33, DetectionRules.effectiveCreatureFlee(33, true));
        assertEquals(20, DetectionRules.effectiveCreatureFlee(-1, true));
    }

    @Test
    void creatureFight90AggroBoundaryAt2000() {
        // fight 90 + bias (20 - 0.005*dist) reaches 100 exactly at 2000.
        assertTrue(DetectionRules.isAggressiveAt(90, 0f, 2000f));
        assertFalse(DetectionRules.isAggressiveAt(90, 0f, 2001f));
        assertEquals(2000f, DetectionRules.maxAggressiveDistance(90, 0f), 0.01f);
    }

    @Test
    void defaultNpcFight30NeverAggros() {
        assertEquals(-1f, DetectionRules.maxAggressiveDistance(30, 0f), 0f);
        // Even point-blank with the best disposition bias (+10) stays under 100.
        assertFalse(DetectionRules.isAggressiveAt(30, 10f, 0f));
    }

    @Test
    void fight100TruncationExtendsPast4000() {
        // (int) truncates toward zero: small negative bias still counts 0.
        assertTrue(DetectionRules.isAggressiveAt(100, 0f, 4001f));
        assertFalse(DetectionRules.isAggressiveAt(100, 0f, 4200f));
        float max = DetectionRules.maxAggressiveDistance(100, 0f);
        assertTrue(max > 4000f && max < 4200f);
        assertTrue(DetectionRules.isAggressiveAt(100, 0f, max));
    }

    @Test
    void losRefreshDueFollowsTimerAndTargetKey() {
        // aicombat.cpp:350-361 @ f4bec41: 0.5s cadence, verdict per target.
        assertEquals(0.5f, DetectionRules.LOS_UPDATE_SECONDS, 0f);
        // Same target: only the expired timer refreshes.
        assertFalse(DetectionRules.losRefreshDue(true, 0.25f));
        assertTrue(DetectionRules.losRefreshDue(true, 0f));
        assertTrue(DetectionRules.losRefreshDue(true, -1f));
        // Target switch refreshes even with time left: hostile-vs-hostile
        // must never reuse the player-cached verdict (and back).
        assertTrue(DetectionRules.losRefreshDue(false, 0.25f));
        assertTrue(DetectionRules.losRefreshDue(false, 0.5f));
        assertTrue(DetectionRules.losRefreshDue(false, 0f));
    }

    @Test
    void helloRangeBoundaryIsInclusiveAndClamped() {
        assertTrue(DetectionRules.withinHelloRange(100f * 100f, 100));
        assertFalse(DetectionRules.withinHelloRange(101f * 101f, 100));
        assertTrue(DetectionRules.withinHelloRange(0f, -5));
        assertFalse(DetectionRules.withinHelloRange(1f, -5));
    }
}

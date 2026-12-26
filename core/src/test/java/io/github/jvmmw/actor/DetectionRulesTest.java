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

    // ---- Proximity greeting (actors.cpp:477-573 @ f4bec41) ----
    // Vanilla: hello 30 * multiplier 6 = 180 range, reset 512,
    // duration 4s / 0.25s poll = 16 ticks, first dispatch on poll 2.

    private static final float HELLO_RANGE = 180f;
    private static final float RESET_RANGE = 512f;
    private static final int DURATION_TICKS = 16;
    private static final float NEAR_SQ = 100f * 100f;

    private static boolean poll(DetectionRules.GreetingTracker tracker,
                                boolean eligible, float distSq) {
        return tracker.updateTick(eligible, distSq, HELLO_RANGE, RESET_RANGE, DURATION_TICKS);
    }

    @Test
    void greetingDistanceTimesMultiplierWithClamps() {
        // actors.cpp:523-524 @ f4bec41; defaultgmsts.cpp:1929-1930 @ f4bec41.
        assertEquals(180f, DetectionRules.greetingDistance(30, 6), 0f);
        assertEquals(180f, DetectionRules.greetingDistance(
            DetectionRules.effectiveNpcHello(-1),
            DetectionRules.GREET_DISTANCE_MULTIPLIER_DEFAULT), 0f);
        assertEquals(0f, DetectionRules.greetingDistance(0, 6), 0f);
        assertEquals(0f, DetectionRules.greetingDistance(-5, 6), 0f);
        assertEquals(0f, DetectionRules.greetingDistance(30, 0), 0f);
        assertEquals(0f, DetectionRules.greetingDistance(30, -2), 0f);
        assertEquals(16, DetectionRules.greetingDurationTicks(4));
        assertEquals(4, DetectionRules.greetingDurationTicks(1));
        assertEquals(0, DetectionRules.greetingDurationTicks(0));
        assertEquals(0.25f, DetectionRules.GREETING_POLL_SECONDS, 0f);
        assertEquals(2, DetectionRules.GREETING_INITIAL_DELAY_TICKS);
    }

    @Test
    void greetingFiresOnSecondEligiblePollOnly() {
        DetectionRules.GreetingTracker tracker = new DetectionRules.GreetingTracker();
        assertEquals(DetectionRules.GreetingState.NONE, tracker.state());
        assertEquals(0, tracker.timer());
        // Poll 1: timer 0 -> 1, below the initial delay of 2.
        assertFalse(poll(tracker, true, NEAR_SQ));
        assertEquals(DetectionRules.GreetingState.NONE, tracker.state());
        assertEquals(1, tracker.timer());
        // Poll 2: dispatch; the same poll's InProgress step sets timer 1.
        assertTrue(poll(tracker, true, NEAR_SQ));
        assertEquals(DetectionRules.GreetingState.IN_PROGRESS, tracker.state());
        assertEquals(1, tracker.timer());
        tracker.dispatchOutcome(true);
        assertEquals(DetectionRules.GreetingState.IN_PROGRESS, tracker.state());
        assertEquals(1, tracker.timer());
    }

    @Test
    void greetingRangeBoundaryIsInclusive() {
        DetectionRules.GreetingTracker atEdge = new DetectionRules.GreetingTracker();
        assertFalse(poll(atEdge, true, HELLO_RANGE * HELLO_RANGE));
        assertTrue(poll(atEdge, true, HELLO_RANGE * HELLO_RANGE));

        DetectionRules.GreetingTracker pastEdge = new DetectionRules.GreetingTracker();
        for (int i = 0; i < 3; i++) {
            assertFalse(poll(pastEdge, true, 181f * 181f));
        }
        assertEquals(DetectionRules.GreetingState.NONE, pastEdge.state());
        assertEquals(0, pastEdge.timer());
    }

    @Test
    void greetingBlockedPollHoldsNoneTimer() {
        // LOS blocked / unaware polls neither advance nor clear the
        // held timer (actors.cpp:536-539 @ f4bec41 increments only).
        DetectionRules.GreetingTracker tracker = new DetectionRules.GreetingTracker();
        assertFalse(poll(tracker, true, NEAR_SQ));
        assertFalse(poll(tracker, false, NEAR_SQ));
        assertEquals(1, tracker.timer());
        assertTrue(poll(tracker, true, NEAR_SQ));
    }

    @Test
    void greetingNoneTimerSurvivesExcursionPastReset() {
        // The >= reset clear skips None state (actors.cpp:565 @ f4bec41),
        // so one held poll fires on the first poll back in range.
        DetectionRules.GreetingTracker tracker = new DetectionRules.GreetingTracker();
        assertFalse(poll(tracker, true, NEAR_SQ));
        assertFalse(poll(tracker, false, 600f * 600f));
        assertEquals(DetectionRules.GreetingState.NONE, tracker.state());
        assertEquals(1, tracker.timer());
        assertTrue(poll(tracker, true, NEAR_SQ));
    }

    @Test
    void greetingInProgressExpiresToDoneAndStaysQuiet() {
        DetectionRules.GreetingTracker tracker = new DetectionRules.GreetingTracker();
        assertFalse(poll(tracker, true, NEAR_SQ));
        assertTrue(poll(tracker, true, NEAR_SQ));
        tracker.dispatchOutcome(true);
        // Fire poll left timer 1; polls 2..16 of 16 still in progress.
        for (int i = 0; i < 15; i++) {
            assertFalse(poll(tracker, true, NEAR_SQ));
            assertEquals(DetectionRules.GreetingState.IN_PROGRESS, tracker.state());
        }
        // Timer 17 > 16: expires to Done (actors.cpp:555-562 @ f4bec41).
        assertFalse(poll(tracker, true, NEAR_SQ));
        assertEquals(DetectionRules.GreetingState.DONE, tracker.state());
        // Standing in range never re-fires from Done.
        for (int i = 0; i < 5; i++) {
            assertFalse(poll(tracker, true, NEAR_SQ));
        }
        assertEquals(DetectionRules.GreetingState.DONE, tracker.state());
    }

    @Test
    void greetingFailedDispatchLandsDoneAtOnce() {
        // say() false -> Done (actors.cpp:545-546 @ f4bec41).
        DetectionRules.GreetingTracker tracker = new DetectionRules.GreetingTracker();
        assertFalse(poll(tracker, true, NEAR_SQ));
        assertTrue(poll(tracker, true, NEAR_SQ));
        tracker.dispatchOutcome(false);
        assertEquals(DetectionRules.GreetingState.DONE, tracker.state());
        assertEquals(0, tracker.timer());
        assertFalse(poll(tracker, true, NEAR_SQ));
        assertFalse(poll(tracker, true, NEAR_SQ));
    }

    @Test
    void greetingReapproachRefiresAfterResetDistance() {
        DetectionRules.GreetingTracker tracker = new DetectionRules.GreetingTracker();
        assertFalse(poll(tracker, true, NEAR_SQ));
        assertTrue(poll(tracker, true, NEAR_SQ));
        tracker.dispatchOutcome(false);
        assertEquals(DetectionRules.GreetingState.DONE, tracker.state());
        // Just inside the reset distance Done survives (clear is >=).
        assertFalse(poll(tracker, false, 511f * 511f));
        assertEquals(DetectionRules.GreetingState.DONE, tracker.state());
        // At the reset distance the approach rearms (actors.cpp:565 @ f4bec41).
        assertFalse(poll(tracker, false, RESET_RANGE * RESET_RANGE));
        assertEquals(DetectionRules.GreetingState.NONE, tracker.state());
        assertEquals(0, tracker.timer());
        assertFalse(poll(tracker, true, NEAR_SQ));
        assertTrue(poll(tracker, true, NEAR_SQ));
    }

    @Test
    void greetingHardResetRearmsFromHeldTimer() {
        // Hostile/fighting entry resets in the mannequin
        // (actors.cpp:487-494 @ f4bec41); the held poll is discarded.
        DetectionRules.GreetingTracker tracker = new DetectionRules.GreetingTracker();
        assertFalse(poll(tracker, true, NEAR_SQ));
        tracker.reset();
        assertEquals(DetectionRules.GreetingState.NONE, tracker.state());
        assertEquals(0, tracker.timer());
        assertFalse(poll(tracker, true, NEAR_SQ));
        assertTrue(poll(tracker, true, NEAR_SQ));
    }
}

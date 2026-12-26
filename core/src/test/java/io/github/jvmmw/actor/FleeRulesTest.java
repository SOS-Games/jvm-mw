package io.github.jvmmw.actor;

import org.junit.jupiter.api.Test;

import java.util.function.IntUnaryOperator;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Hand-computed checks for the flee decisions ported from
 * aicombataction.cpp:507-554, aicombataction.hpp:24-33, and
 * aicombat.cpp:363-467 @ f4bec41. Rating arithmetic is shown per
 * case; GMST weights are fAIFleeHealthMult 7 and fAIFleeFleeMult
 * 0.3 (defaultgmsts.cpp:1623-1624).
 */
class FleeRulesTest {

    @Test
    void fleeRatingShortcutFormulaAndWerewolfMod() {
        // flee >= 100 shortcut: the setting itself, no bias added
        // (aicombataction.cpp:513-515).
        assertEquals(100.0, FleeRules.fleeRating(100, 0.5f, 5, true, true, false, 20f), 0.001);
        assertEquals(100.0, FleeRules.fleeRating(100, 1.0f, 5, true, true, false, 20f), 0.001);
        // Full health, flee 30: (1-1)*7 + 30*0.3 = 9, plus bias 20 = 29
        // (aicombataction.cpp:520-536).
        assertEquals(29.0, FleeRules.fleeRating(30, 1.0f, 5, true, true, false, 20f), 0.001);
        // Half health: (1-0.5)*7 + 9 = 12.5, plus 20 = 32.5.
        assertEquals(32.5, FleeRules.fleeRating(30, 0.5f, 5, true, true, false, 20f), 0.001);
        // Werewolf NPC enemy below level 20: rating = iWereWolfFleeMod
        // 100, plus bias = 120 (aicombataction.cpp:525-535).
        assertEquals(120.0, FleeRules.fleeRating(30, 1.0f, 10, true, true, true, 20f), 0.001);
        // At level 20 the werewolf term is gone: back to 29.
        assertEquals(29.0, FleeRules.fleeRating(30, 1.0f, 20, true, true, true, 20f), 0.001);
        // A creature actor never takes the werewolf term.
        assertEquals(29.0, FleeRules.fleeRating(30, 1.0f, 10, false, true, true, 20f), 0.001);
    }

    @Test
    void fleeDecisionThresholdIsStrictAndFlooredAt100() {
        // aicombataction.cpp:542-547: under 100 the rating reads 0,
        // and fleeing needs a strict win over the anti-flee rating.
        assertFalse(FleeRules.decidesFlee(99.9f, 0f, false));
        assertFalse(FleeRules.decidesFlee(100f, 100f, false));
        assertTrue(FleeRules.decidesFlee(100f, 99.9f, false));
        assertTrue(FleeRules.decidesFlee(120f, 50f, false));
        assertFalse(FleeRules.decidesFlee(0f, 0f, false));
    }

    @Test
    void strongerOpponentKeepsActorFighting() {
        // A coward (flee 100) still stands when its best weapon or
        // spell rating beats the flee rating (aicombataction.cpp:
        // 242-243, 546), and a potion or enchanted item selection
        // carries the float-max anti-flee rating upstream
        // (aicombataction.cpp:187, 197).
        assertFalse(FleeRules.decidesFlee(100f, 150f, false));
        assertFalse(FleeRules.decidesFlee(120f, Float.MAX_VALUE, false));
        // Bare hands rate 0 upstream, so the same coward runs.
        assertTrue(FleeRules.decidesFlee(100f, 0f, false));
    }

    @Test
    void summonsWithOnlyFistsFlees() {
        // aicombataction.cpp:549-551: anti-flee exactly 0 plus a
        // summoned creature runs even at flee rating 0.
        assertTrue(FleeRules.decidesFlee(0f, 0f, true));
        assertFalse(FleeRules.decidesFlee(0f, 0.1f, true));
        assertFalse(FleeRules.decidesFlee(0f, 0f, false));
    }

    @Test
    void startDistanceGateBoundary() {
        // Java entry gate at fFleeDistance 3000 (aicombat.cpp:
        // 450-454): inside flees, past it does not start.
        assertTrue(FleeRules.withinStartDistance(0f));
        assertTrue(FleeRules.withinStartDistance(3000f));
        assertFalse(FleeRules.withinStartDistance(3000.01f));
        assertEquals(3000.0, FleeRules.FLEE_DISTANCE, 0.0);
    }

    @Test
    void stopFleeingNeedsDistanceAndBlockedSightOrHeal() {
        // Past 3000 (strict) and out of sight ends the run
        // (aicombat.cpp:458-462); still seen keeps running.
        assertFalse(FleeRules.shouldStopFleeing(3000f, true, 10f, 100));
        assertTrue(FleeRules.shouldStopFleeing(3000.01f, true, 10f, 100));
        assertFalse(FleeRules.shouldStopFleeing(3000.01f, false, 10f, 100));
        // Healed past the AIDT flee percent ends it (strict):
        // 50% health at flee percent 50 still runs, 51 stops.
        assertFalse(FleeRules.shouldStopFleeing(100f, false, 50f, 50));
        assertTrue(FleeRules.shouldStopFleeing(100f, false, 51f, 50));
    }

    @Test
    void blindRunExpiresAtOneSecond() {
        // aicombat.cpp:366, 432-444: the blind heading is held for
        // blindRunDuration 1.0s, then the Idle state re-picks.
        assertFalse(FleeRules.blindRunExpired(0f));
        assertFalse(FleeRules.blindRunExpired(0.99f));
        assertTrue(FleeRules.blindRunExpired(1.0f));
        assertEquals(1.0, FleeRules.BLIND_RUN_DURATION_SECONDS, 0.0);
    }

    @Test
    void blindDestinationRunsDirectlyAway() {
        // Actor at (100,100), target offset (30,40), length 50:
        // dest = actor - offset/50 * 384 = (100-230.4, 100-307.2).
        // Cornering has no input upstream either: the heading is
        // held away from the target (aicombat.cpp:437-441) and
        // collision stops the feet.
        assertArrayEquals(new float[] {-130.4f, -207.2f},
            FleeRules.blindDestination(100f, 100f, 30f, 40f), 0.001f);
        // Zero target vector: length floors at 1, run is a no-op.
        assertArrayEquals(new float[] {100f, 100f},
            FleeRules.blindDestination(100f, 100f, 0f, 0f), 0.001f);
        assertEquals(384.0, FleeRules.BLIND_RUN_LENGTH, 0.0);
    }

    @Test
    void idleRetriggerNeedsSightAndRange() {
        // aicombat.cpp:378-380: LOS and within the target's max
        // attack distance, or the target's distance reaches 1000.
        assertTrue(FleeRules.idleTriggersRun(true, 500f, 600f));
        assertTrue(FleeRules.idleTriggersRun(true, 600f, 600f));
        assertFalse(FleeRules.idleTriggersRun(true, 600.01f, 600f));
        assertTrue(FleeRules.idleTriggersRun(true, 5000f, 1000f));
        assertFalse(FleeRules.idleTriggersRun(false, 500f, 600f));
        assertFalse(FleeRules.idleTriggersRun(false, 5000f, 1000f));
    }

    @Test
    void runToDestinationEndsOnReachOrEscape() {
        // aicombat.cpp:458-462: reached, or past flee distance
        // out of sight; past flee distance still seen runs on.
        assertTrue(FleeRules.runToDestinationDone(100f, true, true));
        assertTrue(FleeRules.runToDestinationDone(3000.01f, false, false));
        assertFalse(FleeRules.runToDestinationDone(3000.01f, true, false));
        assertFalse(FleeRules.runToDestinationDone(3000f, false, false));
    }

    @Test
    void forcedFleeNeedsPlayerSideExchange() {
        // aicombat.cpp:199-201: unfightable player-side target with
        // a hit attempt exchanged either direction.
        assertTrue(FleeRules.forcedFlee(true, true, false));
        assertTrue(FleeRules.forcedFlee(true, false, true));
        assertFalse(FleeRules.forcedFlee(true, false, false));
        assertFalse(FleeRules.forcedFlee(false, true, true));
    }

    // Shared synthetic graph: nodes 0,1,2,4 in component 0, node 3
    // alone in component 1. Upstream picks uniformly from the
    // closest node's component, closest excluded
    // (aicombat.cpp:397-410 @ f4bec41).
    private static final float[] NX = {0f, 100f, 0f, 200f, 300f};
    private static final float[] NY = {0f, 0f, 100f, 200f, 0f};
    private static final float[] NZ = {0f, 0f, 50f, 0f, 0f};
    private static final int[] COMP = {0, 0, 0, 1, 0};

    private static int fleeNode(float ax, float ay, float az, IntUnaryOperator roll) {
        return FleeRules.fleeDestinationIndex(NX, NY, NZ, COMP, ax, ay, az, roll);
    }

    @Test
    void fleeNodeRollsOverComponentExcludingClosest() {
        // Actor at (10,0,0): closest is node 0 (100 vs 8100, 12600,
        // 76100, 84100), so candidates in index order are [1, 2, 4]
        // and the roll bound handed in is their count, 3.
        int[] bound = {-1};
        assertEquals(1, fleeNode(10f, 0f, 0f, n -> {
            bound[0] = n;
            return 0;
        }));
        assertEquals(3, bound[0]);
        assertEquals(2, fleeNode(10f, 0f, 0f, n -> 1));
        assertEquals(4, fleeNode(10f, 0f, 0f, n -> 2));
    }

    @Test
    void fleeNodeClosestTiesGoFirstAndZCounts() {
        // Actor at (50,0,0) ties nodes 0 and 1 at 2500 each; the
        // first wins upstream (pathgridutils.hpp:42-46 @ f4bec41),
        // leaving [1, 2, 4]. One step closer to node 1 (2401 vs
        // 2601) flips the closest, leaving [0, 2, 4].
        assertEquals(1, fleeNode(50f, 0f, 0f, n -> 0));
        assertEquals(0, fleeNode(51f, 0f, 0f, n -> 0));
        assertEquals(2, fleeNode(51f, 0f, 0f, n -> 1));
        assertEquals(4, fleeNode(51f, 0f, 0f, n -> 2));
        // Actor at (0,90,40): node 2 wins on 3D distance
        // (10^2 + 10^2 = 200, next is node 0 at 9700), leaving
        // [0, 1, 4] even though node 0 is nearest in XY alone.
        assertEquals(0, fleeNode(0f, 90f, 40f, n -> 0));
        assertEquals(4, fleeNode(0f, 90f, 40f, n -> 2));
    }

    @Test
    void fleeNodeIsMinusOneWithoutCandidates() {
        // Actor at (150,150,0): closest is the isolated node 3
        // (5000 vs 25000, 27500, 45000), whose component holds
        // nothing else, so there is no pick and no roll.
        boolean[] rolled = {false};
        assertEquals(-1, fleeNode(150f, 150f, 0f, n -> {
            rolled[0] = true;
            return 0;
        }));
        assertFalse(rolled[0]);
        // Single-node and empty graphs have no candidate either.
        assertEquals(-1, FleeRules.fleeDestinationIndex(
            new float[] {5f}, new float[] {5f}, new float[] {5f}, new int[] {0},
            0f, 0f, 0f, n -> 0));
        assertEquals(-1, FleeRules.fleeDestinationIndex(
            new float[0], new float[0], new float[0], new int[0],
            0f, 0f, 0f, n -> 0));
        assertEquals(-1, FleeRules.fleeDestinationIndex(
            null, null, null, null, 0f, 0f, 0f, n -> 0));
    }

    @Test
    void fleeNodeWrapsOutOfRangeRolls() {
        // The caller contract is [0, count); a roll at or past the
        // bound wraps (3 of 3 -> first candidate), a negative roll
        // wraps to the last (-1 of 3 -> node 4 from (10,0,0)).
        assertEquals(1, fleeNode(10f, 0f, 0f, n -> 3));
        assertEquals(4, fleeNode(10f, 0f, 0f, n -> -1));
    }

    @Test
    void fleeCooldownMatchesActionHeader() {
        // aicombataction.hpp:30: ActionFlee cooldown 3s.
        assertEquals(3.0, FleeRules.ACTION_FLEE_COOLDOWN_SECONDS, 0.0);
    }
}

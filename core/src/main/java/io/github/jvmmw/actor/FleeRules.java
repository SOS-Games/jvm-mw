package io.github.jvmmw.actor;

import io.github.jvmmw.esm.CombatRules;

import java.util.function.IntUnaryOperator;

/**
 * Pure flee decisions for a losing actor in combat (@ f4bec41): when
 * to break off and run, where to run, and when the run ends. The
 * rating arithmetic itself stays in {@link CombatRules}
 * (vanillaRateFlee / makeFleeDecision); this class owns the combat
 * step's start/stop/destination semantics around it and reads no
 * cell, store, or actor state.
 *
 * Upstream shape: prepareNextAction replaces the best combat action
 * with ActionFlee when makeFleeDecision wins (aicombataction.cpp:
 * 242-243 @ f4bec41), and ActionFlee carries a 3s cooldown so the
 * decision is not remade every frame (aicombataction.hpp:30
 * @ f4bec41). While fleeing, updateFleeing runs the actor: from
 * Idle it rolls a random connected pathgrid point as the
 * destination when the target is seen within its max attack
 * distance, else it runs blindly away from the target for 1s
 * (aicombat.cpp:366-467 @ f4bec41). The Java step wires both
 * branches through armWalkTo/stepPath; the blind horizon below is
 * a Java constant where upstream's blind run is 1s of forward
 * movement at the actor's run speed. Fatigue has no
 * direct term in the flee rating (aicombataction.cpp:520-521
 * @ f4bec41); it reaches the decision only through the weapon and
 * spell ratings that stand against fleeing as the anti-flee rating.
 */
public final class FleeRules {

    /** GMST fFleeDistance (3000): a run to a destination ends past it out of sight (aicombat.cpp:450-462 @ f4bec41). */
    public static final float FLEE_DISTANCE = CombatRules.FLEE_DISTANCE;

    /** ActionFlee cooldown (aicombataction.hpp:30 @ f4bec41): next combat action waits 3s. */
    public static final float ACTION_FLEE_COOLDOWN_SECONDS = CombatRules.ACTION_FLEE_COOLDOWN_SECONDS;

    /** Blind run duration before the actor re-picks a heading (aicombat.cpp:366 @ f4bec41). */
    public static final float BLIND_RUN_DURATION_SECONDS = 1.0f;

    /**
     * Java horizon for one blind run, in TES units along the away
     * vector. Upstream blind running is a heading held for
     * BLIND_RUN_DURATION_SECONDS (aicombat.cpp:429-445 @ f4bec41),
     * so the travelled distance follows the actor's run speed
     * there; armWalkTo needs a point, so the Java step re-arms
     * every second instead.
     */
    public static final float BLIND_RUN_LENGTH = 384f;

    private FleeRules() {
    }

    /**
     * Flee rating (aicombataction.cpp:507-538 @ f4bec41): flee
     * setting 100+ rates at the setting itself; otherwise
     * (1 - healthRatio) * fAIFleeHealthMult + flee *
     * fAIFleeFleeMult, replaced by iWereWolfFleeMod when a
     * sub-level-20 NPC faces a werewolf NPC, plus the fight
     * distance bias when the rating is nonzero.
     */
    public static float fleeRating(int flee, float healthRatio, int level,
                                   boolean actorIsNpc, boolean enemyIsNpc, boolean enemyWerewolf,
                                   float fightDistanceBias) {
        return CombatRules.vanillaRateFlee(flee, healthRatio, level,
            actorIsNpc, enemyIsNpc, enemyWerewolf, fightDistanceBias);
    }

    /**
     * Whether fleeing replaces the best combat action
     * (aicombataction.cpp:540-554 @ f4bec41): ratings under 100
     * never flee, a flee rating must strictly beat the anti-flee
     * rating, and a bare-handed actor (anti-flee 0) with a summoned
     * creature runs regardless.
     */
    public static boolean decidesFlee(float fleeRating, float antiFleeRating, boolean hasSummons) {
        return CombatRules.makeFleeDecision(fleeRating, antiFleeRating, hasSummons);
    }

    /**
     * Java entry gate on the bounds distance to the target: past
     * fFleeDistance the run cannot end sooner than the chase, so
     * the combat step does not start one. Upstream prepareNextAction
     * has no distance gate (aicombataction.cpp:242 @ f4bec41); the
     * distance bound there is the run-to-destination exit below.
     */
    public static boolean withinStartDistance(float boundsDistToTarget) {
        return boundsDistToTarget <= FLEE_DISTANCE;
    }

    /**
     * Java flee exit: past flee distance out of sight, or healed
     * past the AIDT flee percent. The distance half is upstream's
     * run-to-destination exit (aicombat.cpp:458-462 @ f4bec41);
     * upstream otherwise ends fleeing when a later
     * prepareNextAction stops picking ActionFlee
     * (aicombat.cpp:230-240 @ f4bec41), which the percent check
     * stands in for on the Java blind-run subset.
     */
    public static boolean shouldStopFleeing(float distToTarget, boolean losBlocked,
                                            float healthPct, int fleeSetting) {
        return (distToTarget > FLEE_DISTANCE && losBlocked) || healthPct > fleeSetting;
    }

    /** Whether the blind run heading is due a re-pick (aicombat.cpp:432-444 @ f4bec41). */
    public static boolean blindRunExpired(float blindTimer) {
        return blindTimer >= BLIND_RUN_DURATION_SECONDS;
    }

    /**
     * Blind run destination: BLIND_RUN_LENGTH further along the
     * away vector from the target (aicombat.cpp:437-441 @ f4bec41
     * faces the actor directly away from the target and runs
     * forward). Cornering does not cancel the run upstream: the
     * heading is held for the blind duration and collision stops
     * the feet, then the Idle state re-picks. A zero target vector
     * keeps the actor in place.
     */
    public static float[] blindDestination(float actorX, float actorY,
                                           float dxToTarget, float dyToTarget) {
        float len = Math.max(1f, (float) Math.hypot(dxToTarget, dyToTarget));
        return new float[] {
            actorX - dxToTarget / len * BLIND_RUN_LENGTH,
            actorY - dyToTarget / len * BLIND_RUN_LENGTH
        };
    }

    /**
     * Idle re-trigger for the destination branch (aicombat.cpp:
     * 378-380 @ f4bec41): with line of sight, a new destination is
     * picked when the target is within its max attack distance,
     * or always when that distance reaches 1000 (ranged targets).
     * The Java step gates its pathgrid destination pick on this
     * and falls back to the blind run otherwise.
     */
    public static boolean idleTriggersRun(boolean hasLos, float distMinusHalfExtents,
                                          float targetMaxAttackDistance) {
        return hasLos && (targetMaxAttackDistance >= 1000f
            || distMinusHalfExtents <= targetMaxAttackDistance);
    }

    /**
     * Destination-branch node pick (aicombat.cpp:394-410 @ f4bec41):
     * the closest node to the actor (pathgridutils.hpp:29-50
     * @ f4bec41, 3D distance, first wins ties) is excluded, and the
     * destination is a uniform roll over every other node in its
     * connected component (pathgrid.cpp:195-198 @ f4bec41) — no
     * radius cap and no scoring against the threat.
     * {@code rollBelow} receives the candidate count and must
     * return a value in [0, count); out-of-range rolls wrap.
     * Returns -1 when no candidate exists (empty graph, single
     * node, or the closest node's component holds nothing else),
     * and then never rolls.
     */
    public static int fleeDestinationIndex(float[] nodeX, float[] nodeY, float[] nodeZ, int[] component,
                                           float actorX, float actorY, float actorZ,
                                           IntUnaryOperator rollBelow) {
        if (nodeX == null || nodeY == null || nodeZ == null || component == null || rollBelow == null) {
            return -1;
        }
        int n = nodeX.length;
        if (n == 0 || nodeY.length != n || nodeZ.length != n || component.length != n) {
            return -1;
        }
        int closest = 0;
        float bestD = dist2(nodeX, nodeY, nodeZ, 0, actorX, actorY, actorZ);
        for (int i = 1; i < n; i++) {
            float d = dist2(nodeX, nodeY, nodeZ, i, actorX, actorY, actorZ);
            if (d < bestD) {
                bestD = d;
                closest = i;
            }
        }
        int count = 0;
        for (int i = 0; i < n; i++) {
            if (i != closest && component[i] == component[closest]) {
                count++;
            }
        }
        if (count == 0) {
            return -1;
        }
        int pick = Math.floorMod(rollBelow.applyAsInt(count), count);
        for (int i = 0; i < n; i++) {
            if (i != closest && component[i] == component[closest] && pick-- == 0) {
                return i;
            }
        }
        return -1;
    }

    private static float dist2(float[] nodeX, float[] nodeY, float[] nodeZ, int i,
                               float x, float y, float z) {
        float dx = nodeX[i] - x;
        float dy = nodeY[i] - y;
        float dz = nodeZ[i] - z;
        return dx * dx + dy * dy + dz * dz;
    }

    /**
     * Run-to-destination end (aicombat.cpp:456-463 @ f4bec41):
     * reached the destination, or past flee distance with the
     * target out of sight. Not wired in the Java step yet, which
     * runs blind only.
     */
    public static boolean runToDestinationDone(float distToTarget, boolean hasLos,
                                               boolean reachedDestination) {
        return (distToTarget > FLEE_DISTANCE && !hasLos) || reachedDestination;
    }

    /**
     * Forced flee against an unfightable player-side target whose
     * fight was already exchanged either way (aicombat.cpp:
     * 199-201 @ f4bec41). The caller tracks hit attempts; the Java
     * combat step does not record them yet, so this is not wired.
     */
    public static boolean forcedFlee(boolean targetIsPlayerOrSidesWithPlayer,
                                     boolean actorHitAttemptMatches,
                                     boolean targetHitAttemptMatches) {
        return CombatRules.hitAttemptForcesFlee(targetIsPlayerOrSidesWithPlayer,
            actorHitAttemptMatches, targetHitAttemptMatches);
    }
}

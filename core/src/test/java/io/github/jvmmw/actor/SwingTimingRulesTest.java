package io.github.jvmmw.actor;

import io.github.jvmmw.actor.SwingTimingRules.Input;
import io.github.jvmmw.actor.SwingTimingRules.Phase;
import io.github.jvmmw.actor.SwingTimingRules.Step;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Hand-computed checks for SwingTimingRules against the upstream
 * bodies @ f4bec41: character.cpp wind-up/release/hit-key handling,
 * aicombat.cpp NPC hold, actionbindings.lua held Use. Window
 * defaults: min attack at 1s, max attack at 2s, fallback roll 0.5
 * (fallback strength 0.6).
 */
class SwingTimingRulesTest {

    private static Input in(boolean held, boolean readyToStart, float animTime) {
        return new Input(held, readyToStart, false, false, animTime, 1f, 2f, 0.5f,
            false, false, false);
    }

    private static Input in(boolean held, float animTime, boolean hitKey,
                            boolean followReady, boolean followFinished) {
        return new Input(held, true, false, false, animTime, 1f, 2f, 0.5f,
            hitKey, followReady, followFinished);
    }

    private static SwingTimingRules started() {
        SwingTimingRules swing = new SwingTimingRules();
        Step step = swing.tick(in(true, true, 0f));
        assertTrue(step.startedWindup());
        assertEquals(Phase.WINDUP, step.phase());
        return swing;
    }

    @Test
    void windUpStrengthClampsBetweenMinAndMax() {
        // (t - 1) / (2 - 1) clamped: 0.5 -> 0, 1.5 -> 0.5, 2 -> 1, 3 -> 1.
        assertEquals(0f, SwingTimingRules.windUpStrength(0.5f, 1f, 2f), 1e-6);
        assertEquals(0f, SwingTimingRules.windUpStrength(1f, 1f, 2f), 1e-6);
        assertEquals(0.5f, SwingTimingRules.windUpStrength(1.5f, 1f, 2f), 1e-6);
        assertEquals(1f, SwingTimingRules.windUpStrength(2f, 1f, 2f), 1e-6);
        assertEquals(1f, SwingTimingRules.windUpStrength(3f, 1f, 2f), 1e-6);
    }

    @Test
    void windUpStrengthSentinelForMissingOrInvertedWindow() {
        // character.cpp:1240-1243: min -1, or min >= max, reads -1.
        assertEquals(-1f, SwingTimingRules.windUpStrength(1.5f, -1f, 2f), 0f);
        assertEquals(-1f, SwingTimingRules.windUpStrength(1.5f, 2f, 2f), 0f);
        assertEquals(-1f, SwingTimingRules.windUpStrength(1.5f, 3f, 2f), 0f);
        // No wind-up animation at all (random groups): -1 regardless.
        assertEquals(-1f, SwingTimingRules.windUpStrength(1.5f, 1f, 2f, false), 0f);
    }

    @Test
    void fallbackStrengthCapsAtOne() {
        // character.cpp:1257: min(1, 0.1 + roll).
        assertEquals(0.1f, SwingTimingRules.fallbackStrength(0f), 1e-6);
        assertEquals(0.6f, SwingTimingRules.fallbackStrength(0.5f), 1e-6);
        assertEquals(1f, SwingTimingRules.fallbackStrength(0.9f), 1e-6);
        assertEquals(1f, SwingTimingRules.fallbackStrength(1f), 1e-6);
        // A -1 wind-up sample resolves to the fallback at release.
        assertEquals(0.6f, SwingTimingRules.releaseStrength(1.5f, -1f, 2f, true, 0.5f), 1e-6);
        assertEquals(0.5f, SwingTimingRules.releaseStrength(1.5f, 1f, 2f, true, 0.5f), 1e-6);
    }

    @Test
    void pressStartsWindupOnlyWhenReady() {
        SwingTimingRules swing = new SwingTimingRules();
        // Gate closed (hit state): a held press starts nothing yet.
        Step gated = swing.tick(in(true, false, 0f));
        assertFalse(gated.startedWindup());
        assertEquals(Phase.READY, gated.phase());
        // Level-triggered: still held when the gate opens, it starts.
        Step step = swing.tick(in(true, true, 0f));
        assertTrue(step.startedWindup());
        assertFalse(step.released());
        assertEquals(Phase.WINDUP, step.phase());
        assertEquals(-1f, step.strength(), 0f);
        assertFalse(step.readyToHit());
        // A press sampled only after release never started a swing.
        SwingTimingRules tapped = new SwingTimingRules();
        assertFalse(tapped.tick(in(false, true, 0f)).startedWindup());
        assertEquals(Phase.READY, tapped.phase());
    }

    @Test
    void holdKeepsWindupAndReleaseSamplesStrength() {
        SwingTimingRules swing = started();
        // Holding through the window: no release, strength still unset.
        Step held = swing.tick(in(true, 1.5f, false, false, false));
        assertFalse(held.released());
        assertEquals(Phase.WINDUP, held.phase());
        assertEquals(-1f, held.strength(), 0f);
        // Release at animTime 1.5: (1.5-1)/(2-1) = 0.5, hit armed.
        Step released = swing.tick(in(false, 1.5f, false, false, false));
        assertTrue(released.released());
        assertEquals(Phase.RELEASE, released.phase());
        assertEquals(0.5f, released.strength(), 1e-6);
        assertTrue(released.readyToHit());
        assertTrue(swing.readyToHit());
    }

    @Test
    void earlyReleaseBeforeMinIsZeroStrengthSwingNotCancel() {
        SwingTimingRules swing = started();
        // Released at 0.5, before min attack at 1: clamp 0, still releases.
        Step released = swing.tick(in(false, 0.5f, false, false, false));
        assertTrue(released.released());
        assertEquals(0f, released.strength(), 1e-6);
        assertEquals(Phase.RELEASE, released.phase());
        // Holding past max attack clamps to full strength.
        SwingTimingRules longHold = started();
        Step full = longHold.tick(in(false, 3f, false, false, false));
        assertEquals(1f, full.strength(), 1e-6);
    }

    @Test
    void hitFiresOnceAtHitMoment() {
        SwingTimingRules swing = started();
        // A hit key during wind-up, before release armed it, lands nothing.
        Step early = swing.tick(in(true, 1.5f, true, false, false));
        assertFalse(early.hitMoment());
        assertEquals(Phase.WINDUP, early.phase());
        swing.tick(in(false, 1.5f, false, false, false));
        // The hit key after release: lands once and disarms.
        Step hit = swing.tick(in(false, 2f, true, false, false));
        assertTrue(hit.hitMoment());
        assertFalse(hit.readyToHit());
        Step again = swing.tick(in(false, 2f, true, false, false));
        assertFalse(again.hitMoment());
        assertEquals(Phase.RELEASE, again.phase());
    }

    @Test
    void followDisarmsWithoutHitKey() {
        SwingTimingRules swing = started();
        swing.tick(in(false, 1.5f, false, false, false));
        // Release segment ends with no hit key crossed: follow-through
        // disarms the swing (character.cpp:1806), so a late key is dead.
        Step follow = swing.tick(in(false, 2f, false, true, false));
        assertTrue(follow.followStarted());
        assertEquals(Phase.FOLLOW, follow.phase());
        assertFalse(follow.readyToHit());
        assertFalse(swing.tick(in(false, 2f, true, true, false)).hitMoment());
    }

    @Test
    void followFinishReturnsReadyAndHeldRestartsNextTick() {
        SwingTimingRules swing = started();
        swing.tick(in(false, 1.5f, true, false, false));
        swing.tick(in(false, 2f, false, true, false));
        // Finish frame: back to READY, but no restart on this same tick
        // even though the input is held again.
        Step done = swing.tick(in(true, 2f, false, false, true));
        assertTrue(done.finished());
        assertEquals(Phase.READY, done.phase());
        assertFalse(done.startedWindup());
        // Last sampled strength persists until the next start resets it.
        assertEquals(0.5f, done.strength(), 1e-6);
        Step restarted = swing.tick(in(true, true, 0f));
        assertTrue(restarted.startedWindup());
        assertEquals(-1f, restarted.strength(), 0f);
    }

    @Test
    void randomAnimReleasesSameTickWithFallbackStrength() {
        // attack1-3 groups read -1 (character.cpp:1236-1238): the press
        // starts and releases in one tick at the fallback roll 0.5 -> 0.6,
        // straight to follow-through, and a same-tick hit key lands.
        SwingTimingRules swing = new SwingTimingRules();
        Input press = new Input(true, true, false, true, 0f, 1f, 2f, 0.5f,
            true, false, false);
        Step step = swing.tick(press);
        assertTrue(step.startedWindup());
        assertTrue(step.released());
        assertTrue(step.followStarted());
        assertTrue(step.hitMoment());
        assertEquals(Phase.FOLLOW, step.phase());
        assertEquals(0.6f, step.strength(), 1e-6);
        assertFalse(step.readyToHit());
    }

    @Test
    void missingWindowReleaseUsesFallback() {
        SwingTimingRules swing = started();
        Input release = new Input(false, true, false, false, 1.5f, -1f, -1f, 0.5f,
            false, false, false);
        Step step = swing.tick(release);
        assertTrue(step.released());
        assertEquals(0.6f, step.strength(), 1e-6);
        assertEquals(Phase.RELEASE, step.phase());
    }

    @Test
    void cancelInterruptsWindupAndRelease() {
        // Cancel during wind-up: no release afterwards, no hit.
        SwingTimingRules swing = started();
        assertTrue(swing.cancel());
        assertEquals(Phase.READY, swing.phase());
        assertEquals(-1f, swing.strength(), 0f);
        Step after = swing.tick(in(false, 1.5f, true, false, false));
        assertFalse(after.released());
        assertFalse(after.hitMoment());
        assertFalse(after.cancelled());
        // Cancel on an idle machine interrupts nothing.
        assertFalse(swing.cancel());
        // Cancel via the tick input during release disarms the hit key.
        SwingTimingRules armed = started();
        armed.tick(in(false, 1.5f, false, false, false));
        assertTrue(armed.readyToHit());
        Input cancel = new Input(false, true, true, false, 2f, 1f, 2f, 0.5f,
            true, false, false);
        Step cancelled = armed.tick(cancel);
        assertTrue(cancelled.cancelled());
        assertFalse(cancelled.hitMoment());
        assertEquals(Phase.READY, cancelled.phase());
        assertFalse(armed.tick(in(false, 2f, true, false, false)).hitMoment());
    }

    @Test
    void npcHoldCrossesAtRolledStrength() {
        // aicombat.cpp:690-692 via CombatRules.attackWindUpContinues:
        // sample (t-1)/1 below target 0.8 holds, at/above it releases.
        assertTrue(SwingTimingRules.npcHold(false, 1.5f, 1f, 2f, true, 0.8f));
        assertFalse(SwingTimingRules.npcHold(false, 1.9f, 1f, 2f, true, 0.8f));
        // Exactly at target releases (sample 3.2/4 == 0.8f exactly).
        assertFalse(SwingTimingRules.npcHold(false, 3.2f, 0f, 4f, true, 0.8f));
        // Ready to prepare again ends the hold even below target.
        assertFalse(SwingTimingRules.npcHold(true, 1.5f, 1f, 2f, true, 0.8f));
        // Missing window reads -1, which never holds.
        assertFalse(SwingTimingRules.npcHold(false, 1.5f, -1f, 2f, true, 0.8f));
        assertFalse(SwingTimingRules.npcHold(false, 1.5f, 1f, 2f, false, 0.8f));
    }

    @Test
    void readyGatesMatchController() {
        // character.cpp:2994-3006: hit state none/block plus the phase.
        assertTrue(SwingTimingRules.readyToStartAttack(true, Phase.READY));
        assertFalse(SwingTimingRules.readyToStartAttack(true, Phase.WINDUP));
        assertFalse(SwingTimingRules.readyToStartAttack(false, Phase.READY));
        assertTrue(SwingTimingRules.readyToPrepareAttack(true, Phase.READY));
        assertFalse(SwingTimingRules.readyToPrepareAttack(true, Phase.RELEASE));
        assertFalse(SwingTimingRules.readyToPrepareAttack(false, Phase.READY));
    }

    @Test
    void releaseStartPointScalesByMinHitWindow() {
        // character.cpp:1777-1782 @ f4bec41: base 1 - strength, scaled
        // by (minHit - max) / (hit - max) only when min attack is a real
        // window and max <= minHit < hit. Window min 1, max 2, hit 3.
        assertEquals(0.5f, SwingTimingRules.releaseStartPoint(0.5f, 1f, 2f, -1f, 3f), 1e-6);
        assertEquals(1f, SwingTimingRules.releaseStartPoint(0f, 1f, 2f, -1f, 3f), 1e-6);
        assertEquals(0f, SwingTimingRules.releaseStartPoint(1f, 1f, 2f, -1f, 3f), 1e-6);
        // minHit 2.5: (1 - 0.5) * (2.5 - 2) / (3 - 2) = 0.5 * 0.5 = 0.25.
        assertEquals(0.25f, SwingTimingRules.releaseStartPoint(0.5f, 1f, 2f, 2.5f, 3f), 1e-6);
        // minHit at max: scale factor 0, entry at the hit key.
        assertEquals(0f, SwingTimingRules.releaseStartPoint(0.5f, 1f, 2f, 2f, 3f), 1e-6);
        // (1 - 0.25) * (2.25 - 2) / (3 - 2) = 0.75 * 0.25 = 0.1875.
        assertEquals(0.1875f, SwingTimingRules.releaseStartPoint(0.25f, 1f, 2f, 2.25f, 3f), 1e-6);
        // Outside max <= minHit < hit the base offset stands unscaled.
        assertEquals(0.5f, SwingTimingRules.releaseStartPoint(0.5f, 1f, 2f, 1.5f, 3f), 1e-6);
        assertEquals(0.5f, SwingTimingRules.releaseStartPoint(0.5f, 1f, 2f, 3f, 3f), 1e-6);
        // Missing or empty min window also leaves it unscaled.
        assertEquals(0.5f, SwingTimingRules.releaseStartPoint(0.5f, -1f, 2f, 2.5f, 3f), 1e-6);
        assertEquals(0.5f, SwingTimingRules.releaseStartPoint(0.5f, 2f, 2f, 2.5f, 3f), 1e-6);
    }

    @Test
    void followBandBoundaries() {
        // character.cpp:1799-1801 @ f4bec41: < 0.33 small, < 0.66 medium, else large.
        assertEquals("small", SwingTimingRules.followBand(0f));
        assertEquals("small", SwingTimingRules.followBand(0.32f));
        assertEquals("medium", SwingTimingRules.followBand(0.33f));
        assertEquals("medium", SwingTimingRules.followBand(0.65f));
        assertEquals("large", SwingTimingRules.followBand(0.66f));
        assertEquals("large", SwingTimingRules.followBand(1f));
    }

    // Window for the scaled-clock drive: segment starts at anim 0,
    // min attack 1, max attack 3, hit key 3.5. Weapon speed scales
    // the clip clock (character.cpp:1324 weapSpeed, :1717 playback),
    // so anim time = wall time * speed.
    private static float[] driveScaled(float speed, float releaseWall) {
        SwingTimingRules swing = new SwingTimingRules();
        float strength = -1f;
        float hitWall = -1f;
        for (float wall = 0f; wall <= 8f; wall += 0.25f) {
            float anim = wall * speed;
            Step step = swing.tick(new Input(wall < releaseWall, true, false, false,
                anim, 1f, 3f, 0.5f, anim >= 3.5f, anim >= 3.5f, false));
            if (wall == 0f) {
                assertTrue(step.startedWindup());
            }
            if (step.released()) {
                strength = step.strength();
            }
            if (step.hitMoment()) {
                hitWall = wall;
                break;
            }
        }
        return new float[] {strength, hitWall};
    }

    @Test
    void weaponSpeedScalesWindupAndHitClock() {
        // Speed 2, release at wall 1.0 (anim 2.0): strength
        // (2 - 1) / (3 - 1) = 0.5; hit key anim 3.5 at wall 1.75.
        float[] fast = driveScaled(2f, 1f);
        assertEquals(0.5f, fast[0], 1e-6);
        assertEquals(1.75f, fast[1], 1e-6);
        // Speed 1, release at wall 2.0 (anim 2.0): same strength,
        // hit key at wall 3.5.
        float[] plain = driveScaled(1f, 2f);
        assertEquals(0.5f, plain[0], 1e-6);
        assertEquals(3.5f, plain[1], 1e-6);
        // Speed 0.5, release at wall 1.0 (anim 0.5, before min attack
        // at 1): strength clamps to 0; hit key at wall 7.0.
        float[] slow = driveScaled(0.5f, 1f);
        assertEquals(0f, slow[0], 1e-6);
        assertEquals(7f, slow[1], 1e-6);
    }

    @Test
    void creatureHitWaitsForHitKeyAtFallbackStrength() {
        // Random attack groups release on the start tick at the
        // fallback strength, but the hit still waits for the hit
        // key (character.cpp:1088-1112, :1725-1758 @ f4bec41).
        SwingTimingRules swing = new SwingTimingRules();
        Step start = swing.tick(new Input(true, true, false, true, 0f, 1f, 2f, 0.5f,
            false, false, false));
        assertTrue(start.released());
        assertTrue(start.followStarted());
        assertFalse(start.hitMoment());
        assertEquals(0.6f, start.strength(), 1e-6);
        Step before = swing.tick(new Input(true, true, false, true, 2f, 1f, 2f, 0.5f,
            false, false, false));
        assertFalse(before.hitMoment());
        Step hit = swing.tick(new Input(true, true, false, true, 2.5f, 1f, 2f, 0.5f,
            true, false, false));
        assertTrue(hit.hitMoment());
        assertEquals(0.6f, hit.strength(), 1e-6);
    }
}

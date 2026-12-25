package io.github.jvmmw.actor;

import io.github.jvmmw.esm.SwimRules;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * WaterCurrentRules: seam only — upstream defines no water current
 * (movementsolver.cpp:161-166 swim velocity is the rotated actor
 * movement; physicssystem.cpp:662-668,889-895 carries the scalar
 * water level; loadcell.hpp:103-107,133-134 and loadregn.hpp:21-58
 * hold no velocity field @ f4bec41). Zero current must therefore
 * reproduce today's swim velocity and displacement exactly, and
 * the surface clamp (movementsolver.cpp:208-214) must still turn
 * a composed rising velocity back at the swim level.
 */
class WaterCurrentRulesTest {

    // Zero current: today's velocity, bit-exact on every axis.
    @Test
    void zeroCurrentIsExactlyTodaysVelocity() {
        WaterCurrentRules.Velocity v = WaterCurrentRules.composeVelocity(
            true, 12.5f, -3f, 40f, 0f, 0f, 0f);
        assertEquals(12.5f, v.x(), 0f);
        assertEquals(-3f, v.y(), 0f);
        assertEquals(40f, v.z(), 0f);

        WaterCurrentRules.Velocity idle = WaterCurrentRules.composeVelocity(
            true, new WaterCurrentRules.Velocity(0f, 0f, 0f), WaterCurrentRules.Current.ZERO);
        assertEquals(0f, idle.x(), 0f);
        assertEquals(0f, idle.y(), 0f);
        assertEquals(0f, idle.z(), 0f);
    }

    // Zero current: today's per-frame displacement unchanged at any dt.
    @Test
    void zeroCurrentLeavesDisplacementUnchanged() {
        WaterCurrentRules.Displacement d = WaterCurrentRules.withCurrentDisplacement(
            true, 5f, -1.25f, 7.5f, 0f, 0f, 0f, 0.016f);
        assertEquals(5f, d.dx(), 0f);
        assertEquals(-1.25f, d.dy(), 0f);
        assertEquals(7.5f, d.dz(), 0f);

        WaterCurrentRules.Displacement viaRecord = WaterCurrentRules.withCurrentDisplacement(
            true, new WaterCurrentRules.Displacement(5f, -1.25f, 7.5f),
            WaterCurrentRules.Current.ZERO, 0.5f);
        assertEquals(d, viaRecord);
    }

    // An opposing current subtracts from the swim speed on that axis.
    @Test
    void opposingCurrentSlowsSwimmer() {
        WaterCurrentRules.Velocity v = WaterCurrentRules.composeVelocity(
            true, 100f, 0f, 0f, -30f, 0f, 0f);
        assertEquals(70f, v.x(), 1e-6f);

        // Stronger than the swimmer: pushed backwards overall.
        WaterCurrentRules.Velocity swept = WaterCurrentRules.composeVelocity(
            true, 20f, 0f, 0f, -50f, 0f, 0f);
        assertEquals(-30f, swept.x(), 1e-6f);

        // Displacement shape: swim 100 u/s for 0.5 s against -30 u/s.
        WaterCurrentRules.Displacement d = WaterCurrentRules.withCurrentDisplacement(
            true, 50f, 0f, 0f, -30f, 0f, 0f, 0.5f);
        assertEquals(35f, d.dx(), 1e-6f);
    }

    // A following current adds; a cross current turns without slowing.
    @Test
    void followingAndCrossCurrentsCompose() {
        WaterCurrentRules.Velocity v = WaterCurrentRules.composeVelocity(
            true, 100f, 0f, 0f, 25f, 4f, -10f);
        assertEquals(125f, v.x(), 1e-6f);
        assertEquals(4f, v.y(), 1e-6f);
        assertEquals(-10f, v.z(), 1e-6f);
    }

    // Idle swimmer drifts at the current (the seam's definition).
    @Test
    void idleSwimmerDriftsWithCurrent() {
        WaterCurrentRules.Velocity v = WaterCurrentRules.composeVelocity(
            true, 0f, 0f, 0f, 0f, 0f, 12f);
        assertEquals(0f, v.x(), 1e-6f);
        assertEquals(12f, v.z(), 1e-6f);
    }

    // Only swimmers are pushed: wading/land/levitation read unchanged.
    @Test
    void notSwimmingIgnoresCurrent() {
        WaterCurrentRules.Velocity v = WaterCurrentRules.composeVelocity(
            false, 100f, 0f, 0f, -500f, 9f, 9f);
        assertEquals(100f, v.x(), 0f);
        assertEquals(0f, v.y(), 0f);
        assertEquals(0f, v.z(), 0f);

        WaterCurrentRules.Displacement d = WaterCurrentRules.withCurrentDisplacement(
            false, 50f, 0f, 0f, -500f, 9f, 9f, 0.5f);
        assertEquals(50f, d.dx(), 0f);
        assertEquals(0f, d.dy(), 0f);
        assertEquals(0f, d.dz(), 0f);
    }

    // Frame-rate independence: two half steps equal one full step.
    @Test
    void displacementPushIsFrameRateIndependent() {
        WaterCurrentRules.Displacement whole = WaterCurrentRules.withCurrentDisplacement(
            true, 0f, 0f, 0f, 64f, -8f, 32f, 0.5f);
        WaterCurrentRules.Displacement half1 = WaterCurrentRules.withCurrentDisplacement(
            true, 0f, 0f, 0f, 64f, -8f, 32f, 0.25f);
        WaterCurrentRules.Displacement half2 = WaterCurrentRules.withCurrentDisplacement(
            true, half1.dx(), half1.dy(), half1.dz(), 64f, -8f, 32f, 0.25f);
        assertEquals(whole.dx(), half2.dx(), 1e-6f);
        assertEquals(whole.dy(), half2.dy(), 1e-6f);
        assertEquals(whole.dz(), half2.dz(), 1e-6f);
        assertEquals(32f, whole.dx(), 1e-6f);
        assertEquals(-4f, whole.dy(), 1e-6f);
        assertEquals(16f, whole.dz(), 1e-6f);
    }

    // Non-positive or non-finite dt never moves the displacement.
    @Test
    void badDtIsNoOp() {
        for (float dt : new float[] {0f, -0.5f, Float.NaN, Float.POSITIVE_INFINITY}) {
            WaterCurrentRules.Displacement d = WaterCurrentRules.withCurrentDisplacement(
                true, 5f, 1f, 2f, 100f, 100f, 100f, dt);
            assertEquals(5f, d.dx(), 0f);
            assertEquals(1f, d.dy(), 0f);
            assertEquals(2f, d.dz(), 0f);
        }
    }

    // A non-finite current axis reads as zero; the other axes still compose.
    @Test
    void nonFiniteCurrentAxisZeroedPerAxis() {
        WaterCurrentRules.Current c = WaterCurrentRules.Current.of(Float.NaN, 3f, Float.POSITIVE_INFINITY);
        assertEquals(0f, c.x(), 0f);
        assertEquals(3f, c.y(), 0f);
        assertEquals(0f, c.z(), 0f);

        WaterCurrentRules.Velocity v = WaterCurrentRules.composeVelocity(
            true, 10f, 10f, 10f, Float.NaN, 5f, Float.NEGATIVE_INFINITY);
        assertEquals(10f, v.x(), 0f);
        assertEquals(15f, v.y(), 1e-6f);
        assertEquals(10f, v.z(), 0f);

        // A null sampled current is the zero current.
        WaterCurrentRules.Velocity fromNull = WaterCurrentRules.composeVelocity(
            true, new WaterCurrentRules.Velocity(1f, 2f, 3f), null);
        assertEquals(new WaterCurrentRules.Velocity(1f, 2f, 3f), fromNull);
    }

    // movementsolver.cpp:208-214 via SwimRules.clampNextFeetZ: composing a
    // rising current before the clamp still pins the next feet z at the
    // swim level, exactly as today's pitch-up does.
    @Test
    void risingCurrentStillClampedAtSwimLevel() {
        float swimLevel = SwimRules.swimLevelFeet(100f, 30f); // 100 - 60*0.9 = 46
        float curFeet = swimLevel - 10f;
        float dt = 0.5f;
        WaterCurrentRules.Displacement d = WaterCurrentRules.withCurrentDisplacement(
            true, 0f, 4f, 0f, 0f, 50f, 0f, dt); // dy = 4 + 25 = 29 this step
        float next = SwimRules.clampNextFeetZ(curFeet, curFeet + d.dy(), swimLevel, false);
        assertEquals(swimLevel, next, 1e-6f);
        // ...while the same current below the level moves freely.
        float deepNext = SwimRules.clampNextFeetZ(curFeet - 100f, curFeet - 100f + d.dy(), swimLevel, false);
        assertEquals(curFeet - 100f + 29f, deepNext, 1e-6f);
    }
}

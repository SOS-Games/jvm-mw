package io.github.jvmmw.actor;

import io.github.jvmmw.esm.MagicRules;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** StuntedMagickaDuration: constant and timed stunting over the effect list, and one-hour magicka restore. */
class StuntedMagickaDurationTest {

    private static EffectInstance effect(int effectId, float durationTotal, float timeLeft) {
        EffectInstance instance = new EffectInstance();
        instance.effectId = effectId;
        instance.durationTotal = durationTotal;
        instance.timeLeft = timeLeft;
        return instance;
    }

    private static EffectInstance stunted(float durationTotal, float timeLeft) {
        return effect(MagicRules.EFFECT_STUNTED_MAGICKA, durationTotal, timeLeft);
    }

    // actors.cpp:147-163 @ f4bec41: a -1 duration returns -1 at once,
    // even when a stunted effect with a larger timeLeft came first.
    @Test
    void constantDurationShortCircuits() {
        assertEquals(-1f, StuntedMagickaDuration.stuntedDuration(List.of(
                stunted(7200f, 5000f), stunted(-1f, -1f))));
        assertEquals(-1f, StuntedMagickaDuration.stuntedDuration(List.of(
                stunted(-1f, -1f), stunted(7200f, 5000f))));
    }

    // actors.cpp:158 @ f4bec41: remainingTime = max(remainingTime, mTimeLeft), starting at 0.
    @Test
    void maxTimeLeftWins() {
        assertEquals(300f, StuntedMagickaDuration.stuntedDuration(List.of(
                stunted(3600f, 120f), stunted(3600f, 45f), stunted(3600f, 300f))));
        assertEquals(120f, StuntedMagickaDuration.stuntedDuration(List.of(
                effect(MagicRules.EFFECT_FIRE_SHIELD, -1f, 9999f), stunted(3600f, 120f))));
    }

    // actors.cpp:149,162 @ f4bec41: no stunted effect leaves remainingTime at 0.
    @Test
    void noStuntedEffectIsZero() {
        assertEquals(0f, StuntedMagickaDuration.stuntedDuration(List.of()));
        assertEquals(0f, StuntedMagickaDuration.stuntedDuration(null));
        assertEquals(0f, StuntedMagickaDuration.stuntedDuration(List.of(
                effect(MagicRules.EFFECT_FIRE_SHIELD, 3600f, 120f))));
    }

    // actors.cpp:860-879 @ f4bec41 (hours = 1): no stunting leaves restoreHours = 1.
    @Test
    void restoreHoursUnstuntedIsOne() {
        assertEquals(1.0, StuntedMagickaDuration.magickaRestoreHours(0f, -1f, 30.0), 0.0);
        assertEquals(1.0, StuntedMagickaDuration.magickaRestoreHours(-5f, 3600f, 30.0), 0.0);
        assertEquals(1.0, StuntedMagickaDuration.magickaRestoreHours(10f, 0f, 30.0), 0.0);
    }

    // actors.cpp:877-878 @ f4bec41: a constant (-1) stunted effect zeroes the hour.
    @Test
    void restoreHoursConstantIsZero() {
        assertEquals(0.0, StuntedMagickaDuration.magickaRestoreHours(10f, -1f, 30.0), 0.0);
    }

    // actors.cpp:875 @ f4bec41: max(0, 1 - 1800 * 30 / 3600) = max(0, 1 - 15) = 0.
    @Test
    void restoreHoursLongDurationClampsToZero() {
        assertEquals(0.0, StuntedMagickaDuration.magickaRestoreHours(10f, 1800f, 30.0), 0.0);
    }

    // actors.cpp:875 @ f4bec41: 1 - 360 * 1 / 3600 = 1 - 0.1 = 0.9.
    @Test
    void restoreHoursPartial() {
        assertEquals(0.9, StuntedMagickaDuration.magickaRestoreHours(10f, 360f, 1.0), 1e-9);
    }

    // actors.cpp:875 @ f4bec41: 1 - 1800 * 1 / 3600 = 1 - 0.5 = 0.5.
    @Test
    void restoreHoursHalf() {
        assertEquals(0.5, StuntedMagickaDuration.magickaRestoreHours(10f, 1800f, 1.0), 1e-9);
    }

    // actors.cpp:871-873 @ f4bec41: timeScale 0 remaps to 1, so 1 - 360 * 1 / 3600 = 0.9.
    @Test
    void restoreHoursZeroTimeScaleIsOne() {
        assertEquals(0.9, StuntedMagickaDuration.magickaRestoreHours(10f, 360f, 0.0), 1e-9);
    }
}

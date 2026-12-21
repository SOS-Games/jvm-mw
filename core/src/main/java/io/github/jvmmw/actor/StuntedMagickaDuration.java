package io.github.jvmmw.actor;

import io.github.jvmmw.esm.MagicRules;

import java.util.List;

/**
 * Stunted Magicka rest gates: the remaining stunted duration over an
 * actor's active effects and the magicka restore hours for one rest
 * hour under stunting. Pure headless statics; the caller supplies the
 * aggregated stunted magnitude and the live time scale.
 */
public final class StuntedMagickaDuration {

    private StuntedMagickaDuration() {
    }

    // OpenMW apps/openmw/mwmechanics/actors.cpp:147-163 @ f4bec41
    public static float stuntedDuration(List<EffectInstance> effects) {
        if (effects == null || effects.isEmpty()) {
            return 0f;
        }
        float remainingTime = 0f;
        for (EffectInstance effect : effects) {
            if (effect == null) {
                continue;
            }
            if (effect.effectId == MagicRules.EFFECT_STUNTED_MAGICKA) {
                if (effect.durationTotal == -1f) {
                    return -1f;
                }
                remainingTime = Math.max(remainingTime, effect.timeLeft);
            }
        }
        return remainingTime;
    }

    /** Bulk form for a multi-hour rest: hours - remaining*ts/3600, floored at 0. */
    public static double magickaRestoreHoursBulk(float stuntedMagnitude, float durationSeconds,
                                                 double timeScale, double hours) {
        if (stuntedMagnitude <= 0) {
            return hours;
        }
        if (durationSeconds > 0) {
            double ts = timeScale == 0.0 ? 1 : timeScale;
            return Math.max(0.0, hours - durationSeconds * ts / 3600.0);
        }
        if (durationSeconds == -1f) {
            return 0;
        }
        return hours;
    }

    // OpenMW apps/openmw/mwmechanics/actors.cpp:860-879 @ f4bec41
    public static double magickaRestoreHours(float stuntedMagnitude, float durationSeconds, double timeScale) {
        double restoreHours = 1.0;
        boolean stunted = stuntedMagnitude > 0;
        if (stunted) {
            if (durationSeconds > 0) {
                double ts = timeScale;
                if (ts == 0.0) {
                    ts = 1;
                }
                restoreHours = Math.max(0.0, 1.0 - durationSeconds * ts / 3600.0);
            } else if (durationSeconds == -1f) {
                restoreHours = 0;
            }
        }
        return restoreHours;
    }
}

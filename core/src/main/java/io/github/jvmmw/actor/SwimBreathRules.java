package io.github.jvmmw.actor;

import io.github.jvmmw.esm.SwimRules;

/**
 * Player swim vertical intent and breath/drowning rules, pure and
 * headless. Breath follows OpenMW actors.cpp:963-1024
 * (updateDrowning @ f4bec41): the pool drains only while submerged
 * (world isSubmerged, the head point; actors.cpp:987) without Water
 * Breathing, clamps at zero, and suffocation damage runs at
 * fSuffocationDamage per second once the pool reads zero
 * (actors.cpp:995-1009); otherwise it refills instantly to
 * fHoldBreathTime (actors.cpp:1022-1023). The -1 sentinel starts at
 * the full pool (actors.cpp:974-975). Vertical intent follows
 * character.cpp:2197-2203 and :2006-2007 @ f4bec41 (jump zeroes and
 * sneak stance suppressed while in water) plus look-pitch swim
 * through {@link SwimRules#pitchVertical} (movementsolver.cpp:
 * 161-165 @ f4bec41).
 *
 * <p>The integrator feeds the head-underwater flag
 * (io.github.jvmmw.esm.WaterRules#isSubmerged over the loaded cell
 * level), the frame dt, and live GMST values; it applies
 * {@link BreathTick#drownDamage} to ActorVitals and the vertical
 * intent as the dy displacement fed to BulletWorld.move.</p>
 */
public final class SwimBreathRules {
    /** GMST fHoldBreathTime vanilla 20s (defaultgmsts.cpp:1734 @ f4bec41). */
    public static final float DEFAULT_HOLD_BREATH_TIME = StatsWatcher.F_HOLD_BREATH_TIME;

    /** GMST fSuffocationDamage vanilla 3/s (defaultgmsts.cpp:1817 @ f4bec41). */
    public static final float DEFAULT_SUFFOCATION_DAMAGE = 3f;

    private SwimBreathRules() {
    }

    /** One breath tick out: pool left, damage this tick, and the two state flags. */
    public record BreathTick(float breathRemaining, float drownDamage, boolean submerged, boolean drowning) {
    }

    /** Vanilla-GMST breath tick (actors.cpp:963-1024 @ f4bec41). */
    public static BreathTick tickBreath(float breathRemaining, boolean headUnderwater,
                                        boolean waterBreathing, float dt) {
        return tickBreath(breathRemaining, headUnderwater, waterBreathing, dt,
            DEFAULT_HOLD_BREATH_TIME, DEFAULT_SUFFOCATION_DAMAGE);
    }

    /**
     * Breath tick with live GMST values (actors.cpp:969-973 reads
     * fHoldBreathTime and :1006-1007 reads fSuffocationDamage @
     * f4bec41). A negative pool is the -1 init sentinel and starts
     * full. The crossing frame clamps to zero and already pays the
     * full tick of damage, as upstream's timeLeft==0 test does
     * (actors.cpp:995-1003). Non-positive dt never moves the pool;
     * a non-finite hold time falls back to vanilla. Damage is the
     * raw GMST product; ActorVitals.damage drops non-positive
     * amounts.
     */
    public static BreathTick tickBreath(float breathRemaining, boolean headUnderwater,
                                        boolean waterBreathing, float dt,
                                        float holdBreathTime, float suffocationDamage) {
        float hold = Float.isFinite(holdBreathTime) ? holdBreathTime : DEFAULT_HOLD_BREATH_TIME;
        float remaining = breathRemaining < 0f || !Float.isFinite(breathRemaining)
            ? hold : breathRemaining;
        boolean submerged = headUnderwater && !waterBreathing;
        if (!submerged) {
            return new BreathTick(hold, 0f, false, false);
        }
        float step = dt > 0f && Float.isFinite(dt) ? dt : 0f;
        float left = Math.max(0f, remaining - step);
        boolean drowning = left == 0f;
        float damage = drowning && Float.isFinite(suffocationDamage)
            ? suffocationDamage * step : 0f;
        return new BreathTick(left, damage, true, drowning);
    }

    /**
     * Vertical swim velocity in units per second, positive rising
     * (TES +z, GL +y here): forward swim speed times sin(look pitch)
     * while swimming (movementsolver.cpp:161-165 @ f4bec41 via
     * {@link SwimRules#pitchVertical}). Jump and sneak carry no
     * vertical term underwater (character.cpp:2197-2202 zeroes the
     * jump vector in water; :2006-2007 suppresses the sneak stance
     * in water), so neither key appears here. Idle or not swimming
     * reads zero; sinking is pitching down while moving, never a
     * key.
     */
    public static float verticalIntent(boolean swimming, float forwardSpeed, float pitchRad) {
        return swimming ? SwimRules.pitchVertical(forwardSpeed, pitchRad) : 0f;
    }
}

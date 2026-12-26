package io.github.jvmmw.actor;

import io.github.jvmmw.esm.CombatRules;

/**
 * Pure melee swing timing: when a swing starts, when holding charges
 * it, when the hit lands, and when the next swing may start. One
 * instance per swinger; the caller ticks it once per frame with the
 * held input, whether the controller may start, and the weapon
 * animation clock plus its text keys, then acts on the events in
 * {@link Step}. No dice, animation, or world access here: rolls are
 * handed in as {@link Input#fallbackRoll}.
 *
 * <p>Upstream (@ f4bec41) really is hold-to-charge for bipedal
 * weapon animations. The player Use action is a held level
 * (files/data/scripts/omw/input/actionbindings.lua:86-90) copied to
 * the attacking flag while held (actors.cpp:386); CharacterController
 * starts AttackWindUp only from WeaponEquipped with no hit state
 * (character.cpp:1521-1528, :1704-1718) playing
 * {@code <type> start} to {@code <type> max attack}. Releasing the
 * flag moves to AttackRelease and prepares the hit
 * (character.cpp:1725-1755 @ f4bec41): strength is the clamped
 * wind-up fraction between the min and max attack text keys
 * (character.cpp:1240-1246), falling back to a roll when there is
 * no reading (character.cpp:1236-1243, :1255-1257). Damage applies
 * later, at the {@code <type> hit} text key, once only
 * (character.cpp:1088-1112 @ f4bec41). NPCs hold synthetically:
 * AiCombat keeps the flag set until the sampled wind-up crosses
 * its rolled strength (aicombat.cpp:686-695 @ f4bec41), which
 * {@link #npcHold} delegates to
 * {@link CombatRules#attackWindUpContinues}. Random attack
 * animations (attack1-3, character.cpp:2903-2907 @ f4bec41) never
 * wind up: they release the same frame they start
 * (character.cpp:1725-1727, :1757-1758 @ f4bec41).
 */
public final class SwingTimingRules {

    /**
     * Swing phases in upstream order, mirroring UpperBodyState
     * (character.hpp:107-117 @ f4bec41) minus the equip states this
     * machine never enters.
     */
    public enum Phase {
        /** WeaponEquipped: a held input may start the next wind-up. */
        READY,
        /** AttackWindUp: held; the wind-up animation segment plays. */
        WINDUP,
        /** AttackRelease: released and armed; plays max attack to hit. */
        RELEASE,
        /** AttackEnd: follow-through after the hit segment. */
        FOLLOW
    }

    /** Everything one frame of timing needs, sampled by the caller. */
    public record Input(
            /** Attacking flag level: player Use held, or the NPC hold verdict. */
            boolean held,
            /** Start gate open: no hit state and upper body equipped. */
            boolean readyToStart,
            /** Weapon-type change or forced reset interrupts this swing. */
            boolean cancelAttack,
            /** Random attack animation group (attack1-3): no wind-up. */
            boolean randomAnim,
            /** Current time in the weapon animation group, -1 if none. */
            float animTime,
            /** {@code <type> min attack} text-key time, -1 if missing. */
            float minAttackTime,
            /** {@code <type> max attack} text-key time, -1 if missing. */
            float maxAttackTime,
            /** Closed-probability roll in [0,1] for the no-reading fallback. */
            float fallbackRoll,
            /** The hit text key was crossed this frame. */
            boolean hitKeyReached,
            /** Release segment ended, so the follow-through may start. */
            boolean followReady,
            /** Follow-through segment ended, so the swing is done. */
            boolean followFinished) {
    }

    /**
     * One tick's outcome. {@code strength} is the sampled swing
     * strength once released (-1 before release or after a cancel,
     * mirroring mAttackStrength at character.cpp:1527 @ f4bec41);
     * it persists after the swing finishes until the next start.
     */
    public record Step(
            Phase phase,
            boolean startedWindup,
            boolean released,
            boolean hitMoment,
            boolean followStarted,
            boolean finished,
            boolean cancelled,
            float strength,
            boolean readyToHit) {
    }

    private Phase phase = Phase.READY;
    private float strength = -1f;
    private boolean readyToHit;

    /** Current phase, for the caller's start and prepare gates. */
    public Phase phase() {
        return phase;
    }

    /** Sampled strength of the current or last swing, -1 before release. */
    public float strength() {
        return strength;
    }

    /** A release armed the hit and its text key has not consumed it yet. */
    public boolean readyToHit() {
        return readyToHit;
    }

    /**
     * Wind-up fraction (currentTime - min) / (max - min) clamped to
     * [0,1] (character.cpp:1245-1246 @ f4bec41); -1 when there is no
     * reading: no wind-up animation, a missing min key, or an empty
     * window (character.cpp:1236-1243 @ f4bec41).
     */
    public static float windUpStrength(float animTime, float minAttackTime, float maxAttackTime,
                                       boolean hasWindUp) {
        if (!hasWindUp || !Float.isFinite(animTime) || !Float.isFinite(minAttackTime)
                || !Float.isFinite(maxAttackTime) || minAttackTime == -1f
                || !(minAttackTime < maxAttackTime)) {
            return -1f;
        }
        float fraction = (animTime - minAttackTime) / (maxAttackTime - minAttackTime);
        return Math.max(0f, Math.min(1f, fraction));
    }

    /** Wind-up fraction assuming a wind-up animation exists. */
    public static float windUpStrength(float animTime, float minAttackTime, float maxAttackTime) {
        return windUpStrength(animTime, minAttackTime, maxAttackTime, true);
    }

    /**
     * No-reading fallback at prepareHit: min(1, 0.1 + roll)
     * (character.cpp:1256-1257 @ f4bec41), roll a closed probability
     * in [0,1] (rng.cpp:49-52 @ f4bec41). Out-of-range rolls clamp.
     */
    public static float fallbackStrength(float fallbackRoll) {
        float roll = Float.isFinite(fallbackRoll) ? Math.max(0f, Math.min(1f, fallbackRoll)) : 0f;
        return Math.min(1f, 0.1f + roll);
    }

    /** Release strength: the wind-up sample, or the fallback when it reads -1. */
    public static float releaseStrength(float animTime, float minAttackTime, float maxAttackTime,
                                        boolean hasWindUp, float fallbackRoll) {
        float sampled = windUpStrength(animTime, minAttackTime, maxAttackTime, hasWindUp);
        return sampled == -1f ? fallbackStrength(fallbackRoll) : sampled;
    }

    /**
     * NPC hold verdict for one AI tick: keep attacking while the
     * sampled wind-up is below the rolled strength target
     * (aicombat.cpp:686-695 @ f4bec41), delegating the comparison to
     * {@link CombatRules#attackWindUpContinues}. A -1 sample (random
     * animation or missing keys) ends the hold at once.
     */
    public static boolean npcHold(boolean readyToPrepareAttack, float animTime,
                                  float minAttackTime, float maxAttackTime, boolean hasWindUp,
                                  float strengthTarget) {
        float sampled = windUpStrength(animTime, minAttackTime, maxAttackTime, hasWindUp);
        return CombatRules.attackWindUpContinues(readyToPrepareAttack, sampled, strengthTarget);
    }

    /**
     * Release-segment entry offset (character.cpp:1772-1782 @ f4bec41):
     * {@code 1 - strength}, scaled by the min-hit window when the keys
     * sit between max attack and hit:
     * {@code (minHit - max) / (hit - max)}. The caller resumes the
     * release clip at {@code max + startPoint * (hit - max)}; a
     * full-strength swing enters at the hit key itself.
     */
    public static float releaseStartPoint(float strength, float minAttackTime, float maxAttackTime,
                                          float minHitTime, float hitTime) {
        float clamped = Float.isFinite(strength) ? Math.max(0f, Math.min(1f, strength)) : 0f;
        float startPoint = 1f - clamped;
        if (minAttackTime != -1f && minAttackTime < maxAttackTime
                && maxAttackTime <= minHitTime && minHitTime < hitTime) {
            startPoint *= (minHitTime - maxAttackTime) / (hitTime - maxAttackTime);
        }
        return Math.max(0f, Math.min(1f, startPoint));
    }

    /**
     * Follow-through band name (character.cpp:1799-1803 @ f4bec41):
     * small below 0.33, medium below 0.66, otherwise large.
     */
    public static String followBand(float strength) {
        return strength < 0.33f ? "small" : strength < 0.66f ? "medium" : "large";
    }

    /**
     * readyToStartAttack gate (character.cpp:3000-3006 @ f4bec41):
     * no hit state beyond block, and the upper body is exactly
     * WeaponEquipped.
     */
    public static boolean readyToStartAttack(boolean hitStateNoneOrBlock, Phase phase) {
        return hitStateNoneOrBlock && phase == Phase.READY;
    }

    /**
     * readyToPrepareAttack gate (character.cpp:2994-2998 @ f4bec41):
     * no hit state beyond block, and the upper body is at most
     * WeaponEquipped. Within swing phases only READY qualifies.
     */
    public static boolean readyToPrepareAttack(boolean hitStateNoneOrBlock, Phase phase) {
        return hitStateNoneOrBlock && phase == Phase.READY;
    }

    /**
     * Interrupt the live swing without a hit: a weapon-type change
     * mid-attack forces WeaponEquipped and clears the attacking
     * flag (character.cpp:1364-1376 @ f4bec41), as does a forced
     * state update (character.cpp:2759-2765 @ f4bec41). Returns
     * true when a swing was actually interrupted.
     */
    public boolean cancel() {
        boolean wasLive = phase != Phase.READY;
        phase = Phase.READY;
        strength = -1f;
        readyToHit = false;
        return wasLive;
    }

    /**
     * Advance one frame in upstream update order: start gate, then
     * release, then the hit key, then follow-through, then finish
     * (character.cpp:1521-1528, :1725-1755, :1088-1112,
     * :1761-1812, :1821-1856 @ f4bec41). A held input is
     * level-triggered: it starts the wind-up on the first frame the
     * gate is open, and again on the frame after a finish while
     * still held. Releasing before the min-attack key is a weak
     * swing at strength 0 (the clamp at character.cpp:1245-1246),
     * not a cancel; only {@link #cancel} or a cancel input drops a
     * swing before its hit key.
     */
    public Step tick(Input in) {
        boolean startedWindup = false;
        boolean released = false;
        boolean hitMoment = false;
        boolean followStarted = false;
        boolean finished = false;

        if (in.cancelAttack()) {
            boolean cancelled = cancel();
            return new Step(phase, false, false, false, false, false, cancelled, strength, readyToHit);
        }

        // Start: held while equipped and unhit (character.cpp:1524-1528).
        if (phase == Phase.READY && in.held() && in.readyToStart()) {
            phase = Phase.WINDUP;
            strength = -1f;
            readyToHit = false;
            startedWindup = true;
        }

        // Release: the flag dropped, or a random animation that never
        // holds (character.cpp:1725-1727). Sampling the strength and
        // arming the hit is prepareHit (character.cpp:1750-1755).
        if (phase == Phase.WINDUP && (in.randomAnim() || !in.held())) {
            strength = releaseStrength(in.animTime(), in.minAttackTime(), in.maxAttackTime(),
                !in.randomAnim(), in.fallbackRoll());
            readyToHit = true;
            released = true;
            if (in.randomAnim()) {
                // Random animations skip the release segment straight
                // to AttackEnd (character.cpp:1757-1758).
                phase = Phase.FOLLOW;
                followStarted = true;
            } else {
                phase = Phase.RELEASE;
            }
        }

        // Hit key: damage applies once, on the armed swing only
        // (character.cpp:1108-1112). Checked before the follow
        // transition disarms, so a same-frame hit key still lands.
        if (in.hitKeyReached() && readyToHit) {
            readyToHit = false;
            hitMoment = true;
        }

        // Follow-through: the release segment ended (not playing, or
        // past max attack at complete); the hit disarms here
        // (character.cpp:1791-1812).
        if (phase == Phase.RELEASE && in.followReady()) {
            phase = Phase.FOLLOW;
            readyToHit = false;
            followStarted = true;
        }

        // Finish: AttackEnd completed, back to WeaponEquipped
        // (character.cpp:1821-1856). A still-held input restarts on
        // the next tick, since the start gate above already passed.
        if (phase == Phase.FOLLOW && in.followFinished()) {
            phase = Phase.READY;
            finished = true;
        }

        return new Step(phase, startedWindup, released, hitMoment, followStarted, finished,
            false, strength, readyToHit);
    }
}

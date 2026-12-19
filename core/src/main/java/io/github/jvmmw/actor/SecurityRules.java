package io.github.jvmmw.actor;

/**
 * Lockpick and trap-probe rolls for the Security skill. Pure
 * value-in/value-out port of OpenMW security.cpp @ f4bec41: the
 * 0..99 roll arrives as a parameter and the lockpick/probe charge
 * decrement, lock unlock, trap clearing, skill-use credit, crime
 * callback and message/sound playback come back as data in
 * {@link Attempt} for the caller to apply.
 */
public final class SecurityRules {
    /** GMST fPickLockMult (Morrowind.esm FLTV, security.cpp:45-53 @ f4bec41). */
    public static final float PICK_LOCK_MULT = -1f;
    /** GMST fTrapCostMult (Morrowind.esm FLTV, security.cpp:95-102 @ f4bec41). */
    public static final float TRAP_COST_MULT = 0f;

    /**
     * Outcome of one pick/probe attempt. {@code attempted} is false only on
     * the OpenMW early returns (security.cpp:34-39, :82-87 @ f4bec41), where
     * the message/sound out-params stay untouched (null here) and the tool
     * charge is unchanged. Otherwise {@code usesAfter} is uses - 1 (the
     * {@code setCharge(--uses)} at security.cpp:74, :125 @ f4bec41, spent on
     * impossible, failed and successful attempts alike) and the caller
     * removes the tool when it reaches 0.
     */
    public record Attempt(boolean attempted, boolean success, boolean impossible,
                          int usesAfter, String message, String sound) {
    }

    private SecurityRules() {
    }

    // OpenMW security.cpp:51-53 @ f4bec41.
    public static float pickLockChanceX(float agility, float luck, float securitySkill,
                                        float pickQuality, float fatigueTerm, int lockStrength) {
        float x = 0.2f * agility + 0.1f * luck + securitySkill;
        x *= pickQuality * fatigueTerm;
        x += PICK_LOCK_MULT * lockStrength;
        return x;
    }

    // OpenMW security.cpp:101-103 @ f4bec41.
    public static float probeTrapChanceX(float agility, float luck, float securitySkill,
                                         float probeQuality, float fatigueTerm, int trapSpellPoints) {
        float x = 0.2f * agility + 0.1f * luck + securitySkill;
        x += TRAP_COST_MULT * trapSpellPoints;
        x *= probeQuality * fatigueTerm;
        return x;
    }

    /**
     * One lockpick attempt. OpenMW security.cpp:29-77 @ f4bec41
     * (Security::pickLock), branch order literal: lock level / tool-tip
     * and zero-uses early returns, chance term, unlockAttempted (caller's
     * {@code attempted} handling), impossible at x &lt;= 0, else roll &lt;= x
     * unlocks. The roll is only consulted when x &gt; 0, exactly as OpenMW
     * only rolls there (security.cpp:62-64 @ f4bec41).
     */
    // OpenMW security.cpp:29-77 @ f4bec41.
    public static Attempt pickLock(int lockLevel, boolean hasToolTip, int uses, float pickQuality,
                                   float agility, float luck, float securitySkill, float fatigueTerm,
                                   int roll0to99) {
        if (lockLevel <= 0 || !hasToolTip) {
            return new Attempt(false, false, false, uses, null, null);
        }
        if (uses == 0) {
            return new Attempt(false, false, false, uses, null, null);
        }

        float x = pickLockChanceX(agility, luck, securitySkill, pickQuality, fatigueTerm, lockLevel);
        int usesAfter = uses - 1;

        if (x <= 0) {
            return new Attempt(true, false, true, usesAfter, "#{sLockImpossible}", "Open Lock Fail");
        }
        if (roll0to99 <= x) {
            return new Attempt(true, true, false, usesAfter, "#{sLockSuccess}", "Open Lock");
        }
        return new Attempt(true, false, false, usesAfter, "#{sLockFail}", "Open Lock Fail");
    }

    /**
     * One trap-probe attempt. OpenMW security.cpp:79-128 @ f4bec41
     * (Security::probeTrap), branch order literal: empty-trap and
     * zero-uses early returns, chance term (trap spell points are the
     * caller's calcSpellCost result, security.cpp:91-93 @ f4bec41),
     * unlockAttempted, impossible at x &lt;= 0, else roll &lt;= x disarms.
     * The roll is only consulted when x &gt; 0 (security.cpp:112-113
     * @ f4bec41).
     */
    // OpenMW security.cpp:79-128 @ f4bec41.
    public static Attempt probeTrap(boolean trapEmpty, int uses, float probeQuality, int trapSpellPoints,
                                    float agility, float luck, float securitySkill, float fatigueTerm,
                                    int roll0to99) {
        if (trapEmpty) {
            return new Attempt(false, false, false, uses, null, null);
        }
        if (uses == 0) {
            return new Attempt(false, false, false, uses, null, null);
        }

        float x = probeTrapChanceX(agility, luck, securitySkill, probeQuality, fatigueTerm, trapSpellPoints);
        int usesAfter = uses - 1;

        if (x <= 0) {
            return new Attempt(true, false, true, usesAfter, "#{sTrapImpossible}", "Disarm Trap Fail");
        }
        if (roll0to99 <= x) {
            return new Attempt(true, true, false, usesAfter, "#{sTrapSuccess}", "Disarm Trap");
        }
        return new Attempt(true, false, false, usesAfter, "#{sTrapFail}", "Disarm Trap Fail");
    }
}

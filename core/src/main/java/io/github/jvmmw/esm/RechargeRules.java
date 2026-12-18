package io.github.jvmmw.esm;

/**
 * Soul-gem recharge pure rules: the gem-spending charge
 * transfer. Ported from mwmechanics/recharge.cpp (the timed
 * tick already lives in MagicRules.rechargedCharge). Rolls
 * arrive as parameters; consuming the gem is the caller's job.
 */
public final class RechargeRules {
    /** Outcome of one gem recharge: success and the new item charge. */
    public record RechargeAttempt(boolean success, float newCharge) {
    }

    private RechargeRules() {
    }

    /**
     * Luck term with its clamp. OpenMW recharge.cpp:49-51
     * @ f4bec41: 0.1 * luck, reset to 1 outside [1, 10].
     */
    public static float luckTerm(float luck) {
        float term = 0.1f * luck;
        if (term < 1 || term > 10) {
            term = 1;
        }
        return term;
    }

    /**
     * Intelligence term with its clamp. OpenMW recharge.cpp:53-58
     * @ f4bec41: 0.2 * intelligence, capped at 20, floored at 1.
     */
    public static float intelligenceTerm(float intelligence) {
        float term = 0.2f * intelligence;
        if (term > 20) {
            term = 20;
        }
        if (term < 1) {
            term = 1;
        }
        return term;
    }

    /** Success chance x of a gem recharge (recharge.cpp:60-61 @ f4bec41). */
    public static float rechargeChanceX(float enchantSkill, float intelligence, float luck, float fatigueTerm) {
        return (enchantSkill + intelligenceTerm(intelligence) + luckTerm(luck)) * fatigueTerm;
    }

    /** Whether a gem may be spent at all (recharge.cpp:41 @ f4bec41). */
    public static boolean canSpendGem(int gemCount) {
        return gemCount != 0;
    }

    /**
     * Whether a soul gem carries a soul (recharge.cpp:66-67,
     * enchanting.cpp:312-316 @ f4bec41): the soul creature's
     * soul value is positive. Java passes the resolved soul
     * value, 0 when the gem holds no soul.
     */
    public static boolean hasSoul(int soulValue) {
        return soulValue > 0;
    }

    /**
     * One gem recharge. OpenMW recharge.cpp:60-76 @ f4bec41
     * (rechargeItem(item, gem)): the roll succeeds strictly
     * under x; restored = soul * (roll / x) is added to the
     * item charge, capped at the maximum. On failure the charge
     * is unchanged. The -1 untouched sentinel must be resolved
     * to the maximum by the caller before this call (OpenMW
     * reads the live cell charge, which creation initializes).
     * The gem is consumed either way in OpenMW (:87-88); that
     * removal, and the Azura's Star re-add, are the caller's job.
     */
    public static RechargeAttempt rechargeFromGem(float currentCharge, float maxCharge, int soulValue,
                                                  float enchantSkill, float intelligence, float luck,
                                                  float fatigueTerm, int roll0to99) {
        float x = rechargeChanceX(enchantSkill, intelligence, luck, fatigueTerm);
        if (roll0to99 < x) {
            float restored = soulValue * (roll0to99 / x);
            float updated = Math.min(currentCharge + restored, maxCharge);
            return new RechargeAttempt(true, updated);
        }
        return new RechargeAttempt(false, currentCharge);
    }
}

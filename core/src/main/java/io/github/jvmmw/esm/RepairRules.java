package io.github.jvmmw.esm;

/**
 * Repair pure rules: the merchant repair price, damaged-item
 * and tool predicates, and the self-repair roll. Ported from
 * mwgui/merchantrepair.cpp and mwmechanics/repair.cpp; rolls
 * and the barter offer arrive as parameters.
 */
public final class RepairRules {
    /** Vanilla GMST fRepairMult (merchantrepair.cpp:70-80 @ f4bec41). */
    public static final float REPAIR_MULT = 1f;
    /** Vanilla GMST fRepairAmountMult (repair.cpp:42-56 @ f4bec41). */
    public static final float REPAIR_AMOUNT_MULT = 3f;

    /** Outcome of one self-repair attempt. */
    public record RepairAttempt(boolean success, int repairedAmount, int newHealth) {
    }

    private RepairRules() {
    }

    /**
     * Whether an item shows in the merchant repair list. OpenMW
     * merchantrepair.cpp:62-67 @ f4bec41: items with item health
     * whose durability is below the maximum (a zero maximum is
     * always skipped).
     */
    public static boolean isDamaged(int maxHealth, int health) {
        return maxHealth > health && maxHealth != 0;
    }

    /**
     * Merchant repair price before the barter offer. OpenMW
     * merchantrepair.cpp:69-83 @ f4bec41: p = max(1, value),
     * r = max(1, (int)(maxHealth / p)), x = (int)(fRepairMult *
     * (int)((maxHealth - health) / r)), floored at 1.
     */
    public static int merchantPrice(int maxHealth, int health, int basePrice) {
        float p = Math.max(1, basePrice);
        float r = Math.max(1, (int) (maxHealth / p));
        int x = (int) ((maxHealth - health) / r);
        x = (int) (REPAIR_MULT * x);
        return Math.max(1, x);
    }

    /** Whether a repair tool still has uses (repair.cpp:31-33 @ f4bec41). */
    public static boolean hasUses(int toolUses) {
        return toolUses > 0;
    }

    /**
     * Tool uses after one attempt, success or fail. OpenMW
     * repair.cpp:31-33 @ f4bec41: uses drop by min(uses, 1).
     */
    public static int usesAfterAttempt(int toolUses) {
        return toolUses - Math.min(toolUses, 1);
    }

    /** Success chance term x of a repair attempt (repair.cpp:50 @ f4bec41). */
    public static float repairChanceX(float strength, float luck, float armorerSkill, float fatigueTerm) {
        return (0.1f * strength + 0.1f * luck + armorerSkill) * fatigueTerm;
    }

    /**
     * One self-repair attempt. OpenMW repair.cpp:50-62
     * @ f4bec41 (MWMechanics::Repair::repair): the roll succeeds
     * at or under x; the amount is max(1, (int)(fRepairAmountMult
     * * toolQuality * roll)) and the health caps at the maximum.
     * The tool use is spent either way (see usesAfterAttempt);
     * playing sounds and messages is the caller's job.
     */
    public static RepairAttempt repairAttempt(int roll0to99, float strength, float luck, float armorerSkill,
                                              float fatigueTerm, float toolQuality, int health, int maxHealth) {
        float x = repairChanceX(strength, luck, armorerSkill, fatigueTerm);
        if (roll0to99 <= x) {
            int y = (int) (REPAIR_AMOUNT_MULT * toolQuality * roll0to99);
            y = Math.max(1, y);
            int repaired = Math.min(health + y, maxHealth);
            return new RepairAttempt(true, y, repaired);
        }
        return new RepairAttempt(false, 0, health);
    }
}

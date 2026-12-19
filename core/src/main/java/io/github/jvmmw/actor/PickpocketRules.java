package io.github.jvmmw.actor;

/**
 * Pickpocket detection rolls. Pure value-in/value-out port of OpenMW
 * pickpocket.cpp @ f4bec41: each side arrives as its modified
 * agility/luck, Sneak skill and fatigue term, and the 0..99 roll
 * arrives as a parameter. Whether the thief was detected is the
 * whole answer; committing the crime and moving the item are the
 * caller's job.
 */
public final class PickpocketRules {
    /** GMST iPickMinChance (Morrowind.esm INTV, pickpocket.cpp:39-43 @ f4bec41). */
    public static final int PICK_MIN_CHANCE = 5;
    /** GMST iPickMaxChance (Morrowind.esm INTV, pickpocket.cpp:44-48 @ f4bec41). */
    public static final int PICK_MAX_CHANCE = 75;
    /** GMST fPickPocketMod (Morrowind.esm FLTV, pickpocket.cpp:66-71 @ f4bec41). */
    public static final float PICK_POCKET_MOD = 0.3f;

    private PickpocketRules() {
    }

    /** Chance modifier with the OpenMW default add of 0 (pickpocket.hpp:23 @ f4bec41). */
    // OpenMW pickpocket.cpp:22-29 @ f4bec41.
    public static float getChanceModifier(float agility, float luck, float sneak, float fatigueTerm) {
        return getChanceModifier(agility, luck, sneak, fatigueTerm, 0f);
    }

    // OpenMW pickpocket.cpp:22-29 @ f4bec41.
    public static float getChanceModifier(float agility, float luck, float sneak, float fatigueTerm, float add) {
        return (add + 0.2f * agility + 0.1f * luck + sneak) * fatigueTerm;
    }

    /**
     * Whether the victim notices. OpenMW pickpocket.cpp:31-61 @ f4bec41
     * (Pickpocket::getDetected), branch order and float/int casts
     * literal: t = 2x - y against the thief's Sneak over
     * iPickMinChance, clamped at iPickMaxChance in the other branch,
     * detected when the roll exceeds the truncated threshold.
     */
    // OpenMW pickpocket.cpp:31-61 @ f4bec41.
    public static boolean getDetected(float thiefAgility, float thiefLuck, float thiefSneak, float thiefFatigueTerm,
                                      float victimAgility, float victimLuck, float victimSneak, float victimFatigueTerm,
                                      float valueTerm, int roll0to99) {
        float x = getChanceModifier(thiefAgility, thiefLuck, thiefSneak, thiefFatigueTerm);
        float y = getChanceModifier(victimAgility, victimLuck, victimSneak, victimFatigueTerm, valueTerm);

        float t = 2 * x - y;

        float pcSneak = thiefSneak;
        if (t < pcSneak / PICK_MIN_CHANCE) {
            return roll0to99 > (int) (pcSneak / PICK_MIN_CHANCE);
        } else {
            t = Math.min((float) PICK_MAX_CHANCE, t);
            return roll0to99 > (int) t;
        }
    }

    /**
     * Stealing {@code count} of an item worth {@code itemValue} each.
     * OpenMW pickpocket.cpp:63-74 @ f4bec41 (Pickpocket::pick):
     * stackValue is the float product, valueTerm is
     * 10 * fPickPocketMod * stackValue.
     */
    // OpenMW pickpocket.cpp:63-74 @ f4bec41.
    public static boolean pick(int itemValue, int count,
                               float thiefAgility, float thiefLuck, float thiefSneak, float thiefFatigueTerm,
                               float victimAgility, float victimLuck, float victimSneak, float victimFatigueTerm,
                               int roll0to99) {
        float stackValue = (float) (itemValue * count);
        float valueTerm = 10 * PICK_POCKET_MOD * stackValue;

        return getDetected(thiefAgility, thiefLuck, thiefSneak, thiefFatigueTerm,
            victimAgility, victimLuck, victimSneak, victimFatigueTerm, valueTerm, roll0to99);
    }

    /** Closing the container without taking anything. OpenMW pickpocket.cpp:76-79 @ f4bec41 (Pickpocket::finish). */
    // OpenMW pickpocket.cpp:76-79 @ f4bec41.
    public static boolean finish(float thiefAgility, float thiefLuck, float thiefSneak, float thiefFatigueTerm,
                                 float victimAgility, float victimLuck, float victimSneak, float victimFatigueTerm,
                                 int roll0to99) {
        return getDetected(thiefAgility, thiefLuck, thiefSneak, thiefFatigueTerm,
            victimAgility, victimLuck, victimSneak, victimFatigueTerm, 0f, roll0to99);
    }
}

package io.github.jvmmw.esm;

/**
 * OpenMW movement speeds and jump (mwclass npc.cpp and creature.cpp,
 * mwworld class.cpp, mwphysics physicssystem.cpp @ f4bec41). All
 * formulas are float, like OpenMW. Vanilla GMST values were read from
 * the installed Morrowind.esm.
 */
public final class MovementRules {
    /** GMST fMinWalkSpeed. */
    public static final float MIN_WALK_SPEED = 100f;
    /** GMST fMaxWalkSpeed. */
    public static final float MAX_WALK_SPEED = 200f;
    /** GMST fMinWalkSpeedCreature. */
    public static final float MIN_WALK_SPEED_CREATURE = 5f;
    /** GMST fMaxWalkSpeedCreature. */
    public static final float MAX_WALK_SPEED_CREATURE = 300f;
    /** GMST fEncumberedMoveEffect. */
    public static final float ENCUMBERED_MOVE_EFFECT = 0.3f;
    /** GMST fSneakSpeedMultiplier. */
    public static final float SNEAK_SPEED_MULTIPLIER = 0.75f;
    /** GMST fAthleticsRunBonus. */
    public static final float ATHLETICS_RUN_BONUS = 1f;
    /** GMST fBaseRunMultiplier. */
    public static final float BASE_RUN_MULTIPLIER = 1.75f;
    /** GMST fMinFlySpeed. */
    public static final float MIN_FLY_SPEED = 5f;
    /** GMST fMaxFlySpeed. */
    public static final float MAX_FLY_SPEED = 300f;
    /** GMST fSwimRunBase. */
    public static final float SWIM_RUN_BASE = 0.5f;
    /** GMST fSwimRunAthleticsMult. */
    public static final float SWIM_RUN_ATHLETICS_MULT = 0.1f;
    /** GMST fJumpEncumbranceBase. */
    public static final float JUMP_ENC_BASE = 0.5f;
    /** GMST fJumpEncumbranceMultiplier. */
    public static final float JUMP_ENC_MULTIPLIER = 1f;
    /** GMST fJumpAcrobaticsBase. */
    public static final float JUMP_ACRO_BASE = 128f;
    /** GMST fJumpAcroMultiplier. */
    public static final float JUMP_ACRO_MULTIPLIER = 4f;
    /** GMST fJumpRunMultiplier. */
    public static final float JUMP_RUN_MULTIPLIER = 1f;
    /** GMST fFatigueJumpBase. */
    public static final float FATIGUE_JUMP_BASE = 5f;
    /** GMST fFatigueJumpMult. */
    public static final float FATIGUE_JUMP_MULT = 0f;
    /** GMST fFallDamageDistanceMin. */
    public static final float FALL_DAMAGE_DISTANCE_MIN = 400f;
    /** GMST fFallAcroBase. */
    public static final float FALL_ACRO_BASE = 0.25f;
    /** GMST fFallAcroMult. */
    public static final float FALL_ACRO_MULT = 0.01f;
    /** GMST fFallDistanceBase. */
    public static final float FALL_DISTANCE_BASE = 0f;
    /** GMST fFallDistanceMult. */
    public static final float FALL_DISTANCE_MULT = 0.07f;
    /** GMST fEncumbranceStrMult: capacity per Strength point. */
    public static final float ENC_STRENGTH_MULT = 5f;
    /** Gravity in meters per second squared (components/misc/constants.hpp @ f4bec41). */
    public static final float GRAVITY_CONST = 8.96f;
    /** Game units per meter (components/misc/constants.hpp @ f4bec41). */
    public static final float UNITS_PER_METER = 69.99125109f;
    /** Gravity in game units per second squared. */
    public static final float GRAVITY = GRAVITY_CONST * UNITS_PER_METER;

    private MovementRules() {
    }

    /** Carrying capacity: modified Strength times fEncumbranceStrMult (npc.cpp:1057-1065 @ f4bec41). */
    public static float capacity(int strength) {
        return strength * ENC_STRENGTH_MULT;
    }

    /**
     * Encumbrance over capacity (class.cpp:479-496 @ f4bec41). Zero
     * weight reads 0; weight with zero capacity reads just over 1.
     */
    /**
     * Actor encumbrance weight (actor.cpp:50-58 @ f4bec41): inventory
     * weight minus Feather plus Burden, floored at zero. The player
     * god-mode Burden skip and the werewolf zero (npc.cpp:1068-1073)
     * have no Java counterparts yet.
     */
    public static float encumbrance(float inventoryWeight, float featherMagnitude, float burdenMagnitude) {
        float weight = inventoryWeight - featherMagnitude + burdenMagnitude;
        return weight < 0f ? 0f : weight;
    }

    public static float normalizedEncumbrance(float encumbrance, float capacity) {
        if (encumbrance == 0) {
            return 0f;
        }
        if (capacity == 0) {
            return 1f + 1e-6f;
        }
        return encumbrance / capacity;
    }

    /** NPC walk speed (npc.cpp:1424-1440 @ f4bec41, getWalkSpeed). */
    public static float npcWalkSpeed(int speed, float normalizedEnc, boolean sneaking) {
        float walkSpeed = MIN_WALK_SPEED + 0.01f * speed * (MAX_WALK_SPEED - MIN_WALK_SPEED);
        walkSpeed *= 1.0f - ENCUMBERED_MOVE_EFFECT * normalizedEnc;
        walkSpeed = Math.max(0.0f, walkSpeed);
        if (sneaking) {
            walkSpeed *= SNEAK_SPEED_MULTIPLIER;
        }
        return walkSpeed;
    }

    /** NPC run speed (npc.cpp:1442-1448 @ f4bec41, getRunSpeed). */
    public static float npcRunSpeed(float walkSpeed, int athletics) {
        return walkSpeed * (0.01f * athletics * ATHLETICS_RUN_BONUS + BASE_RUN_MULTIPLIER);
    }

    /** Swim speed over a walk or run base (actor.hpp:28-34 @ f4bec41, getSwimSpeedImpl). */
    public static float swimSpeed(float baseSpeed, float swiftSwimMagnitude, int athletics) {
        return baseSpeed * (1.0f + 0.01f * swiftSwimMagnitude)
            * (SWIM_RUN_BASE + 0.01f * athletics * SWIM_RUN_ATHLETICS_MULT);
    }

    /** Fly speed under levitation or flight (npc.cpp:938-947, creature.cpp:545-553 @ f4bec41). */
    public static float flySpeed(int speed, float levitateMagnitude, float normalizedEnc) {
        float fly = 0.01f * (speed + levitateMagnitude);
        fly = MIN_FLY_SPEED + fly * (MAX_FLY_SPEED - MIN_FLY_SPEED);
        fly *= 1.0f - ENCUMBERED_MOVE_EFFECT * normalizedEnc;
        return Math.max(0.0f, fly);
    }

    /** Creature walk speed; run speed equals it (creature.cpp:899-912 @ f4bec41). */
    public static float creatureWalkSpeed(int speed) {
        return MIN_WALK_SPEED_CREATURE
            + 0.01f * speed * (MAX_WALK_SPEED_CREATURE - MIN_WALK_SPEED_CREATURE);
    }

    /**
     * NPC top speed by stance (npc.cpp:919-960 @ f4bec41, getMaxSpeed).
     * The werewolf run multiplier is skipped (no werewolves in Java).
     */
    public static float npcMaxSpeed(int speed, int athletics, float normalizedEnc,
                                    boolean sneaking, boolean running, boolean swimming,
                                    float levitateMagnitude, float swiftSwimMagnitude,
                                    boolean paralyzed, boolean knockedDown, boolean dead) {
        if (paralyzed || knockedDown || dead) {
            return 0f;
        }
        if (normalizedEnc > 1.0f) {
            return 0f;
        }
        if (levitateMagnitude > 0) {
            return flySpeed(speed, levitateMagnitude, normalizedEnc);
        }
        float walk = npcWalkSpeed(speed, normalizedEnc, sneaking);
        if (swimming) {
            float base = running && !sneaking ? npcRunSpeed(walk, athletics) : walk;
            return swimSpeed(base, swiftSwimMagnitude, athletics);
        }
        if (running && !sneaking) {
            return npcRunSpeed(walk, athletics);
        }
        return walk;
    }

    /**
     * Creature top speed by stance (creature.cpp:526-560 @ f4bec41,
     * getMaxSpeed). Run equals walk for creatures.
     */
    public static float creatureMaxSpeed(int speed, int athletics, float normalizedEnc,
                                         boolean canFly, boolean swimming,
                                         float levitateMagnitude, float swiftSwimMagnitude,
                                         boolean running, boolean paralyzed, boolean knockedDown,
                                         boolean dead) {
        if (paralyzed || knockedDown || dead) {
            return 0f;
        }
        if (normalizedEnc > 1.0f) {
            return 0f;
        }
        if (canFly || levitateMagnitude > 0) {
            return flySpeed(speed, levitateMagnitude, normalizedEnc);
        }
        float walk = creatureWalkSpeed(speed);
        if (swimming) {
            return swimSpeed(walk, swiftSwimMagnitude, athletics);
        }
        return walk;
    }

    /**
     * Jump takeoff velocity in units per second (npc.cpp:962-998
     * @ f4bec41, getJump). Zero when overencumbered or helpless.
     */
    public static float npcJump(int acrobatics, float jumpMagnitude, float normalizedEnc,
                                double fatigueTerm, boolean running,
                                boolean paralyzed, boolean knockedDown, boolean dead) {
        if (normalizedEnc > 1.0f) {
            return 0f;
        }
        if (paralyzed || knockedDown || dead) {
            return 0f;
        }
        float encumbranceTerm = JUMP_ENC_BASE + JUMP_ENC_MULTIPLIER * (1.0f - normalizedEnc);
        float a = acrobatics;
        float b = 0.0f;
        if (a > 50.0f) {
            b = a - 50.0f;
            a = 50.0f;
        }
        float x = JUMP_ACRO_BASE + (float) Math.pow(a / 15.0f, JUMP_ACRO_MULTIPLIER);
        x += 3.0f * b * JUMP_ACRO_MULTIPLIER;
        x += jumpMagnitude * 64;
        x *= encumbranceTerm;
        if (running) {
            x *= JUMP_RUN_MULTIPLIER;
        }
        x *= (float) fatigueTerm;
        x -= -GRAVITY;
        x /= 3.0f;
        return x;
    }

    /**
     * Fall damage for a landing after {@code fallHeight} of descent
     * (character.cpp:281-312 @ f4bec41, getFallDamage). Zero below
     * the minimum distance; the acrobatics skill and any Jump spell
     * magnitude shave the effective height.
     */
    public static float fallDamage(float fallHeight, int acrobatics, float jumpSpellBonus) {
        if (fallHeight < FALL_DAMAGE_DISTANCE_MIN) {
            return 0f;
        }
        float x = fallHeight - FALL_DAMAGE_DISTANCE_MIN;
        x -= (1.5f * acrobatics) + jumpSpellBonus;
        x = Math.max(0f, x);
        float a = FALL_ACRO_BASE + FALL_ACRO_MULT * (100 - acrobatics);
        x = FALL_DISTANCE_BASE + FALL_DISTANCE_MULT * x;
        x *= a;
        return x;
    }

    /** Fatigue a jump costs (physicssystem.cpp:80-83 @ f4bec41, handleJump). */
    public static float jumpFatigueLoss(float normalizedEnc) {
        return FATIGUE_JUMP_BASE + Math.min(1.0f, normalizedEnc) * FATIGUE_JUMP_MULT;
    }
}

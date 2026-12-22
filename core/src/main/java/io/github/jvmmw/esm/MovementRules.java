package io.github.jvmmw.esm;

/**
 * OpenMW movement speeds and jump (mwclass npc.cpp and creature.cpp,
 * mwworld class.cpp, mwphysics physicssystem.cpp @ f4bec41). All
 * formulas are float, like OpenMW. Vanilla GMST values were read from
 * the installed ESM files (fWereWolfRunMult from Bloodmoon.esm:
 * Tribunal.esm defines 1.5 and loads first). GMST values ride the
 * {@link Gmsts} record supplied live by the integrator; the legacy
 * no-Gmsts overloads delegate with {@link Gmsts#VANILLA}.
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
    /** GMST fWereWolfRunMult (Bloodmoon.esm; Tribunal.esm defines 1.5). */
    public static final float WEREWOLF_RUN_MULT = 1.3f;
    /** Gravity in meters per second squared (components/misc/constants.hpp @ f4bec41). */
    public static final float GRAVITY_CONST = 8.96f;
    /** Game units per meter (components/misc/constants.hpp @ f4bec41). */
    public static final float UNITS_PER_METER = 69.99125109f;
    /** Gravity in game units per second squared. */
    public static final float GRAVITY = GRAVITY_CONST * UNITS_PER_METER;

    private MovementRules() {
    }

    /**
     * The 26 movement GMSTs (npc.cpp:919-998, :1424-1455, creature.cpp:
     * 526-560 and :899-912, actor.hpp:28-34, physicssystem.cpp:80-83,
     * character.cpp:281-312 @ f4bec41), supplied live by the integrator.
     * VANILLA backs the legacy no-Gmsts overloads.
     */
    public record Gmsts(
            float minWalkSpeed, float maxWalkSpeed,
            float minWalkSpeedCreature, float maxWalkSpeedCreature,
            float encumberedMoveEffect, float sneakSpeedMultiplier,
            float athleticsRunBonus, float baseRunMultiplier,
            float minFlySpeed, float maxFlySpeed,
            float swimRunBase, float swimRunAthleticsMult,
            float jumpEncumbranceBase, float jumpEncumbranceMultiplier,
            float jumpAcrobaticsBase, float jumpAcroMultiplier, float jumpRunMultiplier,
            float fatigueJumpBase, float fatigueJumpMult,
            float fallDamageDistanceMin, float fallAcroBase, float fallAcroMult,
            float fallDistanceBase, float fallDistanceMult,
            float encumbranceStrMult, float werewolfRunMult) {
        /** Vanilla values read from the installed ESM files. */
        public static final Gmsts VANILLA = new Gmsts(
                MIN_WALK_SPEED, MAX_WALK_SPEED,
                MIN_WALK_SPEED_CREATURE, MAX_WALK_SPEED_CREATURE,
                ENCUMBERED_MOVE_EFFECT, SNEAK_SPEED_MULTIPLIER,
                ATHLETICS_RUN_BONUS, BASE_RUN_MULTIPLIER,
                MIN_FLY_SPEED, MAX_FLY_SPEED,
                SWIM_RUN_BASE, SWIM_RUN_ATHLETICS_MULT,
                JUMP_ENC_BASE, JUMP_ENC_MULTIPLIER,
                JUMP_ACRO_BASE, JUMP_ACRO_MULTIPLIER, JUMP_RUN_MULTIPLIER,
                FATIGUE_JUMP_BASE, FATIGUE_JUMP_MULT,
                FALL_DAMAGE_DISTANCE_MIN, FALL_ACRO_BASE, FALL_ACRO_MULT,
                FALL_DISTANCE_BASE, FALL_DISTANCE_MULT,
                ENC_STRENGTH_MULT, WEREWOLF_RUN_MULT);
    }

    /** Carrying capacity: modified Strength times fEncumbranceStrMult (npc.cpp:1057-1065 @ f4bec41). */
    public static float capacity(int strength) {
        return capacity(Gmsts.VANILLA, strength);
    }

    public static float capacity(Gmsts gmsts, int strength) {
        return strength * gmsts.encumbranceStrMult();
    }

    /**
     * Actor encumbrance weight (actor.cpp:50-58 @ f4bec41): inventory
     * weight minus Feather plus Burden, floored at zero. The player
     * god-mode Burden skip has no Java counterpart yet.
     */
    public static float encumbrance(float inventoryWeight, float featherMagnitude, float burdenMagnitude) {
        float weight = inventoryWeight - featherMagnitude + burdenMagnitude;
        return weight < 0f ? 0f : weight;
    }

    /**
     * Encumbrance over capacity (class.cpp:479-496 @ f4bec41). Zero
     * weight reads 0; weight with zero capacity reads just over 1.
     */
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
        return npcWalkSpeed(Gmsts.VANILLA, speed, normalizedEnc, sneaking);
    }

    public static float npcWalkSpeed(Gmsts gmsts, int speed, float normalizedEnc, boolean sneaking) {
        float walkSpeed = gmsts.minWalkSpeed()
            + 0.01f * speed * (gmsts.maxWalkSpeed() - gmsts.minWalkSpeed());
        walkSpeed *= 1.0f - gmsts.encumberedMoveEffect() * normalizedEnc;
        walkSpeed = Math.max(0.0f, walkSpeed);
        if (sneaking) {
            walkSpeed *= gmsts.sneakSpeedMultiplier();
        }
        return walkSpeed;
    }

    /** NPC run speed (npc.cpp:1442-1448 @ f4bec41, getRunSpeed). */
    public static float npcRunSpeed(float walkSpeed, int athletics) {
        return npcRunSpeed(Gmsts.VANILLA, walkSpeed, athletics);
    }

    public static float npcRunSpeed(Gmsts gmsts, float walkSpeed, int athletics) {
        return walkSpeed * (0.01f * athletics * gmsts.athleticsRunBonus() + gmsts.baseRunMultiplier());
    }

    /** Swim speed over a walk or run base (actor.hpp:28-34 @ f4bec41, getSwimSpeedImpl). */
    public static float swimSpeed(float baseSpeed, float swiftSwimMagnitude, int athletics) {
        return swimSpeed(Gmsts.VANILLA, baseSpeed, swiftSwimMagnitude, athletics);
    }

    public static float swimSpeed(Gmsts gmsts, float baseSpeed, float swiftSwimMagnitude, int athletics) {
        return baseSpeed * (1.0f + 0.01f * swiftSwimMagnitude)
            * (gmsts.swimRunBase() + 0.01f * athletics * gmsts.swimRunAthleticsMult());
    }

    /** Fly speed under levitation or flight (npc.cpp:938-947, creature.cpp:545-553 @ f4bec41). */
    public static float flySpeed(int speed, float levitateMagnitude, float normalizedEnc) {
        return flySpeed(Gmsts.VANILLA, speed, levitateMagnitude, normalizedEnc);
    }

    public static float flySpeed(Gmsts gmsts, int speed, float levitateMagnitude, float normalizedEnc) {
        float fly = 0.01f * (speed + levitateMagnitude);
        fly = gmsts.minFlySpeed() + fly * (gmsts.maxFlySpeed() - gmsts.minFlySpeed());
        fly *= 1.0f - gmsts.encumberedMoveEffect() * normalizedEnc;
        return Math.max(0.0f, fly);
    }

    /** Creature walk speed; run speed equals it (creature.cpp:899-912 @ f4bec41). */
    public static float creatureWalkSpeed(int speed) {
        return creatureWalkSpeed(Gmsts.VANILLA, speed);
    }

    public static float creatureWalkSpeed(Gmsts gmsts, int speed) {
        return gmsts.minWalkSpeedCreature()
            + 0.01f * speed * (gmsts.maxWalkSpeedCreature() - gmsts.minWalkSpeedCreature());
    }

    /**
     * NPC top speed by stance (npc.cpp:919-960 @ f4bec41, getMaxSpeed).
     * Legacy overload: vanilla GMSTs, never a werewolf.
     */
    public static float npcMaxSpeed(int speed, int athletics, float normalizedEnc,
                                    boolean sneaking, boolean running, boolean swimming,
                                    float levitateMagnitude, float swiftSwimMagnitude,
                                    boolean paralyzed, boolean knockedDown, boolean dead) {
        return npcMaxSpeed(Gmsts.VANILLA, speed, athletics, normalizedEnc, sneaking, running,
            swimming, levitateMagnitude, swiftSwimMagnitude, paralyzed, knockedDown, dead,
            false, false);
    }

    /**
     * NPC top speed by stance with live GMSTs (npc.cpp:919-960
     * @ f4bec41, getMaxSpeed): helpless and overencumbered stop, then
     * levitate, swim (run base whenever running, npc.cpp:1450-1454),
     * run, walk. A running werewolf with draw state Nothing gains
     * fWereWolfRunMult (npc.cpp:956-957).
     */
    public static float npcMaxSpeed(Gmsts gmsts, int speed, int athletics, float normalizedEnc,
                                    boolean sneaking, boolean running, boolean swimming,
                                    float levitateMagnitude, float swiftSwimMagnitude,
                                    boolean paralyzed, boolean knockedDown, boolean dead,
                                    boolean werewolf, boolean drawNothing) {
        float moveSpeed;
        if (paralyzed || knockedDown || dead) {
            moveSpeed = 0f;
        } else if (normalizedEnc > 1.0f) {
            moveSpeed = 0f;
        } else if (levitateMagnitude > 0) {
            moveSpeed = flySpeed(gmsts, speed, levitateMagnitude, normalizedEnc);
        } else if (swimming) {
            float walk = npcWalkSpeed(gmsts, speed, normalizedEnc, sneaking);
            float base = running ? npcRunSpeed(gmsts, walk, athletics) : walk;
            moveSpeed = swimSpeed(gmsts, base, swiftSwimMagnitude, athletics);
        } else if (running && !sneaking) {
            moveSpeed = npcRunSpeed(gmsts,
                npcWalkSpeed(gmsts, speed, normalizedEnc, sneaking), athletics);
        } else {
            moveSpeed = npcWalkSpeed(gmsts, speed, normalizedEnc, sneaking);
        }
        if (werewolf && running && drawNothing) {
            moveSpeed *= gmsts.werewolfRunMult();
        }
        return moveSpeed;
    }

    /**
     * Creature top speed by stance (creature.cpp:526-560 @ f4bec41,
     * getMaxSpeed). Run equals walk for creatures, so the running flag
     * is unused.
     */
    public static float creatureMaxSpeed(int speed, int athletics, float normalizedEnc,
                                         boolean canFly, boolean swimming,
                                         float levitateMagnitude, float swiftSwimMagnitude,
                                         boolean running, boolean paralyzed, boolean knockedDown,
                                         boolean dead) {
        return creatureMaxSpeed(Gmsts.VANILLA, speed, athletics, normalizedEnc, canFly, swimming,
            levitateMagnitude, swiftSwimMagnitude, running, paralyzed, knockedDown, dead);
    }

    public static float creatureMaxSpeed(Gmsts gmsts, int speed, int athletics, float normalizedEnc,
                                         boolean canFly, boolean swimming,
                                         float levitateMagnitude, float swiftSwimMagnitude,
                                         boolean running, boolean paralyzed, boolean knockedDown,
                                         boolean dead) {
        float moveSpeed;
        if (paralyzed || knockedDown || dead) {
            moveSpeed = 0f;
        } else if (normalizedEnc > 1.0f) {
            moveSpeed = 0f;
        } else if (canFly || levitateMagnitude > 0) {
            moveSpeed = flySpeed(gmsts, speed, levitateMagnitude, normalizedEnc);
        } else if (swimming) {
            moveSpeed = swimSpeed(gmsts, creatureWalkSpeed(gmsts, speed), swiftSwimMagnitude, athletics);
        } else {
            moveSpeed = creatureWalkSpeed(gmsts, speed);
        }
        return moveSpeed;
    }

    /**
     * Jump takeoff velocity in units per second (npc.cpp:962-998
     * @ f4bec41, getJump). Zero when overencumbered or helpless.
     */
    public static float npcJump(int acrobatics, float jumpMagnitude, float normalizedEnc,
                                double fatigueTerm, boolean running,
                                boolean paralyzed, boolean knockedDown, boolean dead) {
        return npcJump(Gmsts.VANILLA, acrobatics, jumpMagnitude, normalizedEnc, fatigueTerm,
            running, paralyzed, knockedDown, dead);
    }

    public static float npcJump(Gmsts gmsts, int acrobatics, float jumpMagnitude, float normalizedEnc,
                                double fatigueTerm, boolean running,
                                boolean paralyzed, boolean knockedDown, boolean dead) {
        if (normalizedEnc > 1.0f) {
            return 0f;
        }
        if (paralyzed || knockedDown || dead) {
            return 0f;
        }
        float encumbranceTerm = gmsts.jumpEncumbranceBase()
            + gmsts.jumpEncumbranceMultiplier() * (1.0f - normalizedEnc);
        float a = acrobatics;
        float b = 0.0f;
        if (a > 50.0f) {
            b = a - 50.0f;
            a = 50.0f;
        }
        float x = gmsts.jumpAcrobaticsBase() + (float) Math.pow(a / 15.0f, gmsts.jumpAcroMultiplier());
        x += 3.0f * b * gmsts.jumpAcroMultiplier();
        x += jumpMagnitude * 64;
        x *= encumbranceTerm;
        if (running) {
            x *= gmsts.jumpRunMultiplier();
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
        return fallDamage(Gmsts.VANILLA, fallHeight, acrobatics, jumpSpellBonus);
    }

    public static float fallDamage(Gmsts gmsts, float fallHeight, int acrobatics, float jumpSpellBonus) {
        if (fallHeight < gmsts.fallDamageDistanceMin()) {
            return 0f;
        }
        float x = fallHeight - gmsts.fallDamageDistanceMin();
        x -= (1.5f * acrobatics) + jumpSpellBonus;
        x = Math.max(0f, x);
        float a = gmsts.fallAcroBase() + gmsts.fallAcroMult() * (100 - acrobatics);
        x = gmsts.fallDistanceBase() + gmsts.fallDistanceMult() * x;
        x *= a;
        return x;
    }

    /** Fatigue a jump costs (physicssystem.cpp:80-83 @ f4bec41, handleJump). */
    public static float jumpFatigueLoss(float normalizedEnc) {
        return jumpFatigueLoss(Gmsts.VANILLA, normalizedEnc);
    }

    public static float jumpFatigueLoss(Gmsts gmsts, float normalizedEnc) {
        return gmsts.fatigueJumpBase() + normalizedEnc * gmsts.fatigueJumpMult();
    }
}

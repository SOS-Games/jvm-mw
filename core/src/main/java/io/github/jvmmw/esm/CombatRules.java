package io.github.jvmmw.esm;

import java.util.Map;

/**
 * Pure combat numbers for one strike or shot: whether it hits,
 * how much raw damage the swing or draw carries, whether a
 * shield stops a melee swing, and what armor leaves of that
 * damage. Nothing here rolls dice, reads cells, or touches the
 * screen. The caller hands in every roll (ints from 0 to 99), a
 * {@link Fighter} snapshot for each side, and lifts the answers
 * into health and fatigue pools.
 *
 * Tuning numbers are the vanilla defaults named at the top of
 * the class. Modded values from game data are not read. Weapon
 * and armor condition, spell terms, and per-piece armor skill
 * scaling are left out for now because this port has no store
 * for them yet, so ratings and damage stay raw.
 */
public final class CombatRules {
    /** Attribute indices in stored order. */
    public static final int ATTRIBUTE_STRENGTH = 0;
    public static final int ATTRIBUTE_AGILITY = 3;
    public static final int ATTRIBUTE_SPEED = 4;
    public static final int ATTRIBUTE_LUCK = 7;

    /** Skill indices in stored order that melee needs. */
    public static final int SKILL_BLOCK = 0;
    public static final int SKILL_BLUNT_WEAPON = 4;
    public static final int SKILL_LONG_BLADE = 5;
    public static final int SKILL_AXE = 6;
    public static final int SKILL_SPEAR = 7;
    public static final int SKILL_SHORT_BLADE = 22;
    public static final int SKILL_MARKSMAN = 23;
    public static final int SKILL_HAND_TO_HAND = 26;

    /** Attack types: chop, slash, thrust. Anything else counts as chop. */
    public static final int ATTACK_CHOP = 0;
    public static final int ATTACK_SLASH = 1;
    public static final int ATTACK_THRUST = 2;

    /** Fatigue term at full pools and the falloff to empty pools. */
    public static final double FATIGUE_BASE = 1.25;
    public static final double FATIGUE_MULT = 0.5;

    /** Weapon damage scales by base plus Strength times this per point. */
    public static final double DAMAGE_STRENGTH_BASE = 0.5;
    public static final double DAMAGE_STRENGTH_PER_POINT = 0.01;

    /** Hand-to-hand damage runs from skill times min to skill times max. */
    public static final double HAND_TO_HAND_MIN_MULT = 0.1;
    public static final double HAND_TO_HAND_MAX_MULT = 0.5;

    /** Block tuning: still bonus, chance clamp, and swing terms. */
    public static final double BLOCK_STILL_BONUS = 1.25;
    public static final int BLOCK_MIN_CHANCE = 10;
    public static final int BLOCK_MAX_CHANCE = 50;
    public static final double SWING_BLOCK_BASE = 1.0;
    public static final double SWING_BLOCK_MULT = 1.0;

    /** Block arc edges in degrees, caller normalized to -180..180. */
    public static final double BLOCK_LEFT_ANGLE = -90.0;
    public static final double BLOCK_RIGHT_ANGLE = 30.0;

    /** Armor never cuts incoming health damage below this share. */
    public static final double ARMOR_MIN_MULT = 0.25;

    /** A critical strike multiplies raw damage by this before armor. */
    public static final double CRITICAL_STRIKE_MULT = 4.0;

    /** Fatigue costs: flat charge plus weapon weight times swing times rate. */
    public static final double ATTACK_FATIGUE_BASE = 2.0;
    public static final double ATTACK_FATIGUE_WEAPON_MULT = 0.25;
    public static final double BLOCK_FATIGUE_BASE = 4.0;
    public static final double BLOCK_FATIGUE_WEAPON_MULT = 1.0;

    /**
     * Melee reach in world units before the weapon reach multiplier:
     * OpenMW {@code fCombatDistance} (100 in Morrowind.esm). The product
     * is the full center-to-center range; body radii are not added on
     * top (OpenMW's attack range already spans center to center).
     */
    public static final double COMBAT_DISTANCE = 100.0;

    /** An attacker only swings at targets within this many degrees ahead. */
    public static final double COMBAT_ANGLE_DEGREES = 60.0;

    /** Bow and crossbow projectile speed at zero and full draw, in TES units per second. */
    public static final double PROJECTILE_MIN_SPEED = 400.0;
    public static final double PROJECTILE_MAX_SPEED = 3000.0;

    /** Thrown weapon speed at zero and full draw, in TES units per second. */
    public static final double THROWN_MIN_SPEED = 300.0;
    public static final double THROWN_MAX_SPEED = 1000.0;

    /**
     * Projectile gravity in TES units per second squared. This is
     * deliberately not the character motor rate: shots drop at the
     * OpenMW rate while characters fall at world rate.
     */
    public static final double PROJECTILE_GRAVITY = 62.7;

    private static final double COMBAT_ANGLE_TAN_SQUARED = 3.0;

    private CombatRules() {
    }

    /**
     * One side of a strike, assembled by the caller before the
     * swing. Weapon weight and swing strength only matter on the
     * attacker. A shield flag only matters on the defender.
     */
    public static final class Fighter {
        public int skill;
        public int agility;
        public int luck;
        public int strength;
        public int blockSkill;
        public double fatigueTerm;
        public double armorRating;
        public boolean hasShield;
        public double weaponWeight;
        public double attackStrength;

        public Fighter() {
        }

        public Fighter(int skill, int agility, int luck, int strength, int blockSkill,
                       double fatigueTerm, double armorRating, boolean hasShield,
                       double weaponWeight, double attackStrength) {
            this.skill = skill;
            this.agility = agility;
            this.luck = luck;
            this.strength = strength;
            this.blockSkill = blockSkill;
            this.fatigueTerm = fatigueTerm;
            this.armorRating = armorRating;
            this.hasShield = hasShield;
            this.weaponWeight = weaponWeight;
            this.attackStrength = attackStrength;
        }
    }

    /** The outcome of one strike. Damage is health damage after armor. */
    public static final class Strike {
        public final boolean hit;
        public final boolean blocked;
        public final double damage;
        public final double fatigueCost;
        public final double blockFatigueCost;

        public Strike(boolean hit, boolean blocked, double damage,
                      double fatigueCost, double blockFatigueCost) {
            this.hit = hit;
            this.blocked = blocked;
            this.damage = damage;
            this.fatigueCost = fatigueCost;
            this.blockFatigueCost = blockFatigueCost;
        }
    }

    /**
     * How tired a fighter fights. Full pools give 1.25, empty
     * pools 0.75, and a base at or under zero reads as neutral 1.
     */
    public static double fatigueTerm(double current, double base) {
        if (base <= 0) {
            return 1.0;
        }
        double ratio = clamp01(current / base);
        return FATIGUE_BASE - FATIGUE_MULT * (1.0 - ratio);
    }

    /**
     * Hit chance with no clamp. The attack term is the attack
     * skill plus a slice of Agility and Luck, scaled by fatigue.
     * The defense term is the same Agility and Luck slice on the
     * defender, or zero when the defender is unaware. Block
     * skill never enters this roll. Callers compare their roll
     * from 0 to 99 against the result: under it hits.
     */
    public static int hitChance(Fighter attacker, Fighter defender, boolean unaware) {
        Fighter att = orEmpty(attacker);
        Fighter def = orEmpty(defender);
        double attackTerm = (att.skill + att.agility / 5.0 + att.luck / 10.0) * att.fatigueTerm;
        double defenseTerm = unaware
            ? 0.0
            : (def.agility / 5.0 + def.luck / 10.0) * def.fatigueTerm;
        return (int) Math.round(attackTerm - defenseTerm);
    }

    /**
     * Raw weapon damage: the swing interpolates between min and
     * max, then Strength scales the result. Strength 50 keeps
     * damage as rolled, Strength 100 grows it by half.
     */
    public static double meleeDamage(double min, double max, double attackStrength, double strength) {
        double swing = clamp01(attackStrength);
        double base = min + (max - min) * swing;
        return base * (DAMAGE_STRENGTH_BASE + strength * DAMAGE_STRENGTH_PER_POINT);
    }

    /** Damage from a weapon record. Unknown attack types chop. */
    public static double weaponDamage(EsmObject obj, int attackType, double attackStrength, double strength) {
        if (obj == null) {
            return 0.0;
        }
        int min;
        int max;
        switch (attackType) {
            case ATTACK_SLASH -> {
                min = obj.slashMin;
                max = obj.slashMax;
            }
            case ATTACK_THRUST -> {
                min = obj.thrustMin;
                max = obj.thrustMax;
            }
            default -> {
                min = obj.chopMin;
                max = obj.chopMax;
            }
        }
        return meleeDamage(min, max, attackStrength, strength);
    }

    /**
     * Raw ranged damage: the weapon chop pair and the ammo chop
     * pair interpolate at the same draw fraction, then one
     * Strength scale applies to the sum. Slash, thrust, and
     * reach never enter. A null weapon deals nothing and a null
     * ammo contributes nothing.
     */
    public static double rangedDamage(EsmObject weapon, EsmObject ammo, double draw, double strength) {
        if (weapon == null) {
            return 0.0;
        }
        double base = chopInterp(weapon.chopMin, weapon.chopMax, draw);
        if (ammo != null) {
            base += chopInterp(ammo.chopMin, ammo.chopMax, draw);
        }
        return base * (DAMAGE_STRENGTH_BASE + strength * DAMAGE_STRENGTH_PER_POINT);
    }

    /**
     * Raw thrown damage: the thrown weapon counts as both the
     * weapon and the projectile, so its chop pair applies twice
     * under the one Strength scale.
     */
    public static double thrownDamage(EsmObject weapon, double draw, double strength) {
        return rangedDamage(weapon, weapon, draw, strength);
    }

    private static double chopInterp(double min, double max, double draw) {
        return min + (max - min) * clamp01(draw);
    }

    /**
     * Draw fraction from hold time: 0 at or before the min-attack
     * time, 1 at or after the max-attack time. With no interval
     * between them the draw snaps to 1 once the time reaches the
     * max-attack time and stays 0 before it.
     */
    public static double drawStrength(double elapsedSeconds, double minAttackSeconds,
                                      double maxAttackSeconds) {
        if (maxAttackSeconds > minAttackSeconds) {
            return clamp01((elapsedSeconds - minAttackSeconds)
                / (maxAttackSeconds - minAttackSeconds));
        }
        return elapsedSeconds >= maxAttackSeconds ? 1.0 : 0.0;
    }

    /**
     * Projectile speed in TES units per second at a draw
     * fraction. The weapon speed record and Strength do not
     * factor in; Strength reaches the shot only through damage.
     */
    public static double projectileSpeed(double draw, boolean thrown) {
        double min = thrown ? THROWN_MIN_SPEED : PROJECTILE_MIN_SPEED;
        double max = thrown ? THROWN_MAX_SPEED : PROJECTILE_MAX_SPEED;
        return min + (max - min) * clamp01(draw);
    }

    /** Drop in TES units after a flight time. Negative times drop nothing. */
    public static double projectileDrop(double seconds) {
        if (seconds < 0) {
            return 0.0;
        }
        return 0.5 * PROJECTILE_GRAVITY * seconds * seconds;
    }

    /** Damage from a creature record attack pair. Unknown attack types use the first pair. */
    public static double creatureDamage(EsmCreature crea, int attackType, double attackStrength, double strength) {
        if (crea == null || crea.attacks == null) {
            return 0.0;
        }
        int pair = attackType == ATTACK_SLASH || attackType == ATTACK_THRUST ? attackType : ATTACK_CHOP;
        int min = pair * 2 < crea.attacks.length ? crea.attacks[pair * 2] : 0;
        int max = pair * 2 + 1 < crea.attacks.length ? crea.attacks[pair * 2 + 1] : 0;
        return meleeDamage(min, max, attackStrength, strength);
    }

    /** Bare-hand damage: skill times a swing-scaled slice. */
    public static double handToHandDamage(double skill, double attackStrength) {
        double swing = clamp01(attackStrength);
        return skill * (HAND_TO_HAND_MIN_MULT
            + (HAND_TO_HAND_MAX_MULT - HAND_TO_HAND_MIN_MULT) * swing);
    }

    /**
     * Shield block chance, clamped to 10..50. The blocker term
     * carries Block skill plus Agility and Luck slices, grows
     * with the incoming swing, and gains a still bonus. The
     * attacker term has no swing growth. Callers compare their
     * roll from 0 to 99 against the result: under it blocks.
     */
    public static int blockChance(Fighter attacker, Fighter defender, boolean defenderStill) {
        Fighter att = orEmpty(attacker);
        Fighter def = orEmpty(defender);
        double swingTerm = SWING_BLOCK_BASE + SWING_BLOCK_MULT * att.attackStrength;
        double blockerTerm = (def.blockSkill + 0.2 * def.agility + 0.1 * def.luck) * swingTerm;
        if (defenderStill) {
            blockerTerm *= BLOCK_STILL_BONUS;
        }
        blockerTerm *= def.fatigueTerm;
        double attackerTerm = (att.skill + 0.2 * att.agility + 0.1 * att.luck) * att.fatigueTerm;
        int chance = (int) (blockerTerm - attackerTerm);
        return Math.max(BLOCK_MIN_CHANCE, Math.min(BLOCK_MAX_CHANCE, chance));
    }

    /** Whether an attack arrives inside the block arc. Angles run -180..180. */
    public static boolean blockAngleOk(double angleDegrees) {
        return angleDegrees >= BLOCK_LEFT_ANGLE && angleDegrees <= BLOCK_RIGHT_ANGLE;
    }

    /**
     * Weighted worn armor over a slot to item map. Cuirass counts
     * most, the big pieces count a tenth each, and gauntlets and
     * bracers count a twentieth. Empty slots add nothing.
     */
    public static double armorRating(Map<Integer, EsmObject> wornBySlot) {
        if (wornBySlot == null || wornBySlot.isEmpty()) {
            return 0.0;
        }
        double rating = 0.0;
        for (Map.Entry<Integer, EsmObject> entry : wornBySlot.entrySet()) {
            EsmObject obj = entry.getValue();
            if (obj == null || entry.getKey() == null) {
                continue;
            }
            rating += slotWeight(entry.getKey()) * obj.armorRating;
        }
        return rating;
    }

    private static double slotWeight(int slot) {
        if (slot == EquipRules.SLOT_CUIRASS) {
            return 0.3;
        }
        if (slot == EquipRules.SLOT_LEFT_GAUNTLET || slot == EquipRules.SLOT_RIGHT_GAUNTLET) {
            return 0.05;
        }
        if (slot == EquipRules.SLOT_HELMET
            || slot == EquipRules.SLOT_GREAVES
            || slot == EquipRules.SLOT_LEFT_PAULDRON
            || slot == EquipRules.SLOT_RIGHT_PAULDRON
            || slot == EquipRules.SLOT_BOOTS
            || slot == EquipRules.SLOT_CARRIED_LEFT) {
            return 0.1;
        }
        return 0.0;
    }

    /**
     * Damage left after armor. Heavy incoming damage dwarfs the
     * rating, light damage still keeps a quarter share, and any
     * positive hit keeps at least 1. Non-positive damage stays 0.
     */
    public static double reduceByArmor(double damage, double rating) {
        if (damage <= 0) {
            return 0.0;
        }
        double armor = Math.max(0.0, rating);
        double reduced = damage * Math.max(damage / (damage + armor), ARMOR_MIN_MULT);
        return Math.max(reduced, 1.0);
    }

    /** Fatigue a swing costs the attacker, hit or miss. Unarmed swings cost the flat charge. */
    public static double attackFatigueCost(Fighter attacker) {
        Fighter att = orEmpty(attacker);
        return ATTACK_FATIGUE_BASE
            + att.weaponWeight * att.attackStrength * ATTACK_FATIGUE_WEAPON_MULT;
    }

    /** Fatigue a successful block costs the defender. Read the weight off the attacker. */
    public static double blockFatigueCost(Fighter attacker) {
        Fighter att = orEmpty(attacker);
        return BLOCK_FATIGUE_BASE
            + att.weaponWeight * att.attackStrength * BLOCK_FATIGUE_WEAPON_MULT;
    }

    /**
     * Skill index a weapon type trains, or -1 for ammo itself and
     * unknown types. Bow, crossbow, and thrown types train
     * Marksman.
     */
    public static int weaponSkillFor(int weaponType) {
        return switch (weaponType) {
            case 0 -> SKILL_SHORT_BLADE;
            case 1, 2 -> SKILL_LONG_BLADE;
            case 3, 4, 5 -> SKILL_BLUNT_WEAPON;
            case 6 -> SKILL_SPEAR;
            case 7, 8 -> SKILL_AXE;
            case 9, 10, 11 -> SKILL_MARKSMAN;
            default -> -1;
        };
    }

    /** Whether a weapon type fires held ammo: bow and crossbow only. */
    public static boolean isRangedWeaponType(int weaponType) {
        return weaponType == 9 || weaponType == 10;
    }

    /** Whether a weapon type is thrown as its own projectile. */
    public static boolean isThrownWeaponType(int weaponType) {
        return weaponType == 11;
    }

    /**
     * Ammo weapon type a launcher needs: bow takes arrow, crossbow
     * takes bolt. Everything else returns -1; a thrown weapon needs
     * no held ammo because it is its own ammo.
     */
    public static int ammoTypeFor(int weaponType) {
        return switch (weaponType) {
            case 9 -> 12;
            case 10 -> 13;
            default -> -1;
        };
    }

    /** Melee reach in world units. Bare hands reach the base distance. */
    public static double meleeReach(boolean hasWeapon, double weaponReach) {
        return hasWeapon ? COMBAT_DISTANCE * weaponReach : COMBAT_DISTANCE;
    }

    /** Seconds between swings at a weapon speed. Dead speeds count as 1. */
    public static double attackCooldownSeconds(double speed) {
        return speed <= 0 ? 1.0 : 1.0 / speed;
    }

    /**
     * Animation group name for a weapon type's clips. Negative is
     * fists. Bow, crossbow, and thrown types name their shoot and
     * throw groups; ammo types keep the default and never play.
     */
    public static String weaponAnimGroup(int weaponType) {
        return switch (weaponType) {
            case 2, 4, 8 -> "weapontwohand";
            case 5, 6 -> "weapontwowide";
            case 9 -> "bowandarrow";
            case 10 -> "crossbow";
            case 11 -> "throwweapon";
            case -3, -1 -> "handtohand";
            default -> "weapononehand";
        };
    }

    /** Text-key name of an attack type inside a weapon animation group. */
    public static String attackTypeName(int attackType) {
        return switch (attackType) {
            case ATTACK_SLASH -> "slash";
            case ATTACK_THRUST -> "thrust";
            default -> "chop";
        };
    }

    /**
     * Whether a target direction sits within 60 degrees of the
     * forward direction. Any zero-length input reads as outside.
     */
    public static boolean inArc(double fwdX, double fwdY, double dx, double dy) {
        double fwdLenSq = fwdX * fwdX + fwdY * fwdY;
        double dirLenSq = dx * dx + dy * dy;
        if (fwdLenSq <= 0 || dirLenSq <= 0) {
            return false;
        }
        double dot = fwdX * dx + fwdY * dy;
        if (dot <= 0) {
            return false;
        }
        double cross = fwdX * dy - fwdY * dx;
        return cross * cross <= COMBAT_ANGLE_TAN_SQUARED * dot * dot;
    }

    /**
     * One full strike in order. The attacker pays fatigue hit or
     * miss. A failed hit roll deals nothing. A shield inside its
     * arc with a passing block roll zeroes the damage and costs
     * the defender block fatigue. Otherwise raw damage takes
     * the critical multiplier when set, then armor reduction.
     */
    public static Strike resolve(double rawDamage, Fighter attacker, Fighter defender,
                                 boolean unaware, boolean blockAngleOk, boolean defenderStill,
                                 boolean critical, int hitRoll, int blockRoll) {
        return resolve(rawDamage, attacker, defender, unaware, blockAngleOk, defenderStill,
            critical, hitRoll, blockRoll, false);
    }

    /**
     * As {@link #resolve} with an explicit hit guarantee (BBC mode): when
     * {@code alwaysHit} is set the swing connects unless the block roll
     * stops it. Fatigue is charged either way.
     */
    public static Strike resolve(double rawDamage, Fighter attacker, Fighter defender,
                                 boolean unaware, boolean blockAngleOk, boolean defenderStill,
                                 boolean critical, int hitRoll, int blockRoll, boolean alwaysHit) {
        Fighter att = orEmpty(attacker);
        Fighter def = orEmpty(defender);
        double fatigueCost = attackFatigueCost(att);
        if (!alwaysHit && hitRoll >= hitChance(att, def, unaware)) {
            return new Strike(false, false, 0.0, fatigueCost, 0.0);
        }
        if (def.hasShield && blockAngleOk
            && blockRoll < blockChance(att, def, defenderStill)) {
            return new Strike(true, true, 0.0, fatigueCost, blockFatigueCost(att));
        }
        double damage = rawDamage;
        if (critical) {
            damage *= CRITICAL_STRIKE_MULT;
        }
        damage = reduceByArmor(damage, def.armorRating);
        return new Strike(true, false, damage, fatigueCost, 0.0);
    }

    /**
     * One projectile impact: the same hit roll as melee, rolled
     * when the shot arrives, but with no block branch. The block
     * arc and block roll are fixed off here, so no shield or Block
     * skill can stop a shot and the block fatigue cost stays 0.
     * The attacker snapshot carries the draw fraction as its
     * attack strength, so the returned fatigue cost matches the
     * release charge; callers that charge fatigue at release
     * ignore it here. {@code alwaysHit} connects regardless of the
     * hit roll, still with no block.
     */
    public static Strike resolveRanged(double rawDamage, Fighter attacker, Fighter defender,
                                       boolean unaware, boolean critical, int hitRoll,
                                       boolean alwaysHit) {
        return resolve(rawDamage, attacker, defender, unaware, false, false,
            critical, hitRoll, 0, alwaysHit);
    }

    private static Fighter orEmpty(Fighter fighter) {
        return fighter == null ? new Fighter() : fighter;
    }

    private static double clamp01(double value) {
        return value < 0.0 ? 0.0 : value > 1.0 ? 1.0 : value;
    }
}

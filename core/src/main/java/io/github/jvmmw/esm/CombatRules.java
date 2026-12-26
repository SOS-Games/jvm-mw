package io.github.jvmmw.esm;

import java.util.List;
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
    public static final int ATTRIBUTE_WILLPOWER = 2;
    public static final int ATTRIBUTE_AGILITY = 3;
    public static final int ATTRIBUTE_SPEED = 4;
    public static final int ATTRIBUTE_LUCK = 7;

    /** Skill indices in stored order that melee needs. */
    public static final int SKILL_BLOCK = 0;
    public static final int SKILL_DESTRUCTION = 10;
    public static final int SKILL_BLUNT_WEAPON = 4;
    public static final int SKILL_LONG_BLADE = 5;
    public static final int SKILL_AXE = 6;
    public static final int SKILL_SPEAR = 7;
    public static final int SKILL_SHORT_BLADE = 22;
    public static final int SKILL_MARKSMAN = 23;
    public static final int SKILL_HAND_TO_HAND = 26;
    public static final int SKILL_SECURITY = 18;
    public static final int SKILL_SNEAK = 19;

    /** Draw states (drawstate.hpp @ f4bec41). */
    public static final int DRAW_NONE = 0;
    public static final int DRAW_WEAPON = 1;
    public static final int DRAW_SPELL = 2;

    /** Combat action kinds (aicombataction.hpp @ f4bec41). */
    public static final int ACTION_WEAPON = 0;
    public static final int ACTION_SPELL = 1;
    public static final int ACTION_ENCHANTED_ITEM = 2;
    public static final int ACTION_POTION = 3;
    public static final int ACTION_FLEE = 4;

    /** Action cooldowns (aicombataction.hpp @ f4bec41): flee 3s, enchanted item and potion 0.75s. */
    public static final float ACTION_FLEE_COOLDOWN_SECONDS = 3.0f;
    public static final float ACTION_ENCHANTED_ITEM_COOLDOWN_SECONDS = 0.75f;
    public static final float ACTION_POTION_COOLDOWN_SECONDS = 0.75f;

    /** Weapon classes (weapontype.hpp @ f4bec41). */
    public static final int WEAPON_CLASS_MELEE = 0;
    public static final int WEAPON_CLASS_RANGED = 1;
    public static final int WEAPON_CLASS_THROWN = 2;
    public static final int WEAPON_CLASS_AMMO = 3;

    /** GMST fWereWolfSilverWeaponDamageMult (Tribunal.esm). */
    public static final float WEREWOLF_SILVER_MULT = 1.5f;
    /** GMST iVoiceAttackOdds (Morrowind.esm). */
    public static final int VOICE_ATTACK_ODDS = 10;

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

    /**
     * Knockout damage multiplier (GMST fCombatKODamageMult): a hit on a
     * knocked-down or unaware victim multiplies raw damage by this.
     * OpenMW combat.cpp:281-284 @ f4bec41.
     */
    public static final double KO_DAMAGE_MULT = 1.5;
    /** GMST fProjectileThrownStoreChance = 25 (combat.cpp:299-302 @ f4bec41). */
    public static final float PROJECTILE_STORE_CHANCE = 25f;

    /** Non-enchanted arrows turn up in the victim inventory at this chance (combat.cpp:294-303 @ f4bec41). */
    public static boolean projectileStoredInInventory(boolean appliedEnchantment, float roll0to1) {
        return !appliedEnchantment && roll0to1 < PROJECTILE_STORE_CHANCE / 100f;
    }

    /** Chameleon and invisibility fold into hit chance at this rate (GMST fCombatInvisoMult). */
    public static final double COMBAT_INVISO_MULT = 0.2;

    /** Hand-to-hand hits on a helpless victim deal this share as health damage (GMST fHandtoHandHealthPer). */
    public static final double HAND_TO_HAND_HEALTH_PER = 0.1;

    /** Elemental shield damage scale before the save roll (GMST fElementalShieldMult). */
    public static final double ELEMENTAL_SHIELD_MULT = 0.1;

    /** Weapon record flag bits (OpenMW loadweap.hpp Flags @ f4bec41). */
    public static final int WEAPON_FLAG_MAGICAL = 0x01;
    public static final int WEAPON_FLAG_SILVER = 0x02;

    /** Fatigue costs: flat charge plus weapon weight times swing times rate. */
    public static final double ATTACK_FATIGUE_BASE = 2.0;
    public static final double ATTACK_FATIGUE_WEAPON_MULT = 0.25;
    public static final double BLOCK_FATIGUE_BASE = 4.0;
    public static final double BLOCK_FATIGUE_WEAPON_MULT = 1.0;

    /** Encumbrance fatigue terms (GMST fFatigueAttackMult and fFatigueBlockMult); both are 0 in vanilla data. */
    public static final double ATTACK_FATIGUE_ENC_MULT = 0.0;
    public static final double BLOCK_FATIGUE_ENC_MULT = 0.0;

    /**
     * Melee reach in world units before the weapon reach multiplier:
     * OpenMW {@code fCombatDistance}. The Morrowind.esm GMST value is
     * 128 (read from the installed ESM for the parity pass, not 100).
     * The product is the full center-to-center range; body radii are
     * not added on top (OpenMW's attack range already spans center to
     * center).
     */
    public static final double COMBAT_DISTANCE = 128.0;

    /** GMST fHandToHandReach (Morrowind.esm). */
    public static final float HAND_TO_HAND_REACH = 0.7460938f;

    /** GMST fFleeDistance (Tribunal.esm). */
    public static final float FLEE_DISTANCE = 3000.0f;

    /** GMST combat delays in seconds (Morrowind.esm). Declared for parity; actor cooldowns still use weapon speed. */
    public static final float COMBAT_DELAY_NPC = 0.1f;
    public static final float COMBAT_DELAY_CREATURE = 0.1f;

    /** GMST flee rating weights (Morrowind.esm). */
    public static final float AI_FLEE_HEALTH_MULT = 7.0f;
    public static final float AI_FLEE_FLEE_MULT = 0.3f;

    /** GMST AI action rating weights (Morrowind.esm). */
    public static final float AI_MELEE_WEAPON_MULT = 2.0f;
    public static final float AI_MELEE_ARMOR_MULT = 1.0f;
    public static final float AI_RANGE_MELEE_WEAPON_MULT = 5.0f;
    public static final float AI_MAGIC_SPELL_MULT = 3.0f;
    public static final float AI_RANGE_MAGIC_SPELL_MULT = 5.0f;

    /** Werewolf GMSTs (Tribunal.esm). */
    public static final int WEREWOLF_LEVEL_TO_ATTACK = 20;
    public static final int WEREWOLF_FLEE_MOD = 100;
    public static final float COMBAT_DISTANCE_WEREWOLF_MOD = 0.3f;

    /** Fight distance bias GMSTs (Morrowind.esm); see fightDistanceBias. */
    public static final int FIGHT_DISTANCE_BASE = 20;
    public static final float FIGHT_DISTANCE_MULTIPLIER = 0.005f;

    /** GMST fFightDispMult (Morrowind.esm); see fightDispositionBias. */
    public static final float FIGHT_DISP_MULT = 0.2f;

    /** GMST fWeaponDamageMult (Morrowind.esm); see reduceWeaponCondition. */
    public static final float WEAPON_DAMAGE_MULT = 0.1f;

    /** GMST fCombatCriticalStrikeMult (Morrowind.esm); see unaware melee hits. */
    public static final float COMBAT_CRITICAL_STRIKE_MULT = 4.0f;

    /** Sneak and awareness GMSTs (Morrowind.esm); see awarenessCheck. */
    public static final float SNEAK_SKILL_MULT = 1.0f;
    public static final float SNEAK_BOOT_MULT = -1.0f;
    public static final float SNEAK_DISTANCE_BASE = 0.5f;
    public static final float SNEAK_DISTANCE_MULTIPLIER = 0.002f;
    public static final float SNEAK_VIEW_MULT = 1.5f;
    public static final float SNEAK_NO_VIEW_MULT = 0.5f;
    /** GMST fSneakUseDist (Morrowind.esm); see the sneak training scan. */
    public static final float SNEAK_USE_DIST = 500.0f;
    /** GMST fSneakUseDelay (Morrowind.esm); see the sneak training scan. */
    public static final float SNEAK_USE_DELAY = 1.0f;

    /** GMST hit-contact angle tolerances (Morrowind.esm). Not degrees: the
     * code divides by 90 to get a sine tolerance (60 gives about 41.8 degrees). */
    public static final float COMBAT_ANGLE_XY = 60f;
    public static final float COMBAT_ANGLE_Z = 60f;

    /** OpenMW AI_REACTION_TIME (aitimer.hpp): the fixed aim-delta window. */
    public static final float AI_REACTION_TIME = 0.25f;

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
        /** Willpower and Destruction skill, for the elemental shield save roll when this fighter attacks. */
        public int willpower;
        public int destructionSkill;
        /** Rolled magic effect magnitudes that feed hit chance (OpenMW combat.cpp:320-341 @ f4bec41). */
        public double fortifyAttack;
        public double blind;
        public double chameleon;
        public double invisibility;
        public double sanctuary;
        /** Current fatigue pool; below zero switches the whole defense term off. */
        public double fatigueCurrent;
        /** Modified fatigue pool, for the elemental shield save roll. */
        public double fatigueMax;
        /** Resist and weakness to normal weapons magnitudes, percent. */
        public double resistNormalWeapons;
        public double weaknessToNormalWeapons;
        /** Weapon record flags and enchanted state of the held weapon, for normal-weapon resistance. */
        public int weaponFlags;
        public boolean weaponEnchanted;
        /** Whether a weapon is held at all (bare hands hold none). */
        public boolean hasWeapon;
        /** Normalized encumbrance 0..1 for the fatigue cost terms; both multipliers are 0 in vanilla data. */
        public double encumbranceNormalized;
        /** Sneak skill for awareness rolls (mechanicsmanagerimp.cpp:1627 @ f4bec41). */
        public int sneakSkill;
        /** Worn boots weight for the sneak term (mechanicsmanagerimp.cpp:1630-1638 @ f4bec41). */
        public double bootWeight;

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
     * pools 0.75.
     *
     * OpenMW creaturestats.cpp getFatigueTerm @ f4bec41: a modified
     * maximum whose floor is zero counts as fully rested (ratio 1),
     * and the ratio is floored at zero but never capped above, so
     * current fatigue over the modified maximum pushes the term
     * past 1.25.
     */
    public static double fatigueTerm(double current, double base) {
        double normalised = Math.floor(base) == 0 ? 1.0 : Math.max(0.0, current / base);
        return FATIGUE_BASE - FATIGUE_MULT * (1.0 - normalised);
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
        // OpenMW combat.cpp:310-344 @ f4bec41 (getHitChance).
        double defenseTerm = 0.0;
        if (def.fatigueCurrent >= 0) {
            if (!unaware) {
                defenseTerm = (def.agility / 5.0 + def.luck / 10.0) * def.fatigueTerm
                    + Math.min(100.0, def.sanctuary);
            }
            defenseTerm += Math.min(100.0, COMBAT_INVISO_MULT * def.chameleon);
            defenseTerm += Math.min(100.0, COMBAT_INVISO_MULT * def.invisibility);
        }
        double attackTerm = (att.skill + att.agility / 5.0 + att.luck / 10.0) * att.fatigueTerm
            + att.fortifyAttack - att.blind;
        // OpenMW returns round(...) with halves away from zero.
        double diff = attackTerm - defenseTerm;
        return (int) (diff >= 0 ? Math.floor(diff + 0.5) : Math.ceil(diff - 0.5));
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
        return weaponDamage(obj, attackType, attackStrength, strength, 1.0);
    }

    /**
     * Damage from a weapon record at a given item condition.
     * OpenMW combat.cpp:446-470 @ f4bec41 (adjustWeaponDamage):
     * normalized health scales the interpolation before the
     * Strength factor.
     */
    public static double weaponDamage(EsmObject obj, int attackType, double attackStrength, double strength,
                                      double normalizedHealth) {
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
        double base = min + (max - min) * clamp01(attackStrength);
        if (weaponHasHealth(obj.weaponType)) {
            base *= normalizedHealth;
        }
        return base * (DAMAGE_STRENGTH_BASE + strength * DAMAGE_STRENGTH_PER_POINT);
    }

    /**
     * Raw ranged damage: the weapon chop pair and the ammo chop
     * pair interpolate at the same draw fraction, then one
     * Strength scale applies to the sum. Slash, thrust, and
     * reach never enter. A null weapon deals nothing and a null
     * ammo contributes nothing.
     */
    public static double rangedDamage(EsmObject weapon, EsmObject ammo, double draw, double strength) {
        return rangedDamage(weapon, ammo, draw, strength, 1.0);
    }

    /**
     * Ranged damage at the bow's item condition. OpenMW
     * combat.cpp:252-262 @ f4bec41 (projectileHit): the weapon and
     * projectile interpolations sum, then adjustWeaponDamage
     * scales the sum by the bow condition and Strength.
     */
    public static double rangedDamage(EsmObject weapon, EsmObject ammo, double draw, double strength,
                                      double normalizedHealth) {
        if (weapon == null) {
            return 0.0;
        }
        double base = chopInterp(weapon.chopMin, weapon.chopMax, draw);
        if (ammo != null) {
            base += chopInterp(ammo.chopMin, ammo.chopMax, draw);
        }
        if (weaponHasHealth(weapon.weaponType)) {
            base *= normalizedHealth;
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

    /**
     * Bare-hand damage. OpenMW combat.cpp:472-508 @ f4bec41
     * (getHandToHandDamage).
     *
     * Skill times the swing-scaled slice between the min and max
     * hand-to-hand multipliers, then Strength over 40 (the default
     * launcher setting factors strength for everyone; there are no
     * werewolves in this port), then the health-damage tenth when
     * the victim is helpless. The swing fraction is not clamped.
     */
    public static double handToHandDamage(double skill, double strength,
                                          double attackStrength, boolean healthdmg) {
        double damage = skill * (HAND_TO_HAND_MIN_MULT
            + (HAND_TO_HAND_MAX_MULT - HAND_TO_HAND_MIN_MULT) * attackStrength);
        damage *= strength / 40.0;
        if (healthdmg) {
            damage *= HAND_TO_HAND_HEALTH_PER;
        }
        return damage;
    }

    /**
     * OpenMW combat.cpp:482,497-499 @ f4bec41 (inside
     * getHandToHandDamage): health damage when the victim is
     * paralyzed or knocked down, or always for a werewolf attacker.
     */
    public static boolean handToHandHealthDamage(boolean victimParalyzed, boolean victimKnockedDown,
                                                 boolean attackerWerewolf) {
        boolean healthdmg = victimParalyzed || victimKnockedDown;
        if (attackerWerewolf) {
            healthdmg = true;
        }
        return healthdmg;
    }

    /**
     * OpenMW combat.cpp:472-508 @ f4bec41 (getHandToHandDamage) with
     * the launcher strength setting and werewolf terms supplied:
     * strength over 40 applies only when factorStrength is 1, or 2
     * for a non-werewolf; a werewolf multiplies by the claw global;
     * healthdmg comes from {@link #handToHandHealthDamage}. The
     * swing fraction is not clamped.
     */
    public static double handToHandDamage(double skill, double strength, double attackStrength,
                                          boolean victimParalyzed, boolean victimKnockedDown,
                                          boolean attackerWerewolf, int factorStrength,
                                          double werewolfClawMult) {
        double damage = skill * (HAND_TO_HAND_MIN_MULT
            + (HAND_TO_HAND_MAX_MULT - HAND_TO_HAND_MIN_MULT) * attackStrength);
        boolean healthdmg = handToHandHealthDamage(victimParalyzed, victimKnockedDown, attackerWerewolf);
        if (factorStrength == 1 || (factorStrength == 2 && !attackerWerewolf)) {
            damage *= strength / 40.0;
        }
        if (attackerWerewolf) {
            damage *= werewolfClawMult;
        }
        if (healthdmg) {
            damage *= HAND_TO_HAND_HEALTH_PER;
        }
        return damage;
    }

    /**
     * Whether normal-weapon resistance applies to a weapon.
     * OpenMW combat.cpp:180-191 @ f4bec41 (isNormalWeapon). An empty
     * weapon (bare hands) is never a normal weapon; an enchanted
     * weapon counts as magical under the default settings.
     */
    public static boolean isNormalWeapon(boolean hasWeapon, int weaponFlags, boolean enchanted) {
        if (!hasWeapon) {
            return false;
        }
        boolean silver = (weaponFlags & WEAPON_FLAG_SILVER) != 0;
        boolean magical = (weaponFlags & WEAPON_FLAG_MAGICAL) != 0;
        return !silver && !magical && !enchanted;
    }

    /**
     * Normal-weapon resistance applied to raw damage.
     * OpenMW combat.cpp:193-207 @ f4bec41 (resistNormalWeapon). The
     * cut is capped at full immunity; weakness can push damage
     * above raw.
     */
    public static double resistNormalWeaponDamage(double damage, boolean normalWeapon,
                                                  double resistancePercent, double weaknessPercent) {
        if (!normalWeapon) {
            return damage;
        }
        double resistance = resistancePercent / 100.0;
        double weakness = weaknessPercent / 100.0;
        return damage * (1.0 - Math.min(1.0, resistance - weakness));
    }

    /**
     * OpenMW combat.cpp:205-206 @ f4bec41 (inside
     * resistNormalWeaponDamage): a player attacker whose normal
     * weapon is fully resisted (resistance minus weakness at
     * least a whole 1.0) gets the target-resists-weapons message.
     */
    public static boolean resistsAllNormalWeapons(double resistancePercent, double weaknessPercent,
                                                  boolean attackerIsPlayer) {
        double resistance = resistancePercent / 100.0;
        double weakness = weaknessPercent / 100.0;
        return resistance - weakness >= 1.0 && attackerIsPlayer;
    }

    /**
     * OpenMW combat.cpp:446-470 @ f4bec41 (adjustWeaponDamage).
     * Item health scales the rating only for types that carry
     * health; Strength scales by fDamageStrengthBase (0.5) plus
     * Strength times fDamageStrengthMult (0.1) times 0.1.
     */
    public static float adjustWeaponDamage(float damage, boolean hasHealth, double normalizedHealth,
                                           int strength) {
        if (hasHealth) {
            damage *= (float) normalizedHealth;
        }
        return damage * (float) (DAMAGE_STRENGTH_BASE + strength * DAMAGE_STRENGTH_PER_POINT);
    }

    /**
     * OpenMW combat.cpp:209-222 @ f4bec41 (applyWerewolfDamageMult):
     * silver weapons bite werewolves harder. enemyIsNpcWerewolf
     * folds the isNpc and isWerewolf checks; Java has no werewolf
     * state yet, so callers pass false.
     */
    public static float applyWerewolfSilverMult(float damage, int weaponFlags, boolean enemyIsNpcWerewolf) {
        if (damage == 0f) {
            return damage;
        }
        if ((weaponFlags & WEAPON_FLAG_SILVER) != 0 && enemyIsNpcWerewolf) {
            return damage * WEREWOLF_SILVER_MULT;
        }
        return damage;
    }

    /**
     * Damage one elemental shield deals to the attacker who just
     * landed a hit. OpenMW combat.cpp:346-399 @ f4bec41
     * (applyElementalShields, before its final scaleDamage step).
     *
     * The attacker saves with Destruction plus Willpower and Luck
     * slices, scaled by the same 1.25 fatigue curve. The roll is
     * 0 to 99; the chance saved caps at 100 together with the
     * attacker's element resistance.
     */
    public static double elementalShieldDamage(double magnitude, int destructionSkill,
                                                double willpower, double luck,
                                                double fatigueCurrent, double fatigueMax,
                                                double elementResistance, int saveRoll) {
        double saveTerm = destructionSkill + 0.2 * willpower + 0.1 * luck;
        double normalised = Math.floor(fatigueMax) == 0 ? 1.0 : Math.max(0.0, fatigueCurrent / fatigueMax);
        saveTerm *= 1.25 * normalised;
        double x = Math.max(0.0, saveTerm - saveRoll);
        x = Math.min(100.0, x + elementResistance);
        return ELEMENTAL_SHIELD_MULT * magnitude * (1.0 - 0.01 * x);
    }

    /**
     * OpenMW difficultyscaling.cpp:11-38 @ f4bec41 (scaleDamage):
     * damage against the player scales by fDifficultyMult times
     * the difficulty term (term positive) or the term over the
     * mult; damage by the player inverts it. Neither side being
     * the player leaves damage untouched. difficultyMult is the
     * GMST fDifficultyMult value supplied by the caller.
     */
    public static double scaleDamageForDifficulty(double damage, boolean victimIsPlayer,
                                                  boolean attackerIsPlayer, int difficulty,
                                                  double difficultyMult) {
        float difficultyTerm = 0.01f * difficulty;
        float x = 0f;
        if (victimIsPlayer) {
            if (difficultyTerm > 0f) {
                x = (float) difficultyMult * difficultyTerm;
            } else {
                x = difficultyTerm / (float) difficultyMult;
            }
        } else if (attackerIsPlayer) {
            if (difficultyTerm > 0f) {
                x = -difficultyTerm / (float) difficultyMult;
            } else {
                x = (float) difficultyMult * (-difficultyTerm);
            }
        }
        return damage * (1.0 + x);
    }

    /**
     * OpenMW combat.cpp:346-408 @ f4bec41 (applyElementalShields)
     * for one shield: the god-mode guard (a player attacker in god
     * mode takes nothing), the save-roll damage of
     * {@link #elementalShieldDamage}, then the scaleDamage step
     * with victim and attacker swapped. Note the swapped roles:
     * here the shield owner is the damage source, so
     * shieldOwnerIsPlayer scales as the attacker side.
     */
    public static double elementalShieldDamageScaled(double magnitude, int destructionSkill,
                                                      double willpower, double luck,
                                                      double fatigueCurrent, double fatigueMax,
                                                      double elementResistance, int saveRoll,
                                                      boolean attackerIsPlayerInGodMode,
                                                      boolean victimIsPlayer, boolean shieldOwnerIsPlayer,
                                                      int difficulty, double difficultyMult) {
        if (attackerIsPlayerInGodMode) {
            return 0.0;
        }
        double damage = elementalShieldDamage(magnitude, destructionSkill, willpower, luck,
            fatigueCurrent, fatigueMax, elementResistance, saveRoll);
        return scaleDamageForDifficulty(damage, victimIsPlayer, shieldOwnerIsPlayer,
            difficulty, difficultyMult);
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
     * OpenMW combat.cpp:71-96 @ f4bec41 (blockMeleeAttack gates):
     * the blocker needs an inventory store, must not be knocked
     * down, in hit recovery, or paralyzed, must be ready to block,
     * must wear a shield in the carried-left slot, and must have a
     * base node. All pure state supplied by the caller.
     */
    public static boolean blockAttemptAllowed(boolean hasInventoryStore, boolean knockedDown,
                                              boolean hitRecovery, boolean paralyzed,
                                              boolean readyToBlock, boolean hasShield,
                                              boolean hasBaseNode) {
        if (!hasInventoryStore) {
            return false;
        }
        if (knockedDown || hitRecovery || paralyzed) {
            return false;
        }
        if (!readyToBlock) {
            return false;
        }
        if (!hasShield) {
            return false;
        }
        return hasBaseNode;
    }

    /**
     * Weighted worn armor over a slot to item map. Cuirass counts
     * most, the big pieces count a tenth each, and gauntlets and
     * bracers count a twentieth. Empty slots add nothing.
     */
    public static double armorRating(Map<Integer, EsmObject> wornBySlot) {
        return armorRating(wornBySlot, null);
    }

    /**
     * Weighted worn armor at each piece's condition. combat/
     * local.lua:83-90 @ f4bec41 (getEffectiveArmorRating): the
     * piece rating scales by condition over record health. The
     * skill-adjusted rating OpenMW multiplies first (local.lua:73-81)
     * stays a separate gap; worn pieces read at record rating here.
     * {@code normalizedByRecord} maps lowercase record ids to
     * normalized health; missing entries read full.
     */
    public static double armorRating(Map<Integer, EsmObject> wornBySlot,
                                     Map<String, Double> normalizedByRecord) {
        if (wornBySlot == null || wornBySlot.isEmpty()) {
            return 0.0;
        }
        double rating = 0.0;
        for (Map.Entry<Integer, EsmObject> entry : wornBySlot.entrySet()) {
            EsmObject obj = entry.getValue();
            if (obj == null || entry.getKey() == null) {
                continue;
            }
            double piece = obj.armorRating;
            if (normalizedByRecord != null && obj.id != null) {
                Double normalized = normalizedByRecord.get(obj.id.toLowerCase(java.util.Locale.ROOT));
                if (normalized != null) {
                    piece *= normalized;
                }
            }
            rating += slotWeight(entry.getKey()) * piece;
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
        return Math.max(adjustDamageForArmor(damage, rating), 1.0);
    }

    /**
     * Damage left after the armor curve, without the minimum-one
     * floor. combat/local.lua:126-130 @ f4bec41
     * (adjustDamageForArmor): damage times the larger of its
     * share against damage plus rating and fCombatArmorMinMult.
     * Armor wear reads the gap between this and the incoming
     * damage (local.lua:182).
     */
    public static double adjustDamageForArmor(double damage, double rating) {
        double armor = Math.max(0.0, rating);
        return damage * Math.max(damage / (damage + armor), ARMOR_MIN_MULT);
    }

    /**
     * Fatigue a swing costs the attacker, hit or miss. Unarmed
     * swings cost the flat charge.
     * OpenMW combat.cpp:526-548 @ f4bec41 (applyFatigueLoss).
     */
    public static double attackFatigueCost(Fighter attacker) {
        Fighter att = orEmpty(attacker);
        double encumbrance = Math.min(1.0, att.encumbranceNormalized);
        double cost = ATTACK_FATIGUE_BASE + encumbrance * ATTACK_FATIGUE_ENC_MULT;
        if (att.weaponWeight != 0) {
            cost += att.weaponWeight * att.attackStrength * ATTACK_FATIGUE_WEAPON_MULT;
        }
        return cost;
    }

    /**
     * Fatigue a successful block costs the defender. Read the
     * weight off the attacker.
     * OpenMW combat.cpp:157-168 @ f4bec41 (inside blockMeleeAttack):
     * the defender pays, so callers pass the defender for the
     * encumbrance term and the attacker for the weapon term.
     */
    public static double blockFatigueCost(Fighter attacker) {
        return blockFatigueCost(attacker, attacker);
    }

    /** Block fatigue with separate attacker and defender snapshots. */
    public static double blockFatigueCost(Fighter attacker, Fighter defender) {
        Fighter att = orEmpty(attacker);
        Fighter def = orEmpty(defender);
        double encumbrance = Math.min(1.0, def.encumbranceNormalized);
        double cost = BLOCK_FATIGUE_BASE + encumbrance * BLOCK_FATIGUE_ENC_MULT;
        if (att.weaponWeight != 0) {
            cost += att.weaponWeight * att.attackStrength * BLOCK_FATIGUE_WEAPON_MULT;
        }
        return cost;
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
     * Weapon class for a record type, mirroring the weapontype.cpp
     * statics (weapontype.cpp:21-342 @ f4bec41). Types 0-8, the
     * pseudo types None (-1), Spell (-2), HandToHand (-3), and
     * PickProbe (-4), and unknown types (the ShortBlade fallback
     * at weapontype.cpp:419) are melee; 9-10 ranged; 11 thrown;
     * 12-13 ammunition.
     */
    public static int weaponClassFor(int weaponType) {
        return switch (weaponType) {
            case 9, 10 -> WEAPON_CLASS_RANGED;
            case 11 -> WEAPON_CLASS_THROWN;
            case 12, 13 -> WEAPON_CLASS_AMMO;
            default -> WEAPON_CLASS_MELEE;
        };
    }

    /** Whether the type's statics carry HasHealth (weapontype.cpp @ f4bec41): record types 0-10 only. */
    public static boolean weaponHasHealth(int weaponType) {
        return weaponType >= 0 && weaponType <= 10;
    }

    /**
     * Whether a record carries item condition (class.cpp:81-84
     * @ f4bec41 base false; weapon and armor classes override):
     * weapons of types 0-10 and all armor. Tool records
     * (lockpick, probe, repair) carry health in OpenMW too but
     * have no Java use sites yet.
     */
    public static boolean hasItemHealth(EsmObject obj) {
        if (obj == null) {
            return false;
        }
        if ("WEAP".equals(obj.rec)) {
            return weaponHasHealth(obj.weaponType);
        }
        return "ARMO".equals(obj.rec);
    }

    /** Record maximum condition (getItemMaxHealth): weapon or armor health. */
    public static int maxItemHealth(EsmObject obj) {
        if (obj == null) {
            return 0;
        }
        if ("WEAP".equals(obj.rec)) {
            return obj.weaponHealth;
        }
        return "ARMO".equals(obj.rec) ? obj.armorHealth : 0;
    }

    /** OpenMW class.cpp:86-92 @ f4bec41 (getItemHealth): -1 reads as maximum. */
    public static int itemHealthCurrent(EsmObject obj, ItemInstance inst) {
        int max = maxItemHealth(obj);
        if (inst == null || inst.charge == -1) {
            return max;
        }
        return inst.charge;
    }

    /** OpenMW class.cpp:94-104 @ f4bec41 (getItemNormalizedHealth): a zero maximum reads 0. */
    public static double itemHealthNormalized(EsmObject obj, ItemInstance inst) {
        int max = maxItemHealth(obj);
        if (max == 0) {
            return 0.0;
        }
        return (double) itemHealthCurrent(obj, inst) / (double) max;
    }

    /**
     * OpenMW combat.cpp:410-444 @ f4bec41 (reduceWeaponCondition),
     * the wear arithmetic only: a miss zeroes the damage first,
     * wear is at least 1 and fWeaponDamageMult of the post-adjust
     * damage, truncated, capped at the current condition. Callers
     * skip the write under godmode (Java has none) and unequip at 0.
     */
    public static int reducedWeaponCondition(int currentHealth, double damageAfterAdjust, boolean hit) {
        double damage = hit ? damageAfterAdjust : 0.0;
        float x = Math.max(1.0f, WEAPON_DAMAGE_MULT * (float) damage);
        int wear = (int) x;
        return currentHealth - Math.min(wear, currentHealth);
    }

    /**
     * OpenMW combat.cpp:150-156 @ f4bec41 (inside
     * blockMeleeAttack): a blocked shield loses int(damage)
     * condition, capped at its current condition.
     */
    public static int shieldWornCondition(int currentHealth, double damage) {
        return currentHealth - Math.min(currentHealth, (int) damage);
    }

    /**
     * OpenMW combat/local.lua:182 @ f4bec41 (applyArmor): the
     * condition delta sent for the picked armor piece is
     * floor(adjusted - original), applied as charge plus delta.
     */
    public static int armorWearDelta(double damageBeforeArmor, double damageAfterArmor) {
        return (int) Math.floor(damageAfterArmor - damageBeforeArmor);
    }

    /**
     * OpenMW combat/local.lua:132-164 @ f4bec41 (pickRandomArmor):
     * the weighted slot roll for armor wear. Returns an
     * EquipRules slot, redistributing shield hits when no shield
     * is worn and the setting asks for it.
     */
    public static int pickRandomArmorSlot(int roll0to99, boolean redistributeShieldHits, boolean hasShield) {
        if (roll0to99 >= 90) {
            if (redistributeShieldHits && !hasShield) {
                return roll0to99 >= 95 ? EquipRules.SLOT_CUIRASS : EquipRules.SLOT_LEFT_PAULDRON;
            }
            return EquipRules.SLOT_CARRIED_LEFT;
        }
        if (roll0to99 >= 85) {
            return EquipRules.SLOT_RIGHT_GAUNTLET;
        }
        if (roll0to99 >= 80) {
            return EquipRules.SLOT_LEFT_GAUNTLET;
        }
        if (roll0to99 >= 70) {
            return EquipRules.SLOT_RIGHT_PAULDRON;
        }
        if (roll0to99 >= 60) {
            return EquipRules.SLOT_LEFT_PAULDRON;
        }
        if (roll0to99 >= 50) {
            return EquipRules.SLOT_BOOTS;
        }
        if (roll0to99 >= 40) {
            return EquipRules.SLOT_GREAVES;
        }
        if (roll0to99 >= 30) {
            return EquipRules.SLOT_HELMET;
        }
        return EquipRules.SLOT_CUIRASS;
    }

    /**
     * Usage skill index for a record type from the weapontype.cpp
     * statics (@ f4bec41), including the pseudo types and the
     * ShortBlade fallback for unknown types.
     */
    public static int usageSkillFor(int weaponType) {
        return switch (weaponType) {
            case -4 -> SKILL_SECURITY;
            case -3, -2, -1 -> SKILL_HAND_TO_HAND;
            case 1, 2 -> SKILL_LONG_BLADE;
            case 3, 4, 5 -> SKILL_BLUNT_WEAPON;
            case 6 -> SKILL_SPEAR;
            case 7, 8 -> SKILL_AXE;
            case 9, 10, 11, 12, 13 -> SKILL_MARKSMAN;
            default -> SKILL_SHORT_BLADE;
        };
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
        return meleeReach(hasWeapon, weaponReach, false);
    }

    // OpenMW combat.cpp:590-600 @ f4bec41: weapon reach scales the combat
    // distance; bare hands use fHandToHandReach for NPCs and the plain
    // combat distance for creatures.
    public static double meleeReach(boolean hasWeapon, double weaponReach, boolean npcKind) {
        if (hasWeapon) {
            return COMBAT_DISTANCE * weaponReach;
        }
        return npcKind ? COMBAT_DISTANCE * HAND_TO_HAND_REACH : COMBAT_DISTANCE;
    }

    // OpenMW aicombataction.cpp @ f4bec41: combat range suggestions and
    // flee ratings. Pure math ports; see docs/parity ledgers for what is
    // wired into the fight step today and what still waits on AIDT.

    // OpenMW aicombataction.cpp:26-48 @ f4bec41
    public static float suggestCombatRange(boolean touch) {
        if (touch) {
            return (float) COMBAT_DISTANCE;
        }
        float distance = (float) COMBAT_DISTANCE * Math.max(2.0f, HAND_TO_HAND_REACH);
        return distance * 4;
    }

    // OpenMW aicombataction.cpp:26-48 @ f4bec41: the range-types form;
    // touch sorts to the plain combat distance, everything else to
    // four times the hand-to-hand distance.
    public static float suggestCombatRange(int rangeTypes) {
        if ((rangeTypes & MagicRules.RANGE_TOUCH) != 0) {
            return (float) COMBAT_DISTANCE;
        }
        float distance = (float) COMBAT_DISTANCE * Math.max(2.0f, HAND_TO_HAND_REACH);
        return distance * 4;
    }

    /**
     * OpenMW aicombataction.cpp:66,83 @ f4bec41
     * (ActionSpell/ActionEnchantedItem::getCombatRange): ranged
     * when the effect range types carry Target or Self.
     */
    public static boolean spellCombatRangeIsRanged(int rangeTypes) {
        return (rangeTypes & MagicRules.RANGE_TARGET) != 0
            || (rangeTypes & MagicRules.RANGE_SELF) != 0;
    }

    /** ActionWeapon::getCombatRange result (aicombataction.cpp:120-153 @ f4bec41). */
    public static final class WeaponCombatRange {
        public float range;
        public boolean ranged;
    }

    /**
     * OpenMW aicombataction.cpp:120-153 @ f4bec41
     * (ActionWeapon::getCombatRange): bare hands reach
     * fHandToHandReach times fCombatDistance; a non-melee weapon
     * class stands at fProjectileMaxSpeed flat (not times ammo
     * speed, unlike getMaxAttackDistance); melee reaches weapon
     * reach times fCombatDistance.
     */
    public static WeaponCombatRange weaponCombatRange(boolean hasWeapon, int weaponType,
                                                      float weaponReach) {
        WeaponCombatRange out = new WeaponCombatRange();
        out.ranged = false;
        if (!hasWeapon) {
            out.range = HAND_TO_HAND_REACH * (float) COMBAT_DISTANCE;
            return out;
        }
        if (weaponClassFor(weaponType) != WEAPON_CLASS_MELEE) {
            out.ranged = true;
            out.range = (float) PROJECTILE_MAX_SPEED;
            return out;
        }
        out.range = weaponReach * (float) COMBAT_DISTANCE;
        return out;
    }

    // OpenMW aicombataction.cpp:301-313 @ f4bec41. dist and dzAbs are the
    // caller-computed 3D distance and absolute height difference.
    public static float distanceMinusHalfExtents(float dist, float dzAbs,
                                                 float halfY1, float halfY2, boolean minusZDist) {
        if (minusZDist) {
            dist -= dzAbs;
        }
        return dist - halfY1 - halfY2;
    }

    /**
     * OpenMW aicombataction.cpp:315-426 @ f4bec41. weaponReach below 0
     * means no active weapon. targetEffectSpeed is the first target-range
     * effect speed of the selected spell or enchantment, or 0 when none
     * was found. hasSpellAndEnchant keeps OpenMW's && quirk literally:
     * the hand-to-hand branch needs both a selected spell and a selected
     * enchanted item.
     */
    public static float maxAttackDistance(float weaponReach, boolean weaponRanged, float ammoSpeed,
                                          boolean spellDraw, float targetEffectSpeed,
                                          boolean hasSpellAndEnchant, boolean werewolf) {
        float dist = 1.0f;
        if (weaponReach < 0f && hasSpellAndEnchant) {
            dist = HAND_TO_HAND_REACH;
        } else if (spellDraw) {
            dist = 1.0f;
            if (targetEffectSpeed > 0f) {
                dist = targetEffectSpeed;
            }
            dist *= Math.max(1000.0f, (float) MagicRules.TARGET_SPELL_MAX_SPEED);
        } else if (weaponReach >= 0f) {
            if (weaponRanged) {
                dist = (float) PROJECTILE_MAX_SPEED;
                dist *= ammoSpeed;
            } else if (weaponReach > 1f) {
                dist = weaponReach;
            }
        }
        dist = dist > 0f ? dist : 1.0f;
        float combatDistance = (float) COMBAT_DISTANCE;
        if (werewolf) {
            combatDistance *= (COMBAT_DISTANCE_WEREWOLF_MOD + 1.0f);
        }
        if (dist < combatDistance) {
            dist *= combatDistance;
        }
        return dist;
    }

    // OpenMW combat.cpp:550-569 @ f4bec41 (getFightDistanceBias). The
    // caller supplies the aggro distance (2D or 3D per canActorMoveByZAxis).
    public static float fightDistanceBias(float aggroDist) {
        return FIGHT_DISTANCE_BASE - FIGHT_DISTANCE_MULTIPLIER * aggroDist;
    }

    /** OpenMW mechanicsmanagerimp.cpp:47-55 @ f4bec41 (getFightDispositionBias). */
    public static float fightDispositionBias(float disposition) {
        return (50.0f - disposition) * FIGHT_DISP_MULT;
    }

    /**
     * OpenMW mechanicsmanagerimp.cpp:1864-1909 @ f4bec41
     * (isAggressive), werewolf terms aside (Java has no werewolf
     * state): calm blocks, already-in-combat reads aggressive, and
     * fight plus the truncated bias sum must reach 100.
     */
    public static boolean isAggressive(int fight, float fightDistanceBias, float fightDispositionBias,
                                       boolean calm, boolean alreadyInCombat) {
        if (alreadyInCombat) {
            return true;
        }
        if (calm) {
            return false;
        }
        int adjustedFight = fight + (int) (fightDistanceBias + fightDispositionBias);
        return adjustedFight >= 100;
    }

    /**
     * OpenMW mechanicsmanagerimp.cpp:383-394 @ f4bec41
     * (isSneaking): the sneak stance holds when the sneak
     * animation plays, or when the actor is airborne out of water
     * and flight in spite of no animation evidence.
     */
    public static boolean isSneaking(boolean stance, boolean animSneaking,
                                     boolean onGround, boolean swimming, boolean flying) {
        if (!stance) {
            return false;
        }
        if (animSneaking) {
            return true;
        }
        return !onGround && !swimming && !flying;
    }

    /**
     * OpenMW mechanicsmanagerimp.cpp:1612-1683 @ f4bec41
     * (awarenessCheck) with the roll supplied: the target hides by
     * its sneak term at distance and fatigue, the observer finds
     * by its own term scaled by facing (front 1.5, back 0.5), and
     * the roll must reach the gap. A zero-length sight vector
     * takes the front branch, as the NaN angle compares false.
     */
    public static boolean awarenessCheck(boolean observerDead, boolean observerEnabled,
                                         boolean targetSneaking, int targetSneakSkill,
                                         int targetAgility, int targetLuck, double targetFatigueTerm,
                                         double targetChameleon, double targetInvisibility,
                                         boolean targetIsNpc, boolean targetOnGround, double bootWeight,
                                         int observerSneakSkill, int observerAgility, int observerLuck,
                                         double observerBlind, double observerFatigueTerm,
                                         float targetX, float targetY, float targetZ,
                                         float observerX, float observerY, float observerZ,
                                         boolean hasObserverDir,
                                         float observerDirX, float observerDirY, float observerDirZ,
                                         int roll0to99) {
        if (observerDead || !observerEnabled) {
            return false;
        }
        double sneakTerm = 0.0;
        if (targetSneaking) {
            double boots = targetIsNpc && targetOnGround ? bootWeight * SNEAK_BOOT_MULT : 0.0;
            sneakTerm = SNEAK_SKILL_MULT * targetSneakSkill + 0.2 * targetAgility
                + 0.1 * targetLuck + boots;
        }
        double dx = targetX - observerX;
        double dy = targetY - observerY;
        double dz = targetZ - observerZ;
        double distTerm = SNEAK_DISTANCE_BASE
            + SNEAK_DISTANCE_MULTIPLIER * Math.sqrt(dx * dx + dy * dy + dz * dz);
        double x = sneakTerm * distTerm * targetFatigueTerm + targetChameleon;
        if (targetInvisibility > 0.0) {
            x += 100.0;
        }
        double obsTerm = observerSneakSkill + 0.2 * observerAgility + 0.1 * observerLuck - observerBlind;
        double y = 0.0;
        if (hasObserverDir) {
            double vecLen = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double dirLen = Math.sqrt((double) observerDirX * observerDirX
                + (double) observerDirY * observerDirY + (double) observerDirZ * observerDirZ);
            double dot = observerDirX * dx + observerDirY * dy + observerDirZ * dz;
            double angleRadians = Math.acos(dot / (dirLen * vecLen));
            if (angleRadians > Math.PI / 2.0) {
                y = obsTerm * observerFatigueTerm * SNEAK_NO_VIEW_MULT;
            } else {
                y = obsTerm * observerFatigueTerm * SNEAK_VIEW_MULT;
            }
        }
        double target = x - y;
        return roll0to99 >= target;
    }

    // OpenMW aicombataction.cpp:507-538 @ f4bec41
    public static float vanillaRateFlee(int flee, float healthRatio, int level,
                                        boolean actorIsNpc, boolean enemyIsNpc, boolean enemyWerewolf,
                                        float fightDistanceBias) {
        if (flee >= 100) {
            return flee;
        }
        float rating = (1.0f - healthRatio) * AI_FLEE_HEALTH_MULT + flee * AI_FLEE_FLEE_MULT;
        if (actorIsNpc && enemyIsNpc && enemyWerewolf && level < WEREWOLF_LEVEL_TO_ATTACK) {
            rating = WEREWOLF_FLEE_MOD;
        }
        if (rating != 0.0f) {
            rating += fightDistanceBias;
        }
        return rating;
    }

    // OpenMW aicombataction.cpp:540-554 @ f4bec41. fleeRating is
    // vanillaRateFlee's result; values under 100 never flee.
    public static boolean makeFleeDecision(float fleeRating, float antiFleeRating, boolean hasSummons) {
        if (fleeRating < 100.0f) {
            fleeRating = 0.0f;
        }
        if (fleeRating > antiFleeRating) {
            return true;
        }
        // Run away after summoning a creature if we have nothing to use but fists.
        return antiFleeRating == 0.0f && hasSummons;
    }

    /**
     * OpenMW aicombataction.cpp:251-299 @ f4bec41
     * (getBestActionRating): the best rating over enchanted items,
     * then weapons (rated with the best arrow and bolt ratings),
     * then spells, each winning only on a strictly greater score.
     * Potions are deliberately absent here, unlike
     * prepareNextAction. A werewolf NPC rates nothing. The caller
     * supplies the per-category ratings; null reads as empty.
     */
    public static float bestActionRating(boolean actorIsNpcWerewolf, float[] enchantedItemRatings,
                                         float[] weaponRatings, float[] spellRatings) {
        float bestActionRating = 0f;
        if (actorIsNpcWerewolf) {
            return bestActionRating;
        }
        if (enchantedItemRatings != null) {
            for (float rating : enchantedItemRatings) {
                if (rating > bestActionRating) {
                    bestActionRating = rating;
                }
            }
        }
        if (weaponRatings != null) {
            for (float rating : weaponRatings) {
                if (rating > bestActionRating) {
                    bestActionRating = rating;
                }
            }
        }
        if (spellRatings != null) {
            for (float rating : spellRatings) {
                if (rating > bestActionRating) {
                    bestActionRating = rating;
                }
            }
        }
        return bestActionRating;
    }

    /**
     * OpenMW weaponpriority.cpp:173-209 @ f4bec41
     * (vanillaRateWeaponAndAmmo). Damage maxima are the weapon
     * record's chop, slash, and thrust highs; ammoChopMax is the
     * ammunition's chop high. armorRating is the actor's merged
     * armor rating.
     */
    public static float vanillaRateWeaponAndAmmo(boolean hasWeapon, boolean weaponRanged,
                                                 int chopMax, int slashMax, int thrustMax,
                                                 boolean hasAmmo, int ammoChopMax,
                                                 int weaponSkill, double armorRating,
                                                 boolean enemySwimming) {
        if (!hasWeapon) {
            return 0f;
        }
        float skillMult = weaponSkill * 0.01f;
        float chopMult = AI_MELEE_WEAPON_MULT;
        float bonusDamage = 0f;
        if (weaponRanged) {
            if (hasAmmo && !enemySwimming) {
                bonusDamage = ammoChopMax;
                chopMult = AI_RANGE_MELEE_WEAPON_MULT;
            } else {
                chopMult = 0f;
            }
        }
        float chopRating = (chopMax + bonusDamage) * skillMult * chopMult;
        float slashRating = slashMax * skillMult * AI_MELEE_WEAPON_MULT;
        float thrustRating = thrustMax * skillMult * AI_MELEE_WEAPON_MULT;
        return (float) armorRating * AI_MELEE_ARMOR_MULT
            + Math.max(Math.max(chopRating, slashRating), thrustRating);
    }

    /**
     * OpenMW spellpriority.cpp:733-757 @ f4bec41 (vanillaRateSpell).
     * The first target-range effect picks the multiplier; a swimming
     * enemy zeroes a target spell's rating. successChance is
     * getSpellSuccessChance with its defaults (capped at 100,
     * magicka checked), supplied by the caller.
     */
    public static float vanillaRateSpell(boolean hasTargetEffect, double successChance,
                                         boolean enemySwimming) {
        float mult = AI_MAGIC_SPELL_MULT;
        if (hasTargetEffect) {
            mult = enemySwimming ? 0f : AI_RANGE_MAGIC_SPELL_MULT;
        }
        return (float) successChance * mult;
    }

    /**
     * OpenMW aicombat.cpp:663-679 @ f4bec41 (startAttackIfReady):
     * the attack cooldown is the base delay plus a 0.to99 roll at
     * one hundredth per point, capped at base plus 0.9.
     */
    public static float aiAttackCooldownSeconds(float baseDelay, int roll0to99) {
        return Math.min(baseDelay + 0.01f * roll0to99, baseDelay + 0.9f);
    }

    /**
     * OpenMW aicombat.cpp:40-44 @ f4bec41
     * (hitAttemptMatchesTarget): the actor's recorded hit-attempt
     * refnum, when set, names this target.
     */
    public static boolean hitAttemptMatchesTarget(boolean hitAttemptSet, int hitAttemptActorRefNum,
                                                  int targetRefNum) {
        return hitAttemptSet && targetRefNum == hitAttemptActorRefNum;
    }

    /**
     * OpenMW aicombat.cpp:199-201 @ f4bec41 (inside attack): an
     * unfightable player-side target whose fight was already
     * exchanged (either direction) forces fleeing instead of
     * ending combat.
     */
    public static boolean hitAttemptForcesFlee(boolean targetIsPlayerOrSidesWithPlayer,
                                               boolean actorHitAttemptMatches,
                                               boolean targetHitAttemptMatches) {
        return targetIsPlayerOrSidesWithPlayer
            && (actorHitAttemptMatches || targetHitAttemptMatches);
    }

    /**
     * OpenMW aicombat.cpp:686-695 @ f4bec41
     * (AiCombatStorage::updateAttack): the wind-up holds while the
     * controller is not ready to prepare again, the sampled
     * strength has not crossed the rolled strength, and the
     * sample is not the -1 no-reading sentinel.
     */
    public static boolean attackWindUpContinues(boolean readyToPrepareAttack, float attackStrength,
                                                float strength) {
        return !readyToPrepareAttack && attackStrength < strength && attackStrength != -1f;
    }

    /** AiCombatStorage::startCombatMove result (aicombat.cpp:533-624 @ f4bec41). */
    public static final class CombatMoveDecision {
        /** mMovement.mPosition[0] after the decision: the strafe sign, or 0. */
        public float strafe;
        /** mMovement.mPosition[1] after the decision: 0, or -1 backing up. */
        public float forward;
        /** mTimerCombatMove after the decision. */
        public float timerSeconds;
        public boolean combatMove;
    }

    /**
     * OpenMW aicombat.cpp:533-624 @ f4bec41
     * (AiCombatStorage::startCombatMove) with the world queries and
     * rolls injected: an existing strafe re-times at 0.1 plus 0.1
     * times its roll; otherwise a bipedal actor in melee flanks
     * past PI/4 for 0.2s, or dodges inside the target's combat
     * range at a quarter chance for 0.1 plus 0.1 times its roll,
     * stepping left or right on its sign roll. Forward is zeroed,
     * then a distant actor backs up unless the target is ranged,
     * already beyond 1.5 times its range, the actor is
     * underwater, or an obstacle or cliff sits behind.
     * targetCombatRange is the target weapon's ActionWeapon range
     * (see {@link #weaponCombatRange}); angleToTargetRadians is
     * the normalized heading difference.
     */
    public static CombatMoveDecision startCombatMoveDecision(float existingStrafe, boolean actorBipedal,
                                                             boolean distantCombat,
                                                             float angleToTargetRadians,
                                                             float distToTarget,
                                                             float targetCombatRange,
                                                             boolean targetUsesRanged,
                                                             boolean actorUnderwater,
                                                             boolean obstacleDetected,
                                                             boolean cliffDetected,
                                                             float rollClosedStrafeDuration,
                                                             float rollClosedDodgeChance,
                                                             float rollClosedDodgeDuration,
                                                             float rollProbabilityStrafeSign) {
        CombatMoveDecision out = new CombatMoveDecision();
        out.strafe = existingStrafe;
        out.forward = 0f;
        out.timerSeconds = 0f;
        out.combatMove = false;
        if (existingStrafe != 0f) {
            out.timerSeconds = 0.1f + 0.1f * rollClosedStrafeDuration;
            out.combatMove = true;
        } else if (actorBipedal && !distantCombat) {
            float moveDuration = 0f;
            if (Math.abs(angleToTargetRadians) > (float) (Math.PI / 4)) {
                moveDuration = 0.2f;
            } else if (distToTarget <= targetCombatRange && rollClosedDodgeChance < 0.25f) {
                moveDuration = 0.1f + 0.1f * rollClosedDodgeDuration;
            }
            if (moveDuration > 0f) {
                out.strafe = rollProbabilityStrafeSign < 0.5f ? 1.0f : -1.0f;
                out.timerSeconds = moveDuration;
                out.combatMove = true;
            }
        }
        out.forward = 0f;
        if (distantCombat) {
            if (targetUsesRanged || distToTarget > targetCombatRange * 1.5f) {
                return out;
            }
            if (actorUnderwater) {
                return out;
            }
            if (obstacleDetected) {
                return out;
            }
            if (cliffDetected) {
                return out;
            }
            out.forward = -1f;
        }
        return out;
    }

    /** Actor and enemy state for rateWeapon, assembled by the caller. */
    public static final class WeaponRatingContext {
        public Fighter attacker;
        public Fighter defender;
        public boolean defenderUnaware;
        public int strength;
        public boolean actorIsNpc;
        public int creatureCombat;
        public boolean actorUnderwater;
        public boolean enemyUnderwater;
        public float distMinusHalfExtents;
        public float enemyMaxAttackDistance;
        /** Enemy is an NPC werewolf; always false until werewolf state exists. */
        public boolean enemyWerewolf;
        public double enemyResistNormalPercent;
        public double enemyWeakNormalPercent;
    }

    /** One inventory weapon plus its per-instance rating inputs. */
    public static final class WeaponRatingInput {
        public EsmObject weapon;
        public int itemHealth;
        public double normalizedHealth = 1.0;
        /** Enchantment charge; -1 mirrors the unlimited sentinel. */
        public int enchantCharge = -1;
        public int enchantCastCost;
        /** rateEffects result for a WhenStrikes enchantment, else 0. */
        public float enchantRating;
        public boolean enchantWhenStrikes;
        /** Modified usage skill value; creatures pass their combat stat. */
        public int equipmentSkill;
    }

    /**
     * OpenMW weaponpriority.cpp:22-144 @ f4bec41 (rateWeapon).
     * typeFilter below 0 accepts every type except ammunition
     * class. A null defender mirrors the empty enemy early out.
     */
    public static float rateWeapon(WeaponRatingContext ctx, WeaponRatingInput in, int typeFilter,
                                   float arrowRating, float boltRating) {
        if (ctx == null || ctx.defender == null || in == null || in.weapon == null) {
            return 0f;
        }
        EsmObject weapon = in.weapon;
        boolean hasHealth = weaponHasHealth(weapon.weaponType);
        if (hasHealth && in.itemHealth == 0) {
            return 0f;
        }
        if (typeFilter != -1 && weapon.weaponType != typeFilter) {
            return 0f;
        }
        int weapclass = weaponClassFor(weapon.weaponType);
        if (typeFilter == -1 && weapclass == WEAPON_CLASS_AMMO) {
            return 0f;
        }
        float ratingMult = AI_MELEE_WEAPON_MULT;
        if (weapclass != WEAPON_CLASS_MELEE) {
            if (ctx.actorUnderwater || ctx.enemyUnderwater) {
                return 0f;
            }
            if (ctx.distMinusHalfExtents >= ctx.enemyMaxAttackDistance) {
                ratingMult = AI_RANGE_MELEE_WEAPON_MULT;
            }
        }
        float chop = (weapon.chopMin + weapon.chopMax) / 2f;
        float rating;
        if (weapclass == WEAPON_CLASS_THROWN) {
            rating = chop * 2f;
        } else if (weapclass != WEAPON_CLASS_MELEE) {
            rating = chop;
        } else {
            float slash = (weapon.slashMin + weapon.slashMax) / 2f;
            float thrust = (weapon.thrustMin + weapon.thrustMax) / 2f;
            rating = (slash * slash + thrust * thrust + chop * chop) / (slash + thrust + chop);
        }
        rating = adjustWeaponDamage(rating, hasHealth, in.normalizedHealth, ctx.strength);
        if (weapclass != WEAPON_CLASS_RANGED) {
            boolean enchanted = weapon.enchantId != null && !weapon.enchantId.isEmpty();
            rating = (float) resistNormalWeaponDamage(rating,
                isNormalWeapon(true, weapon.weaponFlags, enchanted),
                ctx.enemyResistNormalPercent, ctx.enemyWeakNormalPercent);
            rating = applyWerewolfSilverMult(rating, weapon.weaponFlags, ctx.enemyWerewolf);
        } else {
            int ammotype = ammoTypeFor(weapon.weaponType);
            if (ammotype == 12) {
                if (arrowRating <= 0f) {
                    rating = 0f;
                } else {
                    rating += arrowRating;
                }
            } else if (ammotype == 13) {
                if (boltRating <= 0f) {
                    rating = 0f;
                } else {
                    rating += boltRating;
                }
            }
        }
        if (in.enchantWhenStrikes) {
            if (in.enchantCharge == -1 || in.enchantCharge >= in.enchantCastCost
                || weapclass == WEAPON_CLASS_THROWN || weapclass == WEAPON_CLASS_AMMO) {
                rating += in.enchantRating;
            }
        }
        int value = in.equipmentSkill;
        if (value <= 0) {
            return 0f;
        }
        if (!ctx.actorIsNpc) {
            value = ctx.creatureCombat;
        }
        rating *= Math.max(0.01f, Math.min(1f, hitChance(ctx.attacker, ctx.defender, ctx.defenderUnaware) / 100f));
        if (weapclass != WEAPON_CLASS_AMMO) {
            rating *= weapon.weaponSpeed;
        }
        return rating * ratingMult;
    }

    /** Best ammunition pick from rateAmmo (weaponpriority.cpp:146-165 @ f4bec41). */
    public static final class AmmoPick {
        public float rating;
        public EsmObject weapon;
    }

    /**
     * OpenMW weaponpriority.cpp:146-171 @ f4bec41 (rateAmmo): the
     * strictly best rated item of the ammunition type wins.
     */
    public static AmmoPick rateAmmoPick(List<WeaponRatingInput> items, int ammoType,
                                        WeaponRatingContext ctx) {
        AmmoPick pick = new AmmoPick();
        if (items != null) {
            for (WeaponRatingInput in : items) {
                float rating = rateWeapon(ctx, in, ammoType, 0f, 0f);
                if (rating > pick.rating) {
                    pick.rating = rating;
                    pick.weapon = in.weapon;
                }
            }
        }
        return pick;
    }

    /** Rating-only overload (weaponpriority.cpp:167-171 @ f4bec41). */
    public static float rateAmmo(List<WeaponRatingInput> items, int ammoType, WeaponRatingContext ctx) {
        return rateAmmoPick(items, ammoType, ctx).rating;
    }

    /**
     * OpenMW aicombataction.cpp:428-505 @ f4bec41 (canFight), pure
     * form with the world queries injected as booleans: hidden and
     * awareness, the water mediums, line of sight, and the terrain
     * height under a levitating enemy.
     */
    public static boolean canFight(boolean enemyHidden, boolean awarenessPassed,
                                   boolean actorPureWater, boolean enemyWading,
                                   float maxAttackDistance, float distMinusHalfExtents, float absDz,
                                   boolean losClear,
                                   boolean actorPureLand, boolean enemyWaterWalking,
                                   boolean actorPureFlying, boolean enemySwimming,
                                   boolean actorBipedalOrCannotFly, boolean enemyLevitating,
                                   float actorZ, float enemyZ, boolean enemyExterior,
                                   float terrainHeightAtEnemy,
                                   boolean actorCanWalk, boolean actorBipedal,
                                   boolean actorLevitate, boolean actorSwimming,
                                   float distMinusHalfExtentsZ) {
        if (enemyHidden && !awarenessPassed) {
            return false;
        }
        if (actorPureWater && !enemyWading) {
            return false;
        }
        if (maxAttackDistance > distMinusHalfExtents && maxAttackDistance > absDz) {
            if (losClear) {
                return true;
            }
        }
        if (actorPureLand && enemyWaterWalking) {
            return false;
        }
        if ((actorPureFlying || actorPureLand) && enemySwimming) {
            return false;
        }
        if (actorBipedalOrCannotFly && enemyLevitating) {
            if (maxAttackDistance + actorZ < enemyZ) {
                if (enemyExterior && maxAttackDistance < enemyZ - terrainHeightAtEnemy) {
                    return false;
                }
            }
        }
        if (!actorCanWalk && !actorBipedal) {
            return true;
        }
        if (actorLevitate) {
            return true;
        }
        if (actorSwimming) {
            return true;
        }
        if (distMinusHalfExtentsZ <= 0f) {
            return false;
        }
        return true;
    }

    /**
     * OpenMW aicombat.cpp:730-749 @ f4bec41 (chooseBestAttack). Averages
     * are the integer means of each damage pair, as in C++. Note the
     * boundary quirks this keeps: roll 0 always picks slash, even for a
     * weapon with no slash damage.
     */
    public static int chooseBestAttack(int slashAvg, int chopAvg, int thrustAvg, float rollClosed) {
        float roll = rollClosed * (slashAvg + chopAvg + thrustAvg);
        if (roll <= slashAvg) {
            return ATTACK_SLASH;
        } else if (roll <= (slashAvg + thrustAvg)) {
            return ATTACK_THRUST;
        } else {
            return ATTACK_CHOP;
        }
    }

    /** chooseBestAttack over a weapon record's damage pairs. */
    public static int chooseBestAttack(EsmObject weapon, float rollClosed) {
        int slash = (weapon.slashMin + weapon.slashMax) / 2;
        int chop = (weapon.chopMin + weapon.chopMax) / 2;
        int thrust = (weapon.thrustMin + weapon.thrustMax) / 2;
        return chooseBestAttack(slash, chop, thrust, rollClosed);
    }

    /**
     * OpenMW aicombat.cpp:751-816 @ f4bec41 (AimDirToMovingTarget),
     * adapted to GL axes (y up): the perpendicular is dir cross up
     * instead of OpenMW's dir cross (0,0,1) in TES axes. dirToTarget is
     * the unnormalized vector to the target; out receives dir plus
     * target motion times the collision time. A projectile too slow for
     * the perpendicular speed returns the plain direction, as in OpenMW.
     */
    public static void aimDirToMovingTarget(float dirX, float dirY, float dirZ,
                                            float lastX, float lastY, float lastZ,
                                            float tgtX, float tgtY, float tgtZ,
                                            float duration, float projSpeed, float[] out) {
        float moveX = (tgtX - lastX) / duration;
        float moveY = (tgtY - lastY) / duration;
        float moveZ = (tgtZ - lastZ) / duration;
        float dist = (float) Math.sqrt(dirX * dirX + dirY * dirY + dirZ * dirZ);
        float perpX = -dirZ;
        float perpY = 0f;
        float perpZ = dirX;
        float perpLen = (float) Math.sqrt(perpX * perpX + perpY * perpY + perpZ * perpZ);
        if (perpLen > 1e-12f) {
            perpX /= perpLen;
            perpY /= perpLen;
            perpZ /= perpLen;
        } else {
            perpX = 0f;
            perpY = 0f;
            perpZ = 0f;
        }
        float dirLen = dist;
        float dirNx = dirLen > 1e-12f ? dirX / dirLen : 0f;
        float dirNy = dirLen > 1e-12f ? dirY / dirLen : 0f;
        float dirNz = dirLen > 1e-12f ? dirZ / dirLen : 0f;
        float velPerp = moveX * perpX + moveY * perpY + moveZ * perpZ;
        float velDir = moveX * dirNx + moveY * dirNy + moveZ * dirNz;
        float tCollision = 0f;
        float projVelDirSquared = projSpeed * projSpeed - velPerp * velPerp;
        if (projVelDirSquared > 0f) {
            float moveLen = (float) Math.sqrt(moveX * moveX + moveY * moveY + moveZ * moveZ);
            float moveNx = moveLen > 1e-12f ? moveX / moveLen : 0f;
            float moveNy = moveLen > 1e-12f ? moveY / moveLen : 0f;
            float moveNz = moveLen > 1e-12f ? moveZ / moveLen : 0f;
            float projDistDiff = dirX * moveNx + dirY * moveNy + dirZ * moveNz;
            projDistDiff = (float) Math.sqrt(Math.max(0f, dist * dist - projDistDiff * projDistDiff));
            tCollision = projDistDiff / ((float) Math.sqrt(projVelDirSquared) - velDir);
        }
        out[0] = dirX + moveX * tCollision;
        out[1] = dirY + moveY * tCollision;
        out[2] = dirZ + moveZ * tCollision;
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

    // OpenMW combat.cpp:578-588 @ f4bec41: center distance minus both
    // forward half extents. The caller passes the 3D center distance.
    public static float distanceToBounds(float centerDist, float halfY1, float halfY2) {
        return centerDist - halfY1 - halfY2;
    }

    // OpenMW combat.cpp:571-576 and pathfinding.hpp:32-40 @ f4bec41:
    // actors that swim or fly measure ignoring Z; everyone else is 3D.
    public static float aggroDistance(float dx, float dy, float dz, boolean canMoveByZ) {
        if (canMoveByZ) {
            return (float) Math.sqrt(dx * dx + dy * dy);
        }
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    // OpenMW combat.cpp:602-606 @ f4bec41: strict reach on height and bounds distance.
    public static boolean isInMeleeReach(float heightDiffAbs, float boundsDist, float reach) {
        return heightDiffAbs < reach && boundsDist < reach;
    }

    /**
     * OpenMW combat.cpp:651-662 @ f4bec41, the horizontal half of
     * getHitContact. The target direction is normalized; behind is out
     * (dot at most 0), and the perpendicular dot (the sine of the angle
     * between facing and target) may not exceed the fCombatAngleXY
     * tolerance over 90. Facing must be unit length, as in OpenMW.
     */
    public static boolean inHitArc(double fwdX, double fwdY, double toX, double toY) {
        double len = Math.sqrt(toX * toX + toY * toY);
        if (len <= 0) {
            return false;
        }
        double nx = toX / len;
        double ny = toY / len;
        if (nx * fwdX + ny * fwdY <= 0) {
            return false;
        }
        double perp = nx * fwdY - ny * fwdX;
        return Math.abs(perp) <= COMBAT_ANGLE_XY / 90f;
    }

    /**
     * OpenMW combat.cpp:665-678 @ f4bec41, the vertical half of
     * getHitContact. feetZ and headZ are the z components of the
     * normalized eye-to-feet and eye-to-head directions.
     */
    public static boolean verticalAngleOk(float verticalAngle, float feetZ, float headZ) {
        float tolerance = COMBAT_ANGLE_Z / 90f;
        return !(verticalAngle - headZ > tolerance || verticalAngle - feetZ < -tolerance);
    }

    /**
     * One full strike in order. The attacker pays fatigue hit or
     * miss. A failed hit roll deals nothing. A shield inside its
     * arc with a passing block roll zeroes the damage and costs
     * the defender block fatigue. Otherwise raw damage takes
     * normal-weapon resistance, the knockout multiplier when the
     * victim is down or unaware, then armor reduction.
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
        boolean normal = isNormalWeapon(att.hasWeapon, att.weaponFlags, att.weaponEnchanted);
        return resolveInternal(rawDamage, attacker, defender, unaware, blockAngleOk, defenderStill,
            critical, hitRoll, blockRoll, alwaysHit, normal);
    }

    private static Strike resolveInternal(double rawDamage, Fighter attacker, Fighter defender,
                                          boolean unaware, boolean blockAngleOk, boolean defenderStill,
                                          boolean critical, int hitRoll, int blockRoll,
                                          boolean alwaysHit, boolean normalWeapon) {
        return resolveInternal(rawDamage, attacker, defender, unaware, blockAngleOk, defenderStill,
            critical, hitRoll, blockRoll, alwaysHit, normalWeapon, 0, false);
    }

    private static Strike resolveInternal(double rawDamage, Fighter attacker, Fighter defender,
                                          boolean unaware, boolean blockAngleOk, boolean defenderStill,
                                          boolean critical, int hitRoll, int blockRoll,
                                          boolean alwaysHit, boolean normalWeapon,
                                          int projectileWeaponFlags, boolean victimIsNpcWerewolf) {
        Fighter att = orEmpty(attacker);
        Fighter def = orEmpty(defender);
        double fatigueCost = attackFatigueCost(att);
        if (!alwaysHit && hitRoll >= hitChance(att, def, unaware)) {
            return new Strike(false, false, 0.0, fatigueCost, 0.0);
        }
        if (def.hasShield && blockAngleOk
            && blockRoll < blockChance(att, def, defenderStill)) {
            return new Strike(true, true, 0.0, fatigueCost, blockFatigueCost(att, def));
        }
        double damage = rawDamage;
        // OpenMW combat.cpp:269-288 @ f4bec41: normal-weapon
        // resistance first, then the knockout multiplier. The
        // critical flag carries the knocked-down-or-unaware state.
        damage = resistNormalWeaponDamage(damage, normalWeapon,
            def.resistNormalWeapons, def.weaknessToNormalWeapons);
        // OpenMW combat.cpp:272 @ f4bec41 (projectileHit): the werewolf
        // silver multiplier reads the projectile record and lands after
        // normal-weapon resistance, before the knockout multiplier.
        // Melee callers pass no projectile flags here; they pre-apply
        // the same helper to the raw damage instead.
        damage = applyWerewolfSilverMult((float) damage, projectileWeaponFlags, victimIsNpcWerewolf);
        if (critical) {
            damage *= KO_DAMAGE_MULT;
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

    /**
     * OpenMW combat.cpp:269-271 @ f4bec41 (projectileHit): normal
     * weapon resistance is consulted for a shot when the weapon
     * is its own projectile (thrown), when the
     * only-appropriate-ammunition setting is on, or when the
     * launcher itself is a normal weapon. The resistance then
     * reads the projectile (ammo), not the launcher.
     */
    public static boolean projectileResistNormalApplies(boolean weaponIsProjectile,
                                                        boolean onlyAppropriateAmmunitionBypassesResistance,
                                                        boolean launcherIsNormalWeapon) {
        return weaponIsProjectile || onlyAppropriateAmmunitionBypassesResistance
            || launcherIsNormalWeapon;
    }

    /**
     * As {@link #resolveRanged} with the projectile-side normal
     * weapon verdict: OpenMW combat.cpp:269-272 @ f4bec41 reads
     * resistance off the ammo record (or the thrown weapon
     * itself) once {@link #projectileResistNormalApplies} passes,
     * so callers pass that combined verdict here as
     * projectileNormalWeapon. The launcher snapshot still drives
     * the hit roll and release fatigue.
     */
    public static Strike resolveRanged(double rawDamage, Fighter attacker, Fighter defender,
                                       boolean unaware, boolean critical, int hitRoll,
                                       boolean alwaysHit, boolean projectileNormalWeapon) {
        return resolveInternal(rawDamage, attacker, defender, unaware, false, false,
            critical, hitRoll, 0, alwaysHit, projectileNormalWeapon);
    }

    /**
     * As {@link #resolveRanged(double, Fighter, Fighter, boolean, boolean, int, boolean, boolean)}
     * with the projectile-side silver verdict: OpenMW combat.cpp:209-222,272
     * @ f4bec41 (applyWerewolfDamageMult inside projectileHit) reads the
     * silver flag off the projectile record, never the launcher: the ammo
     * record for a bow or crossbow shot, the thrown weapon itself when it
     * is its own projectile. Callers pass that record's weapon flags (0
     * when there is no projectile record) and fold the victim's isNpc and
     * isWerewolf checks into victimIsNpcWerewolf. The multiplier lands
     * after normal-weapon resistance and before the knockout multiplier
     * (combat.cpp:269-288 @ f4bec41), then armor.
     */
    public static Strike resolveRanged(double rawDamage, Fighter attacker, Fighter defender,
                                       boolean unaware, boolean critical, int hitRoll,
                                       boolean alwaysHit, boolean projectileNormalWeapon,
                                       int projectileWeaponFlags, boolean victimIsNpcWerewolf) {
        return resolveInternal(rawDamage, attacker, defender, unaware, false, false,
            critical, hitRoll, 0, alwaysHit, projectileNormalWeapon,
            projectileWeaponFlags, victimIsNpcWerewolf);
    }

    private static Fighter orEmpty(Fighter fighter) {
        return fighter == null ? new Fighter() : fighter;
    }

    private static double clamp01(double value) {
        return value < 0.0 ? 0.0 : value > 1.0 ? 1.0 : value;
    }
}

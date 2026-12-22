package io.github.jvmmw.esm;

import io.github.jvmmw.actor.EffectInstance;

import java.util.List;

/**
 * Pure magic numbers: effect and spell costs, cast chance,
 * resistance, magnitude rolls, tick amounts, and bolt speed.
 * Nothing here rolls dice, reads cells, or stores live effects;
 * the caller hands in every roll and reads the answers back.
 * The live-effect storage and tick live in
 * {@code io.github.jvmmw.actor.EffectInstances}.
 *
 * Tuning numbers are the vanilla defaults named at the top of
 * the class. Modded GMST values are not read, as in
 * {@link CombatRules}.
 */
public final class MagicRules {
    /** Number of effect kinds in the fixed table. */
    public static final int EFFECT_COUNT = 143;

    /**
     * Vanilla {@code fEffectCostMult} GMST value. Confirmed against the
     * shipped Morrowind.esm at phase 84 implementation (same direct
     * GMST parse as {@link #TARGET_SPELL_MAX_SPEED}).
     */
    public static final double EFFECT_COST_MULT = 0.5;

    /** Effect cost methods (OpenMW spellutil.hpp EffectCostMethod @ f4bec41). */
    public static final int COST_GAME_SPELL = 0;
    public static final int COST_PLAYER_SPELL = 1;
    public static final int COST_GAME_ENCHANTMENT = 2;
    public static final int COST_GAME_POTION = 3;

    /** GMST iAlchemyMod: potion cost multiplier (spellutil.cpp:75 @ f4bec41). */
    public static final int ALCHEMY_MOD = 2;
    /** GMST iMagicItemChargeOnce (spellutil.cpp:151 @ f4bec41). */
    public static final int CHARGE_ONCE = 1;
    /** GMST iMagicItemChargeStrike (spellutil.cpp:156 @ f4bec41). */
    public static final int CHARGE_STRIKE = 10;
    /** GMST iMagicItemChargeUse (spellutil.cpp:161 @ f4bec41). */
    public static final int CHARGE_USE = 5;
    /** GMST iMagicItemChargeConst (spellutil.cpp:166 @ f4bec41). */
    public static final int CHARGE_CONST = 10;
    /** GMST fMagicItemRechargePerSecond (Morrowind.esm); see rechargedCharge. */
    public static final float MAGIC_ITEM_RECHARGE_PER_SECOND = 0.05f;
    /** GMST fEnduranceMod (spellutil.cpp:213 @ f4bec41). */
    public static final float ENDURANCE_MOD = 0.1f;
    /** GMST fIntelligenceMod (spellutil.cpp:217 @ f4bec41). */
    public static final float INTELLIGENCE_MOD = 0.2f;
    /** GMST fFatigueSpellBase (worldimp.cpp:2854 @ f4bec41); 0 in vanilla data. */
    public static final float FATIGUE_SPELL_BASE = 0f;
    /** GMST fFatigueSpellMult (worldimp.cpp:2857 @ f4bec41); 0 in vanilla data. */
    public static final float FATIGUE_SPELL_MULT = 0f;

    /**
     * Vanilla {@code fTargetSpellMaxSpeed} GMST value. Confirmed
     * against the shipped Morrowind.esm at phase 84 implementation
     * (GMST record parsed directly; no GMST parser exists here).
     */
    public static final double TARGET_SPELL_MAX_SPEED = 1000.0;

    /** Resistance roll base chance before the caster scale. */
    public static final double RESIST_BASE_CHANCE = 50.0;

    /** Magic effect flag bits (MEDT). */
    public static final int FLAG_NO_DURATION = 0x4;
    public static final int FLAG_NO_MAGNITUDE = 0x8;
    public static final int FLAG_HARMFUL = 0x10;
    public static final int FLAG_APPLIED_ONCE = 0x1000;
    public static final int FLAG_NON_RECASTABLE = 0x4000;
    /** Unreflectable bit (loadmgef.hpp:53 @ f4bec41): the effect always lands normally. */
    public static final int FLAG_UNREFLECTABLE = 0x10000;
    /** Bits a legacy MEDT may set; every other bit comes from the hardcoded table. */
    public static final int FLAG_MODIFIABLE_MASK = 0xE00;

    /** Effect kinds this port ticks or reads as passive aggregates. */
    public static final int EFFECT_FIRE_SHIELD = 4;
    public static final int EFFECT_LIGHTNING_SHIELD = 5;
    public static final int EFFECT_FROST_SHIELD = 6;
    public static final int EFFECT_BURDEN = 7;
    public static final int EFFECT_FEATHER = 8;
    public static final int EFFECT_FIRE_DAMAGE = 14;
    public static final int EFFECT_SHOCK_DAMAGE = 15;
    public static final int EFFECT_FROST_DAMAGE = 16;
    public static final int EFFECT_DRAIN_ATTRIBUTE = 17;
    public static final int EFFECT_DRAIN_HEALTH = 18;
    public static final int EFFECT_DRAIN_MAGICKA = 19;
    public static final int EFFECT_DRAIN_FATIGUE = 20;
    public static final int EFFECT_DRAIN_SKILL = 21;
    public static final int EFFECT_DAMAGE_ATTRIBUTE = 22;
    public static final int EFFECT_DAMAGE_HEALTH = 23;
    public static final int EFFECT_DAMAGE_MAGICKA = 24;
    public static final int EFFECT_DAMAGE_FATIGUE = 25;
    public static final int EFFECT_DAMAGE_SKILL = 26;
    public static final int EFFECT_POISON = 27;
    public static final int EFFECT_WEAKNESS_TO_FIRE = 28;
    public static final int EFFECT_WEAKNESS_TO_FROST = 29;
    public static final int EFFECT_WEAKNESS_TO_SHOCK = 30;
    public static final int EFFECT_WEAKNESS_TO_MAGICKA = 31;
    public static final int EFFECT_WEAKNESS_TO_COMMON_DISEASE = 32;
    public static final int EFFECT_WEAKNESS_TO_BLIGHT_DISEASE = 33;
    public static final int EFFECT_WEAKNESS_TO_CORPRUS_DISEASE = 34;
    public static final int EFFECT_WEAKNESS_TO_POISON = 35;
    public static final int EFFECT_WEAKNESS_TO_NORMAL_WEAPONS = 36;
    public static final int EFFECT_DISINTEGRATE_WEAPON = 37;
    public static final int EFFECT_DISINTEGRATE_ARMOR = 38;
    public static final int EFFECT_INVISIBILITY = 39;
    public static final int EFFECT_CHAMELEON = 40;
    public static final int EFFECT_SANCTUARY = 42;
    public static final int EFFECT_CHARM = 44;
    public static final int EFFECT_PARALYZE = 45;
    public static final int EFFECT_SILENCE = 46;
    public static final int EFFECT_BLIND = 47;
    public static final int EFFECT_SOUND = 48;
    public static final int EFFECT_CALM_HUMANOID = 49;
    public static final int EFFECT_CALM_CREATURE = 50;
    public static final int EFFECT_FRENZY_HUMANOID = 51;
    public static final int EFFECT_FRENZY_CREATURE = 52;
    public static final int EFFECT_DEMORALIZE_HUMANOID = 53;
    public static final int EFFECT_DEMORALIZE_CREATURE = 54;
    public static final int EFFECT_RALLY_HUMANOID = 55;
    public static final int EFFECT_RALLY_CREATURE = 56;
    public static final int EFFECT_RESTORE_ATTRIBUTE = 74;
    public static final int EFFECT_RESTORE_HEALTH = 75;
    public static final int EFFECT_RESTORE_MAGICKA = 76;
    public static final int EFFECT_RESTORE_FATIGUE = 77;
    public static final int EFFECT_RESTORE_SKILL = 78;
    public static final int EFFECT_FORTIFY_ATTRIBUTE = 79;
    public static final int EFFECT_FORTIFY_HEALTH = 80;
    public static final int EFFECT_FORTIFY_MAGICKA = 81;
    public static final int EFFECT_FORTIFY_FATIGUE = 82;
    public static final int EFFECT_FORTIFY_SKILL = 83;
    public static final int EFFECT_ABSORB_ATTRIBUTE = 85;
    public static final int EFFECT_ABSORB_HEALTH = 86;
    public static final int EFFECT_ABSORB_MAGICKA = 87;
    public static final int EFFECT_ABSORB_FATIGUE = 88;
    public static final int EFFECT_ABSORB_SKILL = 89;
    public static final int EFFECT_RESIST_FIRE = 90;
    public static final int EFFECT_RESIST_FROST = 91;
    public static final int EFFECT_RESIST_SHOCK = 92;
    public static final int EFFECT_RESIST_MAGICKA = 93;
    public static final int EFFECT_RESIST_COMMON_DISEASE = 94;
    public static final int EFFECT_RESIST_BLIGHT_DISEASE = 95;
    public static final int EFFECT_RESIST_CORPRUS_DISEASE = 96;
    public static final int EFFECT_RESIST_POISON = 97;
    public static final int EFFECT_RESIST_NORMAL_WEAPONS = 98;
    public static final int EFFECT_RESIST_PARALYSIS = 99;
    public static final int EFFECT_SPELL_ABSORPTION = 67;
    public static final int EFFECT_REFLECT = 68;
    public static final int EFFECT_SWIFT_SWIM = 1;
    public static final int EFFECT_WATER_WALKING = 2;
    public static final int EFFECT_JUMP = 9;
    public static final int EFFECT_LEVITATE = 10;
    public static final int EFFECT_FORTIFY_ATTACK = 117;
    public static final int EFFECT_TURN_UNDEAD = 101;
    public static final int EFFECT_CORPRUS = 132;
    public static final int EFFECT_VAMPIRISM = 133;
    public static final int EFFECT_DISPEL = 57;
    public static final int EFFECT_CURE_COMMON_DISEASE = 69;
    public static final int EFFECT_CURE_BLIGHT_DISEASE = 70;
    public static final int EFFECT_CURE_CORPRUS_DISEASE = 71;
    public static final int EFFECT_CURE_POISON = 72;
    public static final int EFFECT_CURE_PARALYZATION = 73;
    public static final int EFFECT_REMOVE_CURSE = 100;
    public static final int EFFECT_SUN_DAMAGE = 135;
    /** Vanilla GMST fMagicSunBlockedMult (spelleffects.cpp:757-760 @ f4bec41). */
    public static final float SUN_BLOCKED_MULT = 0.5f;

    /**
     * Sun-damage scale (spelleffects.cpp:756-761 @ f4bec41): the greater
     * of sun visibility and the blocked multiplier, times the risen
     * percentage, clamped to 0..1. The caller gates on exterior cells.
     */
    public static float sunDamageScale(float sunPercentage, float sunVisibility) {
        float scale = Math.max(sunVisibility * sunPercentage, SUN_BLOCKED_MULT * sunPercentage);
        return Math.max(0f, Math.min(1f, scale));
    }
    public static final int EFFECT_WATER_BREATHING = 0;
    public static final int EFFECT_SHIELD = 3;
    public static final int EFFECT_SLOW_FALL = 11;
    public static final int EFFECT_LOCK = 12;
    public static final int EFFECT_OPEN = 13;
    public static final int EFFECT_LIGHT = 41;
    public static final int EFFECT_NIGHT_EYE = 43;
    public static final int EFFECT_SOULTRAP = 58;
    public static final int EFFECT_TELEKINESIS = 59;
    public static final int EFFECT_MARK = 60;
    public static final int EFFECT_RECALL = 61;
    public static final int EFFECT_DIVINE_INTERVENTION = 62;
    public static final int EFFECT_ALMSIVI_INTERVENTION = 63;
    public static final int EFFECT_DETECT_ANIMAL = 64;
    public static final int EFFECT_DETECT_ENCHANTMENT = 65;
    public static final int EFFECT_DETECT_KEY = 66;
    public static final int EFFECT_FORTIFY_MAXIMUM_MAGICKA = 84;
    public static final int EFFECT_COMMAND_CREATURE = 118;
    public static final int EFFECT_COMMAND_HUMANOID = 119;
    public static final int EFFECT_BOUND_DAGGER = 120;
    public static final int EFFECT_BOUND_LONGSWORD = 121;
    public static final int EFFECT_BOUND_MACE = 122;
    public static final int EFFECT_BOUND_BATTLE_AXE = 123;
    public static final int EFFECT_BOUND_SPEAR = 124;
    public static final int EFFECT_BOUND_LONGBOW = 125;
    public static final int EFFECT_EXTRA_SPELL = 126;
    public static final int EFFECT_BOUND_CUIRASS = 127;
    public static final int EFFECT_BOUND_HELM = 128;
    public static final int EFFECT_BOUND_BOOTS = 129;
    public static final int EFFECT_BOUND_SHIELD = 130;
    public static final int EFFECT_BOUND_GLOVES = 131;
    public static final int EFFECT_STUNTED_MAGICKA = 136;
    public static final int EFFECT_SUMMON_SCAMP = 102;
    public static final int EFFECT_SUMMON_CLANNFEAR = 103;
    public static final int EFFECT_SUMMON_DAEDROTH = 104;
    public static final int EFFECT_SUMMON_DREMORA = 105;
    public static final int EFFECT_SUMMON_ANCESTRAL_GHOST = 106;
    public static final int EFFECT_SUMMON_SKELETAL_MINION = 107;
    public static final int EFFECT_SUMMON_BONEWALKER = 108;
    public static final int EFFECT_SUMMON_GREATER_BONEWALKER = 109;
    public static final int EFFECT_SUMMON_BONELORD = 110;
    public static final int EFFECT_SUMMON_WINGED_TWILIGHT = 111;
    public static final int EFFECT_SUMMON_HUNGER = 112;
    public static final int EFFECT_SUMMON_GOLDEN_SAINT = 113;
    public static final int EFFECT_SUMMON_FLAME_ATRONACH = 114;
    public static final int EFFECT_SUMMON_FROST_ATRONACH = 115;
    public static final int EFFECT_SUMMON_STORM_ATRONACH = 116;
    public static final int EFFECT_SUMMON_CENTURION_SPHERE = 134;
    public static final int EFFECT_SUMMON_FABRICANT = 137;
    public static final int EFFECT_SUMMON_WOLF = 138;
    public static final int EFFECT_SUMMON_BEAR = 139;
    public static final int EFFECT_SUMMON_BONEWOLF = 140;
    public static final int EFFECT_SUMMON_CREATURE04 = 141;
    public static final int EFFECT_SUMMON_CREATURE05 = 142;

    /** Range type bitflags (spellpriority.hpp:19-24 @ f4bec41). */
    public static final int RANGE_SELF = 0x1;
    public static final int RANGE_TOUCH = 0x10;
    public static final int RANGE_TARGET = 0x100;
    /** EsmEffect.range values: self, touch, target. */
    public static final int EFFECT_RANGE_SELF = 0;
    public static final int EFFECT_RANGE_TOUCH = 1;
    public static final int EFFECT_RANGE_TARGET = 2;

    /**
     * Stored-order skill index per school index (MEDT order:
     * Alteration, Conjuration, Destruction, Illusion, Mysticism,
     * Restoration).
     */
    public static final int[] SCHOOL_SKILL = {11, 13, 10, 12, 14, 15};

    /** School names in MEDT order. */
    public static final String[] SCHOOL_NAMES = {
        "Alteration", "Conjuration", "Destruction", "Illusion", "Mysticism", "Restoration",
    };

    /** Effect range names in stored order. */
    public static final String[] RANGE_NAMES = {"self", "touch", "target"};

    /** Target-range lines cost half again as much. */
    private static final float TARGET_RANGE_MULT = 1.5f;

    /** Fixed per-effect flags ORed into legacy MEDT flags, by effect index. */
    public static final int[] HARDCODED_FLAGS = {
        0x11c8, 0x11c0, 0x11c8, 0x11e0, 0x11e0, 0x11e0, 0x11e0,
        0x11d0, 0x11c0, 0x11c0, 0x11e0, 0x11c0, 0x11184, 0x11184, 0x1f0, 0x1f0, 0x1f0, 0x11d2, 0x11f0, 0x11d0,
        0x11d0, 0x11d1, 0x1d2, 0x1f0, 0x1d0, 0x1d0, 0x1d1, 0x1f0, 0x11d0, 0x11d0, 0x11d0, 0x11d0, 0x11d0, 0x11d0,
        0x11d0, 0x11d0, 0x11d0, 0x1d0, 0x1d0, 0x11c8, 0x31c0, 0x11c0, 0x11c0, 0x11c0, 0x1180, 0x11d8, 0x11d8,
        0x11d0, 0x11d0, 0x11180, 0x11180, 0x11180, 0x11180, 0x11180, 0x11180, 0x11180, 0x11180,
        0x11c4, 0x111b8,
        0x1040, 0x104c, 0x104c, 0x104c, 0x104c, 0x1040, 0x1040, 0x1040, 0x11c0, 0x11c0, 0x1cc, 0x1cc, 0x1cc, 0x1cc,
        0x1cc, 0x1c2, 0x1c0, 0x1c0, 0x1c0, 0x1c1, 0x11c2, 0x11c0, 0x11c0, 0x11c0, 0x11c1, 0x11c0, 0x21192, 0x20190,
        0x20190, 0x20190, 0x21191, 0x11c0, 0x11c0, 0x11c0, 0x11c0, 0x11c0, 0x11c0, 0x11c0, 0x11c0, 0x11c0, 0x11c0,
        0x1c0, 0x11190, 0x9048, 0x9048, 0x9048, 0x9048, 0x9048, 0x9048, 0x9048, 0x9048, 0x9048, 0x9048, 0x9048,
        0x9048, 0x9048, 0x9048, 0x9048, 0x11c0, 0x1180, 0x1180, 0x5048, 0x5048, 0x5048, 0x5048, 0x5048, 0x5048,
        0x1188, 0x5048, 0x5048, 0x5048, 0x5048, 0x5048, 0x1048, 0x104c, 0x1048, 0x40, 0x11c8, 0x1048, 0x1048,
        0x1048, 0x1048, 0x1048, 0x1048,
    };

    /** Canonical effect name per index, for records that carry no name of their own. */
    public static final String[] EFFECT_NAMES = {
        "WaterBreathing", "SwiftSwim", "WaterWalking", "Shield", "FireShield", "LightningShield",
        "FrostShield", "Burden", "Feather", "Jump", "Levitate", "SlowFall", "Lock", "Open",
        "FireDamage", "ShockDamage", "FrostDamage", "DrainAttribute", "DrainHealth",
        "DrainMagicka", "DrainFatigue", "DrainSkill", "DamageAttribute", "DamageHealth",
        "DamageMagicka", "DamageFatigue", "DamageSkill", "Poison", "WeaknessToFire",
        "WeaknessToFrost", "WeaknessToShock", "WeaknessToMagicka", "WeaknessToCommonDisease",
        "WeaknessToBlightDisease", "WeaknessToCorprusDisease", "WeaknessToPoison",
        "WeaknessToNormalWeapons", "DisintegrateWeapon", "DisintegrateArmor", "Invisibility",
        "Chameleon", "Light", "Sanctuary", "NightEye", "Charm", "Paralyze", "Silence", "Blind",
        "Sound", "CalmHumanoid", "CalmCreature", "FrenzyHumanoid", "FrenzyCreature",
        "DemoralizeHumanoid", "DemoralizeCreature", "RallyHumanoid", "RallyCreature", "Dispel",
        "Soultrap", "Telekinesis", "Mark", "Recall", "DivineIntervention", "AlmsiviIntervention",
        "DetectAnimal", "DetectEnchantment", "DetectKey", "SpellAbsorption", "Reflect",
        "CureCommonDisease", "CureBlightDisease", "CureCorprusDisease", "CurePoison",
        "CureParalyzation", "RestoreAttribute", "RestoreHealth", "RestoreMagicka",
        "RestoreFatigue", "RestoreSkill", "FortifyAttribute", "FortifyHealth", "FortifyMagicka",
        "FortifyFatigue", "FortifySkill", "FortifyMaximumMagicka", "AbsorbAttribute",
        "AbsorbHealth", "AbsorbMagicka", "AbsorbFatigue", "AbsorbSkill", "ResistFire",
        "ResistFrost", "ResistShock", "ResistMagicka", "ResistCommonDisease",
        "ResistBlightDisease", "ResistCorprusDisease", "ResistPoison", "ResistNormalWeapons",
        "ResistParalysis", "RemoveCurse", "TurnUndead", "SummonScamp", "SummonClannfear",
        "SummonDaedroth", "SummonDremora", "SummonAncestralGhost", "SummonSkeletalMinion",
        "SummonBonewalker", "SummonGreaterBonewalker", "SummonBonelord", "SummonWingedTwilight",
        "SummonHunger", "SummonGoldenSaint", "SummonFlameAtronach", "SummonFrostAtronach",
        "SummonStormAtronach",
        "FortifyAttack", "CommandCreature", "CommandHumanoid", "BoundDagger", "BoundLongsword",
        "BoundMace", "BoundBattleAxe", "BoundSpear", "BoundLongbow", "ExtraSpell", "BoundCuirass",
        "BoundHelm", "BoundBoots", "BoundShield", "BoundGloves", "Corprus", "Vampirism",
        "SummonCenturionSphere", "SunDamage", "StuntedMagicka", "SummonFabricant", "SummonWolf",
        "SummonBear", "SummonBonewolf", "SummonCreature04", "SummonCreature05",
    };

    /** Resistance effect per damaging kind, -1 where the kind cannot be resisted. */
    private static final int[] RESIST_FOR = new int[EFFECT_COUNT];
    /** Weakness effect per damaging kind, -1 where none applies. */
    private static final int[] WEAKNESS_FOR = new int[EFFECT_COUNT];
    /** Shield effect per elemental kind, -1 elsewhere. */
    private static final int[] SHIELD_FOR = new int[EFFECT_COUNT];

    static {
        java.util.Arrays.fill(RESIST_FOR, -1);
        java.util.Arrays.fill(WEAKNESS_FOR, -1);
        java.util.Arrays.fill(SHIELD_FOR, -1);
        // Full map: loadmgef.cpp:288-347 @ f4bec41 (makeResistancesMap).
        RESIST_FOR[EFFECT_FIRE_DAMAGE] = EFFECT_RESIST_FIRE;
        RESIST_FOR[EFFECT_FROST_DAMAGE] = EFFECT_RESIST_FROST;
        RESIST_FOR[EFFECT_SHOCK_DAMAGE] = EFFECT_RESIST_SHOCK;
        RESIST_FOR[EFFECT_POISON] = EFFECT_RESIST_POISON;
        RESIST_FOR[EFFECT_PARALYZE] = EFFECT_RESIST_PARALYSIS;
        RESIST_FOR[EFFECT_VAMPIRISM] = EFFECT_RESIST_COMMON_DISEASE;
        RESIST_FOR[EFFECT_CORPRUS] = EFFECT_RESIST_CORPRUS_DISEASE;
        RESIST_FOR[EFFECT_DISINTEGRATE_WEAPON] = EFFECT_SANCTUARY;
        RESIST_FOR[EFFECT_DISINTEGRATE_ARMOR] = EFFECT_SANCTUARY;
        RESIST_FOR[EFFECT_DRAIN_ATTRIBUTE] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_DRAIN_HEALTH] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_DRAIN_MAGICKA] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_DRAIN_FATIGUE] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_DRAIN_SKILL] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_DAMAGE_ATTRIBUTE] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_DAMAGE_HEALTH] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_DAMAGE_MAGICKA] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_DAMAGE_FATIGUE] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_DAMAGE_SKILL] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_ABSORB_ATTRIBUTE] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_ABSORB_HEALTH] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_ABSORB_MAGICKA] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_ABSORB_FATIGUE] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_ABSORB_SKILL] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_WEAKNESS_TO_FIRE] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_WEAKNESS_TO_FROST] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_WEAKNESS_TO_SHOCK] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_WEAKNESS_TO_MAGICKA] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_WEAKNESS_TO_COMMON_DISEASE] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_WEAKNESS_TO_BLIGHT_DISEASE] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_WEAKNESS_TO_CORPRUS_DISEASE] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_WEAKNESS_TO_POISON] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_WEAKNESS_TO_NORMAL_WEAPONS] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_BURDEN] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_CHARM] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_SILENCE] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_BLIND] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_SOUND] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_CALM_HUMANOID] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_CALM_CREATURE] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_FRENZY_HUMANOID] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_FRENZY_CREATURE] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_DEMORALIZE_HUMANOID] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_DEMORALIZE_CREATURE] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_RALLY_HUMANOID] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_RALLY_CREATURE] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_TURN_UNDEAD] = EFFECT_RESIST_MAGICKA;
        // Full map: loadmgef.cpp:365-420 @ f4bec41 (makeWeaknessesMap).
        // Paralyze has no weakness entry there, and neither do the
        // disintegrate kinds.
        WEAKNESS_FOR[EFFECT_FIRE_DAMAGE] = EFFECT_WEAKNESS_TO_FIRE;
        WEAKNESS_FOR[EFFECT_FROST_DAMAGE] = EFFECT_WEAKNESS_TO_FROST;
        WEAKNESS_FOR[EFFECT_SHOCK_DAMAGE] = EFFECT_WEAKNESS_TO_SHOCK;
        WEAKNESS_FOR[EFFECT_POISON] = EFFECT_WEAKNESS_TO_POISON;
        WEAKNESS_FOR[EFFECT_VAMPIRISM] = EFFECT_WEAKNESS_TO_COMMON_DISEASE;
        WEAKNESS_FOR[EFFECT_CORPRUS] = EFFECT_WEAKNESS_TO_CORPRUS_DISEASE;
        WEAKNESS_FOR[EFFECT_DRAIN_ATTRIBUTE] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_DRAIN_HEALTH] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_DRAIN_MAGICKA] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_DRAIN_FATIGUE] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_DRAIN_SKILL] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_DAMAGE_ATTRIBUTE] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_DAMAGE_HEALTH] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_DAMAGE_MAGICKA] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_DAMAGE_FATIGUE] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_DAMAGE_SKILL] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_ABSORB_ATTRIBUTE] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_ABSORB_HEALTH] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_ABSORB_MAGICKA] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_ABSORB_FATIGUE] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_ABSORB_SKILL] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_WEAKNESS_TO_FIRE] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_WEAKNESS_TO_FROST] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_WEAKNESS_TO_SHOCK] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_WEAKNESS_TO_MAGICKA] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_WEAKNESS_TO_COMMON_DISEASE] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_WEAKNESS_TO_BLIGHT_DISEASE] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_WEAKNESS_TO_CORPRUS_DISEASE] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_WEAKNESS_TO_POISON] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_WEAKNESS_TO_NORMAL_WEAPONS] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_BURDEN] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_CHARM] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_SILENCE] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_BLIND] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_SOUND] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_CALM_HUMANOID] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_CALM_CREATURE] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_FRENZY_HUMANOID] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_FRENZY_CREATURE] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_DEMORALIZE_HUMANOID] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_DEMORALIZE_CREATURE] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_RALLY_HUMANOID] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_RALLY_CREATURE] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_TURN_UNDEAD] = EFFECT_WEAKNESS_TO_MAGICKA;
        SHIELD_FOR[EFFECT_FIRE_DAMAGE] = EFFECT_FIRE_SHIELD;
        SHIELD_FOR[EFFECT_SHOCK_DAMAGE] = EFFECT_LIGHTNING_SHIELD;
        SHIELD_FOR[EFFECT_FROST_DAMAGE] = EFFECT_FROST_SHIELD;
    }

    /** One caster side, assembled by the caller before a spell lands. */
    public static class Caster {
        public double willpower;
        public double luck;
        public double fatigueTerm = 1.0;
        /** Cast chance before the 0..100 clamp; 100 when nobody casts. */
        public double uncappedChance = 100.0;

        public Caster() {
        }

        public Caster(double willpower, double luck, double fatigueTerm, double uncappedChance) {
            this.willpower = willpower;
            this.luck = luck;
            this.fatigueTerm = fatigueTerm;
            this.uncappedChance = uncappedChance;
        }
    }

    /** The receiving side. {@code isCaster} marks self-casts for the
     * reflect/absorb protection gate; resistance rolls for self-casts too. */
    public static final class Target extends Caster {
        public boolean isCaster;

        public Target() {
        }

        public Target(double willpower, double luck, double fatigueTerm, double uncappedChance,
                      boolean isCaster) {
            super(willpower, luck, fatigueTerm, uncappedChance);
            this.isCaster = isCaster;
        }
    }

    private MagicRules() {
    }

    /** Effect row by index, or null when the index resolves to nothing. */
    public static EsmMagicEffect mgefAt(EsmMagicEffect[] byIndex, int effectId) {
        if (byIndex == null || effectId < 0 || effectId >= byIndex.length) {
            return null;
        }
        return byIndex[effectId];
    }

    /** School name for a MEDT school index, or {@code ?} outside the table. */
    public static String schoolName(int school) {
        return school >= 0 && school < SCHOOL_NAMES.length ? SCHOOL_NAMES[school] : "?";
    }

    /** Range name for a stored range value, or {@code ?} outside the table. */
    public static String rangeName(int range) {
        return range >= 0 && range < RANGE_NAMES.length ? RANGE_NAMES[range] : "?";
    }

    /** Canonical effect name for an index, or null outside the table. */
    public static String effectName(int effectId) {
        return effectId >= 0 && effectId < EFFECT_NAMES.length ? EFFECT_NAMES[effectId] : null;
    }

    /**
     * Magicka cost of one effect line, game-spell method. A null
     * effect row costs nothing.
     */
    public static float effectCost(EsmEffect line, EsmMagicEffect mgef) {
        return effectCost(line, mgef, COST_GAME_SPELL);
    }

    /**
     * One line's cost under one cost method.
     * OpenMW spellutil.cpp:51-84 @ f4bec41 (calcEffectCost). The
     * PlayerSpell and GamePotion methods floor the area at 1; the
     * potion method also swaps the cost multiplier for iAlchemyMod.
     */
    public static float effectCost(EsmEffect line, EsmMagicEffect mgef, int method) {
        if (line == null || mgef == null) {
            return 0f;
        }
        boolean noMagnitude = (mgef.flags & FLAG_NO_MAGNITUDE) != 0;
        // OpenMW spellutil.cpp:51-57 @ f4bec41: magnitudes floor at 1
        // only under the player and game spell cost methods.
        boolean floorMagn = method == COST_GAME_SPELL || method == COST_PLAYER_SPELL;
        float minMagn = noMagnitude ? 1 : (floorMagn ? Math.max(1, line.magnMin) : line.magnMin);
        float maxMagn = noMagnitude ? 1 : (floorMagn ? Math.max(1, line.magnMax) : line.magnMax);
        int duration;
        if ((mgef.flags & FLAG_NO_DURATION) != 0) {
            duration = 1;
        } else {
            duration = line.duration;
            if ((mgef.flags & FLAG_APPLIED_ONCE) == 0) {
                duration = Math.max(1, duration);
            }
        }
        int durationOffset = 0;
        int minArea = 0;
        float costMult = (float) EFFECT_COST_MULT;
        if (method == COST_PLAYER_SPELL) {
            durationOffset = 1;
            minArea = 1;
        } else if (method == COST_GAME_POTION) {
            minArea = 1;
            costMult = ALCHEMY_MOD;
        }
        float x = 0.5f * (minMagn + maxMagn);
        x *= 0.1f * mgef.baseCost;
        x *= durationOffset + duration;
        x += 0.05f * Math.max(minArea, line.area) * mgef.baseCost;
        return x * costMult;
    }

    /** Total line cost under one cost method (OpenMW spellutil.cpp:10-49 @ f4bec41). */
    private static float totalCost(List<EsmEffect> lines, EsmMagicEffect[] byIndex, int method) {
        float cost = 0f;
        if (lines != null) {
            for (EsmEffect line : lines) {
                float lineCost = Math.max(0f, effectCost(line, mgefAt(byIndex, line.effectId), method));
                if (line.range == 2) {
                    lineCost *= TARGET_RANGE_MULT;
                }
                cost += lineCost;
            }
        }
        return cost;
    }

    /** Potion value from its lines (OpenMW spellutil.cpp:168-183 @ f4bec41, getPotionValue). */
    public static int potionValue(List<EsmEffect> lines, EsmMagicEffect[] byIndex) {
        return Math.round(totalCost(lines, byIndex, COST_GAME_POTION));
    }

    /**
     * Skill-adjusted enchantment cast cost (OpenMW spellutil.cpp:104-118
     * @ f4bec41). The Enchanting skill discounts the cost a tenth of a
     * percent per point over 10; the result floors at 1.
     */
    public static int effectiveEnchantmentCastCost(float castCost, int enchantingSkill) {
        float result = castCost - (castCost / 100.0f) * (enchantingSkill - 10);
        // spellutil.cpp:112 @ f4bec41: any sub-1 result floors to 1.
        if (result < 1) {
            result = 1;
        }
        return (int) result;
    }

    /** Enchantment cast cost with the skill adjustment (spellutil.cpp:120-137 @ f4bec41). */
    public static int effectiveEnchantmentCastCost(EsmEnchantment enchantment, EsmMagicEffect[] byIndex,
                                                   int enchantingSkill) {
        if (enchantment == null) {
            return 0;
        }
        float castCost = enchantment.autocalc()
            ? totalCost(enchantment.effects, byIndex, COST_GAME_ENCHANTMENT)
            : enchantment.cost;
        return effectiveEnchantmentCastCost(castCost, enchantingSkill);
    }

    /**
     * Charge to cast this enchantment (OpenMW spellutil.cpp:139-166
     * @ f4bec41, getEnchantmentCharge). Non-autocalc enchantments carry
     * their stored charge; autocalc ones charge by type.
     */
    public static int enchantmentCharge(EsmEnchantment enchantment, EsmMagicEffect[] byIndex) {
        if (enchantment == null) {
            return 0;
        }
        if (!enchantment.autocalc()) {
            return enchantment.charge;
        }
        // spellutil.cpp:139-166 @ f4bec41: round the total cost first,
        // then scale by type (CastOnce x1, Constant x10 included).
        int charge = Math.round(totalCost(enchantment.effects, byIndex, COST_GAME_ENCHANTMENT));
        return switch (enchantment.type) {
            case EsmEnchantment.CAST_ONCE -> charge * CHARGE_ONCE;
            case EsmEnchantment.WHEN_STRIKES -> charge * CHARGE_STRIKE;
            case EsmEnchantment.WHEN_USED -> charge * CHARGE_USE;
            case EsmEnchantment.CONSTANT_EFFECT -> charge * CHARGE_CONST;
            default -> charge;
        };
    }

    /**
     * Raw stored enchantment charge on an instance (cellref.cpp:
     * 136-140 @ f4bec41): -1 while untouched. A null instance
     * reads untouched.
     */
    public static float rawEnchantCharge(ItemInstance inst) {
        return inst == null ? -1f : inst.enchantCharge;
    }

    /**
     * OpenMW cellref.cpp:149-156 @ f4bec41 (normalized charge,
     * max first): a zero maximum reads 0, the -1 sentinel reads
     * full, else charge over maximum.
     */
    public static float normalizedEnchantCharge(float rawCharge, float maxCharge) {
        if (maxCharge == 0f) {
            return 0f;
        }
        if (rawCharge == -1f) {
            return 1f;
        }
        return rawCharge / maxCharge;
    }

    /**
     * OpenMW spellcasting.cpp:303-336 @ f4bec41 (the charge window
     * of CastSpell::cast(item)): WhenUsed always pays, WhenStrikes
     * pays only off projectiles, first use lazily fills -1 to the
     * maximum, and an insufficient charge refuses without
     * spending. CastOnce and Constant costs never pay here.
     * Returns true when the cast may proceed.
     */
    public static boolean spendEnchantmentCharge(ItemInstance inst, EsmEnchantment enchantment,
                                                 EsmMagicEffect[] byIndex, int castCost,
                                                 boolean isProjectile, boolean godmode) {
        if (inst == null || enchantment == null) {
            return false;
        }
        boolean pays = enchantment.type == EsmEnchantment.WHEN_USED
            || (enchantment.type == EsmEnchantment.WHEN_STRIKES && !isProjectile);
        if (godmode || !pays) {
            return true;
        }
        if (inst.enchantCharge == -1f) {
            inst.enchantCharge = enchantmentCharge(enchantment, byIndex);
        }
        if (inst.enchantCharge < castCost) {
            return false;
        }
        inst.enchantCharge -= castCost;
        return true;
    }

    /**
     * OpenMW recharge.cpp:23-37 @ f4bec41 (timed rechargeItem):
     * untouched and full charges stay, else the charge climbs by
     * fMagicItemRechargePerSecond times the duration, capped at
     * the maximum. Returns the new raw charge.
     */
    public static float rechargedCharge(float rawCharge, float maxCharge, float durationSeconds) {
        if (rawCharge == -1f || rawCharge == maxCharge) {
            return rawCharge;
        }
        return Math.min(rawCharge + MAGIC_ITEM_RECHARGE_PER_SECOND * durationSeconds, maxCharge);
    }

    /** One rolled ingredient effect (OpenMW spellutil.cpp:185-247 @ f4bec41). */
    public static final class IngredientRoll {
        public final int effectId;
        public final int skill;
        public final int attribute;
        public final int duration;
        public final int magnitude;

        public IngredientRoll(int effectId, int skill, int attribute, int duration, int magnitude) {
            this.effectId = effectId;
            this.skill = skill;
            this.attribute = attribute;
            this.duration = duration;
            this.magnitude = magnitude;
        }
    }

    /**
     * Rolls one ingredient effect (OpenMW spellutil.cpp:185-247
     * @ f4bec41, rollIngredientEffect). Null when the Alchemy roll
     * fails. The caller picks the slot (OpenMW index 0) and resolves
     * the effect row; Java rows carry no skill or attribute, so those
     * come from the ingredient record slots.
     */
    public static IngredientRoll rollIngredientEffect(int effectId, int skill, int attribute,
                                                      EsmMagicEffect mgef, int alchemySkill,
                                                      int intelligence, int luck, int endurance,
                                                      double fatigueTerm, int roll0to99) {
        if (mgef == null) {
            return null;
        }
        // spellutil.cpp:185-247 @ f4bec41, literal: endurance unused.
        float x = (alchemySkill + 0.2f * intelligence + 0.1f * luck) * (float) fatigueTerm;
        if (roll0to99 > x) {
            return null;
        }
        float y = roll0to99 / Math.min(x, 100f);
        y *= 0.25f * x;
        int duration;
        if ((mgef.flags & FLAG_NO_DURATION) != 0) {
            duration = 1;
        } else {
            duration = (int) y;
        }
        int magnitude = 1;
        if ((mgef.flags & FLAG_NO_MAGNITUDE) == 0) {
            float scaled;
            if ((mgef.flags & FLAG_NO_DURATION) != 0) {
                scaled = y / (0.1f * mgef.baseCost);
            } else {
                scaled = (0.05f * y) / (0.1f * mgef.baseCost);
            }
            magnitude = Math.max(1, (int) Math.floor(scaled));
        }
        return new IngredientRoll(effectId, skill, attribute, duration, magnitude);
    }

    /** Whether a landed spell of this type and flag grows its school skill (spellutil.cpp:362-370 @ f4bec41). */
    public static boolean spellIncreasesSkill(int type, boolean always) {
        return type == EsmSpell.TYPE_SPELL && !always;
    }

    /** Whether a landed spell grows its school skill (spellutil.cpp:367-370 @ f4bec41). */
    public static boolean spellIncreasesSkill(EsmSpell spell) {
        return spell != null && spellIncreasesSkill(spell.type, spell.always());
    }

    /** Reflect and absorb protection roll (spelleffects.cpp:336-365 @ f4bec41): succeeds under the magnitude. */
    public static boolean protectionSucceeds(int roll0to99, double magnitude) {
        return roll0to99 < magnitude;
    }

    /** Rounded line-cost sum; target-range lines carry the 1.5 multiplier. */
    private static float totalCost(List<EsmEffect> lines, EsmMagicEffect[] byIndex) {
        float cost = 0f;
        if (lines != null) {
            for (EsmEffect line : lines) {
                float lineCost = Math.max(0f, effectCost(line, mgefAt(byIndex, line.effectId)));
                if (line.range == 2) {
                    lineCost *= TARGET_RANGE_MULT;
                }
                cost += lineCost;
            }
        }
        return cost;
    }

    /** Spell cost: the stored SPDT cost, or the rounded line sum when autocalc is set. */
    public static int spellCost(EsmSpell spell, EsmMagicEffect[] byIndex) {
        if (spell == null) {
            return 0;
        }
        if (!spell.autocalc()) {
            return spell.storedCost;
        }
        return Math.round(totalCost(spell.effects, byIndex));
    }

    /** Enchantment cost: the stored ENDT cost, or the rounded line sum when autocalc is set. */
    public static int enchantCost(EsmEnchantment enchantment, EsmMagicEffect[] byIndex) {
        if (enchantment == null) {
            return 0;
        }
        if (!enchantment.autocalc()) {
            return enchantment.cost;
        }
        return Math.round(totalCost(enchantment.effects, byIndex));
    }

    /** School skills in MEDT school order, read out of a stored-order skill array. */
    public static int[] schoolSkills(int[] storedSkills) {
        int[] schools = new int[6];
        if (storedSkills != null) {
            for (int school = 0; school < SCHOOL_SKILL.length; school++) {
                int skillIndex = SCHOOL_SKILL[school];
                if (skillIndex < storedSkills.length) {
                    schools[school] = storedSkills[skillIndex];
                }
            }
        }
        return schools;
    }

    private static int skillForSchool(int[] schoolSkills, int school) {
        if (schoolSkills == null || school < 0 || school >= schoolSkills.length) {
            return 0;
        }
        return schoolSkills[school];
    }

    /** The cast-chance weight of one line; the total spell cost still enters the chance. */
    private static float lineSchoolTerm(EsmEffect line, EsmMagicEffect mgef) {
        float x = line.duration;
        if ((mgef.flags & FLAG_APPLIED_ONCE) == 0) {
            x = Math.max(1f, x);
        }
        x *= 0.1f * mgef.baseCost;
        x *= 0.5f * (line.magnMin + line.magnMax);
        x += line.area * 0.05f * mgef.baseCost;
        if (line.range == 2) {
            x *= TARGET_RANGE_MULT;
        }
        return x * (float) EFFECT_COST_MULT;
    }

    /**
     * School index minimizing {@code 2 * schoolSkill - lineWeight}
     * over the spell lines, first line wins a tie. -1 when no line
     * resolves to an effect row.
     */
    public static int effectiveSchoolIndex(EsmSpell spell, EsmMagicEffect[] byIndex, int[] schoolSkills) {
        if (spell == null || spell.effects.isEmpty()) {
            return -1;
        }
        float lowest = Float.MAX_VALUE;
        int school = -1;
        for (EsmEffect line : spell.effects) {
            EsmMagicEffect mgef = mgefAt(byIndex, line.effectId);
            if (mgef == null) {
                continue;
            }
            float value = 2f * skillForSchool(schoolSkills, mgef.school) - lineSchoolTerm(line, mgef);
            if (value < lowest) {
                lowest = value;
                school = mgef.school;
            }
        }
        return school;
    }

    /** Cast chance before sound, fatigue scaling, and the 0..100 clamp. */
    public static double baseCastChance(EsmSpell spell, EsmMagicEffect[] byIndex, int[] schoolSkills,
                                        double willpower, double luck) {
        int school = effectiveSchoolIndex(spell, byIndex, schoolSkills);
        double effectiveSkill = skillForSchool(schoolSkills, school);
        return 2.0 * effectiveSkill - spellCost(spell, byIndex) + 0.2 * willpower + 0.1 * luck;
    }

    /**
     * Cast chance before the 0..100 clamp. Check order follows
     * OpenMW spellutil.cpp:267-303 @ f4bec41 (getSpellSuccessChance):
     * powers, god mode (see the overload below), silence, type,
     * magicka (when asked), always. The resistance roll reads this
     * with checkMagicka off. Callers pass powerReady true until
     * once-per-day power tracking exists.
     */
    public static double uncappedCastChance(EsmSpell spell, EsmMagicEffect[] byIndex, int[] schoolSkills,
                                            double willpower, double luck, double fatigueTerm,
                                            double soundMagnitude, double silenceMagnitude, double magicka,
                                            boolean checkMagicka, boolean powerReady) {
        return uncappedCastChance(spell, byIndex, schoolSkills, willpower, luck, fatigueTerm,
            soundMagnitude, silenceMagnitude, magicka, checkMagicka, powerReady, false);
    }

    /**
     * Same cast chance with the god-mode arm (spellutil.cpp:273, 280-281
     * @ f4bec41): a player caster in god mode reads 100 after the power
     * gate and before silence. Callers pass false until a god-mode
     * state exists (none in Java today).
     */
    public static double uncappedCastChance(EsmSpell spell, EsmMagicEffect[] byIndex, int[] schoolSkills,
                                            double willpower, double luck, double fatigueTerm,
                                            double soundMagnitude, double silenceMagnitude, double magicka,
                                            boolean checkMagicka, boolean powerReady, boolean godMode) {
        // OpenMW spellresistance.cpp:50-52 @ f4bec41: with no spell the
        // resistance roll keeps castChance 100. Java cast callers guard
        // null spells themselves; this default only feeds resistance
        // scaling.
        if (spell == null) {
            return 100.0;
        }
        if (spell.type == EsmSpell.TYPE_POWER) {
            return powerReady ? 100.0 : 0.0;
        }
        // spellutil.cpp:280-281 @ f4bec41: god mode returns 100 here.
        if (godMode) {
            return 100.0;
        }
        if (silenceMagnitude > 0) {
            return 0.0;
        }
        if (spell.type != EsmSpell.TYPE_SPELL) {
            return 100.0;
        }
        int cost = spellCost(spell, byIndex);
        if (checkMagicka && cost > 0 && magicka < cost) {
            return 0.0;
        }
        if (spell.always()) {
            return 100.0;
        }
        double base = baseCastChance(spell, byIndex, schoolSkills, willpower, luck);
        return (base - soundMagnitude) * fatigueTerm;
    }

    /**
     * Cast chance clamped to 0..100 for the success roll itself.
     * Callers roll 0..99 against it: under the chance succeeds.
     * Follows OpenMW spellcasting.cpp:401 @ f4bec41: the roll path
     * passes checkMagicka false (payment happens before the roll).
     */
    public static double castChance(EsmSpell spell, EsmMagicEffect[] byIndex, int[] schoolSkills,
                                    double willpower, double luck, double fatigueTerm,
                                    double soundMagnitude, double silenceMagnitude, double magicka) {
        return castChance(spell, byIndex, schoolSkills, willpower, luck, fatigueTerm,
            soundMagnitude, silenceMagnitude, magicka, true);
    }

    /** Cast chance with the once-per-day power gate (spells.cpp:192-197 @ f4bec41). */
    public static double castChance(EsmSpell spell, EsmMagicEffect[] byIndex, int[] schoolSkills,
                                    double willpower, double luck, double fatigueTerm,
                                    double soundMagnitude, double silenceMagnitude, double magicka,
                                    boolean powerReady) {
        double chance = uncappedCastChance(spell, byIndex, schoolSkills, willpower, luck, fatigueTerm,
            soundMagnitude, silenceMagnitude, magicka, false, powerReady);
        return Math.max(0.0, Math.min(100.0, chance));
    }

    /** Resistance effect index for a damaging kind, or -1 when it cannot be resisted. */
    public static int resistEffectFor(int effectId) {
        return effectId >= 0 && effectId < EFFECT_COUNT ? RESIST_FOR[effectId] : -1;
    }

    /** Weakness effect index for a damaging kind, or -1 where none applies. */
    public static int weaknessEffectFor(int effectId) {
        return effectId >= 0 && effectId < EFFECT_COUNT ? WEAKNESS_FOR[effectId] : -1;
    }

    /** Shield effect index for an elemental kind, or -1 elsewhere. */
    public static int shieldEffectFor(int effectId) {
        return effectId >= 0 && effectId < EFFECT_COUNT ? SHIELD_FOR[effectId] : -1;
    }

    /** Whether the kind has a resistance roll at all. */
    public static boolean hasResistEntry(int effectId) {
        return resistEffectFor(effectId) >= 0;
    }

    /**
     * Resistance attribute for one kind from a target's live
     * instances: resist minus weakness, plus the matching shield
     * on the three elemental kinds.
     */
    public static double resistanceAttr(List<EffectInstance> list, int effectId) {
        if (list == null) {
            return 0.0;
        }
        // Aggregated pools (magiceffects.cpp @ f4bec41): resist minus
        // weakness plus the elemental shield kind.
        double sum = 0.0;
        int resist = resistEffectFor(effectId);
        int weakness = weaknessEffectFor(effectId);
        int shield = shieldEffectFor(effectId);
        if (resist >= 0) {
            sum += io.github.jvmmw.actor.MagicEffects.magnitudeOf(list, resist);
        }
        if (weakness >= 0) {
            sum -= io.github.jvmmw.actor.MagicEffects.magnitudeOf(list, weakness);
        }
        if (shield >= 0) {
            sum += io.github.jvmmw.actor.MagicEffects.magnitudeOf(list, shield);
        }
        return sum;
    }

    // OpenMW spellpriority.cpp:117-130 @ f4bec41 (getRangeTypes).
    public static int getRangeTypes(List<EsmEffect> lines) {
        int types = 0;
        if (lines != null) {
            for (EsmEffect line : lines) {
                if (line.range == EFFECT_RANGE_SELF) {
                    types |= RANGE_SELF;
                } else if (line.range == EFFECT_RANGE_TOUCH) {
                    types |= RANGE_TOUCH;
                } else if (line.range == EFFECT_RANGE_TARGET) {
                    types |= RANGE_TARGET;
                }
            }
        }
        return types;
    }

    /** OpenMW summoning.cpp:26-55 @ f4bec41 (isSummoningEffect). */
    public static boolean isSummoningEffect(int effectId) {
        return switch (effectId) {
            case EFFECT_SUMMON_SCAMP, EFFECT_SUMMON_CLANNFEAR, EFFECT_SUMMON_DAEDROTH,
                EFFECT_SUMMON_DREMORA, EFFECT_SUMMON_ANCESTRAL_GHOST, EFFECT_SUMMON_SKELETAL_MINION,
                EFFECT_SUMMON_BONEWALKER, EFFECT_SUMMON_GREATER_BONEWALKER, EFFECT_SUMMON_BONELORD,
                EFFECT_SUMMON_WINGED_TWILIGHT, EFFECT_SUMMON_HUNGER, EFFECT_SUMMON_GOLDEN_SAINT,
                EFFECT_SUMMON_FLAME_ATRONACH, EFFECT_SUMMON_FROST_ATRONACH, EFFECT_SUMMON_STORM_ATRONACH,
                EFFECT_SUMMON_CENTURION_SPHERE, EFFECT_SUMMON_FABRICANT, EFFECT_SUMMON_WOLF,
                EFFECT_SUMMON_BEAR, EFFECT_SUMMON_BONEWOLF, EFFECT_SUMMON_CREATURE04,
                EFFECT_SUMMON_CREATURE05 -> true;
            default -> false;
        };
    }

    /**
     * OpenMW spellpriority.cpp:33-69 @ f4bec41 (numEffectsToDispel).
     * effectFilter below 0 means no filter, in which case only
     * plain spell sources count. spellTypeBySourceId maps a source
     * spell id to its EsmSpell type, or null when unknown.
     */
    public static int numEffectsToDispel(List<EffectInstance> effects, EsmMagicEffect[] byIndex,
                                         java.util.function.Function<String, Integer> spellTypeBySourceId,
                                         int effectFilter, boolean negative) {
        int toCure = 0;
        if (effects == null) {
            return 0;
        }
        for (EffectInstance inst : effects) {
            if (effectFilter < 0) {
                Integer type = spellTypeBySourceId == null ? null
                    : spellTypeBySourceId.apply(inst.sourceId);
                if (type == null || type != EsmSpell.TYPE_SPELL) {
                    continue;
                }
            }
            if (effectFilter >= 0 && inst.effectId != effectFilter) {
                continue;
            }
            if (inst.timeLeft <= 3f) {
                continue;
            }
            if (effectFilter >= 0) {
                // Filtered counts ignore the harmful flag (spellpriority.cpp:33-69).
                toCure++;
                continue;
            }
            EsmMagicEffect mgef = inst.effectId >= 0 && byIndex != null && inst.effectId < byIndex.length
                ? byIndex[inst.effectId] : null;
            if (mgef == null) {
                continue;
            }
            boolean harmful = (mgef.flags & FLAG_HARMFUL) != 0;
            if (negative && harmful) {
                toCure++;
            }
            if (!negative && !harmful) {
                toCure++;
            }
        }
        return toCure;
    }

    /**
     * OpenMW spellpriority.cpp:71-88 @ f4bec41 (getSpellDuration).
     * Enchantment sources match through the item ref as well,
     * mirroring how ActiveSpells keys item effects by item id.
     */
    public static float getSpellDuration(List<EffectInstance> effects, String sourceId) {
        float duration = 0f;
        if (effects != null && sourceId != null) {
            for (EffectInstance inst : effects) {
                if (!sourceId.equals(inst.sourceId) && !sourceId.equals(inst.itemRef)) {
                    continue;
                }
                if (inst.timeLeft > duration) {
                    duration = inst.timeLeft;
                }
            }
        }
        return duration;
    }

    /** OpenMW spellpriority.cpp:90-97 @ f4bec41 (isSpellActive, caster form). */
    public static boolean isSpellActive(List<EffectInstance> targetEffects, String casterRef, String sourceId) {
        if (targetEffects != null && sourceId != null) {
            for (EffectInstance inst : targetEffects) {
                if (sourceId.equals(inst.sourceId)
                    && java.util.Objects.equals(casterRef, inst.casterRef)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** OpenMW activespells.cpp:531-537 @ f4bec41 (isSpellActive by source only). */
    public static boolean isSpellActiveAny(List<EffectInstance> targetEffects, String sourceId) {
        if (targetEffects != null && sourceId != null) {
            for (EffectInstance inst : targetEffects) {
                if (sourceId.equals(inst.sourceId) || sourceId.equals(inst.itemRef)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * OpenMW spellpriority.cpp:99-112 @ f4bec41
     * (getRestoreMagickaPriority): 2 when some known spell costs
     * more than current magicka but less than the modified pool.
     */
    public static float getRestoreMagickaPriority(List<EsmSpell> knownSpells, EsmMagicEffect[] byIndex,
                                                  float magickaCurrent, float magickaModified) {
        if (knownSpells != null) {
            for (EsmSpell spell : knownSpells) {
                if (spell.type != EsmSpell.TYPE_SPELL) {
                    continue;
                }
                int cost = spellCost(spell, byIndex);
                if (cost > magickaCurrent && cost < magickaModified) {
                    return 2f;
                }
            }
        }
        return 0f;
    }

    /**
     * Actor and enemy state snapshot for the AI spell ratings
     * (spellpriority.cpp @ f4bec41), assembled by the caller.
     * enemyPresent false mirrors OpenMW's empty enemy pointer.
     * Skill and attribute arrays use the CombatRules skill indices
     * and the ESM attribute order (Strength 0 to Luck 7); null
     * arrays read as zero.
     */
    public static final class RateState {
        public boolean actorIsNpc;
        public boolean actorHasInventory;
        public boolean actorRaceBeast;
        public boolean actorHasOneHandedWeapon;
        public float actorEncumbrance;
        public float actorCapacity;
        public float healthCurrent;
        public float healthModified;
        public float magickaCurrent;
        public float magickaModified;
        public float fatigueCurrent;
        public float fatigueModified;
        public float restoreMagickaPriority;
        public boolean actorHasSummoned;
        public boolean actorUnderwater;
        public int[] actorSkills;
        public List<EffectInstance> actorEffects;
        public String actorRef = "";
        public boolean enemyPresent;
        public boolean enemyIsNpc;
        public boolean enemyHasInventory;
        public boolean enemyParalyzed;
        public boolean enemyKnockedDown;
        /** CombatRules DRAW_NONE, DRAW_WEAPON, or DRAW_SPELL. */
        public int enemyDrawState;
        public float enemySilenceMagnitude;
        public float enemyMagickaCurrent;
        public float enemyEncumbrance;
        public float enemyCapacity;
        public boolean enemyUnderwater;
        public boolean enemyHasArmor;
        public boolean enemyHasWeapon;
        public int[] enemySkills;
        public int[] enemyAttributes;
        public List<EffectInstance> enemyEffects;
        public int selfDispelPositive;
        public int selfDispelNegative;
        public int enemyDispelPositive;
        public int enemyDispelNegative;
        public int selfParalyzeCount;
        public int selfPoisonCount;
        /** rateAmmo result for the bow ammunition type (bound bow gate). */
        public float boundLongbowAmmoRating;
    }

    private static int skillOf(int[] skills, int index) {
        return skills != null && index >= 0 && index < skills.length ? skills[index] : 0;
    }

    /** Effects OpenMW never rates above zero (spellpriority.cpp:215-248 @ f4bec41). */
    private static boolean alwaysZeroRated(int effectId) {
        return switch (effectId) {
            case EFFECT_SOULTRAP, EFFECT_ALMSIVI_INTERVENTION, EFFECT_DIVINE_INTERVENTION,
                EFFECT_CALM_HUMANOID, EFFECT_CALM_CREATURE, EFFECT_FRENZY_HUMANOID,
                EFFECT_FRENZY_CREATURE, EFFECT_DEMORALIZE_HUMANOID, EFFECT_DEMORALIZE_CREATURE,
                EFFECT_RALLY_HUMANOID, EFFECT_RALLY_CREATURE, EFFECT_CHARM,
                EFFECT_DETECT_ANIMAL, EFFECT_DETECT_ENCHANTMENT, EFFECT_DETECT_KEY,
                EFFECT_TELEKINESIS, EFFECT_MARK, EFFECT_RECALL, EFFECT_JUMP,
                EFFECT_WATER_BREATHING, EFFECT_SWIFT_SWIM, EFFECT_WATER_WALKING,
                EFFECT_SLOW_FALL, EFFECT_LIGHT, EFFECT_LOCK, EFFECT_OPEN,
                EFFECT_TURN_UNDEAD, EFFECT_WEAKNESS_TO_COMMON_DISEASE,
                EFFECT_WEAKNESS_TO_BLIGHT_DISEASE, EFFECT_WEAKNESS_TO_CORPRUS_DISEASE,
                EFFECT_CURE_COMMON_DISEASE, EFFECT_CURE_BLIGHT_DISEASE,
                EFFECT_CURE_CORPRUS_DISEASE, EFFECT_RESIST_BLIGHT_DISEASE,
                EFFECT_RESIST_COMMON_DISEASE, EFFECT_RESIST_CORPRUS_DISEASE,
                EFFECT_INVISIBILITY, EFFECT_CHAMELEON, EFFECT_NIGHT_EYE, EFFECT_VAMPIRISM,
                EFFECT_STUNTED_MAGICKA, EFFECT_EXTRA_SPELL, EFFECT_REMOVE_CURSE,
                EFFECT_COMMAND_CREATURE, EFFECT_COMMAND_HUMANOID -> true;
            default -> false;
        };
    }

    /**
     * Resistance percent for one landing effect. {@code rollClosed}
     * runs 0..100. The applied multiplier is {@code 1 - percent / 100}.
     */
    public static double resistancePercent(int effectId, double resistAttr, boolean noMagnitude,
                                           double targetWillpower, double targetLuck, double targetFatigueTerm,
                                           double casterUncappedChance, double rollClosed) {
        if (!hasResistEntry(effectId)) {
            return 0.0;
        }
        double x = (targetWillpower + 0.1 * targetLuck) * targetFatigueTerm;
        if (casterUncappedChance > 0) {
            x *= RESIST_BASE_CHANCE / casterUncappedChance;
        }
        double roll = rollClosed;
        if (noMagnitude) {
            roll -= resistAttr;
        }
        if (x <= roll) {
            x = 0.0;
        } else if (noMagnitude) {
            x = 100.0;
        } else {
            x = roll / Math.min(x, 100.0);
        }
        return Math.min(x + resistAttr, 100.0);
    }

    /** Rolled magnitude for one application: line minimum plus the clamped span roll. */
    public static int magnitudeFor(EsmEffect line, EsmMagicEffect mgef, int rollInSpan) {
        if (line == null) {
            return 0;
        }
        if (mgef != null && (mgef.flags & FLAG_NO_MAGNITUDE) != 0) {
            return 1;
        }
        int span = Math.max(0, line.magnMax - line.magnMin);
        int roll = Math.max(0, Math.min(rollInSpan, span));
        return line.magnMin + roll;
    }

    /**
     * Amount one tick of one instance lands: the full rolled value
     * for an applied-once effect, otherwise the rolled value scaled
     * by the shorter of this tick and the time left, floored at 0.
     */
    public static float tickAmount(float rolled, float dt, float timeLeft, boolean appliedOnce) {
        if (appliedOnce) {
            return rolled;
        }
        return Math.max(0f, rolled * Math.min(dt, timeLeft));
    }

    /**
     * OpenMW spellpriority.cpp:210-704 @ f4bec41 (rateEffect).
     * Branch order and early returns match the C++ chain; the
     * summon and bound overlays and the harmful tail run after it,
     * as separate steps there too.
     */
    public static float rateEffect(EsmEffect line, EsmMagicEffect mgef, RateState s) {
        int id = line.effectId;
        float rating = 1f;
        if (alwaysZeroRated(id)) {
            return 0f;
        } else if (id == EFFECT_BLIND) {
            if (!s.enemyPresent) {
                return 0f;
            }
            if (s.enemyParalyzed || s.enemyKnockedDown) {
                return 0f;
            }
            if (s.enemyDrawState != CombatRules.DRAW_WEAPON) {
                return 0f;
            }
        } else if (id == EFFECT_SOUND) {
            if (!s.enemyPresent) {
                return 0f;
            }
            if (s.enemySilenceMagnitude > 0f) {
                return 0f;
            }
            if (s.enemyParalyzed || s.enemyKnockedDown) {
                return 0f;
            }
            if (s.enemyDrawState != CombatRules.DRAW_SPELL) {
                return 0f;
            }
        } else if (id == EFFECT_SILENCE) {
            if (!s.enemyPresent) {
                return 0f;
            }
            if (s.enemyParalyzed || s.enemyKnockedDown) {
                return 0f;
            }
            if (s.enemyDrawState != CombatRules.DRAW_SPELL) {
                return 0f;
            }
        } else if (id == EFFECT_RESTORE_ATTRIBUTE || id == EFFECT_RESTORE_SKILL) {
            return 0f;
        } else if (id == EFFECT_RESIST_FIRE || id == EFFECT_RESIST_FROST
            || id == EFFECT_RESIST_MAGICKA || id == EFFECT_RESIST_NORMAL_WEAPONS
            || id == EFFECT_RESIST_PARALYSIS || id == EFFECT_RESIST_POISON
            || id == EFFECT_RESIST_SHOCK || id == EFFECT_SPELL_ABSORPTION
            || id == EFFECT_REFLECT) {
            return 0f;
        } else if (id == EFFECT_FORTIFY_ATTRIBUTE || id == EFFECT_FORTIFY_HEALTH
            || id == EFFECT_FORTIFY_MAGICKA || id == EFFECT_FORTIFY_FATIGUE
            || id == EFFECT_FORTIFY_SKILL || id == EFFECT_FORTIFY_MAXIMUM_MAGICKA
            || id == EFFECT_FORTIFY_ATTACK) {
            return 0f;
        } else if (id == EFFECT_BURDEN) {
            if (!s.enemyPresent) {
                return 0f;
            }
            if (!s.enemyHasInventory) {
                return 0f;
            }
            float burden = s.enemyEncumbrance - s.enemyCapacity;
            if (burden > 0f) {
                return 0f;
            }
            if ((line.magnMin + line.magnMax) / 2f > -burden) {
                rating *= 3f;
            } else {
                return 0f;
            }
        } else if (id == EFFECT_FEATHER) {
            if (!s.actorHasInventory) {
                return 0f;
            }
            float burden = s.actorEncumbrance - s.actorCapacity;
            if (burden <= 0f) {
                return 0f;
            }
            if ((line.magnMin + line.magnMax) / 2f >= burden) {
                rating *= 3f;
            } else {
                return 0f;
            }
        } else if (id == EFFECT_LEVITATE) {
            return 0f;
        } else if (id == EFFECT_BOUND_BOOTS || id == EFFECT_BOUND_HELM) {
            if (s.actorIsNpc) {
                if (s.actorRaceBeast) {
                    return 0f;
                }
            } else {
                return 0f;
            }
        } else if (id == EFFECT_BOUND_SHIELD) {
            if (!s.actorHasInventory) {
                return 0f;
            } else if (!s.actorIsNpc && !s.actorHasOneHandedWeapon) {
                return 0f;
            }
        } else if (id == EFFECT_BOUND_CUIRASS || id == EFFECT_BOUND_GLOVES) {
            if (!s.actorIsNpc) {
                return 0f;
            }
        } else if (id == EFFECT_ABSORB_MAGICKA) {
            if (s.enemyPresent && s.enemyMagickaCurrent <= 0f) {
                rating = 0.5f;
                rating *= s.restoreMagickaPriority;
            }
        } else if (id == EFFECT_RESTORE_HEALTH || id == EFFECT_RESTORE_MAGICKA
            || id == EFFECT_RESTORE_FATIGUE) {
            if (line.range == EFFECT_RANGE_SELF) {
                float current;
                float modified;
                float priority;
                if (id == EFFECT_RESTORE_HEALTH) {
                    current = s.healthCurrent;
                    modified = s.healthModified;
                    priority = 4f;
                } else if (id == EFFECT_RESTORE_MAGICKA) {
                    current = s.magickaCurrent;
                    modified = s.magickaModified;
                    priority = s.restoreMagickaPriority;
                } else {
                    current = s.fatigueCurrent;
                    modified = s.fatigueModified;
                    priority = 2f;
                }
                float magnitude = (line.magnMin + line.magnMax) / 2f;
                float toHeal = magnitude * Math.max(1, line.duration);
                float damage = Math.max(modified - current, 0f);
                float overheal = 0f;
                float heal = toHeal;
                if (damage < toHeal && current > modified * 0.5f) {
                    overheal = toHeal - damage;
                    heal = damage;
                }
                priority = (priority - 1f) / 2f * (float) Math.pow(damage / modified + 0.6f, priority * 2f)
                    + priority * (heal - 2f * overheal) / modified - 0.5f;
                rating = priority;
            }
        } else if (id == EFFECT_DISPEL) {
            int diff;
            if (line.range == EFFECT_RANGE_SELF) {
                diff = s.selfDispelNegative - s.selfDispelPositive;
            } else {
                if (!s.enemyPresent) {
                    return 0f;
                }
                diff = s.enemyDispelPositive - s.enemyDispelNegative;
                rating *= -1f;
            }
            if (diff <= 0) {
                return 0f;
            }
            rating *= diff / 5f;
        } else if (id == EFFECT_CURE_PARALYZATION) {
            return 1001f * s.selfParalyzeCount;
        } else if (id == EFFECT_CURE_POISON) {
            return 1001f * s.selfPoisonCount;
        } else if (id == EFFECT_DISINTEGRATE_ARMOR) {
            if (!s.enemyPresent) {
                return 0f;
            }
            if (!s.enemyHasInventory) {
                return 0f;
            }
            if (!s.enemyHasArmor) {
                return 0f;
            }
        } else if (id == EFFECT_DISINTEGRATE_WEAPON) {
            if (!s.enemyPresent) {
                return 0f;
            }
            if (!s.enemyHasInventory) {
                return 0f;
            }
            if (!s.enemyHasWeapon) {
                return 0f;
            }
        } else if (id == EFFECT_ABSORB_ATTRIBUTE || id == EFFECT_DAMAGE_ATTRIBUTE
            || id == EFFECT_DRAIN_ATTRIBUTE) {
            if (s.enemyPresent && s.enemyAttributes != null
                && line.attribute >= 0 && line.attribute < s.enemyAttributes.length
                && s.enemyAttributes[line.attribute] <= 0) {
                return 0f;
            }
            if (line.attribute >= 0 && line.attribute < ATTRIBUTE_PRIORITIES.length) {
                rating *= ATTRIBUTE_PRIORITIES[line.attribute];
            }
        } else if (id == EFFECT_ABSORB_SKILL || id == EFFECT_DAMAGE_SKILL
            || id == EFFECT_DRAIN_SKILL) {
            if (!s.enemyPresent || !s.enemyIsNpc) {
                return 0f;
            }
            if (skillOf(s.enemySkills, line.skill) <= 0) {
                return 0f;
            }
        }
        if (isSummoningEffect(id)) {
            if (s.actorHasSummoned) {
                return 0f;
            }
            rating = 3f;
        }
        rating = rateBoundOverlay(line, rating, s);
        if (rating == 0f && (isBoundWeaponEffect(id) || isBoundArmorEffect(id))) {
            return 0f;
        }
        if (line.range == EFFECT_RANGE_TARGET) {
            if (s.actorUnderwater) {
                return 0f;
            }
            if (!s.enemyPresent) {
                return 0f;
            }
            if (s.enemyUnderwater) {
                return 0f;
            }
        }
        boolean harmful = mgef != null && (mgef.flags & FLAG_HARMFUL) != 0;
        if (harmful) {
            rating *= -1f;
            if (!s.enemyPresent) {
                return 0f;
            }
            float resistance = (float) resistanceAttr(s.enemyEffects, id);
            rating *= 1f - Math.min(resistance, 100f) / 100f;
        }
        if (mgef != null && (mgef.flags & FLAG_NO_MAGNITUDE) != 0) {
            if (harmful) {
                if (io.github.jvmmw.actor.MagicEffects.magnitudeOf(s.enemyEffects, id) > 0f) {
                    return 0f;
                }
            } else {
                if (io.github.jvmmw.actor.MagicEffects.magnitudeOf(s.actorEffects, id) > 0f) {
                    return 0f;
                }
            }
        }
        rating *= effectCost(line, mgef);
        if (line.range != EFFECT_RANGE_SELF) {
            rating *= -1f;
        }
        return rating;
    }

    /** Attribute priorities (spellpriority.cpp:548-557 @ f4bec41). */
    private static final float[] ATTRIBUTE_PRIORITIES = {1.0f, 0.5f, 0.6f, 0.7f, 0.5f, 0.8f, 0.7f, 0.3f};

    private static boolean isBoundWeaponEffect(int effectId) {
        return effectId == EFFECT_BOUND_DAGGER || effectId == EFFECT_BOUND_LONGSWORD
            || effectId == EFFECT_BOUND_MACE || effectId == EFFECT_BOUND_BATTLE_AXE
            || effectId == EFFECT_BOUND_SPEAR || effectId == EFFECT_BOUND_LONGBOW;
    }

    private static boolean isBoundArmorEffect(int effectId) {
        return effectId == EFFECT_EXTRA_SPELL || effectId == EFFECT_BOUND_CUIRASS
            || effectId == EFFECT_BOUND_HELM || effectId == EFFECT_BOUND_BOOTS
            || effectId == EFFECT_BOUND_SHIELD || effectId == EFFECT_BOUND_GLOVES;
    }

    /**
     * Bound item overlay (spellpriority.cpp:582-644 @ f4bec41).
     * Zeroes the rating when a matching bound item is already
     * active; bound weapons scale by the matching skill.
     */
    private static float rateBoundOverlay(EsmEffect line, float rating, RateState s) {
        int id = line.effectId;
        if (!isBoundWeaponEffect(id) && !isBoundArmorEffect(id)) {
            return rating;
        }
        rating = 2f;
        if (isBoundWeaponEffect(id)) {
            int[] weapons = {EFFECT_BOUND_DAGGER, EFFECT_BOUND_LONGSWORD, EFFECT_BOUND_MACE,
                EFFECT_BOUND_BATTLE_AXE, EFFECT_BOUND_SPEAR, EFFECT_BOUND_LONGBOW};
            for (int e : weapons) {
                if (io.github.jvmmw.actor.MagicEffects.magnitudeOf(s.actorEffects, e) > 0f
                    && (e != EFFECT_BOUND_LONGBOW || id == e || s.boundLongbowAmmoRating <= 0f)) {
                    return 0f;
                }
            }
            int skill;
            if (id == EFFECT_BOUND_LONGSWORD) {
                skill = CombatRules.SKILL_LONG_BLADE;
            } else if (id == EFFECT_BOUND_MACE) {
                skill = CombatRules.SKILL_BLUNT_WEAPON;
            } else if (id == EFFECT_BOUND_BATTLE_AXE) {
                skill = CombatRules.SKILL_AXE;
            } else if (id == EFFECT_BOUND_SPEAR) {
                skill = CombatRules.SKILL_SPEAR;
            } else if (id == EFFECT_BOUND_LONGBOW) {
                if (s.boundLongbowAmmoRating <= 0f) {
                    return 0f;
                }
                skill = CombatRules.SKILL_MARKSMAN;
            } else {
                skill = CombatRules.SKILL_SHORT_BLADE;
            }
            rating *= (50f + skillOf(s.actorSkills, skill)) / 100f;
        } else if (io.github.jvmmw.actor.MagicEffects.magnitudeOf(s.actorEffects, id) > 0f) {
            return 0f;
        }
        return rating;
    }

    /**
     * OpenMW spellpriority.cpp:706-731 @ f4bec41 (rateEffects).
     * Enemy may be absent (enemyPresent false in the state).
     */
    public static float rateEffects(List<EsmEffect> lines, EsmMagicEffect[] byIndex, RateState s,
                                    boolean useSpellMult) {
        float rating = 0f;
        if (lines != null) {
            for (EsmEffect line : lines) {
                EsmMagicEffect mgef = line.effectId >= 0 && byIndex != null && line.effectId < byIndex.length
                    ? byIndex[line.effectId] : null;
                float effectRating = rateEffect(line, mgef, s);
                if (useSpellMult) {
                    if (line.range == EFFECT_RANGE_TARGET) {
                        effectRating *= CombatRules.AI_RANGE_MAGIC_SPELL_MULT;
                    } else {
                        effectRating *= CombatRules.AI_MAGIC_SPELL_MULT;
                    }
                }
                rating += effectRating;
            }
        }
        return rating;
    }

    /**
     * OpenMW spellpriority.cpp:141-167 @ f4bec41 (rateSpell).
     * successChance is getSpellSuccessChance with cap and the
     * caller's magicka check, supplied by the caller.
     */
    public static float rateSpell(EsmSpell spell, EsmMagicEffect[] byIndex, double successChance,
                                  RateState s, boolean isRacePower) {
        if (successChance == 0.0) {
            return 0f;
        }
        if (spell.type != EsmSpell.TYPE_SPELL) {
            return 0f;
        }
        if (s.actorIsNpc && isRacePower) {
            return 0f;
        }
        int types = getRangeTypes(spell.effects);
        if ((types & RANGE_SELF) != 0 && isSpellActive(s.actorEffects, s.actorRef, spell.id)) {
            return 0f;
        }
        if (((types & RANGE_TOUCH) != 0 || (types & RANGE_TARGET) != 0) && s.enemyPresent
            && isSpellActive(s.enemyEffects, s.actorRef, spell.id)) {
            return 0f;
        }
        return rateEffects(spell.effects, byIndex, s, true) * (float) (successChance / 100.0);
    }

    /** OpenMW spellpriority.cpp:132-139 @ f4bec41 (ratePotion). */
    public static float ratePotion(List<EsmEffect> lines, EsmMagicEffect[] byIndex, RateState s) {
        return rateEffects(lines, byIndex, s, true);
    }

    /**
     * OpenMW spellpriority.cpp:169-208 @ f4bec41 (rateMagicItem).
     * charge below 0 mirrors the unlimited -1 sentinel.
     */
    public static float rateMagicItem(EsmEnchantment enchantment, EsmMagicEffect[] byIndex, int charge,
                                      int effectiveCastCost, boolean equipped, RateState s, String itemRef) {
        if (enchantment == null) {
            return 0f;
        }
        int types = getRangeTypes(enchantment.effects);
        if ((types & RANGE_SELF) != 0 && isSpellActiveAny(s.actorEffects, itemRef)) {
            return 0f;
        }
        if ((types & (RANGE_TOUCH | RANGE_TARGET)) != 0
            && getSpellDuration(s.enemyEffects, itemRef) > 3f) {
            return 0f;
        }
        if (enchantment.type == EsmEnchantment.CAST_ONCE) {
            return rateEffects(enchantment.effects, byIndex, s, true);
        } else if (enchantment.type == EsmEnchantment.WHEN_USED) {
            if (s.actorIsNpc && !equipped) {
                return 0f;
            }
            if (charge != -1 && charge < effectiveCastCost) {
                return 0f;
            }
            return rateEffects(enchantment.effects, byIndex, s, true) * 1.25f;
        }
        return 0f;
    }

    /** Mean MEDT speed over the lines that resolve, or 1 when none do. */
    public static double averageMgefSpeed(List<EsmEffect> lines, EsmMagicEffect[] byIndex) {
        if (lines == null) {
            return 1.0;
        }
        double sum = 0.0;
        int count = 0;
        for (EsmEffect line : lines) {
            EsmMagicEffect mgef = mgefAt(byIndex, line.effectId);
            if (mgef != null) {
                sum += mgef.speed;
                count++;
            }
        }
        return count == 0 ? 1.0 : sum / count;
    }

    /** Bolt speed: the GMST maximum times the average effect speed. */
    public static double boltSpeed(double gmstMaxSpeed, double averageSpeed) {
        return gmstMaxSpeed * averageSpeed;
    }
}

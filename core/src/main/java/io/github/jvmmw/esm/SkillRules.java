package io.github.jvmmw.esm;

/**
 * Pure skill progression math: use gains, progress requirements, and
 * level-up counters. Values are the vanilla Morrowind GMSTs (scanned
 * from Morrowind.esm). OpenMW sources per method.
 * files/data/scripts/omw/skillhandlers.lua @ f4bec41.
 */
public final class SkillRules {
    private SkillRules() {
    }

    /** Progress requirement factors by skill kind. */
    public static final float MISC_SKILL_BONUS = 1.25f;
    public static final float MINOR_SKILL_BONUS = 1f;
    public static final float MAJOR_SKILL_BONUS = 0.75f;
    public static final float SPECIAL_SKILL_BONUS = 0.8f;

    /** Level-up counter amounts. */
    public static final int LEVEL_UP_TOTAL = 10;
    public static final int LEVEL_UP_MAJOR_MULT = 1;
    public static final int LEVEL_UP_MAJOR_MULT_ATTRIBUTE = 1;
    public static final int LEVEL_UP_MINOR_MULT = 1;
    public static final int LEVEL_UP_MINOR_MULT_ATTRIBUTE = 1;
    /** iLevelupMiscMultAttriubte, spelled so in the data. */
    public static final int LEVEL_UP_MISC_MULT_ATTRIBUTE = 1;
    public static final int LEVEL_UP_SPECIALIZATION = 1;
    /** iLevelUp01Mult through iLevelUp10Mult, by capped increase count. */
    public static final int[] LEVEL_UP_MULT_BY_COUNT = {2, 2, 2, 2, 3, 3, 3, 4, 4, 5};
    public static final float LEVEL_UP_HEALTH_END_MULT = 0.1f;

    /** Armor class weight thresholds (combat/local.lua getArmorSkill). */
    public static final float LIGHT_MAX_MOD = 0.5986213f;
    public static final float MED_MAX_MOD = 0.9f;
    /** Per-piece-type weight GMSTs, indexed by EsmObject armor type. */
    public static final int[] ARMOR_TYPE_WEIGHTS = {5, 30, 10, 10, 15, 20, 5, 5, 15, 5, 5};

    /** Skill indices this class names (stored order, as in PlayerStats). */
    public static final int SKILL_MEDIUM_ARMOR = 2;
    public static final int SKILL_HEAVY_ARMOR = 3;
    public static final int SKILL_UNARMORED = 17;
    public static final int SKILL_LIGHT_ARMOR = 21;

    /** Use types (indexes into a skill's use values), as in loadskil.hpp UseType. */
    public static final int USE_ARMOR_HIT_BY_OPPONENT = 0;
    public static final int USE_BLOCK_SUCCESS = 0;
    public static final int USE_SPELLCAST_SUCCESS = 0;
    public static final int USE_WEAPON_SUCCESSFUL_HIT = 0;
    public static final int USE_ALCHEMY_CREATE_POTION = 0;
    public static final int USE_ALCHEMY_USE_INGREDIENT = 1;
    public static final int USE_ENCHANT_RECHARGE = 0;
    public static final int USE_ENCHANT_USE_MAGIC_ITEM = 1;
    public static final int USE_ENCHANT_CREATE_MAGIC_ITEM = 2;
    public static final int USE_ENCHANT_CAST_ON_STRIKE = 3;
    public static final int USE_ACROBATICS_JUMP = 0;
    public static final int USE_ACROBATICS_FALL = 1;
    public static final int USE_MERCANTILE_SUCCESS = 0;
    public static final int USE_SECURITY_DISARM_TRAP = 0;
    public static final int USE_SECURITY_PICK_LOCK = 1;
    public static final int USE_SNEAK_AVOID_NOTICE = 0;
    public static final int USE_SNEAK_PICK_POCKET = 1;
    public static final int USE_SPEECHCRAFT_SUCCESS = 0;
    public static final int USE_SPEECHCRAFT_FAIL = 1;
    public static final int USE_ARMORER_REPAIR = 0;
    public static final int USE_ATHLETICS_RUN_ONE_SECOND = 0;
    public static final int USE_ATHLETICS_SWIM_ONE_SECOND = 1;

    // skillhandlers.lua:59-71 @ f4bec41: gain is the use value for the use
    // type, times the caller scale (1 when the caller passes none).
    public static float skillGain(EsmSkill skill, int useType, float scale) {
        if (skill == null || useType < 0 || useType >= skill.useValue.length) {
            return 0f;
        }
        return skill.useValue[useType] * scale;
    }

    // playerskillhandlers.lua:20-38 and npcstats.cpp:170-210 @ f4bec41:
    // (base + 1) times the kind factor times the specialization factor.
    // Minor wins over major when a skill sits in both lists.
    public static float progressRequirement(float base, boolean major, boolean minor, boolean sameSpec) {
        float typeFactor = MISC_SKILL_BONUS;
        if (minor) {
            typeFactor = MINOR_SKILL_BONUS;
        } else if (major) {
            typeFactor = MAJOR_SKILL_BONUS;
        }
        float requirement = (base + 1f) * typeFactor;
        if (sameSpec) {
            requirement *= SPECIAL_SKILL_BONUS;
        }
        return requirement;
    }

    // playerskillhandlers.lua:45-54 @ f4bec41: level-up progress per skill
    // increase by kind. Misc skills add nothing. Minor wins over major.
    public static int levelUpProgress(boolean major, boolean minor) {
        if (minor) {
            return LEVEL_UP_MINOR_MULT;
        }
        if (major) {
            return LEVEL_UP_MAJOR_MULT;
        }
        return 0;
    }

    // playerskillhandlers.lua:46-54 @ f4bec41: attribute points per skill
    // increase by kind. Minor wins over major.
    public static int levelUpAttributeIncrease(boolean major, boolean minor) {
        if (minor) {
            return LEVEL_UP_MINOR_MULT_ATTRIBUTE;
        }
        if (major) {
            return LEVEL_UP_MAJOR_MULT_ATTRIBUTE;
        }
        return LEVEL_UP_MISC_MULT_ATTRIBUTE;
    }

    // npcstats.cpp:254-266 @ f4bec41: attribute multiplier for a count of
    // skill increases this level. Zero increases still give 1.
    public static int levelUpAttributeMultiplier(int increases) {
        if (increases <= 0) {
            return 1;
        }
        return LEVEL_UP_MULT_BY_COUNT[Math.min(10, increases) - 1];
    }

    // combat/local.lua:57-71 @ f4bec41: armor skill by piece weight class.
    // A missing or non-armor piece counts as unarmored.
    public static int armorSkill(EsmObject obj) {
        if (obj == null || !"ARMO".equals(obj.rec)) {
            return SKILL_UNARMORED;
        }
        if (obj.armorType < 0 || obj.armorType >= ARMOR_TYPE_WEIGHTS.length) {
            return SKILL_UNARMORED;
        }
        float classWeight = ARMOR_TYPE_WEIGHTS[obj.armorType];
        if (obj.weight <= classWeight * LIGHT_MAX_MOD + 0.0005f) {
            return SKILL_LIGHT_ARMOR;
        }
        if (obj.weight <= classWeight * MED_MAX_MOD + 0.0005f) {
            return SKILL_MEDIUM_ARMOR;
        }
        return SKILL_HEAVY_ARMOR;
    }
}

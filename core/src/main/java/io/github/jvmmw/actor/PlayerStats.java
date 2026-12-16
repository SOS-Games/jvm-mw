package io.github.jvmmw.actor;

import io.github.jvmmw.debug.DebugVars;

import java.util.Arrays;

/**
 * The player attribute and skill numbers, in stored ESM order. This is the
 * level-1 base store only: race and class choices, training, and leveling
 * are later phases. Barter reads mercantile, personality, and luck here.
 */
public final class PlayerStats {
    /** Mercantile skill index in stored order. */
    private static final int SKILL_MERCANTILE = 24;
    private static final int ATTRIBUTE_PERSONALITY = 6;
    private static final int ATTRIBUTE_LUCK = 7;

    public static final String[] ATTRIBUTE_NAMES = {
        "Strength", "Intelligence", "Willpower", "Agility",
        "Speed", "Endurance", "Personality", "Luck",
    };

    public static final String[] SKILL_NAMES = {
        "Block", "Armorer", "MediumArmor", "HeavyArmor", "BluntWeapon",
        "LongBlade", "Axe", "Spear", "Athletics", "Enchant", "Destruction",
        "Alteration", "Illusion", "Conjuration", "Mysticism", "Restoration",
        "Alchemy", "Unarmored", "Security", "Sneak", "Acrobatics",
        "LightArmor", "ShortBlade", "Marksman", "Mercantile", "Speechcraft",
        "HandToHand",
    };

    /** Governing attribute index per skill index, in stored order. */
    public static final int[] SKILL_GOVERNING = {
        3, 0, 5, 5, 0, 0, 0, 5, 4, 1, 2, 2, 6, 1, 2, 2, 1, 4, 1, 3, 0, 3, 4, 3, 6, 6, 4,
    };

    public final int[] attributes = new int[8];
    public final int[] skills = new int[27];

    public PlayerStats() {
    }

    /**
     * Level-1 base before race and class choices: every attribute 40 and
     * every skill 5, except mercantile seeded from the debug tuning knob so
     * barter tests keep their old lever.
     */
    public static PlayerStats person() {
        PlayerStats stats = new PlayerStats();
        Arrays.fill(stats.attributes, 40);
        Arrays.fill(stats.skills, 5);
        stats.setSkill(SKILL_MERCANTILE, Math.round(DebugVars.mercantile));
        return stats;
    }

    /** Attribute value, or 0 when the index is out of range. */
    public int attribute(int index) {
        return index < 0 || index >= attributes.length ? 0 : attributes[index];
    }

    /** Skill value, or 0 when the index is out of range. */
    public int skill(int index) {
        return index < 0 || index >= skills.length ? 0 : skills[index];
    }

    public int mercantile() {
        return skill(SKILL_MERCANTILE);
    }

    public int personality() {
        return attribute(ATTRIBUTE_PERSONALITY);
    }

    public int luck() {
        return attribute(ATTRIBUTE_LUCK);
    }

    /** Sets an attribute, clamped to 0..100. Out-of-range indices are ignored. */
    public void setAttribute(int index, int value) {
        if (index >= 0 && index < attributes.length) {
            attributes[index] = clamp(value);
        }
    }

    /** Sets a skill, clamped to 0..100. Out-of-range indices are ignored. */
    public void setSkill(int index, int value) {
        if (index >= 0 && index < skills.length) {
            skills[index] = clamp(value);
        }
    }

    private static int clamp(int value) {
        return Math.max(0, Math.min(100, value));
    }
}

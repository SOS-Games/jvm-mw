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
    /** Bits a legacy MEDT may set; every other bit comes from the hardcoded table. */
    public static final int FLAG_MODIFIABLE_MASK = 0xE00;

    /** Effect kinds this port ticks or reads as passive aggregates. */
    public static final int EFFECT_FIRE_SHIELD = 4;
    public static final int EFFECT_LIGHTNING_SHIELD = 5;
    public static final int EFFECT_FROST_SHIELD = 6;
    public static final int EFFECT_FIRE_DAMAGE = 14;
    public static final int EFFECT_SHOCK_DAMAGE = 15;
    public static final int EFFECT_FROST_DAMAGE = 16;
    public static final int EFFECT_DAMAGE_HEALTH = 23;
    public static final int EFFECT_DAMAGE_MAGICKA = 24;
    public static final int EFFECT_DAMAGE_FATIGUE = 25;
    public static final int EFFECT_POISON = 27;
    public static final int EFFECT_WEAKNESS_TO_FIRE = 28;
    public static final int EFFECT_WEAKNESS_TO_FROST = 29;
    public static final int EFFECT_WEAKNESS_TO_SHOCK = 30;
    public static final int EFFECT_WEAKNESS_TO_MAGICKA = 31;
    public static final int EFFECT_WEAKNESS_TO_POISON = 35;
    public static final int EFFECT_SILENCE = 46;
    public static final int EFFECT_SOUND = 48;
    public static final int EFFECT_RESTORE_HEALTH = 75;
    public static final int EFFECT_RESTORE_MAGICKA = 76;
    public static final int EFFECT_RESTORE_FATIGUE = 77;
    public static final int EFFECT_FORTIFY_HEALTH = 80;
    public static final int EFFECT_FORTIFY_MAGICKA = 81;
    public static final int EFFECT_FORTIFY_FATIGUE = 82;
    public static final int EFFECT_RESIST_FIRE = 90;
    public static final int EFFECT_RESIST_FROST = 91;
    public static final int EFFECT_RESIST_SHOCK = 92;
    public static final int EFFECT_RESIST_MAGICKA = 93;
    public static final int EFFECT_RESIST_POISON = 97;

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
        RESIST_FOR[EFFECT_FIRE_DAMAGE] = EFFECT_RESIST_FIRE;
        RESIST_FOR[EFFECT_FROST_DAMAGE] = EFFECT_RESIST_FROST;
        RESIST_FOR[EFFECT_SHOCK_DAMAGE] = EFFECT_RESIST_SHOCK;
        RESIST_FOR[EFFECT_POISON] = EFFECT_RESIST_POISON;
        RESIST_FOR[EFFECT_DAMAGE_HEALTH] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_DAMAGE_MAGICKA] = EFFECT_RESIST_MAGICKA;
        RESIST_FOR[EFFECT_DAMAGE_FATIGUE] = EFFECT_RESIST_MAGICKA;
        WEAKNESS_FOR[EFFECT_FIRE_DAMAGE] = EFFECT_WEAKNESS_TO_FIRE;
        WEAKNESS_FOR[EFFECT_FROST_DAMAGE] = EFFECT_WEAKNESS_TO_FROST;
        WEAKNESS_FOR[EFFECT_SHOCK_DAMAGE] = EFFECT_WEAKNESS_TO_SHOCK;
        WEAKNESS_FOR[EFFECT_POISON] = EFFECT_WEAKNESS_TO_POISON;
        WEAKNESS_FOR[EFFECT_DAMAGE_HEALTH] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_DAMAGE_MAGICKA] = EFFECT_WEAKNESS_TO_MAGICKA;
        WEAKNESS_FOR[EFFECT_DAMAGE_FATIGUE] = EFFECT_WEAKNESS_TO_MAGICKA;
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

    /** The receiving side. {@code isCaster} marks self-casts, which skip resistance. */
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
        if (line == null || mgef == null) {
            return 0f;
        }
        boolean noMagnitude = (mgef.flags & FLAG_NO_MAGNITUDE) != 0;
        int minMagn = noMagnitude ? 1 : Math.max(1, line.magnMin);
        int maxMagn = noMagnitude ? 1 : Math.max(1, line.magnMax);
        int duration;
        if ((mgef.flags & FLAG_NO_DURATION) != 0) {
            duration = 1;
        } else {
            duration = line.duration;
            if ((mgef.flags & FLAG_APPLIED_ONCE) == 0) {
                duration = Math.max(1, duration);
            }
        }
        float cost = 0.5f * (minMagn + maxMagn) * 0.1f * mgef.baseCost * duration
            + 0.05f * Math.max(0, line.area) * mgef.baseCost;
        return cost * (float) EFFECT_COST_MULT;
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
     * Cast chance before the 0..100 clamp, after the type, silence,
     * magicka, and always arms. The resistance roll reads this.
     */
    public static double uncappedCastChance(EsmSpell spell, EsmMagicEffect[] byIndex, int[] schoolSkills,
                                            double willpower, double luck, double fatigueTerm,
                                            double soundMagnitude, double silenceMagnitude, double magicka) {
        if (spell == null) {
            return 0.0;
        }
        if (spell.type != EsmSpell.TYPE_SPELL) {
            return 100.0;
        }
        if (silenceMagnitude > 0) {
            return 0.0;
        }
        if (magicka < spellCost(spell, byIndex)) {
            return 0.0;
        }
        if (spell.always()) {
            return 100.0;
        }
        double base = baseCastChance(spell, byIndex, schoolSkills, willpower, luck);
        return (base - soundMagnitude) * fatigueTerm;
    }

    /**
     * Cast chance clamped to 0..100. Callers roll 0..99 against it:
     * under the chance succeeds.
     */
    public static double castChance(EsmSpell spell, EsmMagicEffect[] byIndex, int[] schoolSkills,
                                    double willpower, double luck, double fatigueTerm,
                                    double soundMagnitude, double silenceMagnitude, double magicka) {
        double chance = uncappedCastChance(spell, byIndex, schoolSkills, willpower, luck, fatigueTerm,
            soundMagnitude, silenceMagnitude, magicka);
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
        double sum = 0.0;
        int resist = resistEffectFor(effectId);
        int weakness = weaknessEffectFor(effectId);
        int shield = shieldEffectFor(effectId);
        for (EffectInstance instance : list) {
            if (instance == null) {
                continue;
            }
            if (instance.effectId == resist) {
                sum += instance.lastRolled;
            } else if (instance.effectId == weakness) {
                sum -= instance.lastRolled;
            } else if (instance.effectId == shield) {
                sum += instance.lastRolled;
            }
        }
        return sum;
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

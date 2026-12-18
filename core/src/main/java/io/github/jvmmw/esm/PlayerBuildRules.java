package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure {@code MechanicsManager::buildPlayer} equivalent plus the
 * player spell autocalc behind it. No store, world, or inventory
 * access: the caller hands in the NPDT seed, the chosen race,
 * class, and birthsign records, the ordered spell list, the
 * effect table, and the skill table, and reads back the rebuilt
 * bases and the ordered spell adds. Applying the result to live
 * stats, spells, vitals, and the avatar is integrator work.
 *
 * <p>Vanilla GMST constants below were confirmed against the
 * shipped Morrowind.esm by a direct GMST record walk (NAME
 * subrecord, then FLTV/INTV); each constant names its record and
 * value-subrecord offsets in that file.
 */
public final class PlayerBuildRules {
    // GMST fPCbaseMagickaMult = FLTV 1.0 (Morrowind.esm GMST record
    // at 61460 / 0xF014, FLTV subrecord at 61502 / 0xF03E).
    // autocalcspell.cpp:144-147 @ f4bec41; creaturestats.cpp:405
    // @ f4bec41 (player branch of recalculateMagicka).
    public static final float F_PC_BASE_MAGICKA_MULT = 1.0f;
    // GMST fAutoPCSpellChance = FLTV 50.0 (Morrowind.esm GMST
    // record at 61621 / 0xF0B5, FLTV subrecord at 61663 / 0xF0DF).
    // autocalcspell.cpp:172-175 @ f4bec41.
    public static final float F_AUTO_PC_SPELL_CHANCE = 50.0f;
    // GMST iAutoPCSpellMax = INTV 100 (Morrowind.esm GMST record
    // at 62144 / 0xF2C0, INTV subrecord at 62183 / 0xF2E7).
    // autocalcspell.cpp:208-211 @ f4bec41.
    public static final int I_AUTO_PC_SPELL_MAX = 100;
    // GMST iAutoSpellAttSkillMin = INTV 70 (Morrowind.esm GMST
    // record at 61733 / 0xF125, INTV subrecord at 61778 / 0xF152).
    // autocalcspell.cpp:225-244 @ f4bec41.
    public static final int I_AUTO_SPELL_ATT_SKILL_MIN = 70;
    // GMST fEffectCostMult = FLTV 0.5 (Morrowind.esm GMST record
    // at 60361 / 0xEBC9, FLTV subrecord at 60400 / 0xEBF0).
    // autocalcspell.cpp:273-283 @ f4bec41.
    public static final float F_EFFECT_COST_MULT = 0.5f;

    /** SPDT flag bit 1: selectable by the player autocalc (loadspel.hpp:36 @ f4bec41). */
    public static final int PC_START = EsmSpell.PCSTART;
    /** MEDT flag bit 0: the effect targets a skill (loadmgef.hpp:34 @ f4bec41). */
    public static final int TARGET_SKILL = 0x1;
    /** MEDT flag bit 1: the effect targets an attribute (loadmgef.hpp:35-36 @ f4bec41). */
    public static final int TARGET_ATTRIBUTE = 0x2;
    /** MEDT flag bit 2: no duration term (loadmgef.hpp:37 @ f4bec41). */
    public static final int NO_DURATION = 0x4;
    /** MEDT flag bit 3: no magnitude term (loadmgef.hpp:38 @ f4bec41). */
    public static final int NO_MAGNITUDE = 0x8;
    /** MEDT flag bit 12: applied once, duration keeps its stored value (loadmgef.hpp:46-48 @ f4bec41). */
    public static final int APPLIED_ONCE = 0x1000;
    /** Stored effect range for a target spell (effectlist.hpp:27 @ f4bec41). */
    public static final int RANGE_TARGET = 2;

    /** Attribute indices in stored ESM order (PlayerStats.ATTRIBUTE_NAMES). */
    public static final int ATTRIBUTE_STRENGTH = 0;
    public static final int ATTRIBUTE_INTELLIGENCE = 1;
    public static final int ATTRIBUTE_WILLPOWER = 2;
    public static final int ATTRIBUTE_ENDURANCE = 5;
    public static final int ATTRIBUTE_LUCK = 7;

    /**
     * Inputs to one rebuild. Null race/class/birthsign mean "not
     * chosen yet" (the upstream mRaceSelected/mClassSelected flags
     * and the empty-sign check collapse onto record presence).
     * Arrays are read, never mutated.
     */
    public static final class BuildInputs {
        /** NPDT attribute seed bytes in stored order (EsmNpc.attributes). */
        public int[] npdtAttributes = new int[8];
        /** NPDT skill seed bytes in stored order (EsmNpc.skills). */
        public int[] npdtSkills = new int[27];
        /** NPDT level (EsmNpc.level); copied to the result at :133. */
        public int level = 1;
        /** Chosen race, or null before a race is selected. RADT applies from here. */
        public EsmRace race;
        /** Sex for the RADT lookup; male is the upstream default (player.isMale()). */
        public boolean female;
        /** Chosen stock or custom class, or null before a class is selected. */
        public EsmClass clazz;
        /** Chosen birthsign, or null while the sign id is empty. */
        public EsmBirthSign birthSign;
        /** Spell store in file order; autocalc traversal depends on it. */
        public List<EsmSpell> spells = List.of();
        /** Magic effect table by effect index, or null (every line then costs 0). */
        public EsmMagicEffect[] effectsByIndex;
        /** Skill store by skill index; null entries skip the specialization pass. */
        public EsmSkill[] skillsByIndex;
    }

    /** One rebuild's output: bases to apply, derived pools, ordered spell adds. */
    public static final class BuildResult {
        public final int[] attributeBases = new int[8];
        public final int[] skillBases = new int[27];
        /** Race powers, then sign powers, then PCStart picks, in add order. */
        public final List<String> spellAdds = new ArrayList<>();
        public int level = 1;
        /** floor(0.5 * (Strength + Endurance)) over the rebuilt bases. */
        public float healthBase;
        /** fPCbaseMagickaMult * Intelligence over the rebuilt bases. */
        public float magickaBase;
    }

    /** Weakest-school answer: school index (or -1 for none) and its skill term. */
    public record WeakestSchool(int school, float skillTerm) {
    }

    private PlayerBuildRules() {
    }

    // OpenMW mechanicsmanagerimp.cpp:121-247 @ f4bec41
    // (MechanicsManager::buildPlayer). Order is literal: NPDT
    // reset, race, birthsign, class, updateHealth, PCStart picks.
    // Two disclosed deviations: the attribute reset seeds from
    // NPDT attributes where upstream reads mNpdt.mSkills at :141
    // (the NPDT-attributes bug, plan U-7 R-2, deliberately not
    // replicated), and magicka derives after the apply where
    // upstream recalculates it from pre-reset stats at :128
    // (R-3). The :128 recalculateMagicka, the :232-239
    // current:=modified loop, and the :241-246 unequip/auto-equip
    // have no Java surface here; the integrator applies currents
    // and re-equips from the returned bases.
    public static BuildResult buildPlayer(BuildInputs inputs) {
        BuildResult result = new BuildResult();
        if (inputs == null) {
            return result;
        }
        result.level = inputs.level;
        // Reset (:137-141): skills from NPDT skills, attributes
        // from NPDT attributes (R-2; upstream reads mSkills for
        // both at :141).
        copyInto(result.skillBases, inputs.npdtSkills);
        copyInto(result.attributeBases, inputs.npdtAttributes);

        // Race (:146-172): RADT attributes for the chosen sex,
        // every skill rebuilt as 5 + RADT bonus, powers appended.
        if (inputs.race != null) {
            for (int i = 0; i < result.attributeBases.length; i++) {
                result.attributeBases[i] = inputs.race.attributeValue(i, !inputs.female);
            }
            for (int i = 0; i < result.skillBases.length; i++) {
                result.skillBases[i] = 5 + raceSkillBonus(inputs.race, i);
            }
            result.spellAdds.addAll(inputs.race.powers);
        }

        // Birthsign (:174-185): powers appended after race powers.
        if (inputs.birthSign != null) {
            result.spellAdds.addAll(inputs.birthSign.powers);
        }

        // Class (:187-216): favored attributes +10, minor +10 and
        // major +25 (pair slot 0 is minor, slot 1 is major,
        // :201 and :205 over mSkills[i]), specialization skills +5.
        if (inputs.clazz != null) {
            for (int attribute : inputs.clazz.favoredAttributes) {
                if (attribute >= 0 && attribute < result.attributeBases.length) {
                    result.attributeBases[attribute] += 10;
                }
            }
            for (int i = 0; i < 2; i++) {
                int bonus = i == 0 ? 10 : 25;
                for (int slot = 0; slot < inputs.clazz.skillPairs.length; slot++) {
                    int skill = inputs.clazz.skillAt(slot, i == 1);
                    if (skill >= 0 && skill < result.skillBases.length) {
                        result.skillBases[skill] += bonus;
                    }
                }
            }
            if (inputs.skillsByIndex != null) {
                for (int i = 0; i < inputs.skillsByIndex.length && i < result.skillBases.length; i++) {
                    EsmSkill skill = inputs.skillsByIndex[i];
                    if (skill != null && skill.specialization == inputs.clazz.specialization) {
                        result.skillBases[i] += 5;
                    }
                }
            }
        }

        // updateHealth runs before the autocalc in upstream
        // (:223); the derivation reads only the rebuilt bases.
        result.healthBase = derivedHealthBase(result.attributeBases);
        result.magickaBase = derivedMagickaBase(result.attributeBases);

        // F_PCStart spells (:218-229). The race exclusion inside
        // the autocalc reads the race record whether or not the
        // race pass above ran; upstream passes null unless a
        // race was selected (:219-221), which inputs.race being
        // null already encodes.
        result.spellAdds.addAll(autoCalcPlayerSpells(
            result.attributeBases, result.skillBases, inputs.race, inputs.spells,
            inputs.effectsByIndex));
        return result;
    }

    // mechanicsmanagerimp.cpp:160-163 @ f4bec41: the first RADT
    // bonus entry naming the skill index wins.
    private static int raceSkillBonus(EsmRace race, int skillIndex) {
        for (int[] pair : race.skillBonuses) {
            if (pair != null && pair.length >= 2 && pair[0] == skillIndex) {
                return pair[1];
            }
        }
        return 0;
    }

    private static void copyInto(int[] target, int[] source) {
        if (source == null) {
            return;
        }
        for (int i = 0; i < target.length && i < source.length; i++) {
            target[i] = source[i];
        }
    }

    // OpenMW npcstats.cpp:246-252 @ f4bec41 (NpcStats::updateHealth).
    public static float derivedHealthBase(int[] attributeBases) {
        float strength = attributeAt(attributeBases, ATTRIBUTE_STRENGTH);
        float endurance = attributeAt(attributeBases, ATTRIBUTE_ENDURANCE);
        return (float) Math.floor(0.5f * (strength + endurance));
    }

    // OpenMW creaturestats.cpp:397-417 @ f4bec41
    // (CreatureStats::recalculateMagicka), player branch only and
    // with no active effects: the FortifyMaximumMagicka term at
    // :410 is 0 during creation, so the base is the GMST
    // multiplier times Intelligence.
    public static float derivedMagickaBase(int[] attributeBases) {
        return F_PC_BASE_MAGICKA_MULT * attributeAt(attributeBases, ATTRIBUTE_INTELLIGENCE);
    }

    private static int attributeAt(int[] attributes, int index) {
        return attributes != null && index >= 0 && index < attributes.length ? attributes[index] : 0;
    }

    private static int skillAt(int[] skills, int index) {
        return skills != null && index >= 0 && index < skills.length ? skills[index] : 0;
    }

    // OpenMW autocalcspell.cpp:139-216 @ f4bec41
    // (autoCalcPlayerSpells). Spell cost reuses the ported
    // MWMechanics::calcSpellCost dependency,
    // MagicRules.spellCost (stored SPDT cost, or the rounded
    // line sum when the autocalc flag is set). The traversal
    // follows the caller's list order, as upstream follows store
    // order (:55-56). Race powers compare case-insensitively
    // because Java spell ids keep file case while race power
    // lists are stored lowercase.
    public static List<String> autoCalcPlayerSpells(int[] attributeBases, int[] skillBases,
                                                    EsmRace race, List<EsmSpell> spells,
                                                    EsmMagicEffect[] effectsByIndex) {
        float baseMagicka = F_PC_BASE_MAGICKA_MULT
            * attributeAt(attributeBases, ATTRIBUTE_INTELLIGENCE);
        boolean reachedLimit = false;
        EsmSpell weakestSpell = null;
        int minCost = Integer.MAX_VALUE;
        List<String> selectedSpells = new ArrayList<>();
        if (spells == null) {
            return selectedSpells;
        }
        for (EsmSpell spell : spells) {
            if (spell == null || spell.type != EsmSpell.TYPE_SPELL) {
                continue;
            }
            if (!spell.pcStart()) {
                continue;
            }
            int spellCost = MagicRules.spellCost(spell, effectsByIndex);
            if (reachedLimit && spellCost <= minCost) {
                continue;
            }
            if (race != null && containsIgnoreCase(race.powers, spell.id)) {
                continue;
            }
            if (baseMagicka < spellCost) {
                continue;
            }
            float chance = calcAutoCastChance(spell, skillBases, attributeBases, effectsByIndex, -1);
            if (chance < F_AUTO_PC_SPELL_CHANCE) {
                continue;
            }
            if (!attrSkillCheck(spell, skillBases, attributeBases, effectsByIndex)) {
                continue;
            }
            selectedSpells.add(spell.id);
            if (reachedLimit) {
                // Swap out the weakest pick, then re-scan every
                // selected spell for the new weakest (:182-200).
                // weakestSpell is non-null here whenever the
                // vanilla limit is positive; the guard only
                // covers a hand-set zero limit.
                if (weakestSpell != null) {
                    int found = indexOfIgnoreCase(selectedSpells, weakestSpell.id);
                    if (found >= 0) {
                        selectedSpells.remove(found);
                    }
                }
                minCost = Integer.MAX_VALUE;
                for (String testSpellId : selectedSpells) {
                    EsmSpell testSpell = findSpell(spells, testSpellId);
                    if (testSpell == null) {
                        continue;
                    }
                    int testSpellCost = MagicRules.spellCost(testSpell, effectsByIndex);
                    if (testSpellCost < minCost) {
                        minCost = testSpellCost;
                        weakestSpell = testSpell;
                    }
                }
            } else {
                if (spellCost < minCost) {
                    weakestSpell = spell;
                    minCost = spellCost;
                }
                if (selectedSpells.size() == I_AUTO_PC_SPELL_MAX) {
                    reachedLimit = true;
                }
            }
        }
        return selectedSpells;
    }

    private static boolean containsIgnoreCase(List<String> ids, String id) {
        return indexOfIgnoreCase(ids, id) >= 0;
    }

    private static int indexOfIgnoreCase(List<String> ids, String id) {
        if (ids == null || id == null) {
            return -1;
        }
        for (int i = 0; i < ids.size(); i++) {
            if (id.equalsIgnoreCase(ids.get(i))) {
                return i;
            }
        }
        return -1;
    }

    private static EsmSpell findSpell(List<EsmSpell> spells, String id) {
        for (EsmSpell spell : spells) {
            if (spell != null && spell.id != null && spell.id.equalsIgnoreCase(id)) {
                return spell;
            }
        }
        return null;
    }

    // OpenMW autocalcspell.cpp:218-247 @ f4bec41 (attrSkillCheck).
    // A line whose effect row does not resolve is skipped;
    // upstream resolves it through the effect store, which
    // always holds the row for well-formed data.
    public static boolean attrSkillCheck(EsmSpell spell, int[] skillBases, int[] attributeBases,
                                         EsmMagicEffect[] effectsByIndex) {
        if (spell == null) {
            return true;
        }
        for (EsmEffect line : spell.effects) {
            EsmMagicEffect magicEffect = MagicRules.mgefAt(effectsByIndex, line.effectId);
            if (magicEffect == null) {
                continue;
            }
            if ((magicEffect.flags & TARGET_SKILL) != 0) {
                if (line.skill < 0 || skillBases == null || line.skill >= skillBases.length
                    || skillBases[line.skill] < I_AUTO_SPELL_ATT_SKILL_MIN) {
                    return false;
                }
            }
            if ((magicEffect.flags & TARGET_ATTRIBUTE) != 0) {
                if (line.attribute < 0 || attributeBases == null || line.attribute >= attributeBases.length
                    || attributeBases[line.attribute] < I_AUTO_SPELL_ATT_SKILL_MIN) {
                    return false;
                }
            }
        }
        return true;
    }

    // OpenMW autocalcspell.cpp:249-299 @ f4bec41
    // (calcWeakestSchool). The school is the MEDT school index
    // 0..5; its governing skill base comes through
    // MagicRules.SCHOOL_SKILL, the Java form of upstream's
    // school skill RefId lookup at :289-291. A school with no
    // skill row reads a 0 term, as a missing skill does at :290.
    // No line resolving to an effect row answers school -1,
    // upstream's empty effectiveSchool.
    public static WeakestSchool calcWeakestSchool(EsmSpell spell, int[] skillBases,
                                                  EsmMagicEffect[] effectsByIndex) {
        float minChance = Float.MAX_VALUE;
        int effectiveSchool = -1;
        float skillTerm = 0f;
        if (spell == null) {
            return new WeakestSchool(effectiveSchool, skillTerm);
        }
        for (EsmEffect line : spell.effects) {
            EsmMagicEffect magicEffect = MagicRules.mgefAt(effectsByIndex, line.effectId);
            if (magicEffect == null) {
                continue;
            }
            int minMagn = 1;
            int maxMagn = 1;
            if ((magicEffect.flags & NO_MAGNITUDE) == 0) {
                minMagn = line.magnMin;
                maxMagn = line.magnMax;
            }
            int duration = 0;
            if ((magicEffect.flags & NO_DURATION) == 0) {
                duration = line.duration;
            }
            if ((magicEffect.flags & APPLIED_ONCE) == 0) {
                duration = Math.max(1, duration);
            }
            float x = 0.5f * (Math.max(1, minMagn) + Math.max(1, maxMagn));
            x *= 0.1f * magicEffect.baseCost;
            x *= 1 + duration;
            x += 0.05f * Math.max(1, line.area) * magicEffect.baseCost;
            x *= F_EFFECT_COST_MULT;
            if (line.range == RANGE_TARGET) {
                x *= 1.5f;
            }
            float s = 0f;
            int schoolSkill = schoolSkillIndex(magicEffect.school);
            if (schoolSkill >= 0) {
                s = 2f * skillAt(skillBases, schoolSkill);
            }
            if (s - x < minChance) {
                minChance = s - x;
                effectiveSchool = magicEffect.school;
                skillTerm = s;
            }
        }
        return new WeakestSchool(effectiveSchool, skillTerm);
    }

    private static int schoolSkillIndex(int school) {
        return school >= 0 && school < MagicRules.SCHOOL_SKILL.length
            ? MagicRules.SCHOOL_SKILL[school] : -1;
    }

    // OpenMW autocalcspell.cpp:301-325 @ f4bec41
    // (calcAutoCastChance). effectiveSchoolIndex -1 is upstream's
    // empty RefId: the player path passes {} at :174, so the
    // weakest school is computed here and only its skill term is
    // kept (:317-319). The result is unclamped, as upstream.
    public static float calcAutoCastChance(EsmSpell spell, int[] skillBases, int[] attributeBases,
                                           EsmMagicEffect[] effectsByIndex, int effectiveSchoolIndex) {
        if (spell == null || spell.type != EsmSpell.TYPE_SPELL) {
            return 100f;
        }
        if ((spell.flags & EsmSpell.ALWAYS) != 0) {
            return 100f;
        }
        float skillTerm = 0f;
        if (effectiveSchoolIndex >= 0) {
            int schoolSkill = schoolSkillIndex(effectiveSchoolIndex);
            if (schoolSkill >= 0) {
                skillTerm = 2f * skillAt(skillBases, schoolSkill);
            }
        } else {
            skillTerm = calcWeakestSchool(spell, skillBases, effectsByIndex).skillTerm();
        }
        float castChance = skillTerm - MagicRules.spellCost(spell, effectsByIndex)
            + 0.2f * attributeAt(attributeBases, ATTRIBUTE_WILLPOWER)
            + 0.1f * attributeAt(attributeBases, ATTRIBUTE_LUCK);
        return castChance;
    }

    /** Player-path cast chance: no effective school, so the weakest school term applies. */
    public static float calcAutoCastChance(EsmSpell spell, int[] skillBases, int[] attributeBases,
                                           EsmMagicEffect[] effectsByIndex) {
        return calcAutoCastChance(spell, skillBases, attributeBases, effectsByIndex, -1);
    }
}

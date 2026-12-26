package io.github.jvmmw.actor;

import io.github.jvmmw.esm.ChargenRules;
import io.github.jvmmw.esm.EsmCreature;
import io.github.jvmmw.esm.EsmSkill;
import io.github.jvmmw.esm.MagicRules;

import java.util.function.IntFunction;

/**
 * Creature school skills from the generalized NPDT stats.
 *
 * <p>Upstream shape ({@code f4bec41}): a creature record carries one
 * generalized stat per specialization instead of per-skill values —
 * NPDT reads mCombat, mMagic, mStealth as consecutive int32s
 * (loadcrea.hpp:55-71, loadcrea.cpp:14-15) — and
 * {@code Creature::getSkill} switches on the queried skill's SKDT
 * specialization to return the matching generalized stat verbatim
 * (creature.cpp:752-769). There is no class, race, or level
 * autocalc and no specialization bonus on this path: those belong to
 * NPCs, whose own NPDT skill bytes (or autocalc formula,
 * npc.cpp:196-262) fill per-skill stats instead.
 *
 * <p>All six school skills (Alteration, Conjuration, Destruction,
 * Illusion, Mysticism, Restoration — {@link MagicRules#SCHOOL_SKILL})
 * are Magic-specialization skills in the SKIL data, so the plain
 * mapping reads mMagic for every school. The resolver overload
 * mirrors the upstream switch per skill, so a modded SKIL record
 * that re-specializes a school skill reads its generalized stat
 * instead; a missing skill record keeps the vanilla Magic value.
 */
public final class CreatureSchoolRules {

    private CreatureSchoolRules() {
    }

    /**
     * The generalized stat for one specialization index
     * ({@link ChargenRules#SPEC_COMBAT}/{@code SPEC_MAGIC}/
     * {@code SPEC_STEALTH}): combat, magic, or stealth, exactly the
     * creature.cpp getSkill switch. A missing record or an
     * out-of-range specialization refuses with
     * {@link IllegalArgumentException}, the Java form of upstream's
     * invalid-specialisation throw.
     */
    public static int generalizedSkill(EsmCreature crea, int specialization) {
        if (crea == null) {
            throw new IllegalArgumentException("missing creature record");
        }
        if (specialization == ChargenRules.SPEC_COMBAT) {
            return crea.combat;
        }
        if (specialization == ChargenRules.SPEC_MAGIC) {
            return crea.magic;
        }
        if (specialization == ChargenRules.SPEC_STEALTH) {
            return crea.stealth;
        }
        throw new IllegalArgumentException("invalid specialisation: " + specialization);
    }

    /**
     * Six school skill values in MEDT school order
     * ({@link MagicRules#SCHOOL_NAMES}): mMagic for every school,
     * since every school skill is Magic-specialization. Null when
     * the creature record is missing — the caller keeps its own
     * fallback for that case.
     */
    public static int[] schoolSkills(EsmCreature crea) {
        if (crea == null) {
            return null;
        }
        int[] schools = new int[MagicRules.SCHOOL_SKILL.length];
        for (int school = 0; school < schools.length; school++) {
            schools[school] = crea.magic;
        }
        return schools;
    }

    /**
     * Resolver form: each school's skill index
     * ({@link MagicRules#SCHOOL_SKILL}) resolves through
     * {@code skillByIndex} and reads the generalized stat its SKDT
     * specialization selects, mirroring the upstream per-skill
     * switch. A null resolver, a missing skill record, or an
     * out-of-range specialization keeps the vanilla mMagic value
     * for that school. Null when the creature record is missing.
     */
    public static int[] schoolSkills(EsmCreature crea, IntFunction<EsmSkill> skillByIndex) {
        if (crea == null) {
            return null;
        }
        if (skillByIndex == null) {
            return schoolSkills(crea);
        }
        int[] schools = new int[MagicRules.SCHOOL_SKILL.length];
        for (int school = 0; school < schools.length; school++) {
            EsmSkill skill = skillByIndex.apply(MagicRules.SCHOOL_SKILL[school]);
            schools[school] = skill != null
                && (skill.specialization == ChargenRules.SPEC_COMBAT
                    || skill.specialization == ChargenRules.SPEC_MAGIC
                    || skill.specialization == ChargenRules.SPEC_STEALTH)
                ? generalizedSkill(crea, skill.specialization)
                : crea.magic;
        }
        return schools;
    }
}

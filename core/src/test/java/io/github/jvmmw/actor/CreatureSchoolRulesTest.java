package io.github.jvmmw.actor;

import io.github.jvmmw.esm.ChargenRules;
import io.github.jvmmw.esm.EsmCreature;
import io.github.jvmmw.esm.EsmSkill;
import io.github.jvmmw.esm.MagicRules;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Creature school skills: the six MEDT schools read the generalized
 * NPDT magic stat (creature.cpp:752-769 @ f4bec41 switches on the
 * skill's specialization; every school skill is Magic-spec).
 */
class CreatureSchoolRulesTest {

    private static EsmCreature creature() {
        EsmCreature crea = new EsmCreature();
        crea.combat = 55;
        crea.magic = 66;
        crea.stealth = 77;
        return crea;
    }

    private static EsmSkill skill(int specialization) {
        EsmSkill skill = new EsmSkill();
        skill.specialization = specialization;
        return skill;
    }

    @Test
    void allSixSchoolsReadMagic() {
        assertArrayEquals(new int[] {66, 66, 66, 66, 66, 66},
            CreatureSchoolRules.schoolSkills(creature()));
        assertEquals(6, MagicRules.SCHOOL_NAMES.length);
    }

    @Test
    void missingRecordRefuses() {
        assertNull(CreatureSchoolRules.schoolSkills(null));
        assertNull(CreatureSchoolRules.schoolSkills(null, index -> skill(ChargenRules.SPEC_MAGIC)));
        assertThrows(IllegalArgumentException.class,
            () -> CreatureSchoolRules.generalizedSkill(null, ChargenRules.SPEC_MAGIC));
    }

    @Test
    void generalizedSkillSwitchesOnSpecialization() {
        EsmCreature crea = creature();
        assertEquals(55, CreatureSchoolRules.generalizedSkill(crea, ChargenRules.SPEC_COMBAT));
        assertEquals(66, CreatureSchoolRules.generalizedSkill(crea, ChargenRules.SPEC_MAGIC));
        assertEquals(77, CreatureSchoolRules.generalizedSkill(crea, ChargenRules.SPEC_STEALTH));
        assertThrows(IllegalArgumentException.class,
            () -> CreatureSchoolRules.generalizedSkill(crea, 3));
    }

    @Test
    void resolverReadsTheSkillSpecializationPerSchool() {
        // Destruction (skill index 10) re-specialized to Combat,
        // Illusion (12) to Stealth, the rest stay Magic.
        EsmSkill[] byIndex = new EsmSkill[27];
        for (int index : MagicRules.SCHOOL_SKILL) {
            byIndex[index] = skill(ChargenRules.SPEC_MAGIC);
        }
        byIndex[MagicRules.SCHOOL_SKILL[2]] = skill(ChargenRules.SPEC_COMBAT);
        byIndex[MagicRules.SCHOOL_SKILL[3]] = skill(ChargenRules.SPEC_STEALTH);
        assertArrayEquals(new int[] {66, 66, 55, 77, 66, 66},
            CreatureSchoolRules.schoolSkills(creature(), index -> byIndex[index]));
    }

    @Test
    void missingSkillRecordKeepsMagic() {
        assertArrayEquals(new int[] {66, 66, 66, 66, 66, 66},
            CreatureSchoolRules.schoolSkills(creature(), index -> null));
        assertArrayEquals(new int[] {66, 66, 66, 66, 66, 66},
            CreatureSchoolRules.schoolSkills(creature(), null));
        assertArrayEquals(new int[] {66, 66, 66, 66, 66, 66},
            CreatureSchoolRules.schoolSkills(creature(), index -> skill(3)));
    }
}

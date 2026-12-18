package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** buildPlayer recompute and the PCStart autocalc (autocalcspell.cpp:139-325 @ f4bec41). */
class PlayerBuildRulesTest {
    // Vanilla GMST values read from the shipped Morrowind.esm by
    // GMST record walk: fPCbaseMagickaMult FLTV 1.0 (record
    // 61460, FLTV 61502), fAutoPCSpellChance FLTV 50.0 (record
    // 61621, FLTV 61663), iAutoPCSpellMax INTV 100 (record
    // 62144, INTV 62183), iAutoSpellAttSkillMin INTV 70 (record
    // 61733, INTV 61778), fEffectCostMult FLTV 0.5 (record
    // 60361, FLTV 60400).
    @Test
    void vanillaConstants() {
        assertEquals(1.0f, PlayerBuildRules.F_PC_BASE_MAGICKA_MULT, 0.0001f);
        assertEquals(50.0f, PlayerBuildRules.F_AUTO_PC_SPELL_CHANCE, 0.0001f);
        assertEquals(100, PlayerBuildRules.I_AUTO_PC_SPELL_MAX);
        assertEquals(70, PlayerBuildRules.I_AUTO_SPELL_ATT_SKILL_MIN);
        assertEquals(0.5f, PlayerBuildRules.F_EFFECT_COST_MULT, 0.0001f);
    }

    // loadspel.hpp:35-37 @ f4bec41: F_Autocalc=1, F_PCStart=2,
    // F_Always=4. S-1 puts PCSTART on EsmSpell; PlayerBuildRules
    // keeps PC_START as an alias so existing callers read one value.
    @Test
    void pcStartFlag() {
        assertEquals(0x2, EsmSpell.PCSTART);
        assertEquals(EsmSpell.PCSTART, PlayerBuildRules.PC_START);
        EsmSpell spell = new EsmSpell();
        assertFalse(spell.pcStart());
        assertFalse(spell.autocalc());
        assertFalse(spell.always());
        spell.flags = EsmSpell.PCSTART | EsmSpell.AUTOCALC;
        assertTrue(spell.pcStart());
        assertTrue(spell.autocalc());
        assertFalse(spell.always());
        spell.flags = EsmSpell.ALWAYS;
        assertFalse(spell.pcStart());
        assertTrue(spell.always());
    }

    private static EsmRace testRace() {
        EsmRace race = new EsmRace();
        race.id = "TestRace";
        int[] male = {50, 40, 30, 40, 40, 50, 10, 20};   // Str Int Wil Agi Spd End Per Luc
        int[] female = {45, 42, 32, 45, 45, 45, 15, 25};
        for (int i = 0; i < 8; i++) {
            race.attributeValues[i * 2] = male[i];
            race.attributeValues[i * 2 + 1] = female[i];
        }
        int[][] bonuses = {{5, 15}, {10, 10}, {16, 5}, {0, 0}, {1, 0}, {2, 0}, {3, 0}};
        for (int i = 0; i < bonuses.length; i++) {
            race.skillBonuses[i][0] = bonuses[i][0];
            race.skillBonuses[i][1] = bonuses[i][1];
        }
        race.powers.add("test power");
        return race;
    }

    private static EsmClass testClass() {
        EsmClass clazz = new EsmClass();
        clazz.id = "TestClass";
        clazz.favoredAttributes[0] = 0; // Strength
        clazz.favoredAttributes[1] = 5; // Endurance
        clazz.specialization = 0;       // Combat
        int[][] pairs = {{6, 5}, {8, 4}, {11, 10}, {19, 23}, {20, 9}};
        for (int i = 0; i < pairs.length; i++) {
            clazz.skillPairs[i][0] = pairs[i][0]; // minor
            clazz.skillPairs[i][1] = pairs[i][1]; // major
        }
        return clazz;
    }

    private static EsmSkill[] testSkills() {
        EsmSkill[] skills = new EsmSkill[27];
        int[] combat = {0, 4, 5, 6, 8};
        for (int i = 0; i < skills.length; i++) {
            skills[i] = new EsmSkill();
            skills[i].index = i;
            skills[i].specialization = 1;
            for (int c : combat) {
                if (c == i) {
                    skills[i].specialization = 0;
                }
            }
        }
        return skills;
    }

    private static PlayerBuildRules.BuildInputs baseInputs() {
        PlayerBuildRules.BuildInputs inputs = new PlayerBuildRules.BuildInputs();
        for (int i = 0; i < 8; i++) {
            inputs.npdtAttributes[i] = 99;
        }
        for (int i = 0; i < 27; i++) {
            inputs.npdtSkills[i] = 3;
        }
        inputs.level = 3;
        inputs.skillsByIndex = testSkills();
        return inputs;
    }

    // mechanicsmanagerimp.cpp:146-172 @ f4bec41 (race pass):
    // male RADT [50,40,30,40,40,50,10,20] replaces the NPDT
    // seed; skills rebuild as 5 + RADT bonus, so LongBlade
    // 5+15=20, Destruction 5+10=15, Alchemy 5+5=10, rest 5.
    // Health floor(0.5*(50+50))=50; magicka 1.0*Int40=40.
    @Test
    void raceOnlyBuild() {
        PlayerBuildRules.BuildInputs inputs = baseInputs();
        inputs.race = testRace();
        PlayerBuildRules.BuildResult result = PlayerBuildRules.buildPlayer(inputs);
        int[] expectedAttrs = {50, 40, 30, 40, 40, 50, 10, 20};
        for (int i = 0; i < 8; i++) {
            assertEquals(expectedAttrs[i], result.attributeBases[i], "attr " + i);
        }
        assertEquals(20, result.skillBases[5]);
        assertEquals(15, result.skillBases[10]);
        assertEquals(10, result.skillBases[16]);
        assertEquals(5, result.skillBases[0]);
        assertEquals(5, result.skillBases[26]);
        assertEquals(List.of("test power"), result.spellAdds);
        assertEquals(3, result.level);
        assertEquals(50.0f, result.healthBase, 0.0001f);
        assertEquals(40.0f, result.magickaBase, 0.0001f);
    }

    // Female RADT row (:150 male = !female): Strength 45,
    // Intelligence 42 from the female column.
    @Test
    void femaleRaceBuild() {
        PlayerBuildRules.BuildInputs inputs = baseInputs();
        inputs.race = testRace();
        inputs.female = true;
        PlayerBuildRules.BuildResult result = PlayerBuildRules.buildPlayer(inputs);
        assertEquals(45, result.attributeBases[0]);
        assertEquals(42, result.attributeBases[1]);
        assertEquals(42.0f, result.magickaBase, 0.0001f);
    }

    // mechanicsmanagerimp.cpp:187-216 @ f4bec41 (class pass) on
    // the race-only numbers above. Favored Str/End +10 ->
    // [60,40,30,40,40,60,10,20]. Minor +10: Axe 5+10=15,
    // Athletics 15, Alteration 15, Sneak 15, Acrobatics 15.
    // Major +25: LongBlade 20+25=45, BluntWeapon 5+25=30,
    // Destruction 15+25=40, Marksman 30, Enchant 30.
    // Specialization (Combat = skills 0,4,5,6,8) +5: Block
    // 5+5=10, Blunt 35, LongBlade 50, Axe 20, Athletics 20.
    // Health floor(0.5*(60+60))=60.
    @Test
    void raceClassBuild() {
        PlayerBuildRules.BuildInputs inputs = baseInputs();
        inputs.race = testRace();
        inputs.clazz = testClass();
        PlayerBuildRules.BuildResult result = PlayerBuildRules.buildPlayer(inputs);
        int[] expectedAttrs = {60, 40, 30, 40, 40, 60, 10, 20};
        for (int i = 0; i < 8; i++) {
            assertEquals(expectedAttrs[i], result.attributeBases[i], "attr " + i);
        }
        assertEquals(10, result.skillBases[0]);  // Block: 5 + 5 spec
        assertEquals(35, result.skillBases[4]);  // BluntWeapon: 5 + 25 + 5
        assertEquals(50, result.skillBases[5]);  // LongBlade: 20 + 25 + 5
        assertEquals(20, result.skillBases[6]);  // Axe: 5 + 10 + 5
        assertEquals(20, result.skillBases[8]);  // Athletics: 5 + 10 + 5
        assertEquals(30, result.skillBases[9]);  // Enchant: 5 + 25
        assertEquals(40, result.skillBases[10]); // Destruction: 15 + 25
        assertEquals(15, result.skillBases[11]); // Alteration: 5 + 10
        assertEquals(15, result.skillBases[19]); // Sneak: 5 + 10
        assertEquals(15, result.skillBases[20]); // Acrobatics: 5 + 10
        assertEquals(30, result.skillBases[23]); // Marksman: 5 + 25
        assertEquals(5, result.skillBases[1]);   // Armorer: untouched
        assertEquals(60.0f, result.healthBase, 0.0001f);
    }

    // Spell add order (:168-171 race, :181-184 sign, :225-229
    // PCStart): race power, sign power, then the PCStart pick.
    // The pick: Destruction 40 after the class pass, so chance
    // = 2*40 - 20 + 0.2*30 + 0.1*20 = 68 >= 50, and base magicka
    // 40 >= cost 20 (autocalcspell.cpp:169-175 @ f4bec41).
    @Test
    void raceClassBirthsignBuild() {
        PlayerBuildRules.BuildInputs inputs = baseInputs();
        inputs.race = testRace();
        inputs.clazz = testClass();
        EsmBirthSign sign = new EsmBirthSign();
        sign.id = "TestSign";
        sign.powers.add("sign power");
        inputs.birthSign = sign;
        EsmSpell pick = storedSpell("choice spell", 20, PlayerBuildRules.PC_START);
        pick.effects.add(line(0, 10, 0, 0, 5, 5, 10, 0));
        inputs.spells = List.of(pick);
        inputs.effectsByIndex = testEffects(0);
        PlayerBuildRules.BuildResult result = PlayerBuildRules.buildPlayer(inputs);
        assertEquals(List.of("test power", "sign power", "choice spell"), result.spellAdds);
    }

    // Class pass without a race (:187-216 @ f4bec41): the NPDT
    // seed stands (no 5+bonus rebuild), then favored +10, minor
    // +10, major +25, specialization +5 land on it. Seed attrs
    // 40, skills 3: Str/End 50; LongBlade 3+25+5=33, Axe
    // 3+10+5=18, Enchant 3+25=28, Block 3+5=8, Armorer 3.
    @Test
    void classOnlyBuild() {
        PlayerBuildRules.BuildInputs inputs = baseInputs();
        for (int i = 0; i < 8; i++) {
            inputs.npdtAttributes[i] = 40;
        }
        inputs.clazz = testClass();
        PlayerBuildRules.BuildResult result = PlayerBuildRules.buildPlayer(inputs);
        assertEquals(50, result.attributeBases[0]);
        assertEquals(50, result.attributeBases[5]);
        assertEquals(40, result.attributeBases[1]);
        assertEquals(33, result.skillBases[5]);
        assertEquals(18, result.skillBases[6]);
        assertEquals(28, result.skillBases[9]);
        assertEquals(8, result.skillBases[0]);
        assertEquals(3, result.skillBases[1]);
        assertEquals(50.0f, result.healthBase, 0.0001f);
        assertEquals(40.0f, result.magickaBase, 0.0001f);
        assertTrue(result.spellAdds.isEmpty());
    }

    // Birthsign pass alone (:174-185 @ f4bec41): sign powers are
    // the only adds, and the NPDT seed is untouched otherwise.
    @Test
    void birthsignOnlyBuild() {
        PlayerBuildRules.BuildInputs inputs = baseInputs();
        EsmBirthSign sign = new EsmBirthSign();
        sign.id = "TestSign";
        sign.powers.add("sign power");
        inputs.birthSign = sign;
        PlayerBuildRules.BuildResult result = PlayerBuildRules.buildPlayer(inputs);
        assertEquals(List.of("sign power"), result.spellAdds);
        assertEquals(99, result.attributeBases[0]);
        assertEquals(3, result.skillBases[5]);
    }

    // Pre-race rebuild (:132-141): NPDT seeds stand. Attributes
    // seed from NPDT attributes (44), not NPDT skills (33) --
    // the R-2 deviation from the upstream :141 mSkills read.
    @Test
    void seedOnlyBuild() {
        PlayerBuildRules.BuildInputs inputs = baseInputs();
        for (int i = 0; i < 8; i++) {
            inputs.npdtAttributes[i] = 44;
        }
        for (int i = 0; i < 27; i++) {
            inputs.npdtSkills[i] = 33;
        }
        PlayerBuildRules.BuildResult result = PlayerBuildRules.buildPlayer(inputs);
        assertEquals(44, result.attributeBases[0]);
        assertEquals(44, result.attributeBases[7]);
        assertEquals(33, result.skillBases[0]);
        assertEquals(33, result.skillBases[26]);
        assertTrue(result.spellAdds.isEmpty());
    }

    // npcstats.cpp:246-252 @ f4bec41: floor(0.5*(51+50)) =
    // floor(50.5) = 50. Magicka: 1.0 * 43 = 43.
    @Test
    void derivedPools() {
        int[] attrs = new int[8];
        attrs[0] = 51;
        attrs[5] = 50;
        attrs[1] = 43;
        assertEquals(50.0f, PlayerBuildRules.derivedHealthBase(attrs), 0.0001f);
        assertEquals(43.0f, PlayerBuildRules.derivedMagickaBase(attrs), 0.0001f);
    }

    private static EsmEffect line(int effectId, int skill, int attribute, int range,
                                  int min, int max, int duration, int area) {
        return new EsmEffect(effectId, skill, attribute, range, area, duration, min, max);
    }

    private static EsmSpell storedSpell(String id, int storedCost, int flags) {
        EsmSpell spell = new EsmSpell();
        spell.id = id;
        spell.type = EsmSpell.TYPE_SPELL;
        spell.storedCost = storedCost;
        spell.flags = flags;
        return spell;
    }

    // One Destruction effect row (school 2): base cost from the
    // argument, no flags unless set by the caller afterwards.
    private static EsmMagicEffect[] testEffects(float baseCost) {
        EsmMagicEffect effect = new EsmMagicEffect();
        effect.index = 0;
        effect.school = 2;
        effect.baseCost = baseCost;
        EsmMagicEffect[] byIndex = new EsmMagicEffect[1];
        byIndex[0] = effect;
        return byIndex;
    }

    private static int[] autocalcAttrs() {
        int[] attrs = new int[8];
        attrs[1] = 100; // Intelligence: baseMagicka = 1.0 * 100
        attrs[2] = 50;  // Willpower: +0.2*50 = +10
        attrs[7] = 50;  // Luck: +0.1*50 = +5
        return attrs;
    }

    // autocalcspell.cpp:249-299 @ f4bec41 (calcWeakestSchool),
    // one Destruction line: x = 0.5*(5+5) = 5; *0.1*4 = 2;
    // *(1+10) = 22; +0.05*max(1,0)*4 = +0.2 -> 22.2; *0.5 =
    // 11.1. Skill term s = 2*30 = 60, so s-x = 48.9.
    // Chance (:301-325): 60 - 20 + 0.2*50 + 0.1*50 = 55.
    @Test
    void weakestSchoolAndChance() {
        EsmSpell spell = storedSpell("s", 20, PlayerBuildRules.PC_START);
        spell.effects.add(line(0, 10, 0, 0, 5, 5, 10, 0));
        int[] skills = new int[27];
        skills[10] = 30;
        PlayerBuildRules.WeakestSchool weakest =
            PlayerBuildRules.calcWeakestSchool(spell, skills, testEffects(4f));
        assertEquals(2, weakest.school());
        assertEquals(60.0f, weakest.skillTerm(), 0.0001f);
        assertEquals(55.0f, PlayerBuildRules.calcAutoCastChance(spell, skills, autocalcAttrs(), testEffects(4f)), 0.0001f);
        // Destruction 20: chance = 40 - 20 + 10 + 5 = 35.
        skills[10] = 20;
        assertEquals(35.0f, PlayerBuildRules.calcAutoCastChance(spell, skills, autocalcAttrs(), testEffects(4f)), 0.0001f);
        // F_Always short-circuits to 100 (:307-308).
        spell.flags |= EsmSpell.ALWAYS;
        skills[10] = 0;
        assertEquals(100.0f, PlayerBuildRules.calcAutoCastChance(spell, skills, autocalcAttrs(), testEffects(4f)), 0.0001f);
        // Non-spell types also read 100 (:304-305).
        spell.type = EsmSpell.TYPE_POWER;
        assertEquals(100.0f, PlayerBuildRules.calcAutoCastChance(spell, skills, autocalcAttrs(), testEffects(4f)), 0.0001f);
    }

    // Weakest of two lines: Destruction s-x = 100-11.1 = 88.9
    // (skill 50, same line as above); Restoration line magn 1,
    // duration 0, area 0, base 10: x = 0.5*(1+1)=1; *0.1*10=1;
    // *(1+max(1,0))=2; +0.05*1*10=0.5 -> 2.5; *0.5 = 1.25,
    // s = 2*0 = 0, s-x = -1.25 wins. School 5, term 0.
    @Test
    void weakestSchoolPicksLowestLine() {
        EsmMagicEffect[] effects = new EsmMagicEffect[2];
        effects[0] = testEffects(4f)[0];
        EsmMagicEffect restore = new EsmMagicEffect();
        restore.index = 1;
        restore.school = 5;
        restore.baseCost = 10f;
        effects[1] = restore;
        EsmSpell spell = storedSpell("s", 20, PlayerBuildRules.PC_START);
        spell.effects.add(line(0, 10, 0, 0, 5, 5, 10, 0));
        spell.effects.add(line(1, 15, 0, 0, 1, 1, 0, 0));
        int[] skills = new int[27];
        skills[10] = 50;
        PlayerBuildRules.WeakestSchool weakest = PlayerBuildRules.calcWeakestSchool(spell, skills, effects);
        assertEquals(5, weakest.school());
        assertEquals(0.0f, weakest.skillTerm(), 0.0001f);
    }

    // NoMagnitude + AppliedOnce (:261-271): magnitudes read 1
    // despite stored 99, duration 0 stays 0, so
    // x = 0.5*(1+1) *0.1*10 *(1+0) + 0.05*1*10 = 1.5, *0.5 =
    // 0.75. Chance with stored cost 5, Willpower/Luck 0,
    // Destruction 10: 2*10 - 5 + 0 + 0 = 15.
    @Test
    void weakestSchoolNoMagnitudeAppliedOnce() {
        EsmMagicEffect[] effects = testEffects(10f);
        effects[0].flags = PlayerBuildRules.NO_MAGNITUDE | PlayerBuildRules.APPLIED_ONCE;
        EsmSpell spell = storedSpell("s", 5, PlayerBuildRules.PC_START);
        spell.effects.add(line(0, 10, 0, 0, 99, 99, 0, 0));
        int[] skills = new int[27];
        skills[10] = 10;
        int[] attrs = new int[8];
        assertEquals(15.0f, PlayerBuildRules.calcAutoCastChance(spell, skills, attrs, effects), 0.0001f);
    }

    // Target range and NoDuration in calcWeakestSchool
    // (autocalcspell.cpp:267-286 @ f4bec41). Both lines carry a
    // zero skill term, so the lower s-x wins. Line A
    // (Destruction, base 10, magn 1/1, area 0): x = 1.25
    // before the range multiplier. Line B (Restoration, base
    // 20, AppliedOnce, magn 1/1, duration 0): x = 1.5.
    // A at target range reads 1.25*1.5 = 1.875 and wins; with
    // NoDuration instead, A's stored duration 99 reads 0
    // (then max(1,0) = 1), x stays 1.25, and B wins.
    @Test
    void weakestSchoolTargetRangeAndNoDuration() {
        EsmMagicEffect[] effects = new EsmMagicEffect[2];
        effects[0] = testEffects(10f)[0];
        EsmMagicEffect restore = new EsmMagicEffect();
        restore.index = 1;
        restore.school = 5;
        restore.baseCost = 20f;
        restore.flags = PlayerBuildRules.APPLIED_ONCE;
        effects[1] = restore;
        int[] skills = new int[27];

        EsmSpell targeted = storedSpell("s", 20, EsmSpell.PCSTART);
        targeted.effects.add(line(0, 10, 0, PlayerBuildRules.RANGE_TARGET, 1, 1, 0, 0));
        targeted.effects.add(line(1, 15, 0, 0, 1, 1, 0, 0));
        assertEquals(2, PlayerBuildRules.calcWeakestSchool(targeted, skills, effects).school());

        effects[0].flags = PlayerBuildRules.NO_DURATION;
        EsmSpell lingering = storedSpell("s", 20, EsmSpell.PCSTART);
        lingering.effects.add(line(0, 10, 0, 0, 1, 1, 99, 0));
        lingering.effects.add(line(1, 15, 0, 0, 1, 1, 0, 0));
        assertEquals(5, PlayerBuildRules.calcWeakestSchool(lingering, skills, effects).school());
    }

    // No line resolving to an effect row answers school -1
    // with a 0 term (autocalcspell.cpp:253-298 @ f4bec41 leaves
    // the empty school untouched), and the player-path chance
    // then reads 0 - cost (autocalcspell.cpp:317-324 @ f4bec41).
    // attrSkillCheck likewise skips the unresolved line (the
    // documented Java seam in PlayerBuildRules).
    @Test
    void weakestSchoolNoResolvingLines() {
        EsmMagicEffect[] effects = testEffects(4f);
        EsmSpell empty = storedSpell("empty", 20, EsmSpell.PCSTART);
        PlayerBuildRules.WeakestSchool weakest =
            PlayerBuildRules.calcWeakestSchool(empty, new int[27], effects);
        assertEquals(-1, weakest.school());
        assertEquals(0.0f, weakest.skillTerm(), 0.0001f);
        assertEquals(-20.0f,
            PlayerBuildRules.calcAutoCastChance(empty, new int[27], new int[8], effects), 0.0001f);

        EsmSpell unresolved = storedSpell("unresolved", 20, EsmSpell.PCSTART);
        unresolved.effects.add(line(7, 10, 0, 0, 5, 5, 10, 0));
        assertEquals(-1,
            PlayerBuildRules.calcWeakestSchool(unresolved, new int[27], effects).school());
        assertTrue(PlayerBuildRules.attrSkillCheck(unresolved, new int[27], new int[8], effects));
    }

    // autocalcspell.cpp:218-247 @ f4bec41: at the 70 boundary the
    // gate passes; 69 refuses. Checked for both TargetSkill
    // (line skill 10) and TargetAttribute (line attribute 1).
    @Test
    void attrSkillCheckBoundary() {
        EsmMagicEffect[] effects = testEffects(4f);
        effects[0].flags = PlayerBuildRules.TARGET_SKILL;
        EsmSpell bySkill = storedSpell("s", 20, PlayerBuildRules.PC_START);
        bySkill.effects.add(line(0, 10, 0, 0, 5, 5, 10, 0));
        int[] skills = new int[27];
        skills[10] = 70;
        assertTrue(PlayerBuildRules.attrSkillCheck(bySkill, skills, autocalcAttrs(), effects));
        skills[10] = 69;
        assertFalse(PlayerBuildRules.attrSkillCheck(bySkill, skills, autocalcAttrs(), effects));

        effects[0].flags = PlayerBuildRules.TARGET_ATTRIBUTE;
        EsmSpell byAttr = storedSpell("s", 20, PlayerBuildRules.PC_START);
        byAttr.effects.add(line(0, 10, 1, 0, 5, 5, 10, 0));
        int[] attrs = autocalcAttrs();
        attrs[1] = 70;
        assertTrue(PlayerBuildRules.attrSkillCheck(byAttr, new int[27], attrs, effects));
        attrs[1] = 69;
        assertFalse(PlayerBuildRules.attrSkillCheck(byAttr, new int[27], attrs, effects));
    }

    // autocalcspell.cpp:155-178 @ f4bec41 gates, in order: spell
    // type, F_PCStart, baseMagicka >= cost, chance >= 50,
    // attr/skill. Destruction 30 gives chance 55 (see above);
    // Destruction 20 gives 35 and refuses; Intelligence 10
    // gives baseMagicka 10 < cost 20 and refuses.
    @Test
    void autocalcGates() {
        EsmMagicEffect[] effects = testEffects(4f);
        EsmSpell pick = storedSpell("pick", 20, PlayerBuildRules.PC_START);
        pick.effects.add(line(0, 10, 0, 0, 5, 5, 10, 0));
        int[] skills = new int[27];
        skills[10] = 30;
        assertEquals(List.of("pick"),
            PlayerBuildRules.autoCalcPlayerSpells(autocalcAttrs(), skills, null, List.of(pick), effects));

        skills[10] = 20;
        assertTrue(PlayerBuildRules.autoCalcPlayerSpells(autocalcAttrs(), skills, null, List.of(pick), effects).isEmpty());

        skills[10] = 30;
        int[] lowInt = autocalcAttrs();
        lowInt[1] = 10;
        assertTrue(PlayerBuildRules.autoCalcPlayerSpells(lowInt, skills, null, List.of(pick), effects).isEmpty());

        EsmSpell noFlag = storedSpell("noflag", 20, 0);
        noFlag.effects.add(line(0, 10, 0, 0, 5, 5, 10, 0));
        EsmSpell power = storedSpell("power", 20, PlayerBuildRules.PC_START);
        power.type = EsmSpell.TYPE_POWER;
        power.effects.add(line(0, 10, 0, 0, 5, 5, 10, 0));
        assertTrue(PlayerBuildRules.autoCalcPlayerSpells(
            autocalcAttrs(), skills, null, List.of(noFlag, power), effects).isEmpty());

        // Race powers are excluded (:165-168), case-insensitively.
        EsmRace race = new EsmRace();
        race.powers.add("FIRE BITE");
        EsmSpell racial = storedSpell("fire bite", 20, PlayerBuildRules.PC_START);
        racial.effects.add(line(0, 10, 0, 0, 5, 5, 10, 0));
        assertTrue(PlayerBuildRules.autoCalcPlayerSpells(
            autocalcAttrs(), skills, race, List.of(racial), effects).isEmpty());
    }

    // Gate boundaries (autocalcspell.cpp:169-175 @ f4bec41):
    // refusals are strict, so baseMagicka == cost and chance
    // == fAutoPCSpellChance both pass. Cost 15 with
    // Destruction 25: chance = 50 - 15 + 10 + 5 = 50 exactly.
    // Cost 20 with Destruction 30 (chance 55): Intelligence
    // 20 gives baseMagicka 20 == cost; Intelligence 19 refuses.
    @Test
    void autocalcGateBoundaries() {
        EsmMagicEffect[] effects = testEffects(4f);
        EsmSpell cheap = storedSpell("cheap", 15, EsmSpell.PCSTART);
        cheap.effects.add(line(0, 10, 0, 0, 5, 5, 10, 0));
        int[] skills = new int[27];
        skills[10] = 25;
        assertEquals(List.of("cheap"),
            PlayerBuildRules.autoCalcPlayerSpells(autocalcAttrs(), skills, null, List.of(cheap), effects));

        EsmSpell pick = storedSpell("pick", 20, EsmSpell.PCSTART);
        pick.effects.add(line(0, 10, 0, 0, 5, 5, 10, 0));
        skills[10] = 30;
        int[] exactInt = autocalcAttrs();
        exactInt[1] = 20;
        assertEquals(List.of("pick"),
            PlayerBuildRules.autoCalcPlayerSpells(exactInt, skills, null, List.of(pick), effects));
        exactInt[1] = 19;
        assertTrue(PlayerBuildRules.autoCalcPlayerSpells(exactInt, skills, null, List.of(pick), effects).isEmpty());
    }

    // Cap and weakest swap (:182-212 @ f4bec41) at the vanilla
    // iAutoPCSpellMax 100. Intelligence 200 -> baseMagicka 200;
    // Destruction 100 -> term 200, so chance = 200 - cost + 15
    // clears 50 for every cost below (<= 160). Spells cost
    // 60+i for i in 0..100: the first 100 picks (costs 60..159)
    // fill the cap with weakest spell0 (60). Spell100 (160)
    // swaps spell0 out; the rescan leaves spell1 (61) weakest.
    // Spell101 (61) then hits cost <= minCost and is refused;
    // spell102 (62) swaps spell1 out. Result: spell2..spell99,
    // spell100, spell102 -- 100 entries, spell0/spell1 gone.
    @Test
    void autocalcCapWeakestSwap() {
        List<EsmSpell> spells = new ArrayList<>();
        for (int i = 0; i <= 102; i++) {
            int cost = i <= 100 ? 60 + i : (i == 101 ? 61 : 62);
            EsmSpell spell = storedSpell("spell" + i, cost, PlayerBuildRules.PC_START);
            spell.effects.add(line(0, 10, 0, 0, 5, 5, 10, 0));
            spells.add(spell);
        }
        int[] attrs = autocalcAttrs();
        attrs[1] = 200;
        int[] skills = new int[27];
        skills[10] = 100;
        List<String> picks = PlayerBuildRules.autoCalcPlayerSpells(attrs, skills, null, spells, testEffects(4f));
        assertEquals(100, picks.size());
        assertEquals("spell2", picks.get(0));
        assertEquals("spell99", picks.get(97));
        assertEquals("spell100", picks.get(98));
        assertEquals("spell102", picks.get(99));
        assertFalse(picks.contains("spell0"));
        assertFalse(picks.contains("spell1"));
        assertFalse(picks.contains("spell101"));
    }
}
package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Best-3 stable selection, player-base pricing, both refusal branches, and autocalc derivation (npc.cpp @ f4bec41). */
class TrainingRulesTest {
    @Test
    void bestThreeIsStableInSkillOrder() {
        // values [10,50,50,50,20]: first three slots fill 10,50,50; the third 50
        // replaces the 10 (strictly greater), keeping tie order 1,2,3; 20 loses.
        assertEquals(List.of(1, 2, 3), TrainingRules.bestSkills(new float[]{10f, 50f, 50f, 50f, 20f}));
        // equal fourth skill never displaces the lowest (strict less-than test).
        assertEquals(List.of(0, 1, 2), TrainingRules.bestSkills(new float[]{50f, 50f, 50f, 50f}));
        // fewer than three skills: all of them, value order.
        assertEquals(List.of(1, 0), TrainingRules.bestSkills(new float[]{10f, 80f}));
        assertEquals(List.of(), TrainingRules.bestSkills(new float[0]));
    }

    @Test
    void priceUsesPlayerBaseWithDisplayFloor() {
        // (int)(10 * iTrainingMod 10) = 100; (int)(10.5 * 10) = 105.
        assertEquals(100, TrainingRules.displayPrice(10f));
        assertEquals(105, TrainingRules.basePrice(10.5f));
        // display floors at 1; the click-time base price does not.
        assertEquals(1, TrainingRules.displayPrice(0f));
        assertEquals(0, TrainingRules.basePrice(0f));
    }

    @Test
    void refusalsInClickOrder() {
        // gold first (silent in OpenMW): price 100 over gold 50.
        assertEquals(TrainingRules.Refusal.NO_GOLD,
            TrainingRules.refusal(100, 50, 80f, 10f, 50f));
        // trainer at or under player base refuses.
        assertEquals(TrainingRules.Refusal.TRAINER_NOT_BETTER,
            TrainingRules.refusal(10, 100, 50f, 50f, 90f));
        // player base at or over the governing attribute refuses.
        assertEquals(TrainingRules.Refusal.AT_GOVERNING_ATTRIBUTE,
            TrainingRules.refusal(10, 100, 80f, 50f, 50f));
        assertEquals(TrainingRules.Refusal.OK,
            TrainingRules.refusal(10, 100, 80f, 40f, 50f));
    }

    @Test
    void gmstOverridesWinAndNullFallsBackToVanilla() {
        // Resolver: override wins, null reads vanilla iTrainingMod 10.
        assertEquals(10, TrainingRules.trainingMod(null));
        assertEquals(25, TrainingRules.trainingMod(25));
        assertEquals(10, TrainingRules.Gmsts.VANILLA.trainingMod());
        // Vanilla unchanged: (int)(10*10) = 100, (int)(10.5*10) = 105.
        assertEquals(100, TrainingRules.basePrice(10f));
        assertEquals(105, TrainingRules.basePrice(10.5f));
        assertEquals(100, TrainingRules.basePrice((Integer) null, 10f));
        assertEquals(100, TrainingRules.basePrice(TrainingRules.Gmsts.VANILLA, 10f));
        assertEquals(100, TrainingRules.basePrice((TrainingRules.Gmsts) null, 10f));
        assertEquals(100, TrainingRules.displayPrice((Integer) null, 10f));
        // Override 25: (int)(10*25) = 250, (int)(10.5*25) = 262.
        assertEquals(250, TrainingRules.basePrice(Integer.valueOf(25), 10f));
        assertEquals(250, TrainingRules.basePrice(new TrainingRules.Gmsts(25), 10f));
        assertEquals(262, TrainingRules.displayPrice(Integer.valueOf(25), 10.5f));
        assertEquals(262, TrainingRules.displayPrice(new TrainingRules.Gmsts(25), 10.5f));
        assertEquals(100, TrainingRules.displayPrice((TrainingRules.Gmsts) null, 10f));
        // Zero override: base price 0, display price floors at 1.
        assertEquals(0, TrainingRules.basePrice(Integer.valueOf(0), 10f));
        assertEquals(1, TrainingRules.displayPrice(Integer.valueOf(0), 10f));
    }

    // ---- Autocalc trainer skills (mwclass/npc.cpp @ f4bec41) ----
    // Fixture class: Combat specialization (0), pairs [minor, major]
    // 0/1, 2/3, 4/5, 6/7, 8/9. Race gives skill 0 a +10 RADT bonus.
    // Skill rows specialize 0, 1, 10 as Combat; the rest Stealth (2).

    private static EsmClass fixtureClass() {
        EsmClass clazz = new EsmClass();
        clazz.specialization = 0;
        int[][] pairs = {{0, 1}, {2, 3}, {4, 5}, {6, 7}, {8, 9}};
        for (int slot = 0; slot < pairs.length; slot++) {
            clazz.skillPairs[slot][0] = pairs[slot][0];
            clazz.skillPairs[slot][1] = pairs[slot][1];
        }
        return clazz;
    }

    private static EsmRace fixtureRace() {
        EsmRace race = new EsmRace();
        race.skillBonuses[0][0] = 0;
        race.skillBonuses[0][1] = 10;
        return race;
    }

    private static EsmSkill[] fixtureSkills() {
        EsmSkill[] skills = new EsmSkill[27];
        for (int i = 0; i < skills.length; i++) {
            skills[i] = new EsmSkill();
            skills[i].index = i;
            skills[i].specialization = 2;
        }
        skills[0].specialization = 0;
        skills[1].specialization = 0;
        skills[10].specialization = 0;
        return skills;
    }

    private static EsmNpc autocalcNpc(int level) {
        EsmNpc npc = new EsmNpc();
        npc.autocalc = true;
        npc.level = level;
        return npc;
    }

    private static float derived(EsmNpc npc, EsmClass clazz, int skillIndex) {
        return TrainingRules.trainerSkillValue(npc, clazz, fixtureRace(), fixtureSkills(), skillIndex);
    }

    @Test
    void autocalcLevelOneMatchesUpstreamFormula() {
        // (level - 1) = 0: pass 2 adds 5 + race + spec bonus only
        // (npc.cpp:250-253).
        EsmClass clazz = fixtureClass();
        EsmNpc npc = autocalcNpc(1);
        // Minor, Combat, race +10: round(10 + 5 + 10 + 5) = 30.
        assertEquals(30f, derived(npc, clazz, 0), 0f);
        // Major, Combat: round(25 + 5 + 0 + 5) = 35.
        assertEquals(35f, derived(npc, clazz, 1), 0f);
        // Minor, off-specialization: round(10 + 5) = 15.
        assertEquals(15f, derived(npc, clazz, 2), 0f);
        // Major, off-specialization: round(25 + 5) = 30.
        assertEquals(30f, derived(npc, clazz, 3), 0f);
        // Miscellaneous, Combat: round(0 + 5 + 5) = 10.
        assertEquals(10f, derived(npc, clazz, 10), 0f);
        // Miscellaneous, off-specialization: round(0 + 5) = 5.
        assertEquals(5f, derived(npc, clazz, 11), 0f);
    }

    @Test
    void autocalcLevelScalesAndRoundsHalfToEven() {
        EsmClass clazz = fixtureClass();
        // Level 6 (factor 5): skill 10 gains 5 * (0.1 + 0.5) = 3.
        assertEquals(13f, derived(autocalcNpc(6), clazz, 10), 0f);
        // Level 6 skill 3: round(25 + 5 + 5 * 1.0) = 35.
        assertEquals(35f, derived(autocalcNpc(6), clazz, 3), 0f);
        // Level 4 (factor 3): skill 0 is 30 + 3 * 1.5 = 34.5,
        // rounds down to the even 34; skill 1 is 39.5, up to 40
        // (round_ieee_754, npc.cpp:96-107).
        assertEquals(34f, derived(autocalcNpc(4), clazz, 0), 0f);
        assertEquals(40f, derived(autocalcNpc(4), clazz, 1), 0f);
        // Level 0 keeps the -1 term (npc.cpp:252-253): skill 11
        // is round(5 - 0.1) = 5; skill 1 is round(35 - 1.5) = 34.
        assertEquals(5f, derived(autocalcNpc(0), clazz, 11), 0f);
        assertEquals(34f, derived(autocalcNpc(0), clazz, 1), 0f);
        // The 100 cap (npc.cpp:251-253) truncates level growth.
        assertEquals(100f, derived(autocalcNpc(100), clazz, 1), 0f);
    }

    @Test
    void autocalcArrayFeedsBestSkillsNotTemplateZeros() {
        EsmNpc npc = autocalcNpc(1);
        float[] values = TrainingRules.trainerSkillValues(
            npc, fixtureClass(), fixtureRace(), fixtureSkills());
        assertEquals(27, values.length);
        assertEquals(30f, values[0], 0f);
        assertEquals(35f, values[1], 0f);
        assertEquals(5f, values[11], 0f);
        // Skill 1 (35) is the unique maximum; template zeros
        // used to offer skills 0,1,2 at value 0 instead.
        assertEquals(1, TrainingRules.bestSkills(values).get(0));
    }

    @Test
    void nonAutocalcCopiesTemplateSkills() {
        EsmNpc npc = new EsmNpc();
        npc.autocalc = false;
        npc.level = 9;
        npc.skills[3] = 77;
        npc.skills[26] = 12;
        // Class/race ignored on the ensureCustomData copy branch
        // (npc.cpp:338-340).
        assertEquals(77f, derived(npc, fixtureClass(), 3), 0f);
        float[] values = TrainingRules.trainerSkillValues(
            npc, fixtureClass(), fixtureRace(), fixtureSkills());
        assertEquals(77f, values[3], 0f);
        assertEquals(12f, values[26], 0f);
        values[3] = 0f;
        assertEquals(77, npc.skills[3]);
    }

    @Test
    void autocalcNullsAndOutOfRangePairsReadNoBonus() {
        EsmNpc npc = autocalcNpc(1);
        assertEquals(0f, TrainingRules.trainerSkillValue(null, null, null, null, 0), 0f);
        float[] zeros = TrainingRules.trainerSkillValues(null, null, null, null);
        assertEquals(27, zeros.length);
        assertEquals(0f, zeros[0], 0f);
        // No class, race, or skill rows: round(0 + 5) = 5.
        assertEquals(5f, TrainingRules.trainerSkillValue(npc, null, null, null, 0), 0f);
        assertEquals(0f, derived(npc, fixtureClass(), 27), 0f);
        assertEquals(0f, derived(npc, fixtureClass(), -1), 0f);
        // Out-of-range pair entries resolve empty upstream
        // (loadskil.cpp:131-135) and are skipped (npc.cpp:212).
        EsmClass clazz = fixtureClass();
        clazz.skillPairs[0][0] = -1;
        clazz.skillPairs[0][1] = 99;
        // Skill 0 loses its minor bonus and majority multiplier
        // but keeps race +10 and Combat spec: round(0+5+10+5) = 20.
        assertEquals(20f, derived(npc, clazz, 0), 0f);
        // Skill 1 likewise: round(0 + 5 + 0 + 5) = 10.
        assertEquals(10f, derived(npc, clazz, 1), 0f);
    }

    @Test
    void autocalcDuplicatePairEntriesAccumulate() {
        EsmClass clazz = fixtureClass();
        clazz.skillPairs[1][0] = 0;
        // Skill 0 minor twice: round(20 + 5 + 10 + 5) = 40.
        assertEquals(40f, derived(autocalcNpc(1), clazz, 0), 0f);
    }

    // ---- Autocalc stats (mwclass/npc.cpp autoCalculateAttributes @ f4bec41) ----
    // Race male bases Str40 Int32 Wil36 Agi44 Spd48 End30 Per34 Luc40;
    // female differs at Str38 Spd50 End28 Per36. Class: Combat, favored
    // Str+End, pairs {{0,1},{2,3},{4,5},{6,7},{8,9}}. Skills governed:
    // 0 Str minor, 1 Str major, 2 Int minor, 3 End major, 4 End minor,
    // 5 Agi major, 6 Wil minor, 7 Spd major, 8 Luc minor, 9 Per major,
    // 10 Str misc, 11 Int misc; 12-26 absent. Modifier sums (npc.cpp:140-156):
    // Str 1.7, Int 0.7, Wil 0.5, Agi 1.0, Spd 1.0, End 1.5, Per 1.0, Luc 0.5.

    private static EsmRace statsRace() {
        EsmRace race = new EsmRace();
        int[] male = {40, 32, 36, 44, 48, 30, 34, 40};
        int[] female = {38, 32, 36, 44, 50, 28, 36, 40};
        for (int i = 0; i < 8; i++) {
            race.attributeValues[i * 2] = male[i];
            race.attributeValues[i * 2 + 1] = female[i];
        }
        return race;
    }

    private static EsmClass statsClass() {
        EsmClass clazz = fixtureClass();
        clazz.favoredAttributes[0] = 0;
        clazz.favoredAttributes[1] = 5;
        return clazz;
    }

    private static EsmSkill[] statsSkills() {
        EsmSkill[] skills = new EsmSkill[27];
        int[] governing = {0, 0, 1, 5, 5, 3, 2, 4, 7, 6, 0, 1};
        for (int i = 0; i < governing.length; i++) {
            skills[i] = new EsmSkill();
            skills[i].index = i;
            skills[i].attribute = governing[i];
        }
        return skills;
    }

    private static TrainingRules.AutocalcStats statsAt(int level) {
        return TrainingRules.autocalcStats(autocalcNpc(level), statsClass(), statsRace(), statsSkills(), null);
    }

    @Test
    void autocalcStatsLevelOneUsesRaceFavoredAndPoolFormulas() {
        // Level factor 0 (npc.cpp:157-160): race + favored only:
        // Str 50, Int 32, Wil 36, Agi 44, Spd 48, End 40, Per 34, Luc 40.
        TrainingRules.AutocalcStats stats = statsAt(1);
        float[] expected = {50f, 32f, 36f, 44f, 48f, 40f, 34f, 40f};
        assertEquals(8, stats.attributes().length);
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], stats.attributes()[i], 0f);
        }
        // Health (npc.cpp:179): floor(0.5*(50+40)) + 6*0 = 45, multiplier
        // 3 + 2 Combat + 1 favored Endurance. Magicka 2.0 * 32 = 64.
        // Fatigue 50+36+44+40 = 170.
        assertEquals(45f, stats.health(), 0f);
        assertEquals(64f, stats.magicka(), 0f);
        assertEquals(170f, stats.fatigue(), 0f);
    }

    @Test
    void autocalcStatsLevelElevenScalesByGoverningSkills() {
        // Factor 10 over sums Str 1.7, Int 0.7, Wil 0.5, Agi 1.0, Spd 1.0,
        // End 1.5, Per 1.0, Luc 0.5 on the level-1 bases:
        // 67, 39, 41, 54, 58, 55, 44, 45.
        TrainingRules.AutocalcStats stats = statsAt(11);
        float[] expected = {67f, 39f, 41f, 54f, 58f, 55f, 44f, 45f};
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], stats.attributes()[i], 0f);
        }
        // Health floor(0.5*(67+55)) + 6*10 = 61 + 60 = 121.
        // Magicka 2.0 * 39 = 78. Fatigue 67+41+54+55 = 217.
        assertEquals(121f, stats.health(), 0f);
        assertEquals(78f, stats.magicka(), 0f);
        assertEquals(217f, stats.fatigue(), 0f);
    }

    @Test
    void autocalcStatsLevelSixRoundsHalfToEven() {
        // Factor 5: Wil 36 + 2.5 = 38.5 rounds down to even 38; Luc
        // 40 + 2.5 = 42.5 rounds down to even 42 (npc.cpp:96-107);
        // Agi 44 + 5 = 49 exactly.
        TrainingRules.AutocalcStats stats = statsAt(6);
        assertEquals(38f, stats.attributes()[2], 0f);
        assertEquals(42f, stats.attributes()[7], 0f);
        assertEquals(49f, stats.attributes()[3], 0f);
    }

    @Test
    void autocalcStatsLevelZeroKeepsNegativeTerm() {
        // Factor -1: Str round(50-1.7)=48, Int round(32-0.7)=31,
        // Wil round(35.5)=36 (even up), Agi 43, Spd 47,
        // End round(38.5)=38 (even down), Per 33, Luc round(39.5)=40.
        TrainingRules.AutocalcStats stats = statsAt(0);
        float[] expected = {48f, 31f, 36f, 43f, 47f, 38f, 33f, 40f};
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], stats.attributes()[i], 0f);
        }
        // Health floor(0.5*(48+38)) + 6*(-1) = 43 - 6 = 37.
        // Magicka 2.0 * 31 = 62. Fatigue 48+36+43+38 = 165.
        assertEquals(37f, stats.health(), 0f);
        assertEquals(62f, stats.magicka(), 0f);
        assertEquals(165f, stats.fatigue(), 0f);
    }

    @Test
    void autocalcStatsCapsAttributesAt100() {
        // Level 100 (factor 99): Str, End, Int, Agi all pass 100 and cap
        // (npc.cpp:158-160); Wil 36 + 49.5 = 85.5 rounds to even 86.
        TrainingRules.AutocalcStats stats = statsAt(100);
        assertEquals(100f, stats.attributes()[0], 0f);
        assertEquals(100f, stats.attributes()[1], 0f);
        assertEquals(86f, stats.attributes()[2], 0f);
        assertEquals(100f, stats.attributes()[5], 0f);
        // Health uses capped bases: floor(0.5*200) + 6*99 = 694.
        // Magicka 2.0 * 100 = 200. Fatigue 100+86+100+100 = 386.
        assertEquals(694f, stats.health(), 0f);
        assertEquals(200f, stats.magicka(), 0f);
        assertEquals(386f, stats.fatigue(), 0f);
    }

    @Test
    void autocalcStatsHealthMultiplierBySpecAndFavored() {
        // Magic specialization: multiplier 3 + 0 + 1 favored End = 4;
        // level-11 health floor(0.5*(67+55)) + 4*10 = 61 + 40 = 101.
        EsmClass magic = statsClass();
        magic.specialization = 1;
        TrainingRules.AutocalcStats magicStats = TrainingRules.autocalcStats(
            autocalcNpc(11), magic, statsRace(), statsSkills(), null);
        assertEquals(67f, magicStats.attributes()[0], 0f);
        assertEquals(101f, magicStats.health(), 0f);
        // Stealth with favored Str+Wil: multiplier 3 + 1 + 0 = 4;
        // level-11 Wil 46+5 = 51, End unfavored 30+15 = 45;
        // health floor(0.5*(67+45)) + 4*10 = 56 + 40 = 96.
        EsmClass stealth = statsClass();
        stealth.specialization = 2;
        stealth.favoredAttributes[1] = 2;
        TrainingRules.AutocalcStats stealthStats = TrainingRules.autocalcStats(
            autocalcNpc(11), stealth, statsRace(), statsSkills(), null);
        assertEquals(51f, stealthStats.attributes()[2], 0f);
        assertEquals(45f, stealthStats.attributes()[5], 0f);
        assertEquals(96f, stealthStats.health(), 0f);
        // Combat with favored Str+Wil: multiplier 3 + 2 + 0 = 5;
        // health 56 + 5*10 = 106 over the same bases.
        EsmClass combatNoEnd = statsClass();
        combatNoEnd.favoredAttributes[1] = 2;
        TrainingRules.AutocalcStats combatStats = TrainingRules.autocalcStats(
            autocalcNpc(11), combatNoEnd, statsRace(), statsSkills(), null);
        assertEquals(106f, combatStats.health(), 0f);
    }

    @Test
    void autocalcStatsFemaleUsesFemaleRaceBases() {
        // Female RADT column (npc.cpp:114-120): Str 38+10 = 48,
        // End 28+10 = 38, Spd 50, Per 36 at level 1; Int unchanged 32.
        EsmNpc npc = autocalcNpc(1);
        npc.flags = EsmNpc.FLAG_FEMALE;
        TrainingRules.AutocalcStats stats = TrainingRules.autocalcStats(
            npc, statsClass(), statsRace(), statsSkills(), null);
        assertEquals(48f, stats.attributes()[0], 0f);
        assertEquals(50f, stats.attributes()[4], 0f);
        assertEquals(38f, stats.attributes()[5], 0f);
        assertEquals(36f, stats.attributes()[6], 0f);
        // Health floor(0.5*(48+38)) = 43. Fatigue 48+36+44+38 = 166.
        assertEquals(43f, stats.health(), 0f);
        assertEquals(64f, stats.magicka(), 0f);
        assertEquals(166f, stats.fatigue(), 0f);
    }

    @Test
    void autocalcStatsLastPairAssignmentWins() {
        // Pairs slot0 [0,10], slot1 [10,3]: skill 10 takes major 1.0 at
        // slot 0 then minor 0.5 at slot 1 (npc.cpp:148-154 assigns, no
        // break); skill 1 loses its major and stays miscellaneous 0.2.
        // Str sum 0.5 + 0.2 + 0.5 = 1.2; level 11 Str 50 + 12 = 62.
        EsmClass clazz = statsClass();
        clazz.skillPairs[0][1] = 10;
        clazz.skillPairs[1][0] = 10;
        TrainingRules.AutocalcStats stats = TrainingRules.autocalcStats(
            autocalcNpc(11), clazz, statsRace(), statsSkills(), null);
        assertEquals(62f, stats.attributes()[0], 0f);
    }

    @Test
    void autocalcStatsDuplicateFavoredAccumulates() {
        // Favored Str twice: +10 per entry (npc.cpp:125-132):
        // level-1 Str 40 + 20 = 60.
        EsmClass clazz = statsClass();
        clazz.favoredAttributes[1] = 0;
        TrainingRules.AutocalcStats stats = TrainingRules.autocalcStats(
            autocalcNpc(1), clazz, statsRace(), statsSkills(), null);
        assertEquals(60f, stats.attributes()[0], 0f);
    }

    @Test
    void autocalcStatsMagickaMultOverrideAndNulls() {
        // Override 1.0: level-11 magicka 1.0 * 39 = 39 (null reads the
        // vanilla 2.0, asserted in the level-11 test above).
        TrainingRules.AutocalcStats overridden = TrainingRules.autocalcStats(
            autocalcNpc(11), statsClass(), statsRace(), statsSkills(), Float.valueOf(1.0f));
        assertEquals(39f, overridden.magicka(), 0f);
        assertEquals(2.0f, TrainingRules.F_NPC_BASE_MAGICKA_MULT, 0f);
        // Null record: zero attributes and pools.
        TrainingRules.AutocalcStats nullStats = TrainingRules.autocalcStats(
            null, statsClass(), statsRace(), statsSkills(), null);
        assertEquals(8, nullStats.attributes().length);
        assertEquals(0f, nullStats.attributes()[0], 0f);
        assertEquals(0f, nullStats.health(), 0f);
        assertEquals(0f, nullStats.magicka(), 0f);
        assertEquals(0f, nullStats.fatigue(), 0f);
        // Null tables at level 11: no bonuses, health multiplier stays 3:
        // attributes 0, health 0 + 3*10 = 30, pools 0.
        TrainingRules.AutocalcStats noTables = TrainingRules.autocalcStats(
            autocalcNpc(11), null, null, null, null);
        assertEquals(0f, noTables.attributes()[0], 0f);
        assertEquals(30f, noTables.health(), 0f);
        assertEquals(0f, noTables.magicka(), 0f);
        assertEquals(0f, noTables.fatigue(), 0f);
    }

    @Test
    void nonAutocalcCopiesTemplateAttributesAndPools() {
        // ensureCustomData copy branch (npc.cpp:342-348): class, race,
        // skills, and level ignored.
        EsmNpc npc = new EsmNpc();
        npc.autocalc = false;
        npc.level = 99;
        npc.attributes[0] = 41;
        npc.attributes[5] = 43;
        npc.health = 77;
        npc.magicka = 66;
        npc.fatigue = 55;
        float[] attributes = TrainingRules.autocalcAttributes(
            npc, statsClass(), statsRace(), statsSkills());
        assertEquals(41f, attributes[0], 0f);
        assertEquals(43f, attributes[5], 0f);
        TrainingRules.AutocalcStats stats = TrainingRules.autocalcStats(
            npc, statsClass(), statsRace(), statsSkills(), null);
        assertEquals(77f, stats.health(), 0f);
        assertEquals(66f, stats.magicka(), 0f);
        assertEquals(55f, stats.fatigue(), 0f);
    }
}

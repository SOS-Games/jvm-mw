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
}

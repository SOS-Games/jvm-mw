package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Faction rank skill/attribute requirements
 * (filter.cpp:688-702 + npcstats.cpp hasSkillsForRank @ f4bec41).
 * Fixture faction: required skill indexes {5, 2, 9}, favored
 * attributes {1, 4}; rank 3 needs primary 60, favoured 40,
 * attribute1 40, attribute2 30.
 */
class FactionRankRulesTest {
    private static EsmFaction faction() {
        EsmFaction faction = new EsmFaction();
        faction.skills[0] = 5;
        faction.skills[1] = 2;
        faction.skills[2] = 9;
        faction.attributes[0] = 1;
        faction.attributes[1] = 4;
        EsmFaction.RankData rank = faction.rankData[3];
        rank.primarySkill = 60;
        rank.favouredSkill = 40;
        rank.attribute1 = 40;
        rank.attribute2 = 30;
        return faction;
    }

    private static int[] skills(int s5, int s2, int s9) {
        int[] base = new int[27];
        base[5] = s5;
        base[2] = s2;
        base[9] = s9;
        return base;
    }

    private static int[] attributes(int a1, int a4) {
        int[] base = new int[8];
        base[1] = a1;
        base[4] = a4;
        return base;
    }

    @Test
    void allRequirementsMet() {
        // Sorted required bases [42, 45, 70]: 70>=60, 45>=40, 42>=40;
        // attribute bases 50>=40 and 35>=30.
        assertTrue(FactionRankRules.hasSkillRequirements(faction(), 3, skills(70, 45, 42), attributes(50, 35)));
    }

    @Test
    void thirdBestBelowFavouredFails() {
        // Third best 35 < favoured 40 (npcstats.cpp third check).
        assertFalse(FactionRankRules.hasSkillsForRank(faction(), 3, skills(70, 45, 35)));
    }

    @Test
    void bestBelowPrimaryFails() {
        assertFalse(FactionRankRules.hasSkillsForRank(faction(), 3, skills(55, 45, 42)));
    }

    @Test
    void secondBestBelowFavouredFails() {
        assertFalse(FactionRankRules.hasSkillsForRank(faction(), 3, skills(70, 39, 42)));
    }

    @Test
    void attributeBelowRankThresholdFails() {
        // Skills pass; second favored attribute base 29 < 30.
        assertFalse(FactionRankRules.hasSkillRequirements(faction(), 3, skills(70, 45, 42), attributes(50, 29)));
    }

    @Test
    void singleRequiredSkillUsesSizeShortcut() {
        // One valid index: best 70>=60, then size<2 returns true.
        EsmFaction faction = faction();
        faction.skills[1] = -1;
        faction.skills[2] = -1;
        assertTrue(FactionRankRules.hasSkillsForRank(faction, 3, skills(70, 0, 0)));
    }

    @Test
    void twoRequiredSkillsSkipThirdCheck() {
        // Two valid indexes: 70>=60 and 40>=40, size<3 returns true
        // even though no third skill exists.
        EsmFaction faction = faction();
        faction.skills[2] = -1;
        assertTrue(FactionRankRules.hasSkillsForRank(faction, 3, skills(70, 40, 0)));
    }

    @Test
    void noRequiredSkillsPasses() {
        EsmFaction faction = faction();
        for (int i = 0; i < faction.skills.length; i++) {
            faction.skills[i] = -1;
        }
        assertTrue(FactionRankRules.hasSkillsForRank(faction, 3, skills(0, 0, 0)));
    }

    @Test
    void outOfRangeRankAndNullFactionFail() {
        assertFalse(FactionRankRules.hasSkillsForRank(faction(), 10, skills(70, 45, 42)));
        assertFalse(FactionRankRules.hasSkillsForRank(faction(), -1, skills(70, 45, 42)));
        assertFalse(FactionRankRules.hasSkillRequirements(null, 3, skills(70, 45, 42), attributes(50, 35)));
    }
}

package io.github.jvmmw.actor;

import io.github.jvmmw.debug.DebugVars;
import io.github.jvmmw.esm.EsmSkill;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** PlayerStats level-1 base, mercantile seed, clamping, and vanilla tables. */
class PlayerStatsTest {
    @Test
    void applyBasesSetsClampedArraysAndToleratesShortInput() {
        PlayerStats stats = PlayerStats.person();
        int[] attrs = new int[8];
        java.util.Arrays.fill(attrs, 55);
        attrs[0] = 250;
        int[] skills = new int[27];
        java.util.Arrays.fill(skills, 30);
        stats.applyBases(attrs, skills);
        assertEquals(100, stats.attribute(0));
        assertEquals(55, stats.attribute(1));
        assertEquals(30, stats.skills[26]);
        stats.applyBases(null, new int[]{7});
        assertEquals(7, stats.skills[0]);
        assertEquals(100, stats.attribute(0));
        stats.applyBases(new int[]{9}, null);
        assertEquals(9, stats.attribute(0));
    }

    @Test
    void personDefaults() {
        float saved = DebugVars.mercantile;
        try {
            DebugVars.mercantile = 0f;
            PlayerStats stats = PlayerStats.person();
            assertEquals(8, stats.attributes.length);
            assertEquals(27, stats.skills.length);
            for (int i = 0; i < stats.attributes.length; i++) {
                assertEquals(40, stats.attribute(i), "attribute " + i);
            }
            for (int i = 0; i < 24; i++) {
                assertEquals(5, stats.skill(i), "skill " + i);
            }
            assertEquals(0, stats.mercantile());
            assertEquals(5, stats.skill(25));
            assertEquals(5, stats.skill(26));
            assertEquals(40, stats.personality());
            assertEquals(40, stats.luck());
        } finally {
            DebugVars.mercantile = saved;
        }
    }

    @Test
    void mercantileSeededFromDebugVar() {
        float saved = DebugVars.mercantile;
        try {
            DebugVars.mercantile = 63.4f;
            assertEquals(63, PlayerStats.person().mercantile());
            DebugVars.mercantile = 63.6f;
            assertEquals(64, PlayerStats.person().mercantile());
        } finally {
            DebugVars.mercantile = saved;
        }
    }

    @Test
    void settersClampAndIgnoreBadIndices() {
        PlayerStats stats = PlayerStats.person();
        stats.setSkill(0, 150);
        assertEquals(100, stats.skill(0));
        stats.setSkill(0, -5);
        assertEquals(0, stats.skill(0));
        stats.setAttribute(6, 250);
        assertEquals(100, stats.personality());
        stats.setAttribute(7, -1);
        assertEquals(0, stats.luck());
        stats.setSkill(24, 42);
        assertEquals(42, stats.mercantile());
        stats.setSkill(-1, 90);
        stats.setSkill(27, 90);
        stats.setAttribute(-1, 90);
        stats.setAttribute(8, 90);
        assertEquals(0, stats.skill(-1));
        assertEquals(0, stats.skill(27));
        assertEquals(0, stats.attribute(-1));
        assertEquals(0, stats.attribute(8));
    }

    @Test
    void readsReturnModifiedValues() {
        float saved = DebugVars.mercantile;
        try {
            DebugVars.mercantile = 0f;
            PlayerStats stats = PlayerStats.person();
            stats.stats().attributes[0].damage(25);
            assertEquals(15, stats.attribute(0));
            stats.stats().skills[24].setModifier(10);
            assertEquals(10, stats.mercantile());
            assertEquals(40, stats.attributes[0]);
        } finally {
            DebugVars.mercantile = saved;
        }
    }

    @Test
    void settersWriteBaseUnderPoolDamage() {
        PlayerStats stats = PlayerStats.person();
        stats.stats().attributes[6].damage(10);
        assertEquals(30, stats.personality());
        stats.setAttribute(6, 50);
        assertEquals(50, stats.attributes[6]);
        assertEquals(40, stats.personality());
    }

    private static EsmSkill longBladeSkill() {
        EsmSkill skill = new EsmSkill();
        skill.index = 5;
        skill.attribute = 0;
        skill.specialization = 0;
        skill.useValue[0] = 6.25f;
        return skill;
    }

    // playerskillhandlers.lua:154-171: progress grows by gain over requirement.
    // At base 9 misc the requirement is 12.5, so 6.25 gain is exactly half a bar.
    @Test
    void skillUsedAccumulatesAndLevels() {
        PlayerStats stats = PlayerStats.person();
        stats.setSkill(5, 9);
        assertFalse(stats.skillUsed(5, longBladeSkill(), 0, 1f, false, false, false));
        assertEquals(9, stats.skill(5));
        assertEquals(0.5f, stats.stats().skills[5].getProgress(), 0.0001f);
        assertTrue(stats.skillUsed(5, longBladeSkill(), 0, 1f, false, false, false));
        assertEquals(10, stats.skill(5));
        assertEquals(10, stats.skills[5]);
        assertEquals(0f, stats.stats().skills[5].getProgress(), 0.0001f);
        assertEquals(0, stats.levelProgress());
        assertEquals(1, stats.skillIncreasesForAttribute(0));
        assertEquals(1, stats.skillIncreasesForSpecialization(0));
        assertEquals(1, stats.level());
    }

    @Test
    void majorSkillUseAddsLevelProgress() {
        PlayerStats stats = PlayerStats.person();
        stats.setSkill(5, 9);
        assertFalse(stats.skillUsed(5, longBladeSkill(), 0, 1f, true, false, false));
        assertTrue(stats.skillUsed(5, longBladeSkill(), 0, 1f, true, false, false));
        assertEquals(10, stats.skill(5));
        assertEquals(1, stats.levelProgress());
    }

    // playerskillhandlers.lua:72-75: a capped skill refuses the raise and keeps progress.
    @Test
    void cappedSkillRefusesRaiseAndKeepsProgress() {
        PlayerStats stats = PlayerStats.person();
        stats.setSkill(5, 100);
        stats.stats().skills[5].setProgress(0.9f);
        EsmSkill big = longBladeSkill();
        big.useValue[0] = 100f;
        assertFalse(stats.skillUsed(5, big, 0, 1f, false, false, false));
        assertEquals(100, stats.skill(5));
        assertEquals(0.9f, stats.stats().skills[5].getProgress(), 0.0001f);
    }

    @Test
    void zeroGainAndBadInputsDoNothing() {
        PlayerStats stats = PlayerStats.person();
        stats.setSkill(5, 9);
        EsmSkill flat = longBladeSkill();
        flat.useValue[0] = 0f;
        assertFalse(stats.skillUsed(5, flat, 0, 1f, false, false, false));
        assertEquals(0f, stats.stats().skills[5].getProgress(), 0.0001f);
        assertFalse(stats.skillUsed(-1, flat, 0, 1f, false, false, false));
        assertFalse(stats.skillUsed(27, flat, 0, 1f, false, false, false));
        assertFalse(stats.skillUsed(5, null, 0, 1f, false, false, false));
    }

    // npcstats.cpp:222-244: progress pays 10, attribute counters clear,
    // health gains 10% of base Endurance (40 -> 4), level rises.
    @Test
    void levelUpBanksHealthAndClearsCounters() {
        PlayerStats stats = PlayerStats.person();
        stats.setSkill(5, 9);
        assertFalse(stats.skillUsed(5, longBladeSkill(), 0, 1f, false, false, false));
        assertTrue(stats.skillUsed(5, longBladeSkill(), 0, 1f, false, false, false));
        assertEquals(1, stats.skillIncreasesForAttribute(0));
        stats.setLevelProgress(10);
        ActorVitals vitals = ActorVitals.person();
        stats.levelUp(vitals);
        assertEquals(2, stats.level());
        assertEquals(0, stats.levelProgress());
        assertEquals(104f, vitals.baseHealth, 0.0001f);
        assertEquals(104f, vitals.health, 0.0001f);
        assertEquals(0, stats.skillIncreasesForAttribute(0));
        assertEquals(1, stats.skillIncreasesForSpecialization(0));
    }

    @Test
    void vanillaTables() {
        assertEquals(8, PlayerStats.ATTRIBUTE_NAMES.length);
        assertEquals("Strength", PlayerStats.ATTRIBUTE_NAMES[0]);
        assertEquals("Personality", PlayerStats.ATTRIBUTE_NAMES[6]);
        assertEquals("Luck", PlayerStats.ATTRIBUTE_NAMES[7]);
        assertEquals(27, PlayerStats.SKILL_NAMES.length);
        assertEquals("Block", PlayerStats.SKILL_NAMES[0]);
        assertEquals("Mercantile", PlayerStats.SKILL_NAMES[24]);
        assertEquals("HandToHand", PlayerStats.SKILL_NAMES[26]);
        assertEquals(27, PlayerStats.SKILL_GOVERNING.length);
        assertEquals(6, PlayerStats.SKILL_GOVERNING[24]);
        assertEquals(0, PlayerStats.SKILL_GOVERNING[1]);
        assertEquals(3, PlayerStats.SKILL_GOVERNING[0]);
        assertEquals(5, PlayerStats.SKILL_GOVERNING[7]);
        assertEquals(4, PlayerStats.SKILL_GOVERNING[22]);
        assertEquals(1, PlayerStats.SKILL_GOVERNING[16]);
        assertEquals(2, PlayerStats.SKILL_GOVERNING[15]);
        // Crafting-gain skill constants must name their own rows:
        // stored order has Sneak at 19 and Acrobatics at 20, Armorer at 1.
        assertEquals("Acrobatics", PlayerStats.SKILL_NAMES[PlayerStats.SKILL_ACROBATICS]);
        assertEquals("Armorer", PlayerStats.SKILL_NAMES[PlayerStats.SKILL_ARMORER]);
        assertEquals("Alchemy", PlayerStats.SKILL_NAMES[PlayerStats.SKILL_ALCHEMY]);
        assertEquals("Enchant", PlayerStats.SKILL_NAMES[PlayerStats.SKILL_ENCHANT]);
        assertEquals(0, PlayerStats.SKILL_GOVERNING[PlayerStats.SKILL_ACROBATICS]);
    }

    // New-game reset (statemanagerimp.cpp:53-78 @ f4bec41): run state
    // clears hand-computed to fresh defaults (level 1, progress 0,
    // crime ids 0/-1, bounty 0) while the person() bases (40
    // attributes, 5 skills, mercantile 0 under the zeroed knob) stand.
    @Test
    void resetForNewGameClearsRunStateKeepsBases() {
        float savedMerc = DebugVars.mercantile;
        try {
            DebugVars.mercantile = 0f;
            PlayerStats stats = PlayerStats.person();
            stats.setLevel(7);
            stats.setLevelProgress(13);
            stats.restoreSkillIncreases(java.util.List.of(3, 0, 0, 0, 0, 0, 0, 0),
                java.util.List.of(2, 0, 0));
            stats.flagAsUsed("BookA");
            stats.setReputation(99);
            stats.joinFaction("Fighters Guild");
            stats.setFactionReputation("fighters guild", 5);
            assertTrue(stats.expell("thieves guild"));
            stats.setBounty(500);
            assertEquals(1, stats.getNewCrimeId());
            assertEquals(2, stats.getNewCrimeId());
            stats.recordCrimeId();
            float[] wolfAttrs = new float[8];
            java.util.Arrays.fill(wolfAttrs, 61f);
            float[] wolfSkills = new float[27];
            java.util.Arrays.fill(wolfSkills, 62f);
            stats.restoreWerewolfState(true, 3, wolfAttrs, wolfSkills);
            stats.stats().attributes[0].damage(7f); // 40 - 7 = 33
            stats.stats().attributes[0].setModifier(4f); // 33 + 4 = 37
            stats.stats().skills[5].damage(2f); // 5 - 2 = 3
            stats.stats().skills[5].setProgress(0.5f);
            assertEquals(7, stats.level());
            assertEquals(37, stats.attribute(0));
            assertEquals(3, stats.skill(5));

            stats.resetForNewGame();

            assertEquals(1, stats.level());
            assertEquals(0, stats.levelProgress());
            assertEquals(0, stats.skillIncreasesForAttribute(0));
            assertEquals(0, stats.skillIncreasesForSpecialization(0));
            assertFalse(stats.hasBeenUsed("booka"));
            assertEquals(0, stats.getReputation());
            assertEquals(-1, stats.getFactionRank("fighters guild"));
            assertEquals(0, stats.getFactionReputation("fighters guild"));
            assertFalse(stats.getExpelled("thieves guild"));
            assertEquals(0, stats.getBounty());
            assertEquals(0, stats.getCurrentCrimeId());
            assertEquals(-1, stats.getPaidCrimeId());
            assertFalse(stats.isWerewolf());
            assertEquals(0, stats.getWerewolfKills());
            assertEquals(0f, stats.savedAttributesSnapshot()[0], 0.0001f);
            assertEquals(0f, stats.savedSkillsSnapshot()[5], 0.0001f);
            // Pools cleared under the standing bases; bases untouched.
            assertEquals(0f, stats.stats().attributes[0].getDamage(), 0.0001f);
            assertEquals(0f, stats.stats().attributes[0].getModifier(), 0.0001f);
            assertEquals(40, stats.attribute(0));
            assertEquals(40, stats.attributes[0]);
            assertEquals(0f, stats.stats().skills[5].getDamage(), 0.0001f);
            assertEquals(0f, stats.stats().skills[5].getProgress(), 0.0001f);
            assertEquals(5, stats.skill(5));
            assertEquals(0, stats.mercantile());
            assertEquals(0, stats.skills[24]);
        } finally {
            DebugVars.mercantile = savedMerc;
        }
    }
}

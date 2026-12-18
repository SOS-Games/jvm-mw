package io.github.jvmmw.ui;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** StatsSheetModel partition, progress, faction shape, level detail, rep/bounty. */
class StatsSheetModelTest {
    private static StatsSheetModel.SkillRow row(String id, String name, float modified, float base,
                                                float progress, float requirement, boolean known) {
        return new StatsSheetModel.SkillRow(id, name, modified, base, progress, requirement, known);
    }

    // statswindow.cpp:312-330 @ f4bec41 (configureSkills): misc is
    // every store skill in neither list, store order.
    @Test
    void miscPartition() {
        List<String> all = List.of("blade", "block", "sneak", "alchemy", "conjuration");
        // blade is major (case-insensitive RefId match), sneak is minor;
        // block, alchemy, conjuration remain misc in store order.
        assertEquals(List.of("block", "alchemy", "conjuration"),
            StatsSheetModel.miscSkillIds(all, List.of("BLADE"), List.of("sneak")));
        assertEquals(List.of(), StatsSheetModel.miscSkillIds(all, all, List.of()));
    }

    // statswindow.cpp:235-251 @ f4bec41: (int)(p / req * 100 + 0.5).
    @Test
    void skillProgress() {
        assertEquals(25, StatsSheetModel.skillProgressPercent(1f, 4f));
        assertEquals(50, StatsSheetModel.skillProgressPercent(3f, 6f));
        assertEquals(0, StatsSheetModel.skillProgressPercent(0f, 5f));
        assertEquals(0, StatsSheetModel.skillProgressPercent(1f, 0f));
        // statswindow.cpp:282-309: progress hides at base 100.
        assertEquals("Long Blade 45 50/100",
            StatsSheetModel.skillLine(row("blade", "Long Blade", 45.9f, 45f, 3f, 6f, true)));
        assertEquals("Block 30", StatsSheetModel.skillLine(row("block", "Block", 30f, 100f, 9f, 6f, true)));
    }

    // statswindow.cpp:340-368 @ f4bec41: mult capped at 100 - base,
    // lines only above 1: Strength min(5, 10) = 5 shows;
    // Intelligence min(5, 1) = 1 hides; Willpower min(1, 60) hides.
    @Test
    void levelDetail() {
        String[] names = {"Strength", "Intelligence", "Willpower", "Agility",
            "Speed", "Endurance", "Personality", "Luck"};
        int[] bases = {90, 99, 40, 100, 50, 50, 50, 50};
        int[] mults = {5, 5, 1, 5, 2, 1, 0, 1};
        assertEquals(List.of("Strength x5", "Speed x2"),
            StatsSheetModel.levelDetailLines(names, bases, mults));
        assertEquals("7/10", StatsSheetModel.levelProgressLine(7));
    }

    // statswindow.cpp:184-193 @ f4bec41: (int) truncation, health
    // and magicka clamp at 0, fatigue may go negative.
    @Test
    void barLines() {
        assertEquals("Health 83/100", StatsSheetModel.barLine("Health", 83.9f, 100f, true));
        assertEquals("Magicka 0/100", StatsSheetModel.barLine("Magicka", -5f, 100f, true));
        assertEquals("Fatigue -10/150", StatsSheetModel.barLine("Fatigue", -10f, 150f, false));
    }

    // statswindow.cpp:612-664 @ f4bec41: name, current rank, next
    // rank with attribute requirements, favorite skills, skill needs.
    @Test
    void factionShape() {
        StatsSheetModel.FactionRow faction = new StatsSheetModel.FactionRow(
            "guild", "Fighters Guild", false, false, 1,
            List.of("Outlander", "Associate", "Member"),
            "Strength", 40, "Endurance", 30,
            List.of("Long Blade", "Block"), 30, 20);
        assertEquals(List.of(
            "Fighters Guild", "Associate", "Next Rank Member",
            "Strength: 40, Endurance: 30", "Favorite Skills",
            "Long Blade, Block", "Need one skill at 30 and two skills at 20"),
            StatsSheetModel.factionLines(faction));

        StatsSheetModel.FactionRow expelled = new StatsSheetModel.FactionRow(
            "guild", "Fighters Guild", false, true, 1,
            List.of("Outlander", "Associate"), "Strength", 40, "Endurance", 30,
            List.of("Long Blade"), 30, 20);
        assertEquals(List.of("Fighters Guild", "Expelled"), StatsSheetModel.factionLines(expelled));

        StatsSheetModel.FactionRow maxRank = new StatsSheetModel.FactionRow(
            "guild", "Fighters Guild", false, false, 2,
            List.of("Outlander", "Associate", "Member"), "Strength", 40, "Endurance", 30,
            List.of("Long Blade"), 30, 20);
        assertEquals(List.of("Fighters Guild", "Member"), StatsSheetModel.factionLines(maxRank));

        StatsSheetModel.FactionRow hidden = new StatsSheetModel.FactionRow(
            "guild", "Fighters Guild", true, false, 1,
            List.of("Outlander", "Associate"), "Strength", 40, "Endurance", 30,
            List.of("Long Blade"), 30, 20);
        assertEquals(List.of(), StatsSheetModel.factionLines(hidden));
    }

    // statswindow.cpp:541-715 @ f4bec41 (updateSkillArea): groups in
    // major/minor/misc order; unknown (known=false) and unvalued
    // skills skip (:506-514) but the group title stands.
    @Test
    void buildSheet() {
        StatsSheetModel.Input input = new StatsSheetModel.Input();
        input.playerName = "Arya";
        input.raceName = "Nord";
        input.className = "Warrior";
        input.birthSignName = "The Warrior";
        input.health = 83.9f;
        input.maxHealth = 100f;
        input.magicka = 100f;
        input.maxMagicka = 100f;
        input.fatigue = 150f;
        input.maxFatigue = 150f;
        input.attributeModified = new int[] {50, 30, 30, 40, 40, 40, 30, 40};
        input.attributeBases = new int[] {50, 30, 30, 40, 40, 40, 30, 40};
        input.attributeMultipliers = new int[] {1, 1, 1, 1, 1, 1, 1, 1};
        input.majorSkillIds = List.of("blade", "missing");
        input.minorSkillIds = List.of("sneak");
        input.miscSkillIds = List.of("alchemy");
        input.skillValues.put("blade", row("blade", "Long Blade", 45f, 45f, 0f, 6f, true));
        input.skillValues.put("sneak", row("sneak", "Sneak", 20f, 20f, 0f, 6f, false));
        input.skillValues.put("alchemy", row("alchemy", "Alchemy", 10f, 10f, 0f, 6f, true));
        input.reputation = 12;
        input.bounty = 250;
        input.levelProgress = 3;
        List<String> lines = StatsSheetModel.build(input);
        assertTrue(lines.contains("Arya"));
        assertTrue(lines.contains("Health 83/100"));
        assertTrue(lines.contains("Strength 50"));
        assertTrue(lines.contains("3/10"));
        assertTrue(lines.contains("Major Skills"));
        assertTrue(lines.contains("Long Blade 45 0/100"));
        assertFalse(lines.contains("Sneak 20 0/100"));
        assertTrue(lines.contains("Minor Skills"));
        assertTrue(lines.contains("Misc Skills"));
        assertTrue(lines.contains("Alchemy 10 0/100"));
        assertTrue(lines.contains("Sign"));
        assertTrue(lines.contains("The Warrior"));
        assertTrue(lines.contains("Reputation 12"));
        assertTrue(lines.contains("Bounty 250"));
        int major = lines.indexOf("Major Skills");
        int minor = lines.indexOf("Minor Skills");
        int misc = lines.indexOf("Misc Skills");
        assertTrue(major < minor && minor < misc);
    }
}

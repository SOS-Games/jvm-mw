package io.github.jvmmw.ui;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SheetDataTest {

    private static SheetData empty() {
        return new SheetData("", "", "", "", 0f, 0f, 0f, 0f, 0f, 0f,
            null, null, null, null, null, null, 0, 0, 0, 10, 0);
    }

    @Test
    void nullListsNormalizeToEmpty() {
        SheetData data = empty();
        assertTrue(data.attributeNames().isEmpty());
        assertTrue(data.attributeModified().isEmpty());
        assertTrue(data.attributeBases().isEmpty());
        assertTrue(data.attributeMultipliers().isEmpty());
        assertTrue(data.skillGroups().isEmpty());
        assertTrue(data.factions().isEmpty());
        assertEquals(10, data.levelUpTotal());
    }

    @Test
    void listsAreCopiedAtConstruction() {
        List<String> names = new ArrayList<>(List.of("Strength"));
        SheetData data = new SheetData("", "", "", "", 0f, 0f, 0f, 0f, 0f, 0f,
            names, null, null, null, null, null, 0, 0, 0, 10, 0);
        names.add("Agility");
        assertEquals(List.of("Strength"), data.attributeNames());
    }

    @Test
    void nestedNullListsNormalizeToEmpty() {
        SheetData.SkillGroup group = new SheetData.SkillGroup("Major Skills", null);
        assertTrue(group.rows().isEmpty());
        SheetData.FactionRow faction = new SheetData.FactionRow("f", "F", false, false, 0, null,
            "", 0, "", 0, null, 0, 0);
        assertTrue(faction.rankNames().isEmpty());
        assertTrue(faction.favoriteSkillNames().isEmpty());
    }
}

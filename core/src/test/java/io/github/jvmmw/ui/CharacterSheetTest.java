package io.github.jvmmw.ui;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Character sheet line formatting from raw numbers. */
class CharacterSheetTest {
    @Test
    void vitalsLineRounds() {
        assertEquals("Health 84 / 100", CharacterScreen.vitalsLine("Health", 83.6f, 100f));
        assertEquals("Fatigue 150 / 150", CharacterScreen.vitalsLine("Fatigue", 150f, 150f));
    }

    @Test
    void sheetLinesWithAndWithoutGold() {
        assertEquals(List.of(
            "Health 100 / 100", "Magicka 100 / 100", "Fatigue 150 / 150",
            "Items carried: 4", "Gold: 12"),
            CharacterScreen.sheetLines(100, 100, 100, 100, 150, 150, 4, 12));
        assertEquals(4, CharacterScreen.sheetLines(90, 100, 50, 100, 150, 150, 0, 0).size());
    }
}

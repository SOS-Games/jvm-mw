package io.github.jvmmw.save;

import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Save v14 werewolf tail: flag, kills, and the transformation-time
 * stat snapshots (npcstats.cpp:436-506 WOLF/WKIL, player.cpp:67-75
 * @ f4bec41) round-trip through SaveFormat at version 14.
 */
class WerewolfSaveTest {

    private static SaveFormat.Header header(String description) {
        return SaveFormat.Header.builder()
                .description(description)
                .playerName("Test Hero")
                .playerLevel(3)
                .build();
    }

    @Test
    void werewolfTailRoundTrips() throws IOException {
        float[] savedAttributes = {120f, 10f, 40f, 40f, 60f, 40f, 40f, 38f};
        float[] savedSkills = new float[27];
        for (int i = 0; i < savedSkills.length; i++) {
            savedSkills[i] = 5f + i;
        }
        SaveSnapshot snapshot = SaveSnapshot.builder(header("Wolf"))
                .werewolf(new WerewolfSection.Tail(true, 3, savedAttributes, savedSkills))
                .build();
        byte[] bytes = SaveFormat.serialize(snapshot);
        assertEquals(16, bytes[7]);
        SaveSnapshot loaded = SaveFormat.deserialize(bytes);
        assertTrue(loaded.werewolf().werewolf());
        assertEquals(3, loaded.werewolf().kills());
        assertArrayEquals(savedAttributes, loaded.werewolf().savedAttributes(), 0.001f);
        assertArrayEquals(savedSkills, loaded.werewolf().savedSkills(), 0.001f);
    }

    @Test
    void defaultSnapshotReadsNotWerewolf() throws IOException {
        SaveSnapshot loaded = SaveFormat.deserialize(
                SaveFormat.serialize(SaveSnapshot.builder(header("Empty")).build()));
        assertFalse(loaded.werewolf().werewolf());
        assertEquals(0, loaded.werewolf().kills());
        assertEquals(8, loaded.werewolf().savedAttributes().length);
        assertEquals(27, loaded.werewolf().savedSkills().length);
    }
}

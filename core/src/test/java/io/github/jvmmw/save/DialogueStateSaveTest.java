package io.github.jvmmw.save;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Save v16 dialogue tail: known topics plus changed faction
 * reactions (OpenMW DialogueManager::write/readRecord DIAS record,
 * dialoguemanagerimp.cpp:667-698 @ f4bec41). v15 bodies (no tail)
 * load with empty state.
 */
class DialogueStateSaveTest {

    private static SaveFormat.Header header(String description) {
        return SaveFormat.Header.builder()
                .description(description)
                .playerName("Test Hero")
                .playerLevel(3)
                .playerClassName("Adventurer")
                .playerRaceId("dark elf")
                .playerBirthsignId("the steed")
                .playerFemale(false)
                .playerHeadId("b_head_1")
                .playerHairId("b_hair_1")
                .playerCellName("Seyda Neen")
                .currentDay(2)
                .currentHealth(80f)
                .maximumHealth(100f)
                .timePlayedSeconds(60.0)
                .contentFiles(List.of("Morrowind.esm"))
                .build();
    }

    @Test
    void dialogueStateRoundTrip() throws IOException {
        Map<String, Map<String, Integer>> reactions =
                Map.of("fighters guild", Map.of("mages guild", 13));
        SaveSnapshot snapshot = SaveSnapshot.builder(header("Dialogue"))
                .knownTopics(List.of("meyena", "stuff"))
                .changedFactionReactions(reactions)
                .build();
        SaveSnapshot loaded = SaveFormat.deserialize(SaveFormat.serialize(snapshot));
        assertEquals(List.of("meyena", "stuff"), loaded.knownTopics());
        assertEquals(reactions, loaded.changedFactionReactions());
        assertEquals(17, SaveFormat.CURRENT_FORMAT_VERSION);
        assertEquals(17, SaveFormat.serialize(snapshot)[7]);
    }

    @Test
    void v15BodyLoadsWithEmptyDialogueState() throws IOException {
        byte[] v16 = SaveFormat.serialize(SaveSnapshot.builder(header("Old"))
                .knownTopics(List.of("meyena"))
                .build());
        byte[] v15 = Arrays.copyOf(v16, v16.length);
        v15[7] = 15;
        SaveSnapshot loaded = SaveFormat.deserialize(v15);
        assertTrue(loaded.knownTopics().isEmpty());
        assertTrue(loaded.changedFactionReactions().isEmpty());
    }

    @Test
    void truncatedDialogueTailThrows() throws IOException {
        byte[] bytes = SaveFormat.serialize(SaveSnapshot.builder(header("Truncated"))
                .knownTopics(List.of("meyena"))
                .build());
        byte[] truncated = Arrays.copyOf(bytes, bytes.length - 1);
        assertThrows(IOException.class, () -> SaveFormat.deserialize(truncated));
    }
}

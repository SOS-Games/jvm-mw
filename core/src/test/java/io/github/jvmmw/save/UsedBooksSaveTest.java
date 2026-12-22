package io.github.jvmmw.save;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Save v12 used-books tail (batch next31 slice 3): read book ids
 * round-trip; v11 bodies (no tail) load with an empty list.
 * Upstream anchor: actionread.cpp:51-56 @ f4bec41 (hasBeenUsed).
 */
class UsedBooksSaveTest {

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
    void usedBooksRoundTrip() throws IOException {
        SaveSnapshot snapshot = SaveSnapshot.builder(header("Books"))
                .usedBooks(List.of("bookskilllongblade1", "bookskillmarksman1"))
                .build();
        SaveSnapshot loaded = SaveFormat.deserialize(SaveFormat.serialize(snapshot));
        assertEquals(List.of("bookskilllongblade1", "bookskillmarksman1"), loaded.usedBooks());
        assertEquals(16, SaveFormat.serialize(snapshot)[7]);
    }

    @Test
    void v11BodyLoadsWithEmptyUsedBooks() throws IOException {
        byte[] v12 = SaveFormat.serialize(SaveSnapshot.builder(header("Old"))
                .usedBooks(List.of("bookskilllongblade1"))
                .build());
        byte[] v11 = Arrays.copyOf(v12, v12.length);
        v11[7] = 11;
        SaveSnapshot loaded = SaveFormat.deserialize(v11);
        assertTrue(loaded.usedBooks().isEmpty());
    }

    @Test
    void truncatedUsedBooksTailThrows() throws IOException {
        byte[] bytes = SaveFormat.serialize(SaveSnapshot.builder(header("Truncated"))
                .usedBooks(List.of("bookskilllongblade1"))
                .build());
        byte[] truncated = Arrays.copyOf(bytes, bytes.length - 1);
        org.junit.jupiter.api.Assertions.assertThrows(IOException.class,
                () -> SaveFormat.deserialize(truncated));
    }
}

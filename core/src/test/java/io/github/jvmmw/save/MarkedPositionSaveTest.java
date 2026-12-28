package io.github.jvmmw.save;

import io.github.jvmmw.actor.PlayerMarkedPosition;
import io.github.jvmmw.actor.PlayerStats;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Arrays;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Save v20 marked-position tail (batch BR slice C): the player
 * Mark recalled position (mwworld/player.cpp:297-304 write,
 * :393-407 load-drop @ f4bec41; ESM MARK composite,
 * esm3/player.cpp:18-20,91-95 @ f4bec41) round-trips; stale-cell
 * marks drop silently on validated load; v19 bodies read no mark.
 */
class MarkedPositionSaveTest {

    private static SaveFormat.Header header(String description) {
        return SaveFormat.Header.builder()
                .description(description)
                .playerName("Test Hero")
                .playerLevel(3)
                .build();
    }

    private static PlayerMarkedPosition.MarkedPosition interiorMark() {
        return new PlayerMarkedPosition.MarkedPosition(
            10f, 20f, 30f, 1.25f, "Balmora, Crown Office", "", true);
    }

    private static PlayerMarkedPosition.MarkedPosition exteriorMark() {
        // (9000, -100) derives grid (1, -1) at 8192 units per cell.
        return new PlayerMarkedPosition.MarkedPosition(
            9000f, -100f, 64f, -0.5f, "", "Tribunal", false);
    }

    @Test
    void interiorMarkRoundTrips() throws IOException {
        MarkedPositionSection.Tail tail = MarkedPositionSection.Tail.of(interiorMark(), 0, 0);
        SaveSnapshot snapshot = SaveSnapshot.builder(header("MarkIn"))
                .markedPosition(tail)
                .build();
        byte[] bytes = SaveFormat.serialize(snapshot);
        assertEquals(20, bytes[7]);
        SaveSnapshot loaded = SaveFormat.deserialize(bytes);
        assertEquals(tail, loaded.markedPosition());
        assertEquals(interiorMark(), loaded.markedPosition().toMarkedPosition());
        assertTrue(Arrays.equals(bytes, SaveFormat.serialize(loaded)));
    }

    @Test
    void exteriorMarkRoundTripsWithGrid() throws IOException {
        // Explicit integrator grid and x/y-derived grid agree here.
        assertEquals(MarkedPositionSection.Tail.of(exteriorMark(), 1, -1),
            MarkedPositionSection.Tail.of(exteriorMark()));
        MarkedPositionSection.Tail tail = MarkedPositionSection.Tail.of(exteriorMark());
        SaveSnapshot loaded = SaveFormat.deserialize(SaveFormat.serialize(
            SaveSnapshot.builder(header("MarkOut")).markedPosition(tail).build()));
        assertEquals(tail, loaded.markedPosition());
        assertEquals(1, loaded.markedPosition().gridX());
        assertEquals(-1, loaded.markedPosition().gridY());
        assertEquals(exteriorMark(), loaded.markedPosition().toMarkedPosition());
    }

    @Test
    void noMarkRoundTripsAsDefaults() throws IOException {
        assertEquals(MarkedPositionSection.Tail.defaults(),
            MarkedPositionSection.Tail.of(null));
        SaveSnapshot loaded = SaveFormat.deserialize(SaveFormat.serialize(
            SaveSnapshot.builder(header("NoMark")).build()));
        assertEquals(MarkedPositionSection.Tail.defaults(), loaded.markedPosition());
        assertFalse(loaded.markedPosition().hasMark());
        assertNull(loaded.markedPosition().toMarkedPosition());
        // withMarkedPosition copy seam agrees.
        SaveSnapshot markedCopy = loaded.withMarkedPosition(
            MarkedPositionSection.Tail.of(interiorMark(), 0, 0));
        assertTrue(markedCopy.markedPosition().hasMark());
        assertFalse(loaded.markedPosition().hasMark());
    }

    @Test
    void v19BodyLoadsWithNoMark() throws IOException {
        byte[] bytes = SaveFormat.serialize(SaveSnapshot.builder(header("OldMark"))
                .markedPosition(MarkedPositionSection.Tail.of(interiorMark(), 0, 0))
                .build());
        bytes[7] = 19;
        SaveSnapshot loaded = SaveFormat.deserialize(bytes);
        assertEquals(MarkedPositionSection.Tail.defaults(), loaded.markedPosition());
    }

    // Load drop (mwworld/player.cpp:393-407 @ f4bec41): stale-cell
    // marks drop silently; live marks survive the same lookups.
    @Test
    void staleCellMarksDropOnValidatedLoad() {
        Predicate<String> interiors =
            name -> "balmora, crown office".equalsIgnoreCase(name);
        BiPredicate<Integer, Integer> exteriors = (gx, gy) -> gx == 1 && gy == -1;
        MarkedPositionSection.Tail interior = MarkedPositionSection.Tail.of(interiorMark(), 0, 0);
        assertEquals(interior, interior.validated(interiors, exteriors));
        PlayerMarkedPosition.MarkedPosition ghost = new PlayerMarkedPosition.MarkedPosition(
            0f, 0f, 0f, 0f, "Ghostgate, Tower", "", true);
        assertEquals(MarkedPositionSection.Tail.defaults(),
            MarkedPositionSection.Tail.of(ghost, 0, 0).validated(interiors, exteriors));
        MarkedPositionSection.Tail exterior = MarkedPositionSection.Tail.of(exteriorMark());
        assertEquals(exterior, exterior.validated(interiors, exteriors));
        assertEquals(MarkedPositionSection.Tail.defaults(),
            exterior.validated(interiors, (gx, gy) -> gx == 0 && gy == 0));
        // No-mark and null-lookup paths fail closed / stay empty.
        assertEquals(MarkedPositionSection.Tail.defaults(),
            MarkedPositionSection.Tail.defaults().validated(interiors, exteriors));
        assertEquals(MarkedPositionSection.Tail.defaults(),
            interior.validated(null, exteriors));
        assertEquals(MarkedPositionSection.Tail.defaults(),
            exterior.validated(interiors, null));
    }

    @Test
    void validatedTailRestoresIntoPlayerStats() {
        Predicate<String> interiors =
            name -> "balmora, crown office".equalsIgnoreCase(name);
        BiPredicate<Integer, Integer> exteriors = (gx, gy) -> true;
        PlayerStats stats = new PlayerStats();
        MarkedPositionSection.Tail live =
            MarkedPositionSection.Tail.of(interiorMark(), 0, 0).validated(interiors, exteriors);
        stats.markedPosition().markPosition(live.toMarkedPosition());
        assertEquals(interiorMark(), stats.markedPosition().getMarkedPosition());
        // A dropped stale mark restores as no mark.
        PlayerMarkedPosition.MarkedPosition ghost = new PlayerMarkedPosition.MarkedPosition(
            0f, 0f, 0f, 0f, "Ghostgate, Tower", "", true);
        stats.markedPosition().markPosition(
            MarkedPositionSection.Tail.of(ghost, 0, 0)
                .validated(interiors, exteriors).toMarkedPosition());
        assertNull(stats.markedPosition().getMarkedPosition());
    }

    @Test
    void truncatedMarkTailThrows() throws IOException {
        byte[] bytes = SaveFormat.serialize(SaveSnapshot.builder(header("TruncMark"))
                .markedPosition(MarkedPositionSection.Tail.of(interiorMark(), 0, 0))
                .build());
        byte[] truncated = Arrays.copyOf(bytes, bytes.length - 1);
        assertThrows(IOException.class, () -> SaveFormat.deserialize(truncated));
    }
}

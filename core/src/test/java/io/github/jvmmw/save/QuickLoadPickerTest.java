package io.github.jvmmw.save;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Slice C (batch-next7): quickload picker semantics over the real
 * {@link SaveStore} — upstream
 * {@code statemanagerimp.cpp:706-715} @ f4bec41 ({@code quickLoad()}
 * requests the current character's newest slot overall, deferred via
 * {@code requestLoad} {@code statemanagerimp.hpp:46-49}), with
 * "newest" = reverse-storage {@code begin()}
 * ({@code character.cpp:182-185} @ f4bec41) over slots sorted by
 * timestamp ({@code character.cpp:16-19,:120} @ f4bec41).
 *
 * <p>Production wiring is parent-owned and lands after this file:
 * {@code SaveStore.pickQuickLoadSlot()} beside
 * {@code slotsNewestFirst()} plus {@code JvmMwApp.quickLoadNow()}
 * feeding the existing deferred-load consumer. The key binding and
 * the chargen/isLoading guard parity are owner/parent decisions
 * (contract deferred list), so nothing here depends on them; the
 * private GUI-side {@code quickLoadNow()} modal guard is not pinned
 * headlessly. {@code pickQuickLoadSlot()} does not exist yet today —
 * it is the named parent edit below, called for real once the parent
 * wires it. All other production calls below already exist and are
 * exercised for real over {@code @TempDir} storage with
 * {@code headerOnly} snapshots and deterministic mtimes (the
 * {@code SaveFormatTest} save/rescan pattern). Distinct timestamps
 * throughout: the equal-timestamp tie-break is unspecified upstream.
 */
class QuickLoadPickerTest {
    @TempDir
    Path tempDir;

    private static SaveFormat.Header header(String description, String playerName, int level) {
        return SaveFormat.Header.builder()
                .description(description)
                .playerName(playerName)
                .playerLevel(level)
                .contentFiles(List.of("Morrowind.esm"))
                .build();
    }

    private SaveStore openStore() throws IOException {
        return new SaveStore(tempDir.resolve("saves"), "", null);
    }

    private static void stamp(SaveStore.Slot slot, long millis) throws IOException {
        Files.setLastModifiedTime(slot.path(), FileTime.fromMillis(millis));
    }

    // Rescan rebuilds slot instances from disk and clears the
    // current character; re-select by directory name so the picker
    // sees the scanned, timestamp-sorted storage.
    private static SaveStore.Character rescanAsCurrent(SaveStore store, String directoryName)
            throws IOException {
        store.rescan();
        SaveStore.Character character = store.findByDirectoryName(directoryName);
        assertNotNull(character, "scanned character " + directoryName);
        store.setCurrentCharacter(character);
        return character;
    }

    // OpenMW statemanagerimp.cpp:708-714 @ f4bec41: no current
    // character -> no requestLoad at all, even with slots on disk.
    @Test
    void noCurrentCharacterPicksNull() throws IOException {
        SaveStore store = openStore();
        store.save(SaveSnapshot.headerOnly(header("Only", "Hero One", 1)));
        store.setCurrentCharacter(null);
        assertNull(store.currentCharacter());
        assertNull(store.pickQuickLoadSlot());
    }

    // OpenMW statemanagerimp.cpp:710-711 @ f4bec41:
    // begin() == end() (zero slots) -> silent no-op.
    @Test
    void currentCharacterWithZeroSlotsPicksNull() throws IOException {
        SaveStore store = openStore();
        SaveStore.Character empty = store.createCharacter("Hero One");
        store.setCurrentCharacter(empty);
        assertTrue(store.currentCharacter().isEmpty());
        assertNull(store.pickQuickLoadSlot());
    }

    // OpenMW statemanagerimp.cpp:706-715 @ f4bec41: quickload takes
    // the newest slot OVERALL (begin()->mPath), description-blind —
    // unlike quicksave's QuickSaveManager pool
    // (statemanagerimp.cpp:382-396 @ f4bec41). Manual is created
    // FIRST (insertion-oldest) but stamped newest; the two
    // "Quick Save" slots are stamped older. Storage order after
    // scan is by timestamp (character.cpp:16-19,:120 @ f4bec41),
    // so the pick must be Manual, while the description-filtered
    // quicksave picker recycles the oldest "Quick Save" instead.
    @Test
    void newestOverallWinsDescriptionBlind() throws IOException {
        SaveStore store = openStore();
        SaveStore.Slot manual = store.save(
                SaveSnapshot.headerOnly(header("Manual", "Hero One", 3)));
        SaveStore.Slot quickOldest = store.save(
                SaveSnapshot.headerOnly(header("Quick Save", "Hero One", 1)));
        SaveStore.Slot quickNewer = store.save(
                SaveSnapshot.headerOnly(header("Quick Save", "Hero One", 2)));
        String directoryName = store.currentCharacter().directoryName();
        stamp(quickOldest, 1_000L);
        stamp(quickNewer, 2_000L);
        stamp(manual, 3_000L);

        SaveStore.Character character = rescanAsCurrent(store, directoryName);
        List<SaveStore.Slot> newestFirst = character.slotsNewestFirst();
        assertEquals(List.of("Manual", "Quick Save", "Quick Save"),
                newestFirst.stream().map(SaveStore.Slot::description).toList());

        SaveStore.Slot picked = store.pickQuickLoadSlot();
        assertNotNull(picked);
        assertEquals("Manual", picked.description());
        assertEquals(manual.path(), picked.path());
        // Contrast: the real quicksave picker is description-bound
        // and, at cap 1 with two matches, recycles the oldest
        // "Quick Save" (t=1000) — a different slot than the pick.
        SaveStore.Slot recycled = store.pickQuickSaveSlot("Quick Save", 1);
        assertNotNull(recycled);
        assertEquals(quickOldest.path(), recycled.path());
    }

    // OpenMW character.cpp:175-177 @ f4bec41: updateSlot erases and
    // push_backs, so a recycled slot becomes the newest (back) and
    // therefore the quickload pick. SaveStore.updateSlot already
    // mirrors this (SaveStore.java:343-344) and is called for real;
    // no rescan — the in-memory move is the mechanism under test.
    @Test
    void updatedSlotBecomesPick() throws IOException {
        SaveStore store = openStore();
        SaveStore.Slot quick = store.save(
                SaveSnapshot.headerOnly(header("Quick Save", "Hero One", 1)));
        SaveStore.Slot manual = store.save(
                SaveSnapshot.headerOnly(header("Manual", "Hero One", 2)));
        assertEquals("Manual", store.pickQuickLoadSlot().description());

        SaveStore.Slot updated = store.updateSlot(quick,
                SaveSnapshot.headerOnly(header("Quick Save", "Hero One", 3)));
        assertEquals(quick.path(), updated.path());
        assertSame(updated, store.pickQuickLoadSlot());
        assertEquals("Quick Save", store.pickQuickLoadSlot().description());
        assertEquals(manual.path(), store.currentCharacter().slots().get(0).path());
    }

    // OpenMW statemanagerimp.cpp:708,730-732 @ f4bec41: only the
    // current character's slots are considered. The other
    // character's slot carries the newest timestamp on disk
    // (t=9000) yet must be ignored in favour of the current
    // character's own newest (t=2000).
    @Test
    void otherCharactersNewerSlotIgnored() throws IOException {
        SaveStore store = openStore();
        SaveStore.Slot heroOlder = store.save(
                SaveSnapshot.headerOnly(header("Hero Older", "Hero One", 1)));
        SaveStore.Slot heroNewer = store.save(
                SaveSnapshot.headerOnly(header("Hero Newer", "Hero One", 2)));
        String heroDirectory = store.currentCharacter().directoryName();
        store.setCurrentCharacter(null);
        SaveStore.Slot other = store.save(
                SaveSnapshot.headerOnly(header("Other Save", "Other Hero", 9)));
        stamp(heroOlder, 1_000L);
        stamp(heroNewer, 2_000L);
        stamp(other, 9_000L);

        rescanAsCurrent(store, heroDirectory);
        assertEquals(2, store.characters().size());
        SaveStore.Slot picked = store.pickQuickLoadSlot();
        assertNotNull(picked);
        assertEquals("Hero Newer", picked.description());
        assertEquals(heroNewer.path(), picked.path());
        assertEquals(2_000L, picked.timestampMillis());
    }
}

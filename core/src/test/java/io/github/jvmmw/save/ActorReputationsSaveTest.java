package io.github.jvmmw.save;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Slice C (batch-next8): actorReputations persistence as a v3
 * tail-append to the JVMS body. Per-actor reputation is save state
 * upstream: the live member is
 * // OpenMW apps/openmw/mwmechanics/npcstats.hpp:23-30 @ f4bec41
 * (mReputation at :29), the saved struct carries it at
 * // OpenMW components/esm3/npcstats.hpp:38-40 @ f4bec41
 * (mReputation at :39), writeState copies it at
 * // OpenMW apps/openmw/mwmechanics/npcstats.cpp:440-449 @ f4bec41
 * (state.mReputation at :448), and the ESM writer emits REPU at
 * // OpenMW components/esm3/npcstats.cpp:109-114 @ f4bec41
 * only when non-zero (:112-113); the reader defaults absent to 0 at
 * // OpenMW components/esm3/npcstats.cpp:50-55 @ f4bec41 (:53-54).
 *
 * <p>Java shape (parent-owned wiring, not exercised here): the live
 * map exists today at JvmMwApp.java:459, written lowercased at
 * JvmMwApp.java:5550 and read with a record-byte fallback at
 * JvmMwApp.java:5787-5798. This file pins only the headless format
 * seam against the post-parent shape: SaveFormat CURRENT 2->3 with
 * the reputations count+sorted-entries appended after the
 * placed-lock tail (today SaveFormat.java:459, gated read beside
 * SaveFormat.java:552-553) in the actorDispositions inline shape
 * (today SaveFormat.java:404-408), and SaveSnapshot gaining
 * actorReputations as the LAST component after placedLocks (today
 * SaveSnapshot.java:73) with a Builder setter mirroring
 * actorDispositions (today SaveSnapshot.java:212-214). The app
 * collect/apply wiring is parent work and needs live app state, so
 * it is out of scope here; the 0..255 clamp
 * // OpenMW apps/openmw/mwmechanics/npcstats.cpp:320-324 @ f4bec41
 * stays deferred (the format stores the map as-is).
 *
 * <p>Unlike upstream REPU omission, an explicit 0 survives: the
 * Java format writes every map entry like actorDispositions, the
 * same always-write_all-fields deviation PlacedLockSection
 * discloses for its section. Storage does not filter or
 * lowercase; lowercasing is the app writer's job.
 */
class ActorReputationsSaveTest {

    private static SaveFormat.Header header(String description, int level) {
        return SaveFormat.Header.builder()
                .description(description)
                .playerName("Test Hero")
                .playerLevel(level)
                .playerCellName("Balmora")
                .contentFiles(List.of("Morrowind.esm"))
                .build();
    }

    private static PlacedLockSection.PlacedLock lock() {
        return new PlacedLockSection.PlacedLock(
                "7:lock_door:1.0:2.0:3.0", 25, true, "iron_key", "", -1);
    }

    // Pin 1: round-trip keeps both entries, explicit 0 included,
    // and the placed lock written before the reputations tail.
    // Hand-computed: Map.of("npc_a", 55, "sul-matuul", 0) reads
    // back equal as a map; re-serializing is byte-stable because
    // entries write sorted by key (SaveFormat.java:404-408 shape),
    // so npc_a precedes sul-matuul regardless of Map.of order.
    @Test
    void reputationsRoundTripIncludingExplicitZero() throws IOException {
        Map<String, Integer> reputations = Map.of("npc_a", 55, "sul-matuul", 0);
        SaveSnapshot original = SaveSnapshot.builder(header("Reputations", 5))
                .actorReputations(reputations)
                .placedLocks(List.of(lock()))
                .build();
        byte[] bytes = SaveFormat.serialize(original);
        SaveSnapshot restored = SaveFormat.deserialize(bytes);
        assertEquals(reputations, restored.actorReputations());
        assertEquals(List.of(lock()), restored.placedLocks());
        assertArrayEquals(bytes, SaveFormat.serialize(restored));
    }

    // Pin 2: headerOnly defaults to an empty map, round-trips with
    // record equality (no JournalEntry elements to break equals),
    // and re-serializing the restored snapshot is byte-stable.
    @Test
    void headerOnlyRoundTripsEmptyAndByteStable() throws IOException {
        SaveSnapshot original = SaveSnapshot.headerOnly(header("QuickSave", 3));
        assertEquals(Map.of(), original.actorReputations());
        byte[] bytes = SaveFormat.serialize(original);
        SaveSnapshot restored = SaveFormat.deserialize(bytes);
        assertEquals(Map.of(), restored.actorReputations());
        assertEquals(original, restored);
        assertArrayEquals(bytes, SaveFormat.serialize(restored));
    }

    // Pin 3: a v2 body loads with empty reputations and intact
    // placed locks. Hand-built like SaveFormatTest's v1 case
    // (SaveFormatTest.java:287-295): serialize with empty
    // reputations, drop the last 4 bytes (the v4 player-reputation
    // int; the v3 zero count before it stays as unread trailing
    // bytes under a v2 read), stamp version 2. The stamp byte is
    // index 7: magic occupies 0-3 and writeInt(version) occupies
    // 4-7 big-endian, so the least significant byte at 7 carries
    // the version. If the parent wrote reputations before placed
    // locks instead of after, dropping the last bytes would cut
    // the lock record and this load would fail or lose the lock.
    @Test
    void v2BodyLoadsEmptyReputationsPlacedLocksIntact() throws IOException {
        byte[] v3 = SaveFormat.serialize(SaveSnapshot.builder(header("V2Body", 1))
                .placedLocks(List.of(lock()))
                .build());
        byte[] v2 = Arrays.copyOf(v3, v3.length - 4);
        v2[7] = 2;
        SaveSnapshot loaded = SaveFormat.deserialize(v2);
        assertEquals(Map.of(), loaded.actorReputations());
        assertEquals(List.of(lock()), loaded.placedLocks());
        assertEquals("V2Body", loaded.header().description());
    }

    // Pin 4: version gate. CURRENT is 5 post-parent (MIN stays 1;
    // batch-next10 slice 3 added the faction-rank tail), the
    // serialized version int ends in byte 5 at index 7
    // (writeInt(5) = 00 00 00 05 at bytes 4-7), and preamble
    // version 6 is too new, mirroring SaveFormatTest's gate.
    // Gate: // OpenMW apps/openmw/mwstate/statemanagerimp.cpp:462-466 @ f4bec41
    @Test
    void version6RejectedTooNewAndCurrentIs5() throws IOException {
        assertEquals(5, SaveFormat.CURRENT_FORMAT_VERSION);
        assertEquals(1, SaveFormat.MIN_FORMAT_VERSION);
        byte[] v5 = SaveFormat.serialize(SaveSnapshot.headerOnly(header("V5", 1)));
        assertEquals(5, v5[7]);

        SaveFormat.TooNewException newer = assertThrows(SaveFormat.TooNewException.class,
                () -> SaveFormat.deserialize(preambleBytes(6)));
        assertEquals(6, newer.version);
        assertTrue(newer.getMessage().contains("too new"));
    }

    // Pin 5: truncated v5 body (valid bytes minus the last byte)
    // throws IOException. Hand-computed: the final int written is
    // the v5 faction-rank count (default 0, 00 00 00 00); dropping
    // the last byte leaves 3 bytes for that readInt, which fails
    // with EOFException, an IOException, matching SaveFormatTest's
    // truncated style (SaveFormatTest.java:280).
    @Test
    void truncatedV3BodyThrowsIOException() throws IOException {
        byte[] bytes = SaveFormat.serialize(
                SaveSnapshot.builder(header("Truncated", 2))
                        .actorReputations(Map.of("npc_a", 55, "sul-matuul", 0))
                        .build());
        byte[] truncated = Arrays.copyOf(bytes, bytes.length - 1);
        assertThrows(IOException.class, () -> SaveFormat.deserialize(truncated));
    }

    // Null normalizes to empty, mirroring actorDispositions
    // (today SaveSnapshot.java:136 compact ctor): the Builder
    // setter stores null and build() passes it through, so the
    // post-parent compact ctor must turn it into Map.of().
    @Test
    void nullReputationsNormalizeToEmpty() throws IOException {
        SaveSnapshot built = SaveSnapshot.builder(header("NullReps", 1))
                .actorReputations(null)
                .build();
        assertEquals(Map.of(), built.actorReputations());
        assertEquals(Map.of(),
                SaveFormat.deserialize(SaveFormat.serialize(built)).actorReputations());
    }

    // Cloned from SaveFormatTest.java:297-308: magic + version int.
    private static byte[] preambleBytes(int version) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            DataOutputStream dos = new DataOutputStream(out);
            dos.write(SaveFormat.MAGIC);
            dos.writeInt(version);
            dos.flush();
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        return out.toByteArray();
    }
}

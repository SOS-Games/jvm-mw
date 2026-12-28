package io.github.jvmmw.save;

import io.github.jvmmw.esm.CellRef;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Batch AW W1: the v18 CSTA-remainder tail on {@link SaveSnapshot}
 * plus the pure apply rules in {@link CellStateRemainderSection}.
 * Absent/empty remainders must be a byte-identical no-op through
 * the AS-era disabled/lock sinks; pre-v18 bodies read empty.
 */
class CellStateRemainderSectionTest {

    private static SaveFormat.Header header(String name) {
        return SaveFormat.Header.builder().description(name).playerName(name).build();
    }

    private static CellRef ref(int frmr, String refId, float x, float y, float z) {
        CellRef ref = new CellRef();
        ref.frmr = frmr;
        ref.refId = refId;
        ref.startPos[0] = x;
        ref.startPos[1] = y;
        ref.startPos[2] = z;
        ref.pos[0] = x;
        ref.pos[1] = y;
        ref.pos[2] = z;
        return ref;
    }

    private static CellStateRemainders sample() {
        return new CellStateRemainders(
            List.of(
                new CellStateRemainders.DeletedRef("I:zeta", "7:taken_scroll:4.0:5.0:6.0",
                    7, 0, "taken_scroll", 4f, 5f, 6f, true, 1),
                new CellStateRemainders.DeletedRef("I:alpha", "11:gone_chest:1.0:-2.0:3.0",
                    11, 2, "gone_chest", 1f, -2f, 3f, false, 0)),
            List.of(new CellStateRemainders.SpawnedRef("I:crypt",
                "900:spawned_rat:1.0:2.0:3.0", 900, -1, "spawned_rat", 1f, 2f, 3f, 3)),
            List.of(
                new CellStateRemainders.MovedRef("I:some interior", "E:5,-2", 42, 3),
                new CellStateRemainders.MovedRef("I:some interior", "I:target vault", 43, -1)),
            List.of(
                new CellStateRemainders.CellScalars("I:vault",
                    true, -123.5f, true, 1, true, 7.5f, 1234,
                    true, -10f, -20f, 30f, 40f, true, 1.25f, true, 3.5f, -4.5f,
                    List.of(new CellStateRemainders.FogTexture(2, -3, new byte[] {1, 2, 3, 4}),
                        new CellStateRemainders.FogTexture(0, 0, new byte[0]))),
                new CellStateRemainders.CellScalars("E:-1,4",
                    false, 0f, false, 0, true, 0.5f, 9,
                    false, 0f, 0f, 0f, 0f, false, 0f, false, 0f, 0f, List.of())));
    }

    private static CellStateRemainders sortedSample() {
        CellStateRemainders s = sample();
        return new CellStateRemainders(
            List.of(s.deletedRefs().get(1), s.deletedRefs().get(0)),
            s.spawnedRefs(), s.movedRefs(),
            List.of(s.cells().get(1), s.cells().get(0)));
    }

    @Test
    void remainderRoundTripThroughSaveFormat() throws IOException {
        SaveSnapshot snapshot = SaveSnapshot.builder(header("Csta"))
            .cellRemainders(sample())
            .build();
        SaveSnapshot restored = SaveFormat.deserialize(SaveFormat.serialize(snapshot));
        assertEquals(sortedSample(), restored.cellRemainders());
        assertEquals(20, SaveFormat.CURRENT_FORMAT_VERSION);
        // Deterministic bytes: re-serialize of the restored snapshot matches.
        assertTrue(Arrays.equals(SaveFormat.serialize(snapshot),
            SaveFormat.serialize(restored)));
    }

    @Test
    void emptyRemaindersAreByteIdenticalNoOp() throws IOException {
        SaveSnapshot plain = SaveSnapshot.builder(header("Plain")).build();
        SaveSnapshot explicit = SaveSnapshot.builder(header("Plain"))
            .cellRemainders(CellStateRemainders.empty()).build();
        SaveSnapshot nulled = SaveSnapshot.builder(header("Plain"))
            .cellRemainders(null).build();
        assertEquals(CellStateRemainders.empty(), nulled.cellRemainders());
        byte[] a = SaveFormat.serialize(plain);
        assertTrue(Arrays.equals(a, SaveFormat.serialize(explicit)));
        assertTrue(Arrays.equals(a, SaveFormat.serialize(nulled)));
        assertEquals(CellStateRemainders.empty(),
            SaveFormat.deserialize(a).cellRemainders());
        // Empty v18+v19 tails are six zero counts after the v17 body
        // (four v18 counts + two v19 counts).
        byte[] v17 = Arrays.copyOf(a, a.length - 24);
        v17[7] = 17;
        assertEquals(CellStateRemainders.empty(),
            SaveFormat.deserialize(v17).cellRemainders());
    }

    @Test
    void v17BodyReadsEmptyRemainders() throws IOException {
        byte[] v18 = SaveFormat.serialize(SaveSnapshot.builder(header("Old"))
            .cellRemainders(sample()).build());
        byte[] v17 = Arrays.copyOf(v18, v18.length);
        v17[7] = 17;
        SaveSnapshot loaded = SaveFormat.deserialize(v17);
        assertEquals(CellStateRemainders.empty(), loaded.cellRemainders());
        assertEquals("Old", loaded.header().description());
    }

    @Test
    void truncatedRemainderTailThrows() throws IOException {
        byte[] bytes = SaveFormat.serialize(SaveSnapshot.builder(header("Trunc"))
            .cellRemainders(sample()).build());
        byte[] truncated = Arrays.copyOf(bytes, bytes.length - 1);
        assertThrows(IOException.class, () -> SaveFormat.deserialize(truncated));
    }

    @Test
    void withCellRemaindersCopiesAndNullReadsEmpty() {
        SaveSnapshot base = SaveSnapshot.builder(header("Copy")).merchants(List.of()).build();
        SaveSnapshot copy = base.withCellRemainders(sample());
        assertEquals(sample(), copy.cellRemainders());
        assertEquals(CellStateRemainders.empty(), base.cellRemainders());
        assertEquals(CellStateRemainders.empty(), copy.withCellRemainders(null).cellRemainders());
        // Other fields ride along untouched.
        assertEquals(base.header(), copy.header());
        assertEquals(base.merchants(), copy.merchants());
    }

    @Test
    void suppressionRulesMatchCellAndTakeKey() {
        CellStateRemainders r = sample();
        assertTrue(CellStateRemainderSection.shouldSuppress(r, "I:alpha",
            "11:gone_chest:1.0:-2.0:3.0"));
        assertFalse(CellStateRemainderSection.shouldSuppress(r, "I:zeta",
            "11:gone_chest:1.0:-2.0:3.0"));
        assertFalse(CellStateRemainderSection.shouldSuppress(r, "I:alpha", "11:other:0.0:0.0:0.0"));
        CellRef gone = ref(11, "gone_chest", 1f, -2f, 3f);
        assertTrue(CellStateRemainderSection.shouldSuppress(r, "I:alpha", gone));
        assertFalse(CellStateRemainderSection.shouldSuppress(r, "I:alpha", (CellRef) null));
        assertFalse(CellStateRemainderSection.shouldSuppress(null, "I:alpha", gone.takeKey()));
        assertFalse(CellStateRemainderSection.shouldSuppress(r, null, (String) null));
        assertFalse(CellStateRemainderSection.shouldSuppress(
            CellStateRemainders.empty(), "I:alpha", gone.takeKey()));
    }

    @Test
    void applySuppressionMarksDeletedOnlyInCell() {
        CellStateRemainders r = sample();
        CellRef gone = ref(11, "gone_chest", 1f, -2f, 3f);
        CellRef kept = ref(12, "kept_chest", 1f, -2f, 3f);
        int flipped = CellStateRemainderSection.applySuppression(r, "I:alpha",
            Arrays.asList(gone, kept, null));
        assertEquals(1, flipped);
        assertTrue(gone.deleted);
        assertFalse(kept.deleted);
        // Second pass flips nothing more; other cell never matches.
        assertEquals(0, CellStateRemainderSection.applySuppression(r, "I:alpha",
            List.of(gone, kept)));
        CellRef sameKeyOtherCell = ref(11, "gone_chest", 1f, -2f, 3f);
        assertEquals(0, CellStateRemainderSection.applySuppression(r, "I:zeta",
            List.of(sameKeyOtherCell)));
        assertFalse(sameKeyOtherCell.deleted);
        // Nulls are no-ops.
        assertEquals(0, CellStateRemainderSection.applySuppression(null, "I:alpha",
            List.of(kept)));
        assertEquals(0, CellStateRemainderSection.applySuppression(r, "I:alpha", null));
        assertEquals(0, CellStateRemainderSection.applySuppression(
            CellStateRemainders.empty(), "I:alpha", List.of(kept)));
        assertFalse(kept.deleted);
    }

    @Test
    void spawnedRulesEnumeratePerCell() {
        CellStateRemainders r = sample();
        assertTrue(CellStateRemainderSection.isSpawned(r, "I:crypt",
            "900:spawned_rat:1.0:2.0:3.0"));
        assertFalse(CellStateRemainderSection.isSpawned(r, "I:alpha",
            "900:spawned_rat:1.0:2.0:3.0"));
        assertEquals(1, CellStateRemainderSection.spawnedFor(r, "I:crypt").size());
        assertEquals("spawned_rat",
            CellStateRemainderSection.spawnedFor(r, "I:crypt").get(0).refId());
        assertTrue(CellStateRemainderSection.spawnedFor(r, "I:nowhere").isEmpty());
        assertTrue(CellStateRemainderSection.spawnedFor(null, "I:crypt").isEmpty());
        assertFalse(CellStateRemainderSection.isSpawned(null, "I:crypt", "x"));
    }

    @Test
    void movedRulesRetargetAndSuppressInSource() {
        CellStateRemainders r = sample();
        assertEquals(Optional.of("E:5,-2"),
            CellStateRemainderSection.movedTarget(r, "I:some interior", 42, 3));
        assertEquals(Optional.of("I:target vault"),
            CellStateRemainderSection.movedTarget(r, "I:some interior", 43, -1));
        assertTrue(CellStateRemainderSection.movedTarget(r, "I:some interior", 42, -1).isEmpty());
        assertTrue(CellStateRemainderSection.movedTarget(null, "I:some interior", 42, 3).isEmpty());
        assertEquals(1, CellStateRemainderSection.movedInto(r, "E:5,-2").size());
        assertEquals(42, CellStateRemainderSection.movedInto(r, "E:5,-2").get(0).refIndex());
        assertTrue(CellStateRemainderSection.movedInto(r, "I:nowhere").isEmpty());
        assertTrue(CellStateRemainderSection.movedInto(null, "E:5,-2").isEmpty());

        CellRef wanderer = ref(42, "wanderer", 0f, 0f, 0f);
        CellRef stayer = ref(44, "stayer", 0f, 0f, 0f);
        assertEquals(Optional.of("E:5,-2"),
            CellStateRemainderSection.movedTargetForRef(r, "I:some interior", wanderer));
        int flipped = CellStateRemainderSection.applyMovedSuppression(r,
            "I:some interior", List.of(wanderer, stayer));
        assertEquals(1, flipped);
        assertTrue(wanderer.deleted);
        assertFalse(stayer.deleted);
        // Target cell does not suppress its incoming refs.
        CellRef incoming = ref(42, "wanderer", 0f, 0f, 0f);
        assertEquals(0, CellStateRemainderSection.applyMovedSuppression(r, "E:5,-2",
            List.of(incoming)));
        assertEquals(0, CellStateRemainderSection.applyMovedSuppression(null,
            "I:some interior", List.of(stayer)));
        assertFalse(stayer.deleted);
    }

    @Test
    void scalarsForReturnsStoredOrEmpty() {
        CellStateRemainders r = sample();
        Optional<CellStateRemainders.CellScalars> vault =
            CellStateRemainderSection.scalarsFor(r, "I:vault");
        assertTrue(vault.isPresent());
        assertTrue(vault.get().hasWaterLevel());
        assertEquals(-123.5f, vault.get().waterLevel());
        assertTrue(vault.get().hasRespawn());
        assertEquals(1234, vault.get().respawnDay());
        assertEquals(2, vault.get().fogTextures().size());
        Optional<CellStateRemainders.CellScalars> ext =
            CellStateRemainderSection.scalarsFor(r, "E:-1,4");
        assertTrue(ext.isPresent());
        assertFalse(ext.get().hasWaterLevel());
        assertTrue(ext.get().hasRespawn());
        assertTrue(CellStateRemainderSection.scalarsFor(r, "I:absent").isEmpty());
        assertTrue(CellStateRemainderSection.scalarsFor(null, "I:vault").isEmpty());
        assertTrue(CellStateRemainderSection.scalarsFor(r, null).isEmpty());
    }

    @Test
    void snapshotWithoutRemaindersLeavesAsSinksUntouched() throws IOException {
        // AS-era surface on a snapshot with absent remainders: the
        // disabled/lock sections round-trip exactly as before.
        var disabled = List.of(new PlacedEnabledByCellSection.PlacedEnabledByCell(
            "I:vault", "9:chest_1:4.0:5.0:6.0"));
        var locks = List.of(new PlacedLockByCellSection.PlacedLockByCell(
            "I:vault", "9:chest_1:4.0:5.0:6.0", 7, true, "", "", -1));
        SaveSnapshot snapshot = SaveSnapshot.builder(header("AsEra"))
            .placedEnabledByCell(disabled)
            .placedLocksByCell(locks)
            .build();
        assertEquals(CellStateRemainders.empty(), snapshot.cellRemainders());
        SaveSnapshot restored = SaveFormat.deserialize(SaveFormat.serialize(snapshot));
        assertEquals(disabled, restored.placedEnabledByCell());
        assertEquals(locks, restored.placedLocksByCell());
        assertEquals(CellStateRemainders.empty(), restored.cellRemainders());
        CellRef chest = ref(9, "chest_1", 4f, 5f, 6f);
        assertEquals(0, CellStateRemainderSection.applySuppression(
            restored.cellRemainders(), "I:vault", List.of(chest)));
        assertFalse(chest.deleted);
    }
}

package io.github.jvmmw.save;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Batch BB W1: spawned-ref scene-body synthesis in
 * {@link SpawnedRefBodies}. Happy path carries the tag pose
 * verbatim (startPose == pos, so the synthesized takeKey reproduces
 * the tag key), rot/scale keep the upstream blank() defaults the
 * tag never persisted, unknown refIds skip fail-open, and
 * null/absent input synthesizes nothing.
 */
class SpawnedRefBodiesTest {

    private static CellStateRemainders.SpawnedRef rat() {
        return new CellStateRemainders.SpawnedRef("I:crypt",
            "900:spawned_rat:1.0:2.0:3.0", 900, -1, "spawned_rat", 1f, 2f, 3f, 3);
    }

    @Test
    void happyPathSynthesizesVerbatimPoseWithBlankDefaults() {
        Optional<SpawnedRefBodies.Synthesized> body =
            SpawnedRefBodies.synthesize(rat(), key -> key.equals("spawned_rat"));
        assertTrue(body.isPresent());
        assertEquals(-1, body.get().refContentFile());
        var ref = body.get().ref();
        assertEquals(900, ref.frmr);
        assertEquals("spawned_rat", ref.refId);
        assertEquals(1f, ref.pos[0]);
        assertEquals(2f, ref.pos[1]);
        assertEquals(3f, ref.pos[2]);
        assertEquals(1f, ref.startPos[0]);
        assertEquals(2f, ref.startPos[1]);
        assertEquals(3f, ref.startPos[2]);
        assertEquals(0f, ref.rot[0]);
        assertEquals(0f, ref.rot[1]);
        assertEquals(0f, ref.rot[2]);
        assertEquals(0f, ref.startRot[0]);
        assertEquals(1f, ref.scale);
        assertEquals(3, ref.count);
        assertFalse(ref.deleted);
        assertTrue(ref.enabled);
        // Start-pose keying reproduces the persisted tag key.
        assertEquals("900:spawned_rat:1.0:2.0:3.0", ref.takeKey());
        assertEquals(rat().takeKey(), ref.takeKey());
    }

    @Test
    void presenceInResolvesLowercasedAgainstRecordMaps() {
        var predicate = SpawnedRefBodies.presenceIn(
            Map.of(), Map.of("spawned_rat", new Object()), Map.of());
        var mixedCase = new CellStateRemainders.SpawnedRef("I:crypt",
            "901:Spawned_Rat:4.0:5.0:6.0", 901, -1, "Spawned_Rat", 4f, 5f, 6f, 1);
        assertTrue(SpawnedRefBodies.synthesize(mixedCase, predicate).isPresent());
        // Null maps read as absent on every side.
        var none = SpawnedRefBodies.presenceIn(null, null, null);
        assertTrue(SpawnedRefBodies.synthesize(rat(), none).isEmpty());
    }

    @Test
    void presenceInFourMapResolvesLevcOnlyIds() {
        // Slice C: a spawned CreatureLevList ref resolves only
        // through the levc map (upstream typed store,
        // cellstore.cpp:233-236; place() routes LEVC to placeLevc).
        var levcOnly = new CellStateRemainders.SpawnedRef("I:crypt",
            "910:ex_bittercoast_lev+0:1.0:2.0:3.0", 910, -1, "ex_bittercoast_lev+0",
            1f, 2f, 3f, 1);
        var threeMap = SpawnedRefBodies.presenceIn(Map.of(), Map.of(), Map.of());
        assertTrue(SpawnedRefBodies.synthesize(levcOnly, threeMap).isEmpty());
        var fourMap = SpawnedRefBodies.presenceIn(Map.of(), Map.of(), Map.of(),
            Map.of("ex_bittercoast_lev+0", new Object()));
        assertTrue(SpawnedRefBodies.synthesize(levcOnly, fourMap).isPresent());
        // A null levc map reads exactly as the three-map form, and
        // an id in no map still skips.
        var nullLevc = SpawnedRefBodies.presenceIn(null, null, null, null);
        assertTrue(SpawnedRefBodies.synthesize(rat(), nullLevc).isEmpty());
        assertTrue(SpawnedRefBodies.synthesize(levcOnly,
            SpawnedRefBodies.presenceIn(Map.of(), Map.of(), Map.of(), Map.of())).isEmpty());
    }

    @Test
    void unknownRefIdSkipsAndCounts() {
        var spawned = List.of(rat(),
            new CellStateRemainders.SpawnedRef("I:crypt",
                "902:missing_id:7.0:8.0:9.0", 902, -1, "missing_id", 7f, 8f, 9f, 1));
        SpawnedRefBodies.Synthesis synthesis = SpawnedRefBodies.synthesizeAll(
            spawned, key -> key.equals("spawned_rat"));
        assertEquals(1, synthesis.refs().size());
        assertEquals("spawned_rat", synthesis.refs().get(0).ref().refId);
        assertEquals(1, synthesis.skipped());
    }

    @Test
    void malformedTagsSkipFailOpen() {
        var predicate = (java.util.function.Predicate<String>) key -> true;
        // Not a spawned ref: a content-file ref never synthesizes here.
        var placed = new CellStateRemainders.SpawnedRef("I:crypt",
            "903:placed_rat:1.0:2.0:3.0", 903, 0, "placed_rat", 1f, 2f, 3f, 1);
        assertTrue(SpawnedRefBodies.synthesize(placed, predicate).isEmpty());
        var emptyId = new CellStateRemainders.SpawnedRef("I:crypt",
            "904::1.0:2.0:3.0", 904, -1, "", 1f, 2f, 3f, 1);
        assertTrue(SpawnedRefBodies.synthesize(emptyId, predicate).isEmpty());
        assertTrue(SpawnedRefBodies.synthesize(rat(), null).isEmpty());
        SpawnedRefBodies.Synthesis synthesis =
            SpawnedRefBodies.synthesizeAll(java.util.Arrays.asList(rat(), null), predicate);
        assertEquals(1, synthesis.refs().size());
        assertEquals(1, synthesis.skipped());
    }

    @Test
    void absentInputSynthesizesNothing() {
        var predicate = (java.util.function.Predicate<String>) key -> true;
        assertTrue(SpawnedRefBodies.synthesize(null, predicate).isEmpty());
        SpawnedRefBodies.Synthesis fromNull = SpawnedRefBodies.synthesizeAll(null, predicate);
        assertTrue(fromNull.refs().isEmpty());
        assertEquals(0, fromNull.skipped());
        SpawnedRefBodies.Synthesis fromEmpty = SpawnedRefBodies.synthesizeAll(List.of(), predicate);
        assertTrue(fromEmpty.refs().isEmpty());
        assertEquals(0, fromEmpty.skipped());
        assertTrue(SpawnedRefBodies.synthesizeForCell(null, "I:crypt", predicate).refs().isEmpty());
        assertTrue(SpawnedRefBodies.synthesizeForCell(
            CellStateRemainders.empty(), "I:crypt", predicate).refs().isEmpty());
    }

    @Test
    void synthesizeForCellScopesToCellKey() {
        var remainders = new CellStateRemainders(List.of(), List.of(rat(),
            new CellStateRemainders.SpawnedRef("I:vault",
                "905:vault_gem:0.0:0.0:0.0", 905, -1, "vault_gem", 0f, 0f, 0f, 1)),
            List.of(), List.of());
        SpawnedRefBodies.Synthesis synthesis =
            SpawnedRefBodies.synthesizeForCell(remainders, "I:crypt", key -> true);
        assertEquals(1, synthesis.refs().size());
        assertEquals("spawned_rat", synthesis.refs().get(0).ref().refId);
        assertEquals(0, synthesis.skipped());
    }
}

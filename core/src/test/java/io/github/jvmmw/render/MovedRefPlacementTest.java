package io.github.jvmmw.render;

import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.save.CellStateRemainders;
import io.github.jvmmw.save.MovedRefBodies;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Slice C: moved-ref placement join at cell load
 * ({@link CellSceneBuilder#appendMovedRefsTo}) and per-load CSTA
 * suppression ({@link CellSceneBuilder#applyCstaSuppressionTo}).
 * GL-free state assertions over a bare {@link EsmFile.LoadedCell}:
 * a retained moved body appends at its effective pose, an
 * ESM-resolved tag appends at the ESM placement, and self-move,
 * deleted-body, unresolved, unresolvable, duplicate, and
 * exterior-uncovered descriptors append nothing. Suppression
 * flips exactly the deleted and moved-out refs of the loaded cell
 * and is idempotent. GL step routing remains owed to a GL harness.
 */
class MovedRefPlacementTest {

    private static final Predicate<String> ALL = key -> true;
    private static final MovedRefBodies.EsmResolver NO_ESM =
        (sourceCellKey, refIndex, refContentFile) -> Optional.empty();

    private static EsmFile.LoadedCell interiorCell() {
        EsmFile.LoadedCell cell = new EsmFile.LoadedCell();
        cell.name = "crypt";
        cell.interior = true;
        return cell;
    }

    private static float gridCenter(int g) {
        return (g + 0.5f) * 8192f;
    }

    private static EsmFile.GridTile tile(int gx, int gy, boolean far, int refStart, int refs) {
        EsmFile.GridTile tile = new EsmFile.GridTile();
        tile.gridX = gx;
        tile.gridY = gy;
        tile.far = far;
        tile.refStart = refStart;
        tile.refs = refs;
        return tile;
    }

    private static CellRef placedRef(int frmr, String refId, float x, float y, float z) {
        CellRef ref = new CellRef();
        ref.frmr = frmr;
        ref.refId = refId;
        ref.pos[0] = x;
        ref.pos[1] = y;
        ref.pos[2] = z;
        ref.startPos[0] = x;
        ref.startPos[1] = y;
        ref.startPos[2] = z;
        return ref;
    }

    private static EsmFile.LoadedCell exteriorCell() {
        EsmFile.LoadedCell cell = new EsmFile.LoadedCell();
        cell.interior = false;
        cell.gridX = 3;
        cell.gridY = -2;
        cell.tiles.add(tile(2, -2, false, 0, 1));
        cell.tiles.add(tile(3, -2, false, 1, 1));
        cell.tiles.add(tile(4, -2, true, 2, 1));
        cell.refs.add(placedRef(1, "neighbor_stat", gridCenter(2), gridCenter(-2), 0f));
        cell.refs.add(placedRef(2, "center_stat", gridCenter(3), gridCenter(-2), 0f));
        cell.refs.add(placedRef(3, "far_stat", gridCenter(4), gridCenter(-2), 0f));
        return cell;
    }

    /** Tag from I:vault (42, content 0) plus its retained changed body in the source cell. */
    private static CellStateRemainders withMovedBody(float x, float y, float z, float scale, int count) {
        var tag = new CellStateRemainders.MovedRef("I:vault", "I:crypt", 42, 0);
        var body = new CellStateRemainders.MovedBody("I:vault", "I:crypt", 42, 0,
            "moved_stat", "42:moved_stat:1.0:2.0:3.0",
            x, y, z, 0.1f, 0.2f, 0.3f, scale, count);
        return new CellStateRemainders(List.of(), List.of(), List.of(tag), List.of(), List.of(body));
    }

    private static CellStateRemainders withMovedTagOnly() {
        var tag = new CellStateRemainders.MovedRef("I:vault", "I:crypt", 42, 0);
        return new CellStateRemainders(List.of(), List.of(), List.of(tag), List.of());
    }

    @Test
    void interiorAppendsRetainedMovedBodyAtEffectivePose() {
        EsmFile.LoadedCell cell = interiorCell();

        int appended = CellSceneBuilder.appendMovedRefsTo(
            cell, withMovedBody(7f, 8f, 9f, 1.5f, 4), "I:crypt", ALL, NO_ESM);

        assertEquals(1, appended);
        assertEquals(1, cell.refs.size());
        CellRef placed = cell.refs.get(0);
        assertEquals(42, placed.frmr);
        assertEquals("moved_stat", placed.refId);
        assertEquals(7f, placed.pos[0]);
        assertEquals(7f, placed.startPos[0]);
        assertEquals(8f, placed.startPos[1]);
        assertEquals(9f, placed.pos[2]);
        assertEquals(0.1f, placed.rot[0]);
        assertEquals(1.5f, placed.scale);
        assertEquals(4, placed.count);
        assertFalse(placed.deleted);
        assertTrue(CellSceneBuilder.shouldPlace(placed));
    }

    @Test
    void esmResolvedTagAppendsAtEsmPlacement() {
        EsmFile.LoadedCell cell = interiorCell();
        MovedRefBodies.EsmResolver resolver = (sourceCellKey, refIndex, refContentFile) -> {
            assertEquals("I:vault", sourceCellKey);
            assertEquals(42, refIndex);
            assertEquals(0, refContentFile);
            return Optional.of(new MovedRefBodies.EsmPlacement(
                "esm_stat", 11f, 12f, 13f, 0f, 0f, 0.4f, 1f, 2));
        };

        int appended = CellSceneBuilder.appendMovedRefsTo(
            cell, withMovedTagOnly(), "I:crypt", ALL, resolver);

        assertEquals(1, appended);
        CellRef placed = cell.refs.get(0);
        assertEquals(42, placed.frmr);
        assertEquals("esm_stat", placed.refId);
        assertEquals("42:esm_stat:11.0:12.0:13.0", placed.takeKey());
        assertEquals(0.4f, placed.rot[2]);
        assertEquals(2, placed.count);
    }

    @Test
    void unresolvedSelfMoveAndDeletedAppendNothing() {
        // Tag only, resolver miss: still ESM-owed, never placed.
        EsmFile.LoadedCell cell = interiorCell();
        assertEquals(0, CellSceneBuilder.appendMovedRefsTo(
            cell, withMovedTagOnly(), "I:crypt", ALL, NO_ESM));
        assertEquals(0, CellSceneBuilder.appendMovedRefsTo(
            cell, withMovedTagOnly(), "I:crypt", ALL, null));
        assertTrue(cell.refs.isEmpty());

        // Self-move: upstream ignores the tag (cellstore.cpp:1123-1128).
        var selfTag = new CellStateRemainders.MovedRef("I:crypt", "I:crypt", 42, 0);
        var selfBody = new CellStateRemainders.MovedBody("I:crypt", "I:crypt", 42, 0,
            "moved_stat", "42:moved_stat:1.0:2.0:3.0", 7f, 8f, 9f, 0f, 0f, 0f, 1f, 1);
        var selfRemainders = new CellStateRemainders(
            List.of(), List.of(), List.of(selfTag), List.of(), List.of(selfBody));
        assertEquals(0, CellSceneBuilder.appendMovedRefsTo(
            cell, selfRemainders, "I:crypt", ALL, NO_ESM));
        assertTrue(cell.refs.isEmpty());

        // Deleted retained body wins over the tag: never appears.
        var deleted = new CellStateRemainders.DeletedRef("I:vault",
            "42:moved_stat:1.0:2.0:3.0", 42, 0, "moved_stat", 1f, 2f, 3f, true, 0);
        var deletedRemainders = new CellStateRemainders(
            List.of(deleted), List.of(),
            List.of(new CellStateRemainders.MovedRef("I:vault", "I:crypt", 42, 0)), List.of());
        assertEquals(0, CellSceneBuilder.appendMovedRefsTo(
            cell, deletedRemainders, "I:crypt", ALL, NO_ESM));
        assertTrue(cell.refs.isEmpty());
    }

    @Test
    void unresolvableRefIdAndOtherCellTagsAppendNothing() {
        EsmFile.LoadedCell cell = interiorCell();
        assertEquals(0, CellSceneBuilder.appendMovedRefsTo(
            cell, withMovedBody(7f, 8f, 9f, 1f, 1), "I:crypt", key -> false, NO_ESM));
        assertTrue(cell.refs.isEmpty());
        // Tags pointing at another target never enumerate here.
        assertEquals(0, CellSceneBuilder.appendMovedRefsTo(
            cell, withMovedBody(7f, 8f, 9f, 1f, 1), "I:vault", ALL, NO_ESM));
        assertTrue(cell.refs.isEmpty());
    }

    @Test
    void absentInputsLeaveRefsByteIdentical() {
        EsmFile.LoadedCell cell = interiorCell();
        CellRef existing = placedRef(7, "kept_stat", 0f, 0f, 0f);
        cell.refs.add(existing);

        assertEquals(0, CellSceneBuilder.appendMovedRefsTo(
            cell, null, "I:crypt", ALL, NO_ESM));
        assertEquals(0, CellSceneBuilder.appendMovedRefsTo(
            cell, withMovedTagOnly(), "I:crypt", null, NO_ESM));
        assertEquals(0, CellSceneBuilder.appendMovedRefsTo(
            null, withMovedTagOnly(), "I:crypt", ALL, NO_ESM));
        assertEquals(0, CellSceneBuilder.appendMovedRefsTo(
            cell, CellStateRemainders.empty(), "I:crypt", ALL, NO_ESM));

        assertEquals(1, cell.refs.size());
        assertSame(existing, cell.refs.get(0));
    }

    @Test
    void exteriorCoveredAppendsOwnedUncoveredSkips() {
        EsmFile.LoadedCell cell = exteriorCell();
        var tag = new CellStateRemainders.MovedRef("E:2,-2", "E:3,-2", 42, 0);
        var covered = new CellStateRemainders.MovedBody("E:2,-2", "E:3,-2", 42, 0,
            "moved_stat", "42:moved_stat:0.0:0.0:0.0",
            gridCenter(3), gridCenter(-2), 50f, 0f, 0f, 0f, 1f, 1);
        var remainders = new CellStateRemainders(
            List.of(), List.of(), List.of(tag), List.of(), List.of(covered));

        assertEquals(1, CellSceneBuilder.appendMovedRefsTo(
            cell, remainders, "E:3,-2", ALL, NO_ESM));
        CellRef placed = cell.refs.get(3);
        assertSame(cell.tiles.get(1), cell.ownerTileForAppendedRef(placed));
        assertTrue(cell.refActiveMask()[3]);

        // Same tag, pose outside every loaded tile: fail-open absent,
        // mirroring the spawned gate (no building-root parenting).
        EsmFile.LoadedCell uncovered = exteriorCell();
        var outside = new CellStateRemainders.MovedBody("E:2,-2", "E:3,-2", 42, 0,
            "moved_stat", "42:moved_stat:0.0:0.0:0.0",
            gridCenter(10), gridCenter(10), 50f, 0f, 0f, 0f, 1f, 1);
        var outsideRemainders = new CellStateRemainders(
            List.of(), List.of(), List.of(tag), List.of(), List.of(outside));
        List<CellRef> before = List.copyOf(uncovered.refs);
        assertEquals(0, CellSceneBuilder.appendMovedRefsTo(
            uncovered, outsideRemainders, "E:3,-2", ALL, NO_ESM));
        assertEquals(before, uncovered.refs);
    }

    @Test
    void reappendIsIdempotent() {
        EsmFile.LoadedCell cell = interiorCell();
        var remainders = withMovedBody(7f, 8f, 9f, 1f, 1);

        assertEquals(1, CellSceneBuilder.appendMovedRefsTo(
            cell, remainders, "I:crypt", ALL, NO_ESM));
        assertEquals(0, CellSceneBuilder.appendMovedRefsTo(
            cell, remainders, "I:crypt", ALL, NO_ESM));
        assertEquals(1, cell.refs.size());
    }

    @Test
    void suppressionFlipsDeletedAndMovedOutOnly() {
        EsmFile.LoadedCell cell = interiorCell();
        CellRef gone = placedRef(5, "gone_stat", 1f, 2f, 3f);
        CellRef movedOut = placedRef(6, "moved_stat", 4f, 5f, 6f);
        CellRef kept = placedRef(7, "kept_stat", 7f, 8f, 9f);
        cell.refs.add(gone);
        cell.refs.add(movedOut);
        cell.refs.add(kept);

        var deleted = new CellStateRemainders.DeletedRef("I:crypt",
            gone.takeKey(), 5, 0, "gone_stat", 1f, 2f, 3f, true, 0);
        // Same takeKey in another cell must not suppress here.
        var otherCellDeleted = new CellStateRemainders.DeletedRef("I:vault",
            kept.takeKey(), 7, 0, "kept_stat", 7f, 8f, 9f, true, 0);
        var movedTag = new CellStateRemainders.MovedRef("I:crypt", "I:vault", 6, 0);
        var remainders = new CellStateRemainders(
            List.of(deleted, otherCellDeleted), List.of(), List.of(movedTag), List.of());

        assertEquals(2, CellSceneBuilder.applyCstaSuppressionTo(cell, remainders, "I:crypt"));
        assertTrue(gone.deleted);
        assertTrue(movedOut.deleted);
        assertFalse(kept.deleted);
        assertFalse(CellSceneBuilder.shouldPlace(gone));
        assertFalse(CellSceneBuilder.shouldPlace(movedOut));
        assertTrue(CellSceneBuilder.shouldPlace(kept));

        // Idempotent: a second pass (e.g. beside snapshot-apply
        // seeding) recounts nothing.
        assertEquals(0, CellSceneBuilder.applyCstaSuppressionTo(cell, remainders, "I:crypt"));
    }

    @Test
    void suppressionAbsentInputsFlipNothing() {
        EsmFile.LoadedCell cell = interiorCell();
        CellRef kept = placedRef(7, "kept_stat", 7f, 8f, 9f);
        cell.refs.add(kept);

        assertEquals(0, CellSceneBuilder.applyCstaSuppressionTo(cell, null, "I:crypt"));
        assertEquals(0, CellSceneBuilder.applyCstaSuppressionTo(
            cell, CellStateRemainders.empty(), "I:crypt"));
        assertEquals(0, CellSceneBuilder.applyCstaSuppressionTo(null,
            CellStateRemainders.empty(), "I:crypt"));
        assertFalse(kept.deleted);
    }
}

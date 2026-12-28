package io.github.jvmmw.render;

import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.save.CellStateRemainders;
import io.github.jvmmw.save.SpawnedRefBodies;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Batch BF W1: spawned-ref placement join at cell load
 * ({@link CellSceneBuilder#appendSpawnedRefsTo}). GL-free state
 * assertions over a bare {@link EsmFile.LoadedCell}: the synthesized
 * ref lands in the placed list ({@code cell.refs}, consumed by the
 * {@code step()} stage-1 loop) for an interior cell, carries its
 * tag pose/scale and passes the {@code place()} gate predicate
 * ({@link CellSceneBuilder#shouldPlace}); absent remainders/resolver
 * leave the list byte-identical; an unresolved refId skips; a
 * deleted-referenced duplicate (same DATA-pose tag identity, AW
 * semantics) never appends, POS_ override included. Batch BH W1:
 * exterior appends whose start grid a loaded tile covers join the
 * placed list past the tile-owned ranges, parent by that owner
 * tile (active owners read active in {@code refActiveMask}; far
 * owners keep the inactive far reading and route far in
 * {@code step}), while uncovered exterior refs (outside the built
 * grid, or a tile-less exterior cell) append nothing. GL step
 * routing itself remains owed to a GL harness.
 */
class SpawnedRefPlacementTest {

    private static final Predicate<String> ALL = key -> true;

    private static EsmFile.LoadedCell interiorCell() {
        EsmFile.LoadedCell cell = new EsmFile.LoadedCell();
        cell.name = "crypt";
        cell.interior = true;
        return cell;
    }

    private static CellStateRemainders.SpawnedRef rat() {
        return new CellStateRemainders.SpawnedRef("I:crypt",
            "900:spawned_rat:1.0:2.0:3.0", 900, -1, "spawned_rat", 1f, 2f, 3f, 3);
    }

    private static CellStateRemainders withSpawned(CellStateRemainders.SpawnedRef... spawned) {
        return new CellStateRemainders(List.of(), List.of(spawned), List.of(), List.of());
    }

    /** Center coordinate for grid index {@code gx} on either axis (8192-unit cells, LandRecord.CELL_SIZE). */
    private static float gridCenterX(int gx) {
        return (gx + 0.5f) * 8192f;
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

    private static CellRef ownedRef(String refId, float x, float y) {
        CellRef ref = new CellRef();
        ref.refId = refId;
        ref.pos[0] = x;
        ref.pos[1] = y;
        ref.startPos[0] = x;
        ref.startPos[1] = y;
        return ref;
    }

    /**
     * Exterior center (3,-2) with tiles in build order partitioning
     * refs[0,3): active (2,-2), active center (3,-2), far (4,-2).
     */
    private static EsmFile.LoadedCell exteriorCell() {
        EsmFile.LoadedCell cell = new EsmFile.LoadedCell();
        cell.interior = false;
        cell.gridX = 3;
        cell.gridY = -2;
        cell.tiles.add(tile(2, -2, false, 0, 1));
        cell.tiles.add(tile(3, -2, false, 1, 1));
        cell.tiles.add(tile(4, -2, true, 2, 1));
        cell.refs.add(ownedRef("neighbor_stat", gridCenterX(2), gridCenterX(-2)));
        cell.refs.add(ownedRef("center_stat", gridCenterX(3), gridCenterX(-2)));
        cell.refs.add(ownedRef("far_stat", gridCenterX(4), gridCenterX(-2)));
        return cell;
    }

    private static CellStateRemainders.SpawnedRef spawnedAt(String refId, int frmr,
                                                           float x, float y, float z) {
        return new CellStateRemainders.SpawnedRef("E:3,-2",
            frmr + ":" + refId + ":" + x + ":" + y + ":" + z, frmr, -1, refId, x, y, z, 1);
    }

    @Test
    void interiorAppendsSynthesizedRefToPlacedList() {
        EsmFile.LoadedCell cell = interiorCell();
        CellRef existing = new CellRef();
        existing.frmr = 7;
        existing.refId = "furn_de_r_table_01";
        existing.pos[0] = 10f;
        cell.refs.add(existing);

        int appended = CellSceneBuilder.appendSpawnedRefsTo(cell, withSpawned(rat()), "I:crypt", ALL);

        assertEquals(1, appended);
        assertEquals(2, cell.refs.size());
        assertSame(existing, cell.refs.get(0));
        CellRef placed = cell.refs.get(1);
        assertEquals(900, placed.frmr);
        assertEquals("spawned_rat", placed.refId);
        assertEquals(1f, placed.pos[0]);
        assertEquals(2f, placed.pos[1]);
        assertEquals(3f, placed.pos[2]);
        assertEquals(1f, placed.startPos[0]);
        assertEquals(1f, placed.scale);
        assertEquals(3, placed.count);
        assertFalse(placed.deleted);
        // The place() gate admits it, and interior refs read active.
        assertTrue(CellSceneBuilder.shouldPlace(placed));
        assertTrue(cell.refActiveMask()[1]);
        // No POS_ override: synthesized key reproduces the tag key.
        assertEquals("900:spawned_rat:1.0:2.0:3.0", placed.takeKey());
    }

    @Test
    void wideTagRotAndScaleReachPlacedRef() {
        EsmFile.LoadedCell cell = interiorCell();
        var tag = new CellStateRemainders.SpawnedRef("I:crypt",
            "901:spawned_rat:4.0:5.0:6.0", 901, -1, "spawned_rat",
            4f, 5f, 6f, 0.1f, 0.2f, 0.3f, 1.5f, 1);

        assertEquals(1, CellSceneBuilder.appendSpawnedRefsTo(cell, withSpawned(tag), "I:crypt", ALL));
        CellRef placed = cell.refs.get(0);
        assertEquals(0.1f, placed.rot[0]);
        assertEquals(0.2f, placed.rot[1]);
        assertEquals(0.3f, placed.rot[2]);
        assertEquals(1.5f, placed.scale);
        assertTrue(CellSceneBuilder.shouldPlace(placed));
    }

    @Test
    void presenceInResolverOverCellMapsGatesAppend() {
        EsmFile.LoadedCell cell = interiorCell();
        cell.objects = Map.of();
        cell.npcs = Map.of("spawned_rat", new io.github.jvmmw.esm.EsmNpc());
        cell.creatures = Map.of();
        Predicate<String> resolvable =
            SpawnedRefBodies.presenceIn(cell.objects, cell.npcs, cell.creatures);

        assertEquals(1, CellSceneBuilder.appendSpawnedRefsTo(cell, withSpawned(rat()), "I:crypt", resolvable));
        assertEquals(1, cell.refs.size());
    }

    @Test
    void absentRemaindersOrResolverLeaveRefsByteIdentical() {
        EsmFile.LoadedCell cell = interiorCell();
        CellRef existing = new CellRef();
        existing.refId = "furn_de_r_table_01";
        cell.refs.add(existing);
        List<CellRef> before = List.copyOf(cell.refs);

        assertEquals(0, CellSceneBuilder.appendSpawnedRefsTo(cell, null, "I:crypt", ALL));
        assertEquals(0, CellSceneBuilder.appendSpawnedRefsTo(cell, withSpawned(rat()), "I:crypt", null));
        assertEquals(0, CellSceneBuilder.appendSpawnedRefsTo(
            cell, CellStateRemainders.empty(), "I:crypt", ALL));
        assertEquals(0, CellSceneBuilder.appendSpawnedRefsTo(null, withSpawned(rat()), "I:crypt", ALL));

        assertEquals(before, cell.refs);
        assertSame(existing, cell.refs.get(0));
    }

    @Test
    void unresolvedRefIdSkipped() {
        EsmFile.LoadedCell cell = interiorCell();

        int appended = CellSceneBuilder.appendSpawnedRefsTo(
            cell, withSpawned(rat()), "I:crypt", key -> false);

        assertEquals(0, appended);
        assertTrue(cell.refs.isEmpty());
    }

    @Test
    void otherCellTagsIgnored() {
        EsmFile.LoadedCell cell = interiorCell();
        var vaultRat = new CellStateRemainders.SpawnedRef("I:vault",
            "905:vault_rat:0.0:0.0:0.0", 905, -1, "vault_rat", 0f, 0f, 0f, 1);

        assertEquals(0, CellSceneBuilder.appendSpawnedRefsTo(cell, withSpawned(vaultRat), "I:crypt", ALL));
        assertTrue(cell.refs.isEmpty());
    }

    @Test
    void deletedReferencedDuplicateExcluded() {
        EsmFile.LoadedCell cell = interiorCell();
        var deleted = new CellStateRemainders.DeletedRef("I:crypt",
            "900:spawned_rat:1.0:2.0:3.0", 900, -1, "spawned_rat", 1f, 2f, 3f, true, 0);
        var remainders = new CellStateRemainders(
            List.of(deleted), List.of(rat()), List.of(), List.of());

        assertEquals(0, CellSceneBuilder.appendSpawnedRefsTo(cell, remainders, "I:crypt", ALL));
        assertTrue(cell.refs.isEmpty());
    }

    @Test
    void deletedDuplicateExcludedUnderPosOverride() {
        // Tag takeKey stays the DATA pose; the effective (POS_) pose
        // differs. Tag-identity exclusion must still hold even though
        // the synthesized ref's start-pose key moves off the tag key.
        EsmFile.LoadedCell cell = interiorCell();
        var movedTag = new CellStateRemainders.SpawnedRef("I:crypt",
            "900:spawned_rat:1.0:2.0:3.0", 900, -1, "spawned_rat",
            9f, 9f, 9f, 0f, 0f, 0.5f, 1f, 1);
        var deleted = new CellStateRemainders.DeletedRef("I:crypt",
            "900:spawned_rat:1.0:2.0:3.0", 900, -1, "spawned_rat", 1f, 2f, 3f, true, 0);
        var remainders = new CellStateRemainders(
            List.of(deleted), List.of(movedTag), List.of(), List.of());

        assertEquals(0, CellSceneBuilder.appendSpawnedRefsTo(cell, remainders, "I:crypt", ALL));
        assertTrue(cell.refs.isEmpty());
    }

    @Test
    void exteriorAppendsNothingWithoutTiles() {
        // No tiles -> no owner tile covers the start grid -> fail-open absent.
        EsmFile.LoadedCell cell = interiorCell();
        cell.interior = false;
        cell.gridX = 3;
        cell.gridY = -2;
        var tag = new CellStateRemainders.SpawnedRef("E:3,-2",
            "900:spawned_rat:1.0:2.0:3.0", 900, -1, "spawned_rat", 1f, 2f, 3f, 1);

        assertEquals(0, CellSceneBuilder.appendSpawnedRefsTo(cell, withSpawned(tag), "E:3,-2", ALL));
        assertTrue(cell.refs.isEmpty());
    }

    @Test
    void exteriorCenterTileRefAppendsActiveAndOwnedByCenter() {
        EsmFile.LoadedCell cell = exteriorCell();
        assertEquals(3, cell.tileOwnedRefEnd());
        boolean[] before = cell.refActiveMask();
        assertTrue(before[0]);
        assertTrue(before[1]);
        assertFalse(before[2]);

        var tag = spawnedAt("spawned_rat", 900, gridCenterX(3), gridCenterX(-2), 100f);
        assertEquals(1, CellSceneBuilder.appendSpawnedRefsTo(cell, withSpawned(tag), "E:3,-2", ALL));

        assertEquals(4, cell.refs.size());
        CellRef placed = cell.refs.get(3);
        EsmFile.GridTile owner = cell.ownerTileForAppendedRef(placed);
        assertSame(cell.tiles.get(1), owner);
        assertEquals(3, owner.gridX);
        assertEquals(-2, owner.gridY);
        assertFalse(owner.far);
        boolean[] mask = cell.refActiveMask();
        assertTrue(mask[0]);
        assertTrue(mask[1]);
        assertFalse(mask[2]);
        assertTrue(mask[3]);
    }

    @Test
    void exteriorNeighborTileRefParentsByStartPosNotCenterOrLast() {
        EsmFile.LoadedCell cell = exteriorCell();
        // Tag targets the center cell store (E:3,-2) but its start pose
        // sits in the active neighbor tile (2,-2), not the center tile
        // and not the last (far) tile past-range indices used to hit.
        var tag = spawnedAt("spawned_rat", 901, gridCenterX(2), gridCenterX(-2), 100f);

        assertEquals(1, CellSceneBuilder.appendSpawnedRefsTo(cell, withSpawned(tag), "E:3,-2", ALL));

        CellRef placed = cell.refs.get(3);
        EsmFile.GridTile owner = cell.ownerTileForAppendedRef(placed);
        assertSame(cell.tiles.get(0), owner);
        assertEquals(2, owner.gridX);
        assertTrue(cell.refActiveMask()[3]);
    }

    @Test
    void exteriorFarTileRefAppendsOwnedByFarTileAndReadsInactive() {
        EsmFile.LoadedCell cell = exteriorCell();
        var tag = spawnedAt("spawned_rat", 902, gridCenterX(4), gridCenterX(-2), 100f);

        assertEquals(1, CellSceneBuilder.appendSpawnedRefsTo(cell, withSpawned(tag), "E:3,-2", ALL));

        // Appended and owned by its own far tile (step routes far
        // owners to placeFarStat); the mask keeps the far reading.
        CellRef placed = cell.refs.get(3);
        EsmFile.GridTile owner = cell.ownerTileForAppendedRef(placed);
        assertSame(cell.tiles.get(2), owner);
        assertTrue(owner.far);
        assertFalse(cell.refActiveMask()[3]);
    }

    @Test
    void exteriorOutsideGridRefAppendsNothingAndStaysByteIdentical() {
        EsmFile.LoadedCell cell = exteriorCell();
        List<CellRef> beforeRefs = List.copyOf(cell.refs);
        boolean[] beforeMask = cell.refActiveMask();
        var tag = spawnedAt("spawned_rat", 903, gridCenterX(10), gridCenterX(10), 100f);

        assertEquals(0, CellSceneBuilder.appendSpawnedRefsTo(cell, withSpawned(tag), "E:3,-2", ALL));
        assertEquals(0, CellSceneBuilder.appendSpawnedRefsTo(cell, CellStateRemainders.empty(), "E:3,-2", ALL));

        assertEquals(beforeRefs, cell.refs);
        assertEquals(beforeMask.length, cell.refActiveMask().length);
        assertTrue(java.util.Arrays.equals(beforeMask, cell.refActiveMask()));
    }

    @Test
    void manuallyAppendedPastRangeRefUsesStartPosOwner() {
        // The moved-append path (JvmMwApp) adds refs directly to
        // refs, bypassing appendSpawnedRefsTo; the mask/owner layer
        // must still resolve them by start pose, not live pos.
        EsmFile.LoadedCell cell = exteriorCell();
        CellRef movedActive = ownedRef("moved_thing", gridCenterX(4), gridCenterX(-2));
        movedActive.startPos[0] = gridCenterX(2);
        movedActive.startPos[1] = gridCenterX(-2);
        cell.refs.add(movedActive);
        CellRef movedFar = ownedRef("moved_far_thing", gridCenterX(3), gridCenterX(-2));
        movedFar.startPos[0] = gridCenterX(4);
        movedFar.startPos[1] = gridCenterX(-2);
        cell.refs.add(movedFar);

        assertSame(cell.tiles.get(0), cell.ownerTileForAppendedRef(movedActive));
        assertSame(cell.tiles.get(2), cell.ownerTileForAppendedRef(movedFar));
        boolean[] mask = cell.refActiveMask();
        assertTrue(mask[3]);
        assertFalse(mask[4]);
    }

    @Test
    void reappendIsIdempotent() {
        EsmFile.LoadedCell cell = interiorCell();
        var remainders = withSpawned(rat());

        assertEquals(1, CellSceneBuilder.appendSpawnedRefsTo(cell, remainders, "I:crypt", ALL));
        assertEquals(0, CellSceneBuilder.appendSpawnedRefsTo(cell, remainders, "I:crypt", ALL));
        assertEquals(1, cell.refs.size());
    }
}

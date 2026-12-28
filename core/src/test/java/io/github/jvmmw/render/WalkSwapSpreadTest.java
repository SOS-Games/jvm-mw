package io.github.jvmmw.render;

import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.esm.LandRecord;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Walk-swap spread rows: the resumable {@code commitKeptTilesBudgeted}
 * and {@code removeLeavingCollisionBudgeted} twins land exactly the
 * legacy {@code commitKeptTiles} / {@code removeLeavingCollision}
 * state (per-tile child order, registry order, collision split,
 * live-toggle maps) when driven to completion under a 1 ns budget,
 * and the gate-off path stays the legacy single shot. Gate-aware like
 * {@link ChunkedFarFlushTest}: run with
 * {@code -Djvmmw.debug.hitchSmooth=1} for the spread rows, absent for
 * gate-off identity. No fps claims: budgets here are admission
 * decisions over existing cursors only.
 */
class WalkSwapSpreadTest {

    private static final boolean GATE_ON = HitchBudgetRules.parseGate(
        System.getProperty("jvmmw.debug.hitchSmooth"));
    private static final long TILE_A = CellSceneBuilder.gridKeyOf(0, 0);
    private static final long TILE_B = CellSceneBuilder.gridKeyOf(1, 0);
    private static final long TILE_C = CellSceneBuilder.gridKeyOf(2, 0);

    private static Field field(Object o, String name) throws Exception {
        Field f = o.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static SceneNode tileNode(int gx, int gy) {
        SceneNode n = new SceneNode();
        n.name = "tile " + gx + "," + gy;
        n.tile = true;
        n.tileGx = gx;
        n.tileGy = gy;
        return n;
    }

    private static SceneNode child(String name, SceneNode parent) {
        SceneNode n = new SceneNode();
        n.name = name;
        parent.addChild(n);
        return n;
    }

    private static CellRef ref(String refId) {
        CellRef r = new CellRef();
        r.refId = refId;
        return r;
    }

    private static EsmFile.LoadedCell exteriorCell() {
        EsmFile.LoadedCell c = new EsmFile.LoadedCell();
        c.name = "walk-spread";
        c.interior = false;
        return c;
    }

    /** Two-builder walk fixture: A kept, B land-only, C leaving. */
    private static final class World {
        CellSceneBuilder oldB;
        CellSceneBuilder newB;
        SceneNode aOld;
        SceneNode aNew;
        SceneNode bOld;
        SceneNode bNew;
        SceneNode cOld;
        SceneNode a0;
        SceneNode c0;
        CellRef refA;
        CellRef refB;
        CellRef refC;
        CellRef refNull;
    }

    @SuppressWarnings("unchecked")
    private static World buildWorld() throws Exception {
        World w = new World();
        w.oldB = new CellSceneBuilder();
        w.newB = new CellSceneBuilder();
        w.aOld = tileNode(0, 0);
        w.bOld = tileNode(1, 0);
        w.cOld = tileNode(2, 0);
        w.aNew = tileNode(0, 0);
        w.bNew = tileNode(1, 0);
        SceneNode cNew = tileNode(2, 0);

        w.a0 = child("a0", w.aOld);
        child("land:0,0", w.aOld);
        SceneNode a1 = child("a1", w.aOld);
        SceneNode b0 = child("b0", w.bOld);
        child("land:1,0", w.bOld);
        child("b1", w.bOld);
        w.c0 = child("c0", w.cOld);

        Map<Long, SceneNode> oldTiles = (Map<Long, SceneNode>) field(w.oldB, "tileNodes").get(w.oldB);
        oldTiles.put(TILE_A, w.aOld);
        oldTiles.put(TILE_B, w.bOld);
        oldTiles.put(TILE_C, w.cOld);
        Map<Long, SceneNode> newTiles = (Map<Long, SceneNode>) field(w.newB, "tileNodes").get(w.newB);
        newTiles.put(TILE_A, w.aNew);
        newTiles.put(TILE_B, w.bNew);
        newTiles.put(TILE_C, cNew);

        EsmFile.LoadedCell oldCell = exteriorCell();
        oldCell.lands.addAll(List.of(LandRecord.flat(2, 0), LandRecord.flat(0, 0)));
        field(w.oldB, "cell").set(w.oldB, oldCell);
        field(w.newB, "cell").set(w.newB, exteriorCell());

        Set<Long> kept = new HashSet<>(Set.of(TILE_A));
        Set<Long> landKept = new HashSet<>(Set.of(TILE_A, TILE_B));
        Set<Long> leaving = new HashSet<>(Set.of(TILE_C));
        w.newB.keepTilesFrom(w.oldB, kept, leaving, landKept);

        w.refA = ref("ref-a");
        w.refB = ref("ref-b");
        w.refC = ref("ref-c");
        w.refNull = ref("ref-null");

        w.oldB.doors.doors.add(new DoorSwing.Placed(w.a0, ref("door-a")));
        w.oldB.doors.doors.add(new DoorSwing.Placed(w.c0, ref("door-c")));
        w.oldB.doors.doors.add(new DoorSwing.Placed(a1, ref("door-a2")));
        w.oldB.containers.containers.add(new ContainerOpen.Placed(w.c0, "cont-c", null));
        w.oldB.containers.containers.add(new ContainerOpen.Placed(a1, "cont-a", null));
        w.oldB.items.items.add(new ItemTake.Placed(a1, "item-a", "STAT", false, "ka", null));
        w.oldB.items.items.add(new ItemTake.Placed(w.c0, "item-c", "STAT", false, "kc", null));

        CellLight lightKept = new CellLight();
        lightKept.pos[0] = 100f;
        lightKept.pos[2] = -100f;
        CellLight lightLandOnly = new CellLight();
        lightLandOnly.pos[0] = 9000f;
        lightLandOnly.pos[2] = -100f;
        w.oldB.lighting.lights.add(lightKept);
        w.oldB.lighting.lights.add(lightLandOnly);

        List<CollisionMesh.Pending> oldPending =
            (List<CollisionMesh.Pending>) field(w.oldB, "pendingCol").get(w.oldB);
        oldPending.add(new CollisionMesh.Pending(null, w.a0, 0, 0));
        oldPending.add(new CollisionMesh.Pending(null, w.c0, 2, 0));
        oldPending.add(new CollisionMesh.Pending(null, a1, 0, 0));
        oldPending.add(new CollisionMesh.Pending(null, b0, 1, 0));

        Map<CellRef, SceneNode> oldNodeByRef =
            (Map<CellRef, SceneNode>) field(w.oldB, "nodeByRef").get(w.oldB);
        oldNodeByRef.put(w.refA, w.a0);
        oldNodeByRef.put(w.refB, b0);
        oldNodeByRef.put(w.refC, w.c0);
        oldNodeByRef.put(w.refNull, null);
        Map<CellRef, Object> oldStash =
            (Map<CellRef, Object>) field(w.oldB, "disabledStash").get(w.oldB);
        oldStash.put(w.refA, new Object());
        oldStash.put(w.refB, new Object());
        oldStash.put(w.refC, new Object());
        Set<CellRef> oldRecast =
            (Set<CellRef>) field(w.oldB, "recastRemoved").get(w.oldB);
        oldRecast.add(w.refA);
        oldRecast.add(w.refC);
        oldRecast.add(w.refB);
        return w;
    }

    private static List<String> names(List<SceneNode> nodes) {
        List<String> out = new ArrayList<>();
        for (SceneNode n : nodes) {
            out.add(n.name);
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private static List<String> pendingGrids(CellSceneBuilder b) throws Exception {
        List<String> out = new ArrayList<>();
        for (CollisionMesh.Pending p : (List<CollisionMesh.Pending>) field(b, "pendingCol").get(b)) {
            out.add(p.gridX + "," + p.gridY);
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private static Set<String> refIds(Set<CellRef> refs) {
        Set<String> out = new HashSet<>();
        for (CellRef r : refs) {
            out.add(r.refId);
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private static Set<String> mapRefIds(Map<CellRef, ?> map) {
        return refIds(map.keySet());
    }

    /** Absolute final-state pins, independent of which twin produced them. */
    private static void assertCommitted(World w) throws Exception {
        assertEquals(List.of("a0", "land:0,0", "a1"), names(w.aNew.children));
        assertEquals(List.of(), names(w.aOld.children));
        assertEquals(List.of("land:1,0"), names(w.bNew.children));
        assertEquals(List.of("b0", "b1"), names(w.bOld.children));
        assertEquals(List.of("c0"), names(w.cOld.children));

        List<String> doorIds = new ArrayList<>();
        for (DoorSwing.Placed p : w.newB.doors.doors) {
            doorIds.add(p.refId);
        }
        assertEquals(List.of("door-a", "door-a2"), doorIds);
        assertEquals(1, w.oldB.doors.doors.size());
        assertEquals("door-c", w.oldB.doors.doors.get(0).refId);

        assertEquals(1, w.newB.containers.containers.size());
        assertEquals("cont-a", w.newB.containers.containers.get(0).refId);
        assertEquals(1, w.oldB.containers.containers.size());
        assertEquals("cont-c", w.oldB.containers.containers.get(0).refId);

        assertEquals(1, w.newB.items.items.size());
        assertEquals("item-a", w.newB.items.items.get(0).refId);
        assertEquals(1, w.oldB.items.items.size());
        assertEquals("item-c", w.oldB.items.items.get(0).refId);

        assertEquals(1, w.newB.lighting.lights.size());
        assertEquals(100f, w.newB.lighting.lights.get(0).pos[0], 0f);
        assertEquals(2, w.oldB.lighting.lights.size());

        assertEquals(List.of("0,0", "0,0"), pendingGrids(w.newB));
        assertEquals(List.of("2,0", "1,0"), pendingGrids(w.oldB));

        Map<CellRef, SceneNode> newNodeByRef =
            (Map<CellRef, SceneNode>) field(w.newB, "nodeByRef").get(w.newB);
        assertEquals(Set.of("ref-a"), mapRefIds(newNodeByRef));
        Map<CellRef, SceneNode> oldNodeByRef =
            (Map<CellRef, SceneNode>) field(w.oldB, "nodeByRef").get(w.oldB);
        assertEquals(Set.of("ref-b", "ref-c", "ref-null"), mapRefIds(oldNodeByRef));

        Map<CellRef, Object> newStash =
            (Map<CellRef, Object>) field(w.newB, "disabledStash").get(w.newB);
        assertEquals(Set.of("ref-a"), mapRefIds(newStash));
        Set<CellRef> newRecast =
            (Set<CellRef>) field(w.newB, "recastRemoved").get(w.newB);
        assertEquals(Set.of("ref-a"), refIds(newRecast));
        Set<CellRef> oldRecast =
            (Set<CellRef>) field(w.oldB, "recastRemoved").get(w.oldB);
        assertEquals(Set.of("ref-b", "ref-c"), refIds(oldRecast));
    }

    @Test
    void budgetedCommitMatchesLegacySingleShot() throws Exception {
        World legacy = buildWorld();
        legacy.newB.commitKeptTiles();
        assertCommitted(legacy);

        World budgeted = buildWorld();
        int calls = 0;
        boolean sawYield = false;
        boolean done = false;
        while (!done && calls < 100_000) {
            done = budgeted.newB.commitKeptTilesBudgeted(System.nanoTime(), 1L);
            calls++;
            if (!done && !sawYield) {
                sawYield = true;
                // Mid-flight: no child lost or duplicated. The kept-tile
                // move itself is atomic (bulk drain): spreading it across
                // frames emptied the still-rendered old root tile by tile
                // in play, so after the first yield tile A is fully moved
                // while later stages (registries) still spread.
                assertEquals(3, budgeted.aOld.children.size() + budgeted.aNew.children.size());
                assertEquals(3, budgeted.aNew.children.size());
                assertTrue(field(budgeted.newB, "commitStage").getInt(budgeted.newB) < 12);
            }
        }
        assertTrue(done);
        assertCommitted(budgeted);
        if (GATE_ON) {
            assertTrue(sawYield && calls > 1,
                "gate-on 1ns budget must yield between units: calls=" + calls);
        } else {
            assertEquals(1, calls, "gate-off budgeted commit is the legacy single shot");
        }
        // Idempotent after completion: no double move.
        assertTrue(budgeted.newB.commitKeptTilesBudgeted(System.nanoTime(), 1L));
        assertEquals(List.of("a0", "land:0,0", "a1"), names(budgeted.aNew.children));
    }

    @Test
    void budgetedCommitMaxBudgetIsOneShot() throws Exception {
        World w = buildWorld();
        assertTrue(w.newB.commitKeptTilesBudgeted(System.nanoTime(), Long.MAX_VALUE));
        assertCommitted(w);
    }

    @Test
    void budgetedCommitNoKeepFromAndInteriorAreImmediate() throws Exception {
        CellSceneBuilder solo = new CellSceneBuilder();
        field(solo, "cell").set(solo, exteriorCell());
        assertTrue(solo.commitKeptTilesBudgeted(System.nanoTime(), 1L));

        World w = buildWorld();
        EsmFile.LoadedCell interior = exteriorCell();
        interior.interior = true;
        field(w.newB, "cell").set(w.newB, interior);
        assertTrue(w.newB.commitKeptTilesBudgeted(System.nanoTime(), 1L));
        assertTrue(w.aNew.children.isEmpty());
        assertEquals(3, w.aOld.children.size());
    }

    @SuppressWarnings("unchecked")
    private static Set<Long> readyCells() throws Exception {
        Field f = BulletWorld.class.getDeclaredField("readyCells");
        f.setAccessible(true);
        return (Set<Long>) f.get(null);
    }

    @Test
    void leavingRemovalBudgetedMatchesLegacy() throws Exception {
        Set<Long> ready = readyCells();
        Set<Long> saved = new HashSet<>(ready);
        try {
            World legacy = buildWorld();
            ready.clear();
            ready.addAll(Set.of(TILE_A, TILE_B, TILE_C));
            legacy.newB.removeLeavingCollision(legacy.oldB);
            assertEquals(Set.of(TILE_A, TILE_B), new HashSet<>(ready));

            World budgeted = buildWorld();
            ready.clear();
            ready.addAll(Set.of(TILE_A, TILE_B, TILE_C));
            int calls = 0;
            boolean sawYield = false;
            boolean done = false;
            while (!done && calls < 100_000) {
                done = budgeted.newB.removeLeavingCollisionBudgeted(
                    budgeted.oldB, System.nanoTime(), 1L);
                calls++;
                if (!done) {
                    sawYield = true;
                }
            }
            assertTrue(done);
            assertEquals(Set.of(TILE_A, TILE_B), new HashSet<>(ready));
            if (GATE_ON) {
                assertTrue(sawYield && calls > 1,
                    "gate-on 1ns budget must yield between entries: calls=" + calls);
                assertTrue(field(budgeted.newB, "leaveDone").getBoolean(budgeted.newB));
            } else {
                assertEquals(1, calls, "gate-off budgeted removal is the legacy single shot");
            }
            assertTrue(budgeted.newB.removeLeavingCollisionBudgeted(
                budgeted.oldB, System.nanoTime(), 1L));
            assertEquals(Set.of(TILE_A, TILE_B), new HashSet<>(ready));
        } finally {
            ready.clear();
            ready.addAll(saved);
        }
    }

    @Test
    void leavingRemovalNullAndEmptyAreImmediate() throws Exception {
        World w = buildWorld();
        assertTrue(w.newB.removeLeavingCollisionBudgeted(null, System.nanoTime(), 1L));
        assertFalse(field(w.newB, "leaveDone").getBoolean(w.newB));
    }
}

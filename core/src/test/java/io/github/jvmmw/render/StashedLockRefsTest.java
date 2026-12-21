package io.github.jvmmw.render;

import io.github.jvmmw.esm.CellRef;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Slice 2 (Area D) of batch-next16: stash-aware lock harvest.
 *
 * <p>Gap: {@code refreshPlacedLocksFromLive} (JvmMwApp.java:4037-4060)
 * builds its live list only from the door/container registries
 * (:4042-4047). A door/container that was unlocked and then
 * script-disabled is identity-removed from its registry by
 * {@code detachPlaced} (CellSceneBuilder.java:2205-2221), so the
 * harvest misses it and the retained lock record goes stale. The
 * stash key is the identical {@code loadedCell.refs} object whose
 * lock fields unlock mutates, so harvesting the key sees the
 * post-unlock state.
 *
 * <p>Upstream anchors @ f4bec41: none needed (app-private harvest
 * plumbing). The analogue is the CellStore retention cited at
 * JvmMwApp.java:4062-4066: apps/openmw/mwworld/cellstore.cpp:721-732
 * (State_Loaded no-op).
 *
 * <p>Parent-owned wiring (this file mirrors it, never claims it
 * exists): CellSceneBuilder gains, beside {@code stashRefForDisable}
 * (CellSceneBuilder.java:2096), the pure static
 * {@code static List<CellRef> stashedLockRefs(IdentityHashMap<CellRef, Object> stash)}
 * collecting keys whose value is {@code instanceof DoorSwing.Placed ||
 * instanceof ContainerOpen.Placed} (empty list on null/empty stash),
 * plus an instance {@code public List<CellRef> stashedLockRefs()}
 * delegating with the private {@code disabledStash} field (:198).
 * Keys, not {@code value.cellRef}, are the source of truth
 * (null-assignment-proof). JvmMwApp.java:4047 area adds
 * {@code live.addAll(cellBuilder.stashedLockRefs());} after the
 * container loop inside {@code refreshPlacedLocksFromLive}
 * (:4037-4060), the one fix point for both callers
 * ({@code harvestRetainedFromLive} :4067-4073 and
 * {@code placedLocksByCellRecords} :4079-4092). No
 * PlacedLockByCellSection change: {@code collect} already reads the
 * five lock fields off CellRef (save/PlacedLockByCellSection.java:62-79).
 * This test therefore does not compile until the parent adds the static.
 *
 * <p>Limitation: this suite calls only the pure static above, over
 * real CellRef / SceneNode / DoorSwing.Placed / ContainerOpen.Placed /
 * NpcActor fixtures (pure-statics precedent:
 * LiveRefToggleTest.java:53-56). It never touches BulletWorld, GL, or
 * a CellSceneBuilder instance. The instance delegate, the harvest
 * wiring in JvmMwApp, and within-session revisit / save+reload lock
 * retention are GL-manual only. Existing PlacedLockByCellTest (save
 * package) already pins unlocked-ref refresh-replaces-record and is
 * not edited by this slice.
 */
class StashedLockRefsTest {

    private static CellRef ref(String refId) {
        CellRef ref = new CellRef();
        ref.frmr = 7;
        ref.refId = refId;
        return ref;
    }

    private static DoorSwing.Placed doorPlaced(CellRef ref) {
        // Ctor (DoorSwing.java:88-99) reads ref fields only and never
        // sets cellRef; only DoorSwing.add sets it (:151). A direct
        // fixture therefore leaves cellRef null.
        return new DoorSwing.Placed(new SceneNode(), ref);
    }

    private static ContainerOpen.Placed containerPlaced(String refId) {
        // Ctor (ContainerOpen.java:69-74) indexes the node and stores
        // the id; cellRef (:53) stays null on a direct fixture.
        return new ContainerOpen.Placed(new SceneNode(), refId, null);
    }

    private static NpcMannequin.NpcActor actorWith(CellRef ref) {
        // NpcActor ctor at render/NpcMannequin.java:7251-7258 only
        // iterates boneNodes, so (null, null, Map.of()) is safe.
        NpcMannequin.NpcActor actor = new NpcMannequin.NpcActor(null, null, Map.of());
        actor.cellRef = ref;
        return actor;
    }

    private static void assertIdentityContains(List<CellRef> list, CellRef expected) {
        for (CellRef candidate : list) {
            if (candidate == expected) {
                return;
            }
        }
        assertTrue(false, "expected identical key " + expected.refId + " in " + list.size() + " refs");
    }

    private static void assertIdentityNotContains(List<CellRef> list, CellRef unexpected) {
        for (CellRef candidate : list) {
            if (candidate == unexpected) {
                assertTrue(false, "unexpected identical key " + unexpected.refId + " in result");
            }
        }
    }

    // ---- door / container keys returned ----

    @Test
    void doorPlacedKeyIsReturned() {
        CellRef ref = ref("door_hearth01");
        DoorSwing.Placed placed = doorPlaced(ref);
        assertNull(placed.cellRef);
        IdentityHashMap<CellRef, Object> stash = new IdentityHashMap<>();
        stash.put(ref, placed);

        // Expected: 1 entry in, 1 instanceof DoorSwing.Placed match -> size 1.
        List<CellRef> result = CellSceneBuilder.stashedLockRefs(stash);
        assertNotNull(result);
        assertEquals(1, result.size());
        assertSame(ref, result.get(0));
    }

    @Test
    void containerPlacedKeyIsReturned() {
        CellRef ref = ref("chest_01");
        ContainerOpen.Placed placed = containerPlaced("chest_01");
        assertNull(placed.cellRef);
        IdentityHashMap<CellRef, Object> stash = new IdentityHashMap<>();
        stash.put(ref, placed);

        // Expected: 1 entry in, 1 instanceof ContainerOpen.Placed match -> size 1.
        List<CellRef> result = CellSceneBuilder.stashedLockRefs(stash);
        assertNotNull(result);
        assertEquals(1, result.size());
        assertSame(ref, result.get(0));
    }

    @Test
    void mixedStashReturnsOnlyDoorAndContainerKeys() {
        CellRef doorRef = ref("door_hearth01");
        CellRef contRef = ref("chest_01");
        CellRef statRef = ref("furn_de_r_table_01");
        CellRef actorRef = ref("guard_01");
        CellRef itemRef = ref("misc_ComBerry_01");
        IdentityHashMap<CellRef, Object> stash = new IdentityHashMap<>();
        stash.put(doorRef, doorPlaced(doorRef));
        stash.put(contRef, containerPlaced("chest_01"));
        // STAT/light-stub sentinel: for those refs the node itself is
        // the stash value (CellSceneBuilder.java:2200-2201).
        stash.put(statRef, new SceneNode());
        stash.put(actorRef, actorWith(actorRef));
        stash.put(itemRef, new Object());

        // Expected: 5 entries in, 3 excluded (SceneNode sentinel,
        // actor, plain sentinel) -> 5 - 3 = 2 keys. IdentityHashMap
        // iteration order is unspecified, so membership is by
        // identity; downstream records are sorted anyway
        // (JvmMwApp.java:4088-4090).
        List<CellRef> result = CellSceneBuilder.stashedLockRefs(stash);
        assertNotNull(result);
        assertEquals(2, result.size());
        assertIdentityContains(result, doorRef);
        assertIdentityContains(result, contRef);
        assertIdentityNotContains(result, statRef);
        assertIdentityNotContains(result, actorRef);
        assertIdentityNotContains(result, itemRef);
    }

    // ---- keys, not value.cellRef ----

    @Test
    void keysWinOverPlacedCellRefField() {
        CellRef doorRef = ref("door_hearth01");
        CellRef contRef = ref("chest_01");
        CellRef otherDoorRef = ref("door_other");
        CellRef otherContRef = ref("chest_other");
        DoorSwing.Placed door = doorPlaced(doorRef);
        door.cellRef = otherDoorRef;
        ContainerOpen.Placed cont = containerPlaced("chest_01");
        cont.cellRef = otherContRef;
        IdentityHashMap<CellRef, Object> stash = new IdentityHashMap<>();
        stash.put(doorRef, door);
        stash.put(contRef, cont);

        // Expected: both values match the instanceof filter, and the
        // returned refs are the stash keys (2), never the differing
        // value.cellRef fields.
        List<CellRef> result = CellSceneBuilder.stashedLockRefs(stash);
        assertNotNull(result);
        assertEquals(2, result.size());
        assertIdentityContains(result, doorRef);
        assertIdentityContains(result, contRef);
        assertIdentityNotContains(result, otherDoorRef);
        assertIdentityNotContains(result, otherContRef);
    }

    // ---- empty / null stash ----

    @Test
    void emptyStashReturnsEmpty() {
        List<CellRef> result = CellSceneBuilder.stashedLockRefs(new IdentityHashMap<>());
        assertNotNull(result);
        assertTrue(result.isEmpty());
    }

    @Test
    void nullStashReturnsEmpty() {
        List<CellRef> result = CellSceneBuilder.stashedLockRefs(null);
        assertNotNull(result);
        assertTrue(result.isEmpty());
    }

    // ---- read-only snapshot ----

    @Test
    void snapshotIsReadOnlyAndDoesNotMutateStash() {
        CellRef doorRef = ref("door_hearth01");
        CellRef contRef = ref("chest_01");
        CellRef statRef = ref("furn_de_r_table_01");
        DoorSwing.Placed door = doorPlaced(doorRef);
        ContainerOpen.Placed cont = containerPlaced("chest_01");
        SceneNode sentinel = new SceneNode();
        IdentityHashMap<CellRef, Object> stash = new IdentityHashMap<>();
        stash.put(doorRef, door);
        stash.put(contRef, cont);
        stash.put(statRef, sentinel);

        // Expected: 3 entries in, 1 excluded (sentinel) -> 3 - 1 = 2.
        List<CellRef> first = CellSceneBuilder.stashedLockRefs(stash);
        assertEquals(2, first.size());
        // Mutating the returned snapshot must not reach the stash.
        first.clear();
        first.add(ref("intruder"));

        assertEquals(3, stash.size());
        assertSame(door, stash.get(doorRef));
        assertSame(cont, stash.get(contRef));
        assertSame(sentinel, stash.get(statRef));

        List<CellRef> second = CellSceneBuilder.stashedLockRefs(stash);
        assertNotSame(first, second);
        assertEquals(2, second.size());
        assertIdentityContains(second, doorRef);
        assertIdentityContains(second, contRef);
        assertIdentityNotContains(second, statRef);
    }
}

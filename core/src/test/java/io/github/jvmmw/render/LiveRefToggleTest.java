package io.github.jvmmw.render;

import io.github.jvmmw.esm.CellRef;

import com.badlogic.gdx.math.Matrix4;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Slice 3 (Area D stage 1) of batch-next15: live in-session Enable/Disable
 * scene toggle for near (parented-node) refs.
 *
 * <p>Upstream anchors @ f4bec41: apps/openmw/mwscript/miscextensions.cpp:240-290
 * (OpEnable at :241-249 calls World::enable; OpDisable at :252-279 searches
 * then calls World::disable; OpGetDisabled at :282-290); apps/openmw/mwworld/
 * worldimp.cpp:718-738 (World::enable: early-out when already enabled at
 * :723, RefData::enable at :725, addObjectToScene at :727-729, paging
 * reloadTerrain at :731-735) and :758-785 (World::disable: early-outs at
 * :760-765, player-disable throw at :767-768, RefData::disable at :770,
 * paging at :772-777, removeObjectFromScene at :779-784);
 * apps/openmw/mwworld/scene.cpp:1056-1079 (Scene::removeObjectFromScene:
 * mechanics/physics/render/navigator cleanup at :1058-1078);
 * apps/openmw/mwworld/cellstore.cpp:286-290 (CellStore::insert/restore:
 * a restored disabled ref is removed from the scene at load at :286-290,
 * the store keeps the ref). Java today
 * flips only CellRef.enabled in the callbacks at JvmMwApp.java:5971-5986
 * (comment at :5961-5969 admits in-session scene removal stays deferred);
 * this slice's live toggle is the stage-1 analogue of enable/disable
 * above for near refs only.
 *
 * <p>Parent-owned wiring (this file mirrors it, never claims it exists):
 * CellSceneBuilder gains IdentityHashMap fields nodeByRef and disabledStash
 * (stash presence is the source of truth, immune to callback flip
 * ordering), records nodeByRef at the place() insertion points (NPC inst
 * render/CellSceneBuilder.java:2477-2478, creature inst :2500-2501,
 * light-only stub :2528-2531, main inst :2541-2544 with pendingCol at
 * :2549, NIF-fail light stub :2577-2581), and gains the pure package-private
 * statics stashRefForDisable(nodeByRef, disabledStash, ref, placed) and
 * consumeRefForEnable(nodeByRef, disabledStash, ref) beside the
 * shouldPlace/isDisabledOnlySkip precedent at :2047-2056. NpcMannequin
 * gains static takeActorByRef(actors, ref, exclude). JvmMwApp callbacks
 * call cellBuilder.setRefEnabled(ref, ref.enabled) after
 * retainPlacedDisabled(ref) in both overrides. This test therefore does
 * not compile until the parent adds those statics.
 *
 * <p>Batch-next16 Slice 1 (stage 1.5, same file appended): live-enable of a
 * never-placed ref (load-disabled at cell load, so absent from nodeByRef
 * and disabledStash). Parent-owned wiring this append mirrors, never claims
 * exists: CellSceneBuilder gains a pendingLivePlace ArrayDeque<CellRef>
 * field beside nodeByRef/disabledStash (render/CellSceneBuilder.java:195-198),
 * cleared in begin()/dispose(), and the pure package-private static
 * shouldQueueLivePlace(nodeByRef, disabledStash, queue, ref) beside
 * stashRefForDisable (:2096-2108) / consumeRefForEnable (:2113-2125). It
 * returns true iff ref != null && shouldPlace(ref) (:2081-2084: !deleted,
 * !refId.isEmpty(), !EsmFile.isHiddenMarker(refId), enabled) && neither map
 * contains ref (identity) && the queue does not already contain ref by
 * identity (containsIdentity shape at :2259-2266); the predicate itself
 * mutates nothing -- setRefEnabled's enable branch (:2157-2160 today) is
 * the caller that queues, never calling place() synchronously, and
 * update() drains the queue next frame. Null ref/maps/queue follow the
 * stash/consume null-guard precedent at :2098 and :2115-2116 (false, no
 * mutation). This test therefore does not compile until the parent lands
 * shouldQueueLivePlace. Upstream analogue is World::enable above
 * (worldimp.cpp:718-738: flag at :725, active-cell addObjectToScene at
 * :727-729; the paging reload at :731-735 stays unported).
 *
 * <p>Limitation: this suite calls only the pure statics above plus
 * SceneNode.visible (render/SceneNode.java:35, default true), over real
 * CellRef / SceneNode / NpcActor fixtures with plain sentinel Objects. It
 * never touches BulletWorld, GL, or a CellSceneBuilder instance (no test
 * in the tree constructs one). Registry membership in the live builder
 * (doors/containers/items/activators identity-remove and re-add of the
 * same object), BulletWorld.remove/re-cook via pendingCol, node.moved,
 * draw disappearance, and pick behaviour are GL-manual only. For stage 1.5
 * that means the queue drain itself -- place()/placeLevc retry pump,
 * liveTileParentFor, Bullet cook/adopt, finishLight(s), kept-tile transfer
 * of a live-placed ref, and the far-tile drop (flag-only until rebuild,
 * Area B deferred) -- stays GL-manual; only the shouldQueueLivePlace
 * predicate is pinned here, and a load-disabled enable is no longer
 * deferred as a whole. Still deferred, not covered here: the far-tile
 * rebuild drain/strip itself (FarPlacements discarded at flush today; the
 * next17 append below pins only its retention/filter/toggle statics), true
 * detach/kept-tile stash transfer, navmesh recast
 * divergence, dangling lastOpenedContainer on disable, corpse-loot edge
 * for disabled dead actors, and the Slice-1 locks-harvest miss for
 * stashed Placed refs. The instance methods setRefEnabled,
 * removeActorByRef and restoreActor are likewise GL-manual; only the
 * takeActorByRef static they delegate to is pinned here.
 *
 * <p>Batch-next17 Slice 1 (Area A stage 2, same file appended): far-tile
 * (merged-chunk) live Enable/Disable. Today far placements are one-shot:
 * placeFarStat appends a two-field FarPlacement (render/CellSceneBuilder.
 * java:2449-2457, mesh + local only) to farPending (:2438) and
 * flushFarChunk discards the list (:2582), so a far toggle only flips
 * CellRef.enabled (JvmMwApp.java:6009/:6021, setRefEnabled at
 * :6012/:6024) and the chunk never loses or regains the ref. Parent-owned
 * wiring this append mirrors, never claims exists: FarPlacement (same
 * cite) gains package-private fields {@code CellRef ref} and
 * {@code boolean visualEnabled} plus a
 * {@code FarPlacement(String, Matrix4, CellRef)} constructor, and the
 * class itself relaxes from private to package-private so this
 * same-package suite can build records; the three pure package-private
 * statics below land beside shouldQueueLivePlace (:2138-2152) under the
 * same null-guard contract as stashRefForDisable (:2101-2113):
 * {@code static boolean farToggleNeedsRebuild(boolean visualEnabled,
 * boolean enabledNow)} (true iff the two differ -- the known-state guard
 * analogue, so a repeated same-state toggle through the unconditional
 * callback flips is a no-op);
 * {@code static List<FarPlacement> farRebuildFilter(List<FarPlacement>
 * retained, Predicate<CellRef> enabledNow)} (new list, retained order,
 * of records with visualEnabled && enabledNow.test(ref); null list, null
 * predicate, null element, or null ref contribute nothing and the result
 * is never null -- culled records stay retained with
 * visualEnabled=false, so the visual conjunct is what excludes a
 * culled-but-enabled record); and
 * {@code static boolean retainFarPlacement(Map<Long, List<FarPlacement>>
 * byTile, IdentityHashMap<CellRef, FarPlacement> byRef, long tileKey,
 * FarPlacement placement)} (false with no mutation on null
 * maps/placement/ref; else removes any prior record for the same ref
 * identity from its tile list, appends the new record under tileKey,
 * puts it in byRef, returns true). Record identity is the CellRef object
 * (IdentityHashMap), never takeKey equality. Upstream anchors @ f4bec41:
 * apps/openmw/mwrender/objectpaging.cpp:791-803 (disabled skip at
 * :793-795 after the template fetch, before the size cull at :797-803 --
 * retention above the enabled gate) and :1032-1055 (enableObject
 * known-state erase/insert miss -> false at :1040-1043, no rebuild);
 * apps/openmw/mwworld/worldimp.cpp:718-738 (enable early-out at :723,
 * flag at :725, paging reload at :734-735). This test therefore does not
 * compile until the parent lands those statics and the FarPlacement
 * fields. Limitation for this append: only the three statics above are
 * pinned, over real CellRef / FarPlacement fixtures with a dummy mesh
 * path and a plain new Matrix4 (no GL). The drainFarRebuild strip/refill
 * itself, retained-map lifecycle in begin()/dispose() and kept-tile
 * terms, mesh-wait requeue, the liveTileParentFor far drop, and the
 * setRefEnabled far branch stay GL-manual (no builder instance exists in
 * tests, above); a far toggle is no longer deferred as a whole, only its
 * GL half is.
 *
 * <p>Batch-next18 Slice 3 (Area D, same file appended): light back-link
 * so disabling a ref goes dark. Parent-owned wiring this append
 * mirrors, never claims exists: CellLight gains
 * {@code public CellRef cellRef;} and {@code public boolean
 * enabled = true;} after {@code ticks} (render/CellLight.java:16-26
 * today); the PendingLight record (render/CellSceneBuilder.java:3171)
 * swaps its String refId for the CellRef at the three construction
 * sites (:3015, :3053, :3066, each today passing ref.refId),
 * finishLight (:3127-3156) sets {@code light.cellRef = pending.ref}
 * beside {@code new CellLight()} (:3133), and setRefEnabled
 * (:2246-2298) calls the new pure package-private static
 * {@code static int setLightsEnabled(List<CellLight> lights,
 * CellRef ref, boolean enable)} beside stashRefForDisable
 * (:2103-2115) with false after detachPlaced (:2274) in the disable
 * block and true after reattachPlaced (:2287) in the enable block;
 * the far branch (:2250-2263) and the live-place queue path
 * (:2280-2285) stay untouched (no light exists there yet). Identity
 * match {@code l.cellRef == ref} only, sets {@code l.enabled},
 * returns the changed count (already-in-state lights count 0); null
 * list/ref and null-cellRef entries are no-ops. List
 * membership/order is never touched -- item-light removal/re-add
 * stays detach/reattach's job. Upstream anchors @ f4bec41:
 * apps/openmw/mwworld/worldimp.cpp:758-785 (disable:
 * RefData::disable at :770, removeObjectFromScene at :779-784) and
 * :718-738 (enable: early-out at :723, flag at :725,
 * addObjectToScene at :727-729); apps/openmw/mwworld/scene.cpp:
 * 1056-1079 (removeObjectFromScene cleanup, rendering removal at
 * :1075). No literal upstream analogue exists for the Java flag
 * itself (upstream removes the node); the flag is the bounded
 * in-memory equivalent preserving list identity. This test
 * therefore does not compile until the parent lands the CellLight
 * fields and the setLightsEnabled static. Limitation for this
 * append: only the pure static plus the enabled default are
 * pinned, over plain List<CellLight> + bare CellRef fixtures (no
 * GL, no builder instance). The finishLight back-link assignment,
 * the setRefEnabled wiring, the CellLighting.updateFlicker freeze
 * (render/CellLighting.java:183 loop head) and the
 * ForwardRenderer.fillEngineLights enabled-only copy
 * (render/ForwardRenderer.java:2141-2157) stay GL-manual.
 */
class LiveRefToggleTest {

    private static CellRef ref(String refId) {
        CellRef ref = new CellRef();
        ref.frmr = 7;
        ref.refId = refId;
        return ref;
    }

    /** Distinct instance with the same takeKey fields as {@code base}. */
    private static CellRef twinOf(CellRef base) {
        CellRef twin = ref(base.refId);
        twin.frmr = base.frmr;
        System.arraycopy(base.pos, 0, twin.pos, 0, base.pos.length);
        return twin;
    }

    private static NpcMannequin.NpcActor actorWith(CellRef ref) {
        // NpcActor ctor at render/NpcMannequin.java:7186-7193 only iterates
        // boneNodes, so (null, null, Map.of()) is safe; cellRef is the
        // package-private field at :7014.
        NpcMannequin.NpcActor actor = new NpcMannequin.NpcActor(null, null, Map.of());
        actor.cellRef = ref;
        return actor;
    }

    // ---- stashRefForDisable / consumeRefForEnable ----

    @Test
    void disableStashesSentinelAndHidesNode() {
        CellRef ref = ref("furn_de_r_table_01");
        SceneNode node = new SceneNode();
        assertTrue(node.visible);
        IdentityHashMap<CellRef, SceneNode> nodeByRef = new IdentityHashMap<>();
        IdentityHashMap<CellRef, Object> disabledStash = new IdentityHashMap<>();
        nodeByRef.put(ref, node);
        Object sentinel = new Object();

        assertTrue(CellSceneBuilder.stashRefForDisable(nodeByRef, disabledStash, ref, sentinel));
        assertFalse(node.visible);
        assertSame(sentinel, disabledStash.get(ref));
    }

    @Test
    void secondDisableKeepsOriginalSentinel() {
        CellRef ref = ref("furn_de_r_table_01");
        SceneNode node = new SceneNode();
        IdentityHashMap<CellRef, SceneNode> nodeByRef = new IdentityHashMap<>();
        IdentityHashMap<CellRef, Object> disabledStash = new IdentityHashMap<>();
        nodeByRef.put(ref, node);
        Object first = new Object();
        Object second = new Object();
        assertTrue(CellSceneBuilder.stashRefForDisable(nodeByRef, disabledStash, ref, first));

        assertFalse(CellSceneBuilder.stashRefForDisable(nodeByRef, disabledStash, ref, second));
        assertFalse(node.visible);
        assertSame(first, disabledStash.get(ref));
        // Behavioural proof: enable hands back the first sentinel, not the second.
        assertSame(first, CellSceneBuilder.consumeRefForEnable(nodeByRef, disabledStash, ref));
    }

    @Test
    void enableConsumesSameSentinelAndShowsNode() {
        CellRef ref = ref("door_hearth01");
        SceneNode node = new SceneNode();
        IdentityHashMap<CellRef, SceneNode> nodeByRef = new IdentityHashMap<>();
        IdentityHashMap<CellRef, Object> disabledStash = new IdentityHashMap<>();
        nodeByRef.put(ref, node);
        Object sentinel = new Object();
        assertTrue(CellSceneBuilder.stashRefForDisable(nodeByRef, disabledStash, ref, sentinel));
        assertFalse(node.visible);

        assertSame(sentinel, CellSceneBuilder.consumeRefForEnable(nodeByRef, disabledStash, ref));
        assertTrue(node.visible);
        assertFalse(disabledStash.containsKey(ref));
    }

    @Test
    void secondEnableReturnsNullAndNodeStaysVisible() {
        CellRef ref = ref("door_hearth01");
        SceneNode node = new SceneNode();
        IdentityHashMap<CellRef, SceneNode> nodeByRef = new IdentityHashMap<>();
        IdentityHashMap<CellRef, Object> disabledStash = new IdentityHashMap<>();
        nodeByRef.put(ref, node);
        Object sentinel = new Object();
        assertTrue(CellSceneBuilder.stashRefForDisable(nodeByRef, disabledStash, ref, sentinel));
        assertSame(sentinel, CellSceneBuilder.consumeRefForEnable(nodeByRef, disabledStash, ref));

        // Double-adopt guard: nothing left to consume, node already shown.
        assertNull(CellSceneBuilder.consumeRefForEnable(nodeByRef, disabledStash, ref));
        assertTrue(node.visible);
    }

    @Test
    void disableUnknownRefIsNoOp() {
        CellRef known = ref("furn_de_r_table_01");
        CellRef unknown = ref("misc_ComBerry_01");
        SceneNode node = new SceneNode();
        IdentityHashMap<CellRef, SceneNode> nodeByRef = new IdentityHashMap<>();
        IdentityHashMap<CellRef, Object> disabledStash = new IdentityHashMap<>();
        nodeByRef.put(known, node);

        assertFalse(CellSceneBuilder.stashRefForDisable(
                nodeByRef, disabledStash, unknown, new Object()));
        assertTrue(node.visible);
        assertTrue(disabledStash.isEmpty());
        // The known ref is untouched and still stashable afterwards.
        assertTrue(CellSceneBuilder.stashRefForDisable(
                nodeByRef, disabledStash, known, new Object()));
        assertFalse(node.visible);
    }

    @Test
    void disableNullRefOrNullPlacedIsNoOp() {
        CellRef ref = ref("furn_de_r_table_01");
        SceneNode node = new SceneNode();
        IdentityHashMap<CellRef, SceneNode> nodeByRef = new IdentityHashMap<>();
        IdentityHashMap<CellRef, Object> disabledStash = new IdentityHashMap<>();
        nodeByRef.put(ref, node);

        assertFalse(CellSceneBuilder.stashRefForDisable(
                nodeByRef, disabledStash, null, new Object()));
        assertFalse(CellSceneBuilder.stashRefForDisable(
                nodeByRef, disabledStash, ref, null));
        assertTrue(node.visible);
        assertTrue(disabledStash.isEmpty());
    }

    @Test
    void enableUnknownOrNullRefIsNoOp() {
        CellRef ref = ref("furn_de_r_table_01");
        CellRef unknown = ref("misc_ComBerry_01");
        SceneNode node = new SceneNode();
        IdentityHashMap<CellRef, SceneNode> nodeByRef = new IdentityHashMap<>();
        IdentityHashMap<CellRef, Object> disabledStash = new IdentityHashMap<>();
        nodeByRef.put(ref, node);
        Object sentinel = new Object();
        assertTrue(CellSceneBuilder.stashRefForDisable(nodeByRef, disabledStash, ref, sentinel));

        assertNull(CellSceneBuilder.consumeRefForEnable(nodeByRef, disabledStash, unknown));
        assertNull(CellSceneBuilder.consumeRefForEnable(nodeByRef, disabledStash, null));
        // No mutation: still hidden, and the real ref still consumes the sentinel.
        assertFalse(node.visible);
        assertSame(sentinel, disabledStash.get(ref));
        assertSame(sentinel, CellSceneBuilder.consumeRefForEnable(nodeByRef, disabledStash, ref));
        assertTrue(node.visible);
    }

    @Test
    void enableWithTwinRefDoesNotConsume() {
        // IdentityHashMap keying: a distinct CellRef with the same takeKey
        // fields must miss, exactly like the equal-but-distinct actor case.
        CellRef ref = ref("furn_de_r_table_01");
        CellRef twin = twinOf(ref);
        assertNotSame(ref, twin);
        assertEquals(ref.takeKey(), twin.takeKey());
        SceneNode node = new SceneNode();
        IdentityHashMap<CellRef, SceneNode> nodeByRef = new IdentityHashMap<>();
        IdentityHashMap<CellRef, Object> disabledStash = new IdentityHashMap<>();
        nodeByRef.put(ref, node);
        Object sentinel = new Object();
        assertTrue(CellSceneBuilder.stashRefForDisable(nodeByRef, disabledStash, ref, sentinel));

        assertFalse(CellSceneBuilder.stashRefForDisable(
                nodeByRef, disabledStash, twin, new Object()));
        assertNull(CellSceneBuilder.consumeRefForEnable(nodeByRef, disabledStash, twin));
        assertFalse(node.visible);
        assertSame(sentinel, CellSceneBuilder.consumeRefForEnable(nodeByRef, disabledStash, ref));
        assertTrue(node.visible);
    }

    // ---- NpcMannequin.takeActorByRef ----

    @Test
    void takeActorByRefRemovesIdentityMatch() {
        CellRef refA = ref("guard_01");
        CellRef refB = ref("guard_02");
        CellRef refC = ref("guard_03");
        NpcMannequin.NpcActor a = actorWith(refA);
        NpcMannequin.NpcActor b = actorWith(refB);
        NpcMannequin.NpcActor c = actorWith(refC);
        List<NpcMannequin.NpcActor> actors = new ArrayList<>(List.of(a, b, c));

        NpcMannequin.NpcActor taken = NpcMannequin.takeActorByRef(actors, refB, null);
        assertSame(b, taken);
        assertEquals(2, actors.size());
        assertSame(a, actors.get(0));
        assertSame(c, actors.get(1));
    }

    @Test
    void takeActorByRefIgnoresEqualButDistinctRef() {
        CellRef ref = ref("guard_01");
        CellRef twin = twinOf(ref);
        assertNotSame(ref, twin);
        assertEquals(ref.takeKey(), twin.takeKey());
        NpcMannequin.NpcActor actor = actorWith(ref);
        List<NpcMannequin.NpcActor> actors = new ArrayList<>(List.of(actor));

        assertNull(NpcMannequin.takeActorByRef(actors, twin, null));
        assertEquals(1, actors.size());
        assertSame(actor, actors.get(0));
    }

    @Test
    void takeActorByRefExcludePreventsRemoval() {
        CellRef refA = ref("guard_01");
        CellRef refB = ref("guard_02");
        NpcMannequin.NpcActor a = actorWith(refA);
        NpcMannequin.NpcActor b = actorWith(refB);
        List<NpcMannequin.NpcActor> actors = new ArrayList<>(List.of(a, b));

        // The matching actor itself excluded (the playerAvatar case): no-op.
        assertNull(NpcMannequin.takeActorByRef(actors, refA, a));
        assertEquals(2, actors.size());
        assertSame(a, actors.get(0));
        assertSame(b, actors.get(1));

        // Excluding a different actor does not block the real match.
        assertSame(a, NpcMannequin.takeActorByRef(actors, refA, b));
        assertEquals(1, actors.size());
        assertSame(b, actors.get(0));
    }

    @Test
    void takeActorByRefMissReturnsNull() {
        CellRef ref = ref("guard_01");
        CellRef unknown = ref("publican_01");
        NpcMannequin.NpcActor actor = actorWith(ref);
        List<NpcMannequin.NpcActor> actors = new ArrayList<>(List.of(actor));

        assertNull(NpcMannequin.takeActorByRef(actors, unknown, null));
        assertNull(NpcMannequin.takeActorByRef(actors, null, null));
        assertEquals(1, actors.size());
        assertSame(actor, actors.get(0));
    }

    // ---- shouldQueueLivePlace (batch-next16 Slice 1, stage 1.5) ----
    // OpenMW apps/openmw/mwworld/worldimp.cpp:718-738 @ f4bec41
    // (World::enable: flag :725, addObjectToScene :727-729) and
    // apps/openmw/mwworld/cellstore.cpp:286-290 @ f4bec41 (load-disabled
    // ref kept in store, removed from scene). Predicate conjuncts, each
    // hand-evaluated per test below: shouldPlace (:2081-2084) is
    // (ref != null) * (!deleted) * (!refId.isEmpty())
    // * (!isHiddenMarker) * (enabled), times three identity misses:
    // !nodeByRef.containsKey, !disabledStash.containsKey,
    // !containsIdentity(queue, ref). True iff the product is 1.

    @Test
    void shouldQueueLivePlaceTrueForEnabledNeverPlacedRef() {
        // ref() defaults: deleted=false, enabled=true, refId non-empty and
        // not a hidden marker => shouldPlace = 1*1*1*1*1 = 1. Both maps
        // empty (miss=1, miss=1), queue empty (miss=1): product 1 => true.
        CellRef ref = ref("furn_de_r_table_01");
        IdentityHashMap<CellRef, SceneNode> nodeByRef = new IdentityHashMap<>();
        IdentityHashMap<CellRef, Object> disabledStash = new IdentityHashMap<>();
        List<CellRef> queue = new ArrayList<>();

        assertTrue(CellSceneBuilder.shouldQueueLivePlace(nodeByRef, disabledStash, queue, ref));
        // Pure predicate: it does not enqueue itself -- the setRefEnabled
        // caller adds -- so nothing mutated and a second call still hits.
        assertTrue(queue.isEmpty());
        assertTrue(nodeByRef.isEmpty());
        assertTrue(disabledStash.isEmpty());
        assertTrue(CellSceneBuilder.shouldQueueLivePlace(nodeByRef, disabledStash, queue, ref));
        assertTrue(queue.isEmpty());

        // A queue holding a different identity does not block this ref,
        // but blocks that other ref itself (identity miss vs hit).
        CellRef other = ref("misc_ComBerry_01");
        queue.add(other);
        assertTrue(CellSceneBuilder.shouldQueueLivePlace(nodeByRef, disabledStash, queue, ref));
        assertFalse(CellSceneBuilder.shouldQueueLivePlace(nodeByRef, disabledStash, queue, other));
        assertEquals(1, queue.size());
        assertSame(other, queue.get(0));
    }

    @Test
    void shouldQueueLivePlaceFalseWhenAlreadyPlaced() {
        // shouldPlace = 1 (as above), but !containsKey(nodeByRef) = 0:
        // product 0 => false. Already placed; enabling must not re-queue.
        CellRef ref = ref("furn_de_r_table_01");
        SceneNode node = new SceneNode();
        IdentityHashMap<CellRef, SceneNode> nodeByRef = new IdentityHashMap<>();
        IdentityHashMap<CellRef, Object> disabledStash = new IdentityHashMap<>();
        List<CellRef> queue = new ArrayList<>();
        nodeByRef.put(ref, node);

        assertFalse(CellSceneBuilder.shouldQueueLivePlace(nodeByRef, disabledStash, queue, ref));
        // No mutation: still placed, stash/queue untouched.
        assertEquals(1, nodeByRef.size());
        assertSame(node, nodeByRef.get(ref));
        assertTrue(disabledStash.isEmpty());
        assertTrue(queue.isEmpty());
    }

    @Test
    void shouldQueueLivePlaceFalseWhenAlreadyStashed() {
        // shouldPlace = 1, nodeByRef miss = 1, but
        // !containsKey(disabledStash) = 0: product 0 => false. The stage-1
        // consume path owns a stashed ref; it must not also enter the queue.
        CellRef ref = ref("door_hearth01");
        IdentityHashMap<CellRef, SceneNode> nodeByRef = new IdentityHashMap<>();
        IdentityHashMap<CellRef, Object> disabledStash = new IdentityHashMap<>();
        List<CellRef> queue = new ArrayList<>();
        Object sentinel = new Object();
        disabledStash.put(ref, sentinel);

        assertFalse(CellSceneBuilder.shouldQueueLivePlace(nodeByRef, disabledStash, queue, ref));
        assertEquals(1, disabledStash.size());
        assertSame(sentinel, disabledStash.get(ref));
        assertTrue(nodeByRef.isEmpty());
        assertTrue(queue.isEmpty());
    }

    @Test
    void shouldQueueLivePlaceFalseWhenAlreadyQueuedSameIdentity() {
        // shouldPlace = 1, both map misses = 1, but
        // !containsIdentity(queue, ref) = 0 (same object queued):
        // product 0 => false. Double-enable must not double-queue.
        CellRef ref = ref("furn_de_r_table_01");
        IdentityHashMap<CellRef, SceneNode> nodeByRef = new IdentityHashMap<>();
        IdentityHashMap<CellRef, Object> disabledStash = new IdentityHashMap<>();
        List<CellRef> queue = new ArrayList<>(List.of(ref));

        assertFalse(CellSceneBuilder.shouldQueueLivePlace(nodeByRef, disabledStash, queue, ref));
        assertEquals(1, queue.size());
        assertSame(ref, queue.get(0));
        assertTrue(nodeByRef.isEmpty());
        assertTrue(disabledStash.isEmpty());
    }

    @Test
    void shouldQueueLivePlaceFalseForDisabledRef() {
        // enabled=false => shouldPlace factor enabled = 0, so
        // shouldPlace = 1*1*1*1*0 = 0: product 0 => false however empty the
        // maps/queue are. (JvmMwApp flips ref.enabled before the callback,
        // so a live Enable arrives here with enabled=true.)
        CellRef ref = ref("furn_de_r_table_01");
        ref.enabled = false;
        IdentityHashMap<CellRef, SceneNode> nodeByRef = new IdentityHashMap<>();
        IdentityHashMap<CellRef, Object> disabledStash = new IdentityHashMap<>();
        List<CellRef> queue = new ArrayList<>();

        assertFalse(CellSceneBuilder.shouldQueueLivePlace(nodeByRef, disabledStash, queue, ref));
        assertTrue(nodeByRef.isEmpty());
        assertTrue(disabledStash.isEmpty());
        assertTrue(queue.isEmpty());
    }

    @Test
    void shouldQueueLivePlaceFalseForDeletedRef() {
        // deleted=true => shouldPlace factor (!deleted) = 0, so
        // shouldPlace = 1*0*1*1*1 = 0: product 0 => false.
        CellRef ref = ref("furn_de_r_table_01");
        ref.deleted = true;
        IdentityHashMap<CellRef, SceneNode> nodeByRef = new IdentityHashMap<>();
        IdentityHashMap<CellRef, Object> disabledStash = new IdentityHashMap<>();
        List<CellRef> queue = new ArrayList<>();

        assertFalse(CellSceneBuilder.shouldQueueLivePlace(nodeByRef, disabledStash, queue, ref));
        assertTrue(nodeByRef.isEmpty());
        assertTrue(disabledStash.isEmpty());
        assertTrue(queue.isEmpty());
    }

    @Test
    void shouldQueueLivePlaceFalseForEmptyRefId() {
        // refId="" => shouldPlace factor (!refId.isEmpty()) = 0, so
        // shouldPlace = 1*1*0*1*1 = 0: product 0 => false.
        CellRef ref = ref("");
        IdentityHashMap<CellRef, SceneNode> nodeByRef = new IdentityHashMap<>();
        IdentityHashMap<CellRef, Object> disabledStash = new IdentityHashMap<>();
        List<CellRef> queue = new ArrayList<>();

        assertFalse(CellSceneBuilder.shouldQueueLivePlace(nodeByRef, disabledStash, queue, ref));
        assertTrue(nodeByRef.isEmpty());
        assertTrue(disabledStash.isEmpty());
        assertTrue(queue.isEmpty());
    }

    @Test
    void shouldQueueLivePlaceFalseForHiddenMarkerRefId() {
        // EsmFile.isHiddenMarker("prisonmarker") = true (esm/EsmFile.java:95-99:
        // lower-cased equality with prisonmarker/divinemarker/templemarker/
        // northmarker) => shouldPlace factor (!isHiddenMarker) = 0, so
        // shouldPlace = 1*1*1*0*1 = 0: product 0 => false.
        CellRef ref = ref("prisonmarker");
        IdentityHashMap<CellRef, SceneNode> nodeByRef = new IdentityHashMap<>();
        IdentityHashMap<CellRef, Object> disabledStash = new IdentityHashMap<>();
        List<CellRef> queue = new ArrayList<>();

        assertFalse(CellSceneBuilder.shouldQueueLivePlace(nodeByRef, disabledStash, queue, ref));
        assertTrue(nodeByRef.isEmpty());
        assertTrue(disabledStash.isEmpty());
        assertTrue(queue.isEmpty());
    }

    @Test
    void shouldQueueLivePlaceFalseForNullRef() {
        // ref=null => shouldPlace factor (ref != null) = 0 (short-circuit,
        // no dereference): product 0 => false, nothing mutated.
        IdentityHashMap<CellRef, SceneNode> nodeByRef = new IdentityHashMap<>();
        IdentityHashMap<CellRef, Object> disabledStash = new IdentityHashMap<>();
        List<CellRef> queue = new ArrayList<>();

        assertFalse(CellSceneBuilder.shouldQueueLivePlace(nodeByRef, disabledStash, queue, null));
        assertTrue(nodeByRef.isEmpty());
        assertTrue(disabledStash.isEmpty());
        assertTrue(queue.isEmpty());
    }

    @Test
    void shouldQueueLivePlaceFalseForNullMapsOrQueue() {
        // Null-guard precedent: stashRefForDisable returns false on null
        // maps (:2098) and consumeRefForEnable returns null (:2115-2116).
        // Each null below therefore forces false (factor 0) with no
        // mutation of the remaining arguments, and a valid call afterwards
        // still returns true (product 1, empty maps/queue as in the
        // never-placed test).
        CellRef ref = ref("furn_de_r_table_01");
        IdentityHashMap<CellRef, SceneNode> nodeByRef = new IdentityHashMap<>();
        IdentityHashMap<CellRef, Object> disabledStash = new IdentityHashMap<>();
        List<CellRef> queue = new ArrayList<>();

        assertFalse(CellSceneBuilder.shouldQueueLivePlace(null, disabledStash, queue, ref));
        assertFalse(CellSceneBuilder.shouldQueueLivePlace(nodeByRef, null, queue, ref));
        assertFalse(CellSceneBuilder.shouldQueueLivePlace(nodeByRef, disabledStash, null, ref));
        assertFalse(CellSceneBuilder.shouldQueueLivePlace(null, null, null, ref));
        assertTrue(nodeByRef.isEmpty());
        assertTrue(disabledStash.isEmpty());
        assertTrue(queue.isEmpty());
        assertTrue(CellSceneBuilder.shouldQueueLivePlace(nodeByRef, disabledStash, queue, ref));
        assertTrue(queue.isEmpty());
    }

    @Test
    void shouldQueueLivePlaceTwinRefNotDeduplicatedAgainstQueuedOriginal() {
        // Identity, not equality (mirror of enableWithTwinRefDoesNotConsume):
        // twin is a distinct object (twin != ref) with the same takeKey()
        // (frmr 7 + same refId + same pos[0..2], all copied by twinOf), so
        // containsIdentity(queue, twin) scans ref == twin -> false, miss=1.
        // Twin's own shouldPlace = 1*1*1*1*1 = 1 (twinOf copies refId/frmr/
        // pos; deleted=false, enabled=true defaults), both maps empty:
        // product 1 => true. The queued original itself: miss factor 0 =>
        // false. Equal keys must not deduplicate distinct refs.
        CellRef ref = ref("furn_de_r_table_01");
        CellRef twin = twinOf(ref);
        assertNotSame(ref, twin);
        assertEquals(ref.takeKey(), twin.takeKey());
        IdentityHashMap<CellRef, SceneNode> nodeByRef = new IdentityHashMap<>();
        IdentityHashMap<CellRef, Object> disabledStash = new IdentityHashMap<>();
        List<CellRef> queue = new ArrayList<>(List.of(ref));

        assertTrue(CellSceneBuilder.shouldQueueLivePlace(nodeByRef, disabledStash, queue, twin));
        assertFalse(CellSceneBuilder.shouldQueueLivePlace(nodeByRef, disabledStash, queue, ref));
        // No mutation: queue still holds only the original identity.
        assertEquals(1, queue.size());
        assertSame(ref, queue.get(0));
        assertTrue(nodeByRef.isEmpty());
        assertTrue(disabledStash.isEmpty());
    }

    // ---- farToggleNeedsRebuild / farRebuildFilter / retainFarPlacement ----
    // (batch-next17 Slice 1, stage 2: far-tile Enable/Disable)
    // Upstream @ f4bec41: objectpaging.cpp:793-795 disabled skip before
    // the size cull at :797-803 (retained disabled/culled records carry
    // visualEnabled=false); objectpaging.cpp:1040-1043 known-state miss
    // -> no rebuild; worldimp.cpp:723 early-out when already enabled.
    // Hand factors per test: farToggleNeedsRebuild = (visual != now);
    // the filter keeps a record iff visualEnabled * enabledNow.test(ref)
    // = 1; retain counts are plain map/list sizes before and after.

    private static CellSceneBuilder.FarPlacement farPlacement(CellRef ref, boolean visualEnabled) {
        CellSceneBuilder.FarPlacement p =
                new CellSceneBuilder.FarPlacement("meshes/test_far.nif", new Matrix4(), ref);
        p.visualEnabled = visualEnabled;
        return p;
    }

    @Test
    void farToggleNeedsRebuildTrueWhenStatesDiffer() {
        // differ = 1 in both directions: (true,false): true != false = 1;
        // (false,true): false != true = 1. A live Disable of a shown far
        // ref (visual true, callback flipped enabledNow false) and a live
        // Enable of a hidden one each enqueue exactly one tile rebuild.
        assertTrue(CellSceneBuilder.farToggleNeedsRebuild(true, false));
        assertTrue(CellSceneBuilder.farToggleNeedsRebuild(false, true));
    }

    @Test
    void farToggleNeedsRebuildFalseWhenStatesMatch() {
        // differ = 0 in both matches: (true,true): 0; (false,false): 0.
        // The JvmMwApp callbacks flip ref.enabled unconditionally
        // (:6009/:6021) before setRefEnabled, so a second Enable of an
        // already-shown far ref arrives (true,true) and must not rebuild
        // again -- the worldimp.cpp:723 known-state early-out analogue.
        assertFalse(CellSceneBuilder.farToggleNeedsRebuild(true, true));
        assertFalse(CellSceneBuilder.farToggleNeedsRebuild(false, false));
    }

    @Test
    void farRebuildFilterKeepsEnabledVisualRecordsInRetainedOrder() {
        // Keep factor visual*enabledNow per record: a: 1*1=1 keep;
        // b: 1*0=0 drop (visual shown, live flag now disabled);
        // c: 1*1=1 keep. Retained order preserved => [a, c], 3-1=2 kept.
        CellRef refA = ref("furn_de_r_table_01"); // enabled defaults true (CellRef.java:18)
        CellRef refB = ref("furn_de_r_table_02");
        refB.enabled = false;
        CellRef refC = ref("furn_de_r_table_03");
        CellSceneBuilder.FarPlacement a = farPlacement(refA, true);
        CellSceneBuilder.FarPlacement b = farPlacement(refB, true);
        CellSceneBuilder.FarPlacement c = farPlacement(refC, true);
        List<CellSceneBuilder.FarPlacement> retained = new ArrayList<>(List.of(a, b, c));

        List<CellSceneBuilder.FarPlacement> kept =
                CellSceneBuilder.farRebuildFilter(retained, r -> r.enabled);

        assertEquals(2, kept.size());
        assertSame(a, kept.get(0));
        assertSame(c, kept.get(1));
        // Pure filter: the retained list itself is untouched.
        assertEquals(3, retained.size());
        assertSame(b, retained.get(1));
    }

    @Test
    void farRebuildFilterRequiresBothVisualAndLiveEnabled() {
        // Truth table, keep iff visual*enabledNow = 1: (1,1)=1 keep;
        // (1,0)=0, (0,1)=0, (0,0)=0. The (0,1) row is the culled record:
        // enabled but size-culled at load, retained visualEnabled=false,
        // so it stays out of every rebuild.
        CellRef refTT = ref("tt");
        CellRef refTF = ref("tf");
        refTF.enabled = false;
        CellRef refFT = ref("ft");
        CellRef refFF = ref("ff");
        refFF.enabled = false;
        CellSceneBuilder.FarPlacement tt = farPlacement(refTT, true);
        CellSceneBuilder.FarPlacement tf = farPlacement(refTF, true);
        CellSceneBuilder.FarPlacement ft = farPlacement(refFT, false);
        CellSceneBuilder.FarPlacement ff = farPlacement(refFF, false);
        List<CellSceneBuilder.FarPlacement> retained =
                new ArrayList<>(List.of(tt, tf, ft, ff));

        List<CellSceneBuilder.FarPlacement> kept =
                CellSceneBuilder.farRebuildFilter(retained, r -> r.enabled);

        assertEquals(1, kept.size());
        assertSame(tt, kept.get(0));
    }

    @Test
    void farRebuildFilterEmptyNullListAndNullPredicateAreEmpty() {
        // Empty in => empty out (0 kept). Null list => empty, never null.
        // Null predicate => empty: nothing can be proven enabled, the
        // fail-closed shape of the stash statics' null guards above.
        assertEquals(0, CellSceneBuilder.farRebuildFilter(List.of(), r -> r.enabled).size());
        assertNotNull(CellSceneBuilder.farRebuildFilter(null, r -> r.enabled));
        assertEquals(0, CellSceneBuilder.farRebuildFilter(null, r -> r.enabled).size());
        CellRef refA = ref("furn_de_r_table_01");
        List<CellSceneBuilder.FarPlacement> retained =
                new ArrayList<>(List.of(farPlacement(refA, true)));
        assertEquals(0, CellSceneBuilder.farRebuildFilter(retained, null).size());
        assertEquals(1, retained.size());
    }

    @Test
    void farRebuildFilterSkipsNullElementAndNullRefRecord() {
        // Null element: skipped, not dereferenced. Null-ref record
        // (legacy two-arg shape, ref=null): skipped before the predicate
        // runs, so r -> r.enabled never sees null. Good record: 1*1=1
        // keep => result size 1, the good record itself.
        CellRef refGood = ref("furn_de_r_table_01");
        CellSceneBuilder.FarPlacement good = farPlacement(refGood, true);
        CellSceneBuilder.FarPlacement nullRef = farPlacement(null, true);
        List<CellSceneBuilder.FarPlacement> retained = new ArrayList<>();
        retained.add(null);
        retained.add(nullRef);
        retained.add(good);
        Predicate<CellRef> liveEnabled = r -> r.enabled;

        List<CellSceneBuilder.FarPlacement> kept =
                CellSceneBuilder.farRebuildFilter(retained, liveEnabled);

        assertEquals(1, kept.size());
        assertSame(good, kept.get(0));
    }

    @Test
    void retainFarPlacementStoresNewRecordInBothMaps() {
        // First retain: byTile[tileKey] 0->1 records, byRef 0->1 entries,
        // both holding the identical placement object; returns true.
        CellRef ref = ref("furn_de_r_table_01");
        CellSceneBuilder.FarPlacement p = farPlacement(ref, true);
        Map<Long, List<CellSceneBuilder.FarPlacement>> byTile = new HashMap<>();
        IdentityHashMap<CellRef, CellSceneBuilder.FarPlacement> byRef = new IdentityHashMap<>();
        long tileKey = 42L;

        assertTrue(CellSceneBuilder.retainFarPlacement(byTile, byRef, tileKey, p));

        assertEquals(1, byRef.size());
        assertSame(p, byRef.get(ref));
        assertEquals(1, byTile.get(tileKey).size());
        assertSame(p, byTile.get(tileKey).get(0));
    }

    @Test
    void retainFarPlacementSameIdentityReplacesRecord() {
        // Re-place of the same ref object: tile list holds p1 and other
        // (2 records), then p2 for ref replaces p1: list size stays
        // 2-1+1=2 with p1 gone, byRef size stays 2 with get(ref)=p2,
        // and the other ref's record is untouched.
        CellRef ref = ref("furn_de_r_table_01");
        CellRef other = ref("furn_de_r_table_02");
        CellSceneBuilder.FarPlacement p1 = farPlacement(ref, true);
        CellSceneBuilder.FarPlacement pOther = farPlacement(other, true);
        CellSceneBuilder.FarPlacement p2 = farPlacement(ref, false);
        Map<Long, List<CellSceneBuilder.FarPlacement>> byTile = new HashMap<>();
        IdentityHashMap<CellRef, CellSceneBuilder.FarPlacement> byRef = new IdentityHashMap<>();
        long tileKey = 42L;
        assertTrue(CellSceneBuilder.retainFarPlacement(byTile, byRef, tileKey, p1));
        assertTrue(CellSceneBuilder.retainFarPlacement(byTile, byRef, tileKey, pOther));

        assertTrue(CellSceneBuilder.retainFarPlacement(byTile, byRef, tileKey, p2));

        assertEquals(2, byRef.size());
        assertSame(p2, byRef.get(ref));
        assertSame(pOther, byRef.get(other));
        List<CellSceneBuilder.FarPlacement> tile = byTile.get(tileKey);
        assertEquals(2, tile.size());
        assertFalse(tile.contains(p1));
        assertTrue(tile.contains(p2));
        assertTrue(tile.contains(pOther));
    }

    @Test
    void retainFarPlacementTwinRefIsSeparateRecord() {
        // Identity, not takeKey: twin != ref with equal takeKey() (frmr 7
        // + same refId + same pos[0..2], copied by twinOf) still retains
        // as its own record: byRef 0->2 entries, tile list 0->2 records,
        // both placements present under their own ref identities.
        CellRef ref = ref("furn_de_r_table_01");
        CellRef twin = twinOf(ref);
        assertNotSame(ref, twin);
        assertEquals(ref.takeKey(), twin.takeKey());
        CellSceneBuilder.FarPlacement p = farPlacement(ref, true);
        CellSceneBuilder.FarPlacement pTwin = farPlacement(twin, false);
        Map<Long, List<CellSceneBuilder.FarPlacement>> byTile = new HashMap<>();
        IdentityHashMap<CellRef, CellSceneBuilder.FarPlacement> byRef = new IdentityHashMap<>();
        long tileKey = 42L;

        assertTrue(CellSceneBuilder.retainFarPlacement(byTile, byRef, tileKey, p));
        assertTrue(CellSceneBuilder.retainFarPlacement(byTile, byRef, tileKey, pTwin));

        assertEquals(2, byRef.size());
        assertSame(p, byRef.get(ref));
        assertSame(pTwin, byRef.get(twin));
        assertEquals(2, byTile.get(tileKey).size());
        assertTrue(byTile.get(tileKey).contains(p));
        assertTrue(byTile.get(tileKey).contains(pTwin));
    }

    @Test
    void retainFarPlacementNullsAreNoOp() {
        // Each null (either map, the placement, or its ref) forces false
        // with no mutation, the stash-statics guard shape above. A valid
        // call afterwards still stores: 0->1 in both maps.
        CellRef ref = ref("furn_de_r_table_01");
        CellSceneBuilder.FarPlacement p = farPlacement(ref, true);
        CellSceneBuilder.FarPlacement nullRef = farPlacement(null, true);
        Map<Long, List<CellSceneBuilder.FarPlacement>> byTile = new HashMap<>();
        IdentityHashMap<CellRef, CellSceneBuilder.FarPlacement> byRef = new IdentityHashMap<>();

        assertFalse(CellSceneBuilder.retainFarPlacement(null, byRef, 42L, p));
        assertFalse(CellSceneBuilder.retainFarPlacement(byTile, null, 42L, p));
        assertFalse(CellSceneBuilder.retainFarPlacement(byTile, byRef, 42L, null));
        assertFalse(CellSceneBuilder.retainFarPlacement(byTile, byRef, 42L, nullRef));
        assertTrue(byTile.isEmpty());
        assertTrue(byRef.isEmpty());

        assertTrue(CellSceneBuilder.retainFarPlacement(byTile, byRef, 42L, p));
        assertEquals(1, byRef.size());
        assertSame(p, byRef.get(ref));
        assertEquals(1, byTile.get(42L).size());
    }

    // ---- setLightsEnabled (batch-next18 Slice 3, Area D: light back-link) ----
    // OpenMW apps/openmw/mwworld/worldimp.cpp:718-738 @ f4bec41 (enable:
    // early-out :723, flag :725, addObjectToScene :727-729) and :758-785
    // (disable: RefData::disable :770, removeObjectFromScene :779-784);
    // apps/openmw/mwworld/scene.cpp:1056-1079 @ f4bec41 (cleanup incl.
    // rendering removal :1075). No literal upstream analogue for the
    // Java flag (upstream removes the node); the flag is the bounded
    // equivalent. Hand counts per test: return = lights with
    // cellRef == ref (identity) whose enabled actually changes;
    // identity misses and already-in-state lights contribute 0.

    private static CellLight lightWith(CellRef ref) {
        CellLight light = new CellLight();
        light.cellRef = ref;
        return light;
    }

    @Test
    void freshCellLightEnabledDefaultsTrue() {
        // Planned field `public boolean enabled = true` on CellLight:
        // a fresh light starts enabled (1), and its back-link is unset
        // (null) until finishLight binds pending.ref. Unbound lights
        // therefore behave exactly as today.
        CellLight light = new CellLight();
        assertTrue(light.enabled);
        assertNull(light.cellRef);
    }

    @Test
    void setLightsEnabledFlipsOnlySameRefIdentity() {
        // Disable refA over [a1, twinLight, a2, unbound]: a1 changes
        // true->false (1), twinLight misses (twin != refA, 0), a2 changes
        // (1), unbound misses (null != refA, 0): changed = 1+0+1+0 = 2.
        // Twin is distinct (twin != refA) with equal takeKey() (frmr 7 +
        // same refId + same pos copies via twinOf): identity, never
        // takeKey equality, decides the match.
        CellRef refA = ref("light_de_lamp_01");
        CellRef twin = twinOf(refA);
        assertNotSame(refA, twin);
        assertEquals(refA.takeKey(), twin.takeKey());
        CellLight a1 = lightWith(refA);
        CellLight a2 = lightWith(refA);
        CellLight twinLight = lightWith(twin);
        CellLight unbound = new CellLight();
        List<CellLight> lights = new ArrayList<>(List.of(a1, twinLight, a2, unbound));

        assertEquals(2, CellSceneBuilder.setLightsEnabled(lights, refA, false));

        assertFalse(a1.enabled);
        assertFalse(a2.enabled);
        // Twin and unbound never flip, and membership/order is untouched:
        // 4 lights before, 4 after, same identities at the same indices.
        assertTrue(twinLight.enabled);
        assertTrue(unbound.enabled);
        assertEquals(4, lights.size());
        assertSame(a1, lights.get(0));
        assertSame(twinLight, lights.get(1));
        assertSame(a2, lights.get(2));
        assertSame(unbound, lights.get(3));
    }

    @Test
    void setLightsEnabledCountsOnlyChanges() {
        // Two lights bound to ref, both start enabled=true:
        // enable: changes 0+0 = 0 (already enabled, nothing changes);
        // disable: 1+1 = 2; disable again: 0+0 = 0; enable: 1+1 = 2
        // (false->true restores enabled=true); enable again: 0+0 = 0.
        // The return counts changes, not matches.
        CellRef ref = ref("light_de_lamp_01");
        CellLight l1 = lightWith(ref);
        CellLight l2 = lightWith(ref);
        List<CellLight> lights = new ArrayList<>(List.of(l1, l2));

        assertEquals(0, CellSceneBuilder.setLightsEnabled(lights, ref, true));
        assertTrue(l1.enabled);
        assertTrue(l2.enabled);

        assertEquals(2, CellSceneBuilder.setLightsEnabled(lights, ref, false));
        assertFalse(l1.enabled);
        assertFalse(l2.enabled);

        assertEquals(0, CellSceneBuilder.setLightsEnabled(lights, ref, false));
        assertFalse(l1.enabled);
        assertFalse(l2.enabled);

        assertEquals(2, CellSceneBuilder.setLightsEnabled(lights, ref, true));
        assertTrue(l1.enabled);
        assertTrue(l2.enabled);

        assertEquals(0, CellSceneBuilder.setLightsEnabled(lights, ref, true));
        assertTrue(l1.enabled);
        assertTrue(l2.enabled);
        assertEquals(2, lights.size());
    }

    @Test
    void setLightsEnabledNullListOrRefIsNoOp() {
        // Null list or null ref: changed = 0 by the stash-statics
        // null-guard shape, no mutation, no throw. Empty list: no
        // lights to match, 0. Hand count for the valid call afterwards:
        // only light (cellRef == ref, true->false) contributes 1,
        // otherLight misses (0), so changed = 1+0 = 1.
        CellRef ref = ref("light_de_lamp_01");
        CellRef other = ref("light_de_lamp_02");
        CellLight light = lightWith(ref);
        CellLight otherLight = lightWith(other);
        List<CellLight> lights = new ArrayList<>(List.of(light, otherLight));

        assertEquals(0, CellSceneBuilder.setLightsEnabled(null, ref, false));
        assertEquals(0, CellSceneBuilder.setLightsEnabled(lights, null, false));
        assertEquals(0, CellSceneBuilder.setLightsEnabled(lights, null, true));
        assertEquals(0, CellSceneBuilder.setLightsEnabled(null, null, false));
        assertEquals(0, CellSceneBuilder.setLightsEnabled(List.of(), ref, false));
        assertTrue(light.enabled);
        assertTrue(otherLight.enabled);
        assertEquals(2, lights.size());
        assertSame(light, lights.get(0));
        assertSame(otherLight, lights.get(1));

        assertEquals(1, CellSceneBuilder.setLightsEnabled(lights, ref, false));
        assertFalse(light.enabled);
        assertTrue(otherLight.enabled);
    }

    @Test
    void setLightsEnabledRefsFlipIndependentlyAndStayListed() {
        // [a1, b1, a2, unbound], a* bound to refA, b1 bound to refB:
        // disable A: a1 1 + b1 0 + a2 1 + unbound 0 = 2;
        // disable B: 0+1+0+0 = 1; enable A: 1+0+1+0 = 2;
        // enable B: 0+1+0+0 = 1. Size stays 4 and order is identical
        // after every call -- the flag flips in place (item-light-
        // shaped entries stay listed; membership remains
        // detach/reattach's job) and neither ref's toggle touches
        // the other's lights.
        CellRef refA = ref("light_de_lamp_01");
        CellRef refB = ref("light_de_lamp_02");
        CellLight a1 = lightWith(refA);
        CellLight b1 = lightWith(refB);
        CellLight a2 = lightWith(refA);
        CellLight unbound = new CellLight();
        List<CellLight> lights = new ArrayList<>(List.of(a1, b1, a2, unbound));

        assertEquals(2, CellSceneBuilder.setLightsEnabled(lights, refA, false));
        assertFalse(a1.enabled);
        assertFalse(a2.enabled);
        assertTrue(b1.enabled);
        assertTrue(unbound.enabled);

        assertEquals(1, CellSceneBuilder.setLightsEnabled(lights, refB, false));
        assertFalse(b1.enabled);
        assertTrue(unbound.enabled);

        assertEquals(2, CellSceneBuilder.setLightsEnabled(lights, refA, true));
        assertTrue(a1.enabled);
        assertTrue(a2.enabled);
        assertFalse(b1.enabled);

        assertEquals(1, CellSceneBuilder.setLightsEnabled(lights, refB, true));
        assertTrue(b1.enabled);
        assertTrue(unbound.enabled);

        assertEquals(4, lights.size());
        assertSame(a1, lights.get(0));
        assertSame(b1, lights.get(1));
        assertSame(a2, lights.get(2));
        assertSame(unbound, lights.get(3));
    }
}

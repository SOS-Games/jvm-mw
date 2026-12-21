package io.github.jvmmw.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Batch next12 slice 1 — telekinesis completion: ACTI arbitration in
 * {@code lookedRef} plus the GMST {@code iMaxActivateDist} cheap variant.
 * Headless seam only, per contract: the real production
 * {@code CellSceneBuilder.pickWinner} helper (extracted by the parent from
 * the {@code lookedRef} chain) and the real {@link DoorSwing} statics, over
 * plain float tables. No scene nodes: the AABB picks themselves
 * ({@code nearestActi}, the per-type {@code nearest} scans) need live
 * scene nodes and are not headless — the same stated limitation as
 * {@code TelekinesisTrapTest.java:25-27} — so they get the GL-manual
 * close-out check below instead of a mirror here.
 *
 * <p>Parent wiring under test (post-edit API, compile failure until it
 * lands is expected): package-private static
 * {@code CellSceneBuilder.pickWinner(doorDist, contDist, itemDist,
 * actorDist, actiDist)} encoding 0=none / 1=actor / 2=door / 3=cont /
 * 4=item / 5=acti, replicating the exact pre-edit {@code lookedRef} order
 * (CellSceneBuilder.java:1268-1284 @ pre-edit): actor iff strictly less
 * than all four; else door iff {@code <=} cont/item/acti; else cont iff
 * {@code <=} item/acti; else item iff {@code <=} acti; else acti iff
 * finite; else none, with {@code +INF} for null picks. This test also pins
 * the one-line {@code :1272} fix (early return gains {@code && acti == null}):
 * the ACTI-only row below returned null before the fix even when
 * {@code nearestActi} had found an activator, breaking scripted ACTI
 * activation on the E-key branch and security attempts on ACTI-only picks
 * at every range.
 *
 * <p>GMST half under test: {@code DoorSwing.maxActivateDistance(Object)}
 * (Number with value &gt; 0 → its float value; null, String, any other
 * non-Number, or &le; 0 → {@code MAX_ACTIVATE}) and the overload
 * {@code DoorSwing.telekinesisMaxDistance(float base, float magnitude)}
 * (base + magnitude * 22; the existing 1-arg at DoorSwing.java:33-35
 * delegates with {@code MAX_ACTIVATE}). {@code MAX_ACTIVATE = 192f}
 * (DoorSwing.java:27) stays as the fallback constant, so the existing pins
 * survive verbatim ({@code TelekinesisTrapTest.java:76-81,94-108},
 * {@code TrapCompletionTest.java:294}).
 *
 * <p>Upstream anchors @ f4bec41: {@code getMaxActivationDistance()} returns
 * the {@code activate-dist} override if &ge; 0 else the GMST
 * {@code iMaxActivateDist} as int (worldimp.cpp:883-891); the pick is
 * extended by {@code feetToGameUnits(magnitude)} (:916) and beyond-base
 * hits are rejected unless {@code allowTelekinesis} (:918-920). Default
 * allow = true (mwworld/class.hpp:312 @ f4bec41); Door overrides false
 * only for untrapped+unlocked teleport (mwclass/door.cpp:247-253);
 * Actor false (mwclass/actor.cpp:60-63); items/ACTI need no beyond-range
 * gate. Upstream {@code getFocusObject(maxDistance, ignorePlayer)}
 * (:1703-1727) is a single nearest raycast; the defect was purely in the
 * Java per-type approximation's early return. Java beyond-range compares
 * at CellSceneBuilder.java:1151/:1157/:1165 (pre-edit) keep comparing
 * against the base (not the telekinesis-extended pick distance), matching
 * :918-920; {@code MAX_ACTIVATE} there becomes the GMST base via the new
 * helper in the parent edit.
 *
 * <p>Batch next16 slice 3 — {@code lookedNpc} and {@code corpseLootLooking}
 * migrate onto {@code pickWinner} (parent-owned wiring; this file pins the
 * float arithmetic only): {@code lookedNpc} (CellSceneBuilder.java:1243-1257)
 * becomes {@code pickWinner(doorDist, contDist, itemDist, actorDist,
 * Float.POSITIVE_INFINITY) == 1 ? actor.npc : null} with the {@code actor ==
 * null || actor.npc == null} guard kept outside; {@code corpseLootLooking}
 * (CellSceneBuilder.java:1413-1432) becomes {@code pickWinner(doorDist,
 * contDist, itemDist, corpse.dist, Float.POSITIVE_INFINITY) == 1 ?
 * corpse.placed : null} with the corpse-first early return kept outside.
 * {@code pickWinner} itself (CellSceneBuilder.java:1288-1308) is unchanged,
 * so these rows compile against today's helper; they pin the migrated
 * sites' arithmetic, not yet their rewired bodies. Upstream anchors
 * @ f4bec41: {@code getFocusObject(maxDist)} is one
 * {@code castCameraToViewportRay(0.5, 0.5, ...)} (worldimp.cpp:1717)
 * returning the nearest hit (worldimp.cpp:1719), no per-type chain
 * (worldimp.cpp:1703-1727); the telekinesis-extended cap and beyond-base
 * reject (worldimp.cpp:893-922 @ f4bec41, cap at :916, reject at
 * :918-920) stay deferred context. Limitation: the AABB {@code nearest}
 * scans, the {@code actor.npc} guard, and the corpse null early return
 * need live scene state and stay GL-manual; headless rows below pin only
 * the {@code actiDist = +INF} float equivalence. GL-manual half:
 * crosshair NPC tied with a door edge-on still gates dialogue exactly as
 * before (actor loses ties); dead-NPC corpse tied with door/container/
 * item at the same marked distance still refuses loot; an activator
 * nearer than the NPC/corpse still does not suppress dialogue/loot in
 * these two sites (ACTI excluded).
 *
 * <p>Stated limitations / deferred halves (contract slice 1): no
 * {@code activate-dist} CLI/config override (upstream worldimp.cpp:885-886,
 * no Java config surface verified); no GUI-mode focus paths
 * ({@code iMaxInfoDist}, console ×50 at worldimp.cpp:900-905); of the
 * four duplicated arbitration sites, {@code lookedNpc} and
 * {@code corpseLootLooking} migrate onto {@code pickWinner} in batch
 * next16 slice 3 (see above); {@code activateLooking} (ACTI inclusion)
 * and {@code lookedBookItem} (book wins ties) stay unrefactored pending
 * explicit parity decisions; the 1-arg {@code nearest}
 * overloads defaulting to {@code MAX_ACTIVATE} keep their caller trace
 * incomplete; exterior far-tile cells may carry no {@code gmsts} (assigned
 * only to the center cell), which the 192 fallback covers. GL-manual half,
 * required at close-out: (a) interior with a scripted ACTI, crosshair it
 * with no door/container/item on the ray, press E — script runs (before
 * the fix: nothing); (b) lockpick/security tool on an ACTI-adjacent target
 * via the {@code playerSecurityAttempt} path; (c) telekinesis spell
 * active: door at ~300 units opens, trapped door beyond 192 fires the
 * self-arm — vanilla GMST 192, so (c) also proves no default regression.
 */
class TelekinesisPickTest {

    private static final float INF = Float.POSITIVE_INFINITY;

    // pickWinner encoding per contract: 0=none 1=actor 2=door 3=cont 4=item 5=acti.
    private static final int NONE = 0;
    private static final int ACTOR = 1;
    private static final int DOOR = 2;
    private static final int CONT = 3;
    private static final int ITEM = 4;
    private static final int ACTI = 5;

    // ---- (a) Regression pin for the CellSceneBuilder.java:1272 defect ----
    // Pre-edit, door/cont/item all null returned null before the ACTI
    // fallthrough (CellSceneBuilder.java:1272-1274), so an ACTI-only pick
    // read null at every range. Post-edit the chain falls through to ACTI.

    @Test
    void actiOnlyPickWins() {
        // door, cont, item, actor all absent (+INF); acti finite at 150.
        assertEquals(ACTI, CellSceneBuilder.pickWinner(INF, INF, INF, INF, 150f));
    }

    @Test
    void actiOnlyPickWinsAtAnyRangeInTable() {
        assertEquals(ACTI, CellSceneBuilder.pickWinner(INF, INF, INF, INF, 1f));
        assertEquals(ACTI, CellSceneBuilder.pickWinner(INF, INF, INF, INF, 192f));
        assertEquals(ACTI, CellSceneBuilder.pickWinner(INF, INF, INF, INF, 300f));
    }

    // ---- (b) No pick at all ----

    @Test
    void allInfinitePicksNone() {
        assertEquals(NONE, CellSceneBuilder.pickWinner(INF, INF, INF, INF, INF));
    }

    // ---- (c) Actor strict-win; actor loses every exact tie ----

    @Test
    void actorStrictWinBeatsAllFour() {
        assertEquals(ACTOR, CellSceneBuilder.pickWinner(100f, 100f, 100f, 50f, 100f));
        // Actor strictly nearer than the ACTI alone also wins.
        assertEquals(ACTOR, CellSceneBuilder.pickWinner(INF, INF, INF, 149f, 150f));
        // Just inside a tie is still a strict win.
        assertEquals(ACTOR, CellSceneBuilder.pickWinner(50f, INF, INF, 49.999f, INF));
    }

    @Test
    void actorLosesExactTieToDoor() {
        // Pre-edit lookedRef shape (CellSceneBuilder.java:1268-1269) — actor needs strict <.
        assertEquals(DOOR, CellSceneBuilder.pickWinner(50f, INF, INF, 50f, INF));
    }

    @Test
    void actorLosesExactTiesToContItemAndActi() {
        assertEquals(CONT, CellSceneBuilder.pickWinner(INF, 50f, INF, 50f, INF));
        assertEquals(ITEM, CellSceneBuilder.pickWinner(INF, INF, 50f, 50f, INF));
        assertEquals(ACTI, CellSceneBuilder.pickWinner(INF, INF, INF, 150f, 150f));
    }

    @Test
    void absentActorNeverWins() {
        assertEquals(DOOR, CellSceneBuilder.pickWinner(80f, INF, INF, INF, INF));
    }

    // ---- (d) Tie order door <= cont <= item <= acti ----

    @Test
    void fourWayExactTieGoesToDoor() {
        assertEquals(DOOR, CellSceneBuilder.pickWinner(100f, 100f, 100f, INF, 100f));
    }

    @Test
    void contItemActiTieGoesToCont() {
        assertEquals(CONT, CellSceneBuilder.pickWinner(200f, 100f, 100f, INF, 100f));
        assertEquals(CONT, CellSceneBuilder.pickWinner(200f, 100f, 200f, INF, 200f));
    }

    @Test
    void itemActiTieGoesToItem() {
        assertEquals(ITEM, CellSceneBuilder.pickWinner(200f, 200f, 100f, INF, 100f));
        assertEquals(ITEM, CellSceneBuilder.pickWinner(200f, 200f, 100f, INF, 200f));
    }

    @Test
    void actiSmallestAmongFourWins() {
        assertEquals(ACTI, CellSceneBuilder.pickWinner(200f, 200f, 200f, INF, 100f));
    }

    // ---- (e) Finite ACTI that is larger still loses ----

    @Test
    void largerFiniteActiLosesToDoorContAndItem() {
        assertEquals(DOOR, CellSceneBuilder.pickWinner(100f, INF, INF, INF, 300f));
        assertEquals(CONT, CellSceneBuilder.pickWinner(INF, 100f, INF, INF, 300f));
        assertEquals(ITEM, CellSceneBuilder.pickWinner(INF, INF, 100f, INF, 300f));
    }

    // ---- (f) Single finite pick among absences ----

    @Test
    void singleFiniteDoorContItemWin() {
        assertEquals(DOOR, CellSceneBuilder.pickWinner(80f, INF, INF, INF, INF));
        assertEquals(CONT, CellSceneBuilder.pickWinner(INF, 80f, INF, INF, INF));
        assertEquals(ITEM, CellSceneBuilder.pickWinner(INF, INF, 80f, INF, INF));
    }

    // ---- (g) GMST base helper over real DoorSwing statics ----
    // Upstream reads the GMST int (worldimp.cpp:888-890 @ f4bec41); Java
    // carries it in the cell gmsts map (key "imaxactivatedist"), so the
    // helper accepts any Number and falls back to MAX_ACTIVATE otherwise.

    @Test
    void maxActivateDistanceFromNumericGmst() {
        assertEquals(256f, DoorSwing.maxActivateDistance(Integer.valueOf(256)), 1e-6f);
        assertEquals(256f, DoorSwing.maxActivateDistance(Float.valueOf(256f)), 1e-6f);
        assertEquals(256f, DoorSwing.maxActivateDistance(Double.valueOf(256.0)), 1e-6f);
        assertEquals(256f, DoorSwing.maxActivateDistance(Long.valueOf(256L)), 1e-6f);
        assertEquals(100f, DoorSwing.maxActivateDistance(Integer.valueOf(100)), 1e-6f);
    }

    @Test
    void maxActivateDistanceFallbacksToMaxActivate() {
        // The retained fallback constant itself (DoorSwing.java:27).
        assertEquals(192f, DoorSwing.MAX_ACTIVATE);

        assertEquals(192f, DoorSwing.maxActivateDistance(null), 1e-6f);
        // A numeric-looking String is not a Number: fallback, never parsed.
        assertEquals(192f, DoorSwing.maxActivateDistance("256"), 1e-6f);
        assertEquals(192f, DoorSwing.maxActivateDistance(Boolean.TRUE), 1e-6f);
        // Zero and negative GMST values take the fallback (parent owns the
        // <= 0 guard; upstream has no such guard on the stored int).
        assertEquals(192f, DoorSwing.maxActivateDistance(Integer.valueOf(0)), 1e-6f);
        assertEquals(192f, DoorSwing.maxActivateDistance(Integer.valueOf(-5)), 1e-6f);
        assertEquals(192f, DoorSwing.maxActivateDistance(Float.valueOf(0f)), 1e-6f);
        assertEquals(DoorSwing.MAX_ACTIVATE, DoorSwing.maxActivateDistance(null), 1e-6f);
    }

    // ---- (h) Telekinesis extension over an explicit base ----
    // worldimp.cpp:916 @ f4bec41: base + feetToGameUnits(magnitude)
    // = base + magnitude * 22 (see TelekinesisTrapTest (a)).

    @Test
    void telekinesisMaxDistanceExtendsExplicitBase() {
        assertEquals(476f, DoorSwing.telekinesisMaxDistance(256f, 10f), 1e-6f);
        assertEquals(192f, DoorSwing.telekinesisMaxDistance(192f, 0f), 1e-6f);
        assertEquals(256f, DoorSwing.telekinesisMaxDistance(256f, 0f), 1e-6f);
        // GMST base feeds straight through the extension.
        assertEquals(476f, DoorSwing.telekinesisMaxDistance(
                DoorSwing.maxActivateDistance(Integer.valueOf(256)), 10f), 1e-6f);
    }

    @Test
    void telekinesisMaxDistanceAtFallbackBaseMatchesOldOneArgTable() {
        // The deleted 1-arg overload delegated with MAX_ACTIVATE; the
        // same table now goes through the explicit 192f base.
        assertEquals(192f, DoorSwing.telekinesisMaxDistance(192f, 0f), 1e-6f);
        assertEquals(412f, DoorSwing.telekinesisMaxDistance(192f, 10f), 1e-6f);
        assertEquals(DoorSwing.MAX_ACTIVATE, DoorSwing.telekinesisMaxDistance(192f, 0f), 1e-6f);
    }

    // ---- (i) Batch next16 slice 3: lookedNpc shape, actiDist = +INF ----
    // OpenMW apps/openmw/mwworld/worldimp.cpp:1703-1727 @ f4bec41: one
    // center raycast, nearest hit returned (:1717/:1719), no per-type
    // chain; the rows below pin the Java float equivalence only.
    // Pre-migration lookedNpc (CellSceneBuilder.java:1243-1257) returned
    // actor.npc iff actor != null && actor.npc != null (guard :1249-1251,
    // kept outside pickWinner) and actor.dist < doorDist && actor.dist <
    // contDist && actor.dist < itemDist (:1255-1256), with +INF for null
    // picks (:1252-1254). pickWinner(door, cont, item, actor, +INF) == 1
    // adds only actor finite (true for any scanned dist) and actor < +INF,
    // so the two forms agree; every row asserts the exact winner code.

    @Test
    void lookedNpcShapeActorStrictWinWithActiExcluded() {
        // Actor 50 vs door/cont/item 100, acti +INF: branch 1 needs
        // 50 finite && 50 < 100 && 50 < 100 && 50 < 100 && 50 < INF,
        // all true => 1. Old form: 50 < 100 x3 => npc. Same outcome.
        assertEquals(ACTOR, CellSceneBuilder.pickWinner(100f, 100f, 100f, 50f, INF));
        // Actor 80 vs door 120 alone: 80 < 120 && 80 < INF x3 => 1.
        assertEquals(ACTOR, CellSceneBuilder.pickWinner(120f, INF, INF, 80f, INF));
    }

    @Test
    void lookedNpcShapeActorAloneWins() {
        // Actor 80, every rival absent (+INF): 80 < INF x4 => 1.
        // Old form: 80 < INF x3 => npc. Same outcome.
        assertEquals(ACTOR, CellSceneBuilder.pickWinner(INF, INF, INF, 80f, INF));
    }

    @Test
    void lookedNpcShapeActorTieLossesWithActiExcluded() {
        // Door tie at 50: branch 1 fails (50 < 50 is false); branch 2:
        // 50 finite && 50 <= INF && 50 <= INF && 50 <= INF => 2 (!= 1).
        // Old form: 50 < 50 false => null. Same outcome.
        assertEquals(DOOR, CellSceneBuilder.pickWinner(50f, INF, INF, 50f, INF));
        // Cont tie at 50: branch 1 fails (50 < 50 cont); branch 2 skipped
        // (door INF not finite); branch 3: 50 <= INF && 50 <= INF => 3.
        assertEquals(CONT, CellSceneBuilder.pickWinner(INF, 50f, INF, 50f, INF));
        // Item tie at 50: branch 1 fails (50 < 50 item); branches 2-3
        // skipped (INF not finite); branch 4: 50 <= INF => 4 (!= 1).
        assertEquals(ITEM, CellSceneBuilder.pickWinner(INF, INF, 50f, 50f, INF));
    }

    @Test
    void lookedNpcShapeNearerRivalBeatsActor() {
        // Actor 80 vs door 30: branch 1 fails (80 < 30 false); branch 2:
        // 30 <= INF x3 => 2. Old form: 80 < 30 false => null.
        assertEquals(DOOR, CellSceneBuilder.pickWinner(30f, INF, INF, 80f, INF));
        // Actor 80 vs cont 30: branch 3: 30 <= INF && 30 <= INF => 3.
        assertEquals(CONT, CellSceneBuilder.pickWinner(INF, 30f, INF, 80f, INF));
        // Actor 80 vs item 30: branch 4: 30 <= INF => 4.
        assertEquals(ITEM, CellSceneBuilder.pickWinner(INF, INF, 30f, 80f, INF));
    }

    // ---- (j) Batch next16 slice 3: corpseLootLooking shape ----
    // Corpse dist sits in the actor slot, actiDist = +INF, no living
    // actor candidate. Pre-migration corpseLootLooking
    // (CellSceneBuilder.java:1413-1432) vetoed the corpse when any of
    // door/cont/item was <= corpse.dist (:1420-1430, corpse null early
    // return :1414-1417 kept outside), i.e. it returned the corpse iff
    // door > corpse && cont > corpse && item > corpse with +INF for
    // null picks. pickWinner(door, cont, item, corpse, +INF) == 1 iff
    // corpse finite && corpse < door && corpse < cont && corpse < item
    // && corpse < INF: the same strict-greater form read backwards
    // (finite holds for any scanned corpse dist), so zero flips.

    @Test
    void corpseShapeStrictWin() {
        // Corpse slot 40 vs door/cont/item 90, acti +INF: branch 1:
        // 40 < 90 && 40 < 90 && 40 < 90 && 40 < INF => 1.
        // Old vetoes: 90 <= 40 false x3 => corpse. Same outcome.
        assertEquals(ACTOR, CellSceneBuilder.pickWinner(90f, 90f, 90f, 40f, INF));
    }

    @Test
    void corpseShapeAloneWins() {
        // Corpse slot 60, every rival absent (+INF): 60 < INF x4 => 1.
        // Old form: no veto fires => corpse. Same outcome.
        assertEquals(ACTOR, CellSceneBuilder.pickWinner(INF, INF, INF, 60f, INF));
    }

    @Test
    void corpseShapeExactTieVetoes() {
        // Door at exactly corpse 60: branch 1 fails (60 < 60 door false);
        // branch 2: 60 <= INF x3 => 2 (!= 1). Old form: door 60 <= 60
        // vetoes => null. Same outcome.
        assertEquals(DOOR, CellSceneBuilder.pickWinner(60f, INF, INF, 60f, INF));
        // Cont tie: branch 3: 60 <= INF && 60 <= INF => 3 (!= 1);
        // old form: cont 60 <= 60 vetoes => null.
        assertEquals(CONT, CellSceneBuilder.pickWinner(INF, 60f, INF, 60f, INF));
        // Item tie: branch 4: 60 <= INF => 4 (!= 1); old form: item
        // 60 <= 60 vetoes => null.
        assertEquals(ITEM, CellSceneBuilder.pickWinner(INF, INF, 60f, 60f, INF));
    }

    @Test
    void corpseShapeNearerRivalVetoes() {
        // Corpse slot 60 vs door 30: branch 1 fails (60 < 30 false);
        // branch 2: 30 <= INF x3 => 2. Old form: 30 <= 60 vetoes => null.
        assertEquals(DOOR, CellSceneBuilder.pickWinner(30f, INF, INF, 60f, INF));
        // Corpse slot 60 vs cont 30: branch 3: 30 <= INF x2 => 3.
        assertEquals(CONT, CellSceneBuilder.pickWinner(INF, 30f, INF, 60f, INF));
        // Corpse slot 60 vs item 30: branch 4: 30 <= INF => 4.
        assertEquals(ITEM, CellSceneBuilder.pickWinner(INF, INF, 30f, 60f, INF));
    }

    @Test
    void corpseShapeAllInfPicksNone() {
        // Every slot +INF (corpse slot = no corpse): branch 1 needs a
        // finite actor slot (INF fails); branches 2-4 need a finite
        // door/cont/item (all INF fails); branch 5 needs finite acti
        // (INF fails) => 0. The corpse == null early return stays
        // outside pickWinner; this row pins absent-everything only.
        assertEquals(NONE, CellSceneBuilder.pickWinner(INF, INF, INF, INF, INF));
    }

    // ---- (k) Why the migrated sites must pass actiDist = +INF ----
    // Neither pre-migration site scanned an activator, so ACTI stays
    // excluded by construction. This contrast row pins that passing a
    // finite actiDist instead would flip the winner away from the
    // actor slot, i.e. the +INF argument is load-bearing, not cosmetic.

    @Test
    void finiteActiNearerThanActorSlotWouldWinSoMigratedSitesPassInf() {
        // Door/cont/item 100, actor slot 50, acti 30: branch 1 fails
        // (50 < 30 acti false); branch 2 fails (100 <= 30 acti false);
        // branch 3 fails (100 <= 100 item true but 100 <= 30 acti
        // false); branch 4 fails (100 <= 30 false); branch 5: acti 30
        // finite => 5 (!= 1). With actiDist = +INF the same first four
        // dists give 1 (see lookedNpcShapeActorStrictWinWithActiExcluded).
        assertEquals(ACTI, CellSceneBuilder.pickWinner(100f, 100f, 100f, 50f, 30f));
    }
}

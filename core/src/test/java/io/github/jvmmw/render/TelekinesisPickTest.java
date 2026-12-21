package io.github.jvmmw.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
 * float arithmetic only), initially with {@code actiDist = +INF}:
 * {@code lookedNpc} becomes {@code pickWinner(doorDist, contDist, itemDist,
 * actor.dist, +INF) == 1 ? actor.npc : null} with the {@code actor == null
 * || actor.npc == null} guard kept outside; {@code corpseLootLooking}
 * becomes {@code pickWinner(doorDist, contDist, itemDist, corpse.dist,
 * +INF) == 1 ? corpse.placed : null} with the corpse-first early return
 * kept outside. {@code pickWinner} itself (CellSceneBuilder.java:1316-1336
 * today) is unchanged by that migration or by batch next19 slice 3 below,
 * so these rows compile against today's helper; they pin the migrated
 * sites' arithmetic, not their rewired bodies. Upstream anchors
 * @ f4bec41: {@code getFocusObject(maxDist)} is one
 * {@code castCameraToViewportRay(0.5, 0.5, ...)} (worldimp.cpp:1717)
 * returning the nearest hit (worldimp.cpp:1719), no per-type chain
 * (worldimp.cpp:1703-1727); the telekinesis-extended cap
 * (worldimp.cpp:893-922 @ f4bec41, cap at :916) is already wired, and the
 * beyond-base door reject (:918-920) lands in batch next18 slice 1 (see
 * below; the actor half stays deferred). Limitation: the AABB {@code nearest}
 * scans, the {@code actor.npc} guard, and the corpse null early return
 * need live scene state and stay GL-manual; headless rows in blocks (i)/(j)
 * pin only the {@code actiDist = +INF} float equivalence of that stage.
 * GL-manual half of that stage (superseded for the ACTI cases by batch
 * next19 slice 3 below): crosshair NPC tied with a door edge-on still
 * gates dialogue exactly as before (actor loses ties); dead-NPC corpse
 * tied with door/container/item at the same marked distance still
 * refuses loot. The former "an activator nearer than the NPC/corpse
 * still does not suppress dialogue/loot (ACTI excluded)" case flips in
 * batch next19 slice 3: those two sites now pass the finite
 * {@code actiDist} from {@code nearestActi}, so a strictly nearer (or,
 * for the actor slot, exactly tied) activator yields null and the E
 * chain offers the ACTI to scripted activation instead — see block (n).
 *
 * <p>Batch next18 slice 1 — pick defect fixes S1 (ACTI blocks in
 * {@code activateLooking}), S2 (book loses door/cont ties in
 * {@code lookedBookItem}) and S4-door (beyond-base teleport-door reject
 * in {@code lookedRef} plus the post-gate re-read in
 * {@code activateLooking}). Parent-owned wiring (this file mirrors it,
 * never claims it exists; the {@code allowTelekinesisDoor} rows do not
 * compile until it lands, the {@code pickWinner} rows pin arithmetic
 * that already compiles): {@code DoorSwing} gains
 * {@code public static boolean allowTelekinesisDoor(boolean teleport,
 * boolean locked, String trap)} beside {@code telekinesisMaxDistance}
 * (DoorSwing.java:58-60 today) returning
 * {@code !(teleport && !locked && (trap == null || trap.isEmpty()))},
 * cited {@code // OpenMW mwclass/door.cpp:247-253 @ f4bec41} (call-site
 * fields: {@code DoorSwing.Placed.teleport} at DoorSwing.java:75,
 * {@code CellRef.locked} at esm/CellRef.java:39, {@code CellRef.trap}
 * default {@code ""} at esm/CellRef.java:41).
 * {@code activateLooking} (CellSceneBuilder.java:1176-1226 today) adds
 * {@code nearestActi} ({@code :1155-1174}) and migrates to
 * {@code switch (pickWinner(doorDist, contDist, itemDist, actorDist,
 * actiDist))} with {@code case 5 -> ""} and {@code case 0 -> null},
 * deleting the {@code trappedBefore} snapshot (:1194-1195) for a
 * post-{@code applyLockGate} re-read of
 * {@code allowTelekinesisDoor}. {@code lookedBookItem}
 * (CellSceneBuilder.java:1282-1296 today) becomes
 * {@code pickWinner(doorDist, contDist, itemDist, actorDist,
 * Float.POSITIVE_INFINITY) == 4 ? item.item : null}, so the book keeps
 * only the item/strict wins. {@code lookedRef}
 * (CellSceneBuilder.java:1334-1354 today) binds the winner and returns
 * null, with no re-arbitration, iff winner is the door,
 * {@code doorDist > activationBaseDistance()} (:1143-1146) and
 * {@code !allowTelekinesisDoor(...)}. {@code pickWinner} itself
 * (CellSceneBuilder.java:1305-1325) is unchanged. Upstream anchors
 * @ f4bec41: one center raycast, nearest hit only
 * ({@code apps/openmw/mwworld/worldimp.cpp:1703-1727}, focus at
 * {@code :1717}/{@code :1719}); telekinesis cap at {@code :916} and
 * beyond-base reject at {@code :918-920} iff
 * {@code dist > base && !allowTelekinesis(focus) && !inGui};
 * {@code mwclass/door.cpp:247-253} (false iff teleport && !locked &&
 * trap empty) and {@code :184-192} beyond-range {@code FailedAction}
 * after unlock/disarm at {@code :158-171}. Limitation: no test here
 * references the {@code activateLooking}/{@code lookedBookItem}/
 * {@code lookedRef} bodies and the AABB {@code nearest} scans need live
 * scene nodes, so the S1 switch migration, the S4 post-gate predicate
 * application and the {@code lookedRef} reject are GL-manual (below);
 * headless pins cover only {@code pickWinner} arithmetic and the new
 * {@code allowTelekinesisDoor} predicate.
 *
 * <p>Batch next19 slice 3 — finite ACTI at the three typed sites
 * (Area C-minimal; parent-owned wiring, this file pins the float
 * arithmetic only and never claims the rewired bodies exist):
 * {@code lookedNpc} (CellSceneBuilder.java:1264-1281 today, {@code +INF}
 * actiDist at :1279), {@code lookedBookItem} (:1289-1307 today, {@code +INF}
 * at :1305) and {@code corpseLootLooking} (:1450-1466 today, {@code +INF}
 * at :1464) each gain {@code nearestActi(origin, direction, maxDist)}
 * (:1155-1174 today) beside their existing scans and pass
 * {@code acti == null ? +INF : acti.dist} (mirroring {@code lookedRef}
 * :1352-1353 today) instead of {@code +INF}; guards and comments update
 * to finite-ACTI wording, signatures unchanged. {@code pickWinner}
 * (:1316-1336 today: actor strict {@code <} :1318-1319, door {@code <=}
 * :1322-1323, container {@code <=} :1326-1327, item {@code <=} acti
 * :1329-1330, acti finite :1332-1333) is unchanged, so block (n) rows
 * compile against today's helper like blocks (i)/(j)/(l); they pin the
 * finite-{@code actiDist} arithmetic of the three sites, not yet their
 * rewired bodies. Upstream anchors @ f4bec41: single center raycast,
 * nearest hit only ({@code apps/openmw/mwworld/worldimp.cpp:1703-1727},
 * raycast :1717, focus :1719) so the nearest activator is the focus;
 * an activator's default {@code allowTelekinesis} is true
 * ({@code apps/openmw/mwworld/class.hpp:312}) and
 * {@code Activator::activate} is {@code NullAction}
 * ({@code apps/openmw/mwclass/activator.cpp:116-131}, NullAction at
 * :130), matching the existing E-chain fallthrough (typed site null ->
 * scripted {@code lookedRef} -> {@code activateLooking} case 5
 * {@code ""} at CellSceneBuilder.java:1230 today). Limitation: no test
 * here references the three method bodies and {@code nearestActi} plus
 * the per-type {@code nearest} scans need live scene nodes (the
 * limitation at the top of this file), so the scans are GL-manual;
 * headless pins cover only {@code pickWinner} arithmetic with finite
 * {@code actiDist}. GL-manual half, required at close-out: ACTI in
 * front of an NPC gives no dialogue (ACTI scripts or logs {@code ""});
 * ACTI behind the NPC leaves dialogue unchanged; a book behind a
 * nearer ACTI does not open (ACTI fires instead) while a book in front
 * of (or tied with) the ACTI still opens; a corpse behind a nearer ACTI
 * gives no loot pane while a corpse in front still loots; no-ACTI picks
 * (door/cont/item/actor, next18 tie rows) are unchanged and a scripted
 * ACTI still runs its script through {@code lookedRef}.
 *
 * <p>Stated limitations / deferred halves (contract slice 1): no
 * {@code activate-dist} CLI/config override (upstream worldimp.cpp:885-886,
 * no Java config surface verified); no GUI-mode focus paths
 * ({@code iMaxInfoDist}, console ×50 at worldimp.cpp:900-905); of the
 * four duplicated arbitration sites, {@code lookedNpc} and
 * {@code corpseLootLooking} migrate onto {@code pickWinner} in batch
 * next16 slice 3 (see above); in batch next18 slice 1 (see above)
 * {@code activateLooking} gains ACTI inclusion (S1, unscripted fallback
 * only) and {@code lookedBookItem} loses door/cont ties to
 * {@code pickWinner} (S2), and the beyond-base teleport-door reject
 * gains the post-gate re-read and the {@code lookedRef} arm (S4-door).
 * Landed in batch next19 slice 3 (see above; block (k) is reworded to
 * the finite-ACTI premise and block (n) pins it): ACTI-blind
 * {@code lookedNpc}/{@code corpseLootLooking} and ACTI-vs-book at
 * {@code lookedBookItem}. Still deferred: the S4-actor half
 * (beyond-base living-actor reject needs an actor-scan cap change),
 * and the tooltip name gate on {@code nearestActi}; the 1-arg {@code nearest}
 * overloads defaulting to {@code MAX_ACTIVATE} keep their caller trace
 * incomplete; exterior far-tile cells may carry no {@code gmsts} (assigned
 * only to the center cell), which the 192 fallback covers. GL-manual half,
 * required at close-out: (a) interior with a scripted ACTI, crosshair it
 * with no door/container/item on the ray, press E — script runs (before
 * the fix: nothing); (b) lockpick/security tool on an ACTI-adjacent target
 * via the {@code playerSecurityAttempt} path; (c) telekinesis spell
 * active: door at ~300 units opens, trapped door beyond 192 fires the
 * self-arm — vanilla GMST 192, so (c) also proves no default regression.
 * Batch-next18 GL-manual half, also required: (a) unscripted ACTI alone
 * on the ray, E logs {@code ""} with no swing/teleport/open/take; ACTI
 * in front of a door blocks the door; scripted ACTI still runs/silently
 * suppresses; actor strictly nearer still talks, ACTI tied with the
 * actor now returns {@code ""}. (b) Book tied edge-on with a
 * door/container: door/container activates and the book window does not
 * open; book tied with an actor: book opens; strictly-nearest book
 * still opens. (c) Telekinesis active (base 192): unlocked untrapped
 * teleport door at ~300 gives {@code ""} and scripted-E/security aim
 * no-ops; locked+key+trapped teleport door at ~300 unlocks/disarms but
 * does not teleport; locked/trapped/non-teleport beyond-base doors and
 * within-base picks unchanged.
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

    // ---- (k) Batch next19 slice 3: finite ACTI nearer than the actor
    // slot wins, so the migrated sites now pass finite actiDist ----
    // Contrast row kept from the +INF stage above, premise flipped:
    // a finite actiDist flips the winner away from the actor slot to
    // the ACTI (5), which is exactly the landed behaviour at lookedNpc /
    // corpseLootLooking (actor slot) and lookedBookItem (item slot) once
    // they pass acti.dist instead of +INF. Block (n) pins each site's
    // nearer/tie/farther shapes; this row keeps the four-way arithmetic.

    @Test
    void finiteActiNearerThanActorSlotWinsSoMigratedSitesPassFiniteActiDist() {
        // Door/cont/item 100, actor slot 50, acti 30: branch 1 fails
        // (50 < 30 acti false); branch 2 fails (100 <= 30 acti false);
        // branch 3 fails (100 <= 100 item true but 100 <= 30 acti
        // false); branch 4 fails (100 <= 30 false); branch 5: acti 30
        // finite => 5 (!= 1). With actiDist = +INF the same first four
        // dists give 1 (see lookedNpcShapeActorStrictWinWithActiExcluded).
        assertEquals(ACTI, CellSceneBuilder.pickWinner(100f, 100f, 100f, 50f, 30f));
    }

    // ---- (l) Batch next18 slice 1 (S2): lookedBookItem shape ----
    // OpenMW apps/openmw/mwworld/worldimp.cpp:1703-1727 @ f4bec41: one
    // center raycast, nearest hit returned (:1717/:1719). Pre-migration
    // lookedBookItem (CellSceneBuilder.java:1282-1296) returned the book
    // iff item.dist <= doorDist && <= contDist && <= actorDist (:1294),
    // with +INF for null door/cont picks and the book guard (:1287-1289)
    // kept outside. Post-migration it returns the book iff
    // pickWinner(door, cont, item, actor, +INF) == 4 (item branch).
    // Door and cont win ties via <= (pickWinner :1311-1316) so exact
    // book/door and book/cont ties flip book -> null; the actor needs
    // strict < (:1307-1309) so a book/actor tie still reaches the item
    // branch and wins -- that row is already pinned by
    // actorLosesExactTiesToContItemAndActi above
    // (pickWinner(INF, INF, 50f, 50f, INF) == ITEM), cited not duplicated.

    @Test
    void lookedBookShapeDoorTieFlipsToDoor() {
        // Book (item slot) 50 vs door 50, cont/actor/acti +INF: branch 1
        // fails (actor INF not finite); branch 2: door 50 finite &&
        // 50 <= INF (cont) && 50 <= 50 (item) && 50 <= INF (acti) => 2
        // (!= 4). Old form: 50 <= 50 door && 50 <= INF cont &&
        // 50 <= INF actor => book. Flip: lookedBookItem now null, and
        // activation falls through to the door branch.
        assertEquals(DOOR, CellSceneBuilder.pickWinner(50f, INF, 50f, INF, INF));
        // Book/door/cont all tied at 50: branch 2: 50 <= 50 (cont) &&
        // 50 <= 50 (item) && 50 <= INF (acti) => 2 (door branch).
        // Old form: 50 <= 50 x3 => book. Same flip to null.
        assertEquals(DOOR, CellSceneBuilder.pickWinner(50f, 50f, 50f, INF, INF));
    }

    @Test
    void lookedBookShapeContTieFlipsToCont() {
        // Book 50 vs cont 50, door/actor/acti +INF: branch 1 fails
        // (actor INF not finite); branch 2 skipped (door INF not
        // finite); branch 3: cont 50 finite && 50 <= 50 (item) &&
        // 50 <= INF (acti) => 3 (!= 4). Old form: 50 <= INF door &&
        // 50 <= 50 cont && 50 <= INF actor => book. Flip to null, then
        // the container activates instead.
        assertEquals(CONT, CellSceneBuilder.pickWinner(INF, 50f, 50f, INF, INF));
    }

    @Test
    void lookedBookShapeStrictlyNearestBookStillWins() {
        // Book 40 vs actor 50, door/cont/acti +INF: branch 1 fails
        // (actor 50 < 40 item false); branches 2-3 skipped (INF not
        // finite); branch 4: item 40 finite && 40 <= INF (acti) => 4.
        // Old form: 40 <= INF door && 40 <= INF cont && 40 <= 50 actor
        // => book. No flip.
        assertEquals(ITEM, CellSceneBuilder.pickWinner(INF, INF, 40f, 50f, INF));
    }

    // ---- (m) Batch next18 slice 1 (S4-door): allowTelekinesisDoor ----
    // OpenMW mwclass/door.cpp:247-253 @ f4bec41: allowTelekinesis is
    // false iff teleport && !locked && trap empty, else true; paired
    // with the beyond-base reject at worldimp.cpp:918-920 (dist > base
    // && !allowTelekinesis && !inGui). Parent-owned static under test
    // (does not compile until it lands beside telekinesisMaxDistance,
    // DoorSwing.java:58-60):
    // !(teleport && !locked && (trap == null || trap.isEmpty())) --
    // null trap counts as empty, matching CellRef.trap default ""
    // (esm/CellRef.java:41).

    @Test
    void allowTelekinesisDoorRejectsOnlyUnlockedUntrappedTeleport() {
        // Empty trap: true && !false && true => !true = false.
        assertFalse(DoorSwing.allowTelekinesisDoor(true, false, ""));
        // Null trap counts as empty: same -> false.
        assertFalse(DoorSwing.allowTelekinesisDoor(true, false, null));
    }

    @Test
    void allowTelekinesisDoorAllowsLockedTrappedAndNonTeleport() {
        // Locked (trapped or not, empty or null trap): !locked = false
        // kills the conjunction => true.
        assertTrue(DoorSwing.allowTelekinesisDoor(true, true, ""));
        assertTrue(DoorSwing.allowTelekinesisDoor(true, true, null));
        assertTrue(DoorSwing.allowTelekinesisDoor(true, true, "trap_spell"));
        // Trapped and unlocked: trap non-empty kills the conjunction
        // => true.
        assertTrue(DoorSwing.allowTelekinesisDoor(true, false, "trap_spell"));
        // Non-teleport: teleport = false kills the conjunction => true
        // for every lock/trap pairing, including null trap.
        assertTrue(DoorSwing.allowTelekinesisDoor(false, false, ""));
        assertTrue(DoorSwing.allowTelekinesisDoor(false, false, null));
        assertTrue(DoorSwing.allowTelekinesisDoor(false, true, ""));
        assertTrue(DoorSwing.allowTelekinesisDoor(false, true, null));
        assertTrue(DoorSwing.allowTelekinesisDoor(false, false, "trap_spell"));
        assertTrue(DoorSwing.allowTelekinesisDoor(false, true, "trap_spell"));
    }

    // ---- (n) Batch next19 slice 3: finite-ACTI shapes at the three ----
    // typed sites. Parent-owned wiring (see header): lookedNpc,
    // lookedBookItem and corpseLootLooking pass acti.dist (finite) or
    // +INF when nearestActi finds nothing, instead of always +INF.
    // pickWinner is unchanged (CellSceneBuilder.java:1316-1336 today),
    // so these rows pin only the float arithmetic: the typed site
    // returns its target iff pickWinner == its slot (1=actor/corpse,
    // 4=item/book), hence a winner of 5 (ACTI) flips the site to null.
    // OpenMW apps/openmw/mwworld/worldimp.cpp:1703-1727 @ f4bec41: one
    // center raycast (:1717), nearest hit is the focus (:1719).

    @Test
    void finiteActiNearerThanActorFlipsLookedNpcToNull() {
        // door/cont/item +INF, actor 80, acti 30: branch 1 needs
        // 80 < 30 (acti) false; branches 2-4 skipped (INF not finite);
        // branch 5: acti 30 finite => 5 (!= 1). lookedNpc now null,
        // was npc under actiDist = +INF (80 < INF x4 => 1, block (i)).
        assertEquals(ACTI, CellSceneBuilder.pickWinner(INF, INF, INF, 80f, 30f));
    }

    @Test
    void finiteActiTiedWithActorFlipsLookedNpcToNull() {
        // Actor 50, acti 50: branch 1 needs strict 50 < 50 false;
        // branches 2-4 skipped (INF not finite); branch 5 => 5 (!= 1).
        // Tie flips (mirrors actorLosesExactTiesToContItemAndActi).
        assertEquals(ACTI, CellSceneBuilder.pickWinner(INF, INF, INF, 50f, 50f));
    }

    @Test
    void finiteActiFartherThanActorKeepsLookedNpc() {
        // Actor 50, acti 80: branch 1: 50 finite && 50 < INF (door) &&
        // 50 < INF (cont) && 50 < INF (item) && 50 < 80 (acti), all
        // true => 1. No flip; mirrors block (i) strict-win rows.
        assertEquals(ACTOR, CellSceneBuilder.pickWinner(INF, INF, INF, 50f, 80f));
    }

    @Test
    void finiteActiNearerThanBookFlipsLookedBookItemToNull() {
        // door/cont +INF, item (book) 100, actor +INF, acti 30:
        // branch 1 skipped (actor INF not finite); branches 2-3
        // skipped (INF not finite); branch 4 needs 100 <= 30 (acti)
        // false; branch 5: acti 30 finite => 5 (!= 4). lookedBookItem
        // now null, was the book under actiDist = +INF. The book-tie
        // keeper (item == acti, item branch 100 <= 100 true) is pinned
        // by itemActiTieGoesToItem above, cited not duplicated.
        assertEquals(ACTI, CellSceneBuilder.pickWinner(INF, INF, 100f, INF, 30f));
    }

    @Test
    void finiteActiNearerThanCorpseFlipsCorpseLootToNull() {
        // door/cont/item +INF, corpse (actor slot) 60, acti 30:
        // branch 1 needs 60 < 30 (acti) false; branches 2-4 skipped
        // (INF not finite); branch 5 => 5 (!= 1). corpseLootLooking
        // now null, was the corpse under actiDist = +INF (60 < INF x4
        // => 1, block (j) corpseShapeAloneWins).
        assertEquals(ACTI, CellSceneBuilder.pickWinner(INF, INF, INF, 60f, 30f));
    }

    @Test
    void finiteActiTiedWithCorpseFlipsCorpseLootToNull() {
        // Corpse slot 60, acti 60: branch 1 needs strict 60 < 60
        // false; branches 2-4 skipped (INF not finite); branch 5
        // => 5 (!= 1). Tie flips, corpse in the actor slot.
        assertEquals(ACTI, CellSceneBuilder.pickWinner(INF, INF, INF, 60f, 60f));
    }
}

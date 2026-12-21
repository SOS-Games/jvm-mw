package io.github.jvmmw.render;

import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.EsmCreature;
import io.github.jvmmw.esm.EsmNpc;
import io.github.jvmmw.esm.EsmObject;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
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
 * :1329-1330, acti finite :1332-1333) is unchanged in its 5-arg form
 * (batch next20 slice 1 adds a delegating 6-arg overload, see below),
 * so block (n) rows compile against today's helper like blocks
 * (i)/(j)/(l); they pin the finite-{@code actiDist} arithmetic of the
 * three sites. Batch next20 slice 1 rewires the three bodies as
 * {@code scanE} wrappers (one finite-{@code actiDist} scan inside the
 * single pass; {@code corpseLootLooking} moves its dist from the
 * actor slot to the new corpse slot), so the per-site scan
 * descriptions above describe outcomes, not the post-next20 bodies
 * — see the next20 paragraph below and block (o). Upstream anchors @ f4bec41: single center raycast,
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
 * <p>Batch next20 slice 1 — E-chain unification (parent-owned wiring;
 * this file mirrors it, never claims it exists; the 6-arg
 * {@code pickWinner} rows in block (o) do not compile until it lands,
 * the 5-arg rows pin arithmetic that already compiles):
 * {@code CellSceneBuilder} gains a 6-arg overload
 * {@code pickWinner(doorDist, contDist, itemDist, actorDist, actiDist,
 * corpseDist)} returning {@code 6} = corpse, with the 5-arg form
 * delegating at {@code corpseDist = +INF} so every row above survives
 * unchanged; the cascade extends the current order
 * (CellSceneBuilder.java:1323-1343 today: actor strict {@code <}
 * :1325-1327, door {@code <=} :1329-1331, container {@code <=}
 * :1333-1334, item {@code <=} acti :1336-1337, acti finite
 * :1339-1340) by {@code actorDist < corpseDist} (strict), door/cont/
 * item {@code <= corpseDist}, acti finite {@code <= corpseDist}, then
 * a final finite-corpse branch. The corpse is a distinct 6th
 * candidate instead of reusing the actor slot
 * ({@code corpseLootLooking} :1457-1477 today, {@code == 1} at
 * :1475), so a nearer living NPC now beats a farther corpse on the
 * same ray. New {@code scanE(origin, direction)} makes ONE pass
 * (door/cont/item/acti at {@code activationMaxDistance()} :1150-1153,
 * living via {@code nearestPackages}, corpse via
 * {@code nearestCorpse}; caps inside the mannequin scans untouched)
 * into a new {@code EPick} beside {@code ActiPlaced} (:106 today)
 * holding winner, hits, dists ({@code +INF} for nulls) and derived
 * {@code ref}/{@code npc}/{@code book}/{@code corpsePlaced} (the door
 * reject at :1368-1372 today applies ONLY to the exposed {@code ref},
 * not the stored door hit); {@code lookedNpc} (:1264-1285),
 * {@code lookedBookItem} (:1293-1314), {@code lookedRef}
 * (:1352-1381) and {@code corpseLootLooking} (:1457-1477) become
 * wrappers over it with signatures unchanged, and
 * {@code activateLooking} (:1176-1233) delegates to new
 * {@code activateFromEPick(EPick)} holding today's switch verbatim.
 * The {@code JvmMwApp} E branch (:1254-1311 today) replaces its five
 * calls with one {@code scanE} dispatch (loot-first, then
 * dialogue/book/scripted, then {@code activateFromEPick} plus the
 * existing consumption); {@code NpcMannequin} gets zero edits this
 * batch. New tie pinned in block (o): living {@code ==} corpse
 * exactly {@code ->} corpse ({@code 6}); every prior tie is preserved
 * (corpse loses door/cont/item/acti ties, living loses ties to all,
 * book keeps {@code item <= acti}). Upstream anchors @ f4bec41:
 * {@code getFocusObject} is one center raycast taking the single
 * nearest hit (apps/openmw/mwworld/worldimp.cpp:1703-1727;
 * telekinesis cap (:893-922, cap at :916) and beyond-base reject
 * :918-920 on the exposed ref only; mwclass/door.cpp:247-253), and
 * living NPCs and corpses are both Actor hits in that one raycast,
 * so nearest must win. Limitation: no test here references the
 * {@code scanE}/{@code EPick}/{@code activateFromEPick} bodies, the
 * {@code JvmMwApp} dispatch, or the wrapped method bodies — the AABB
 * scans need live scene nodes (the same limitation as the next16
 * paragraph above), so the wiring stays GL-manual; headless pins
 * cover only {@code pickWinner} arithmetic (5-arg delegation and
 * 6-arg corpse arbitration in block (o)). GL-manual half: corpse-only
 * ray loots; living nearer than corpse on the same ray gives dialogue,
 * NOT loot (new — call out at close-out); corpse tied with a door
 * edge activates the door, no loot; ACTI nearer than corpse
 * suppresses loot and runs the scripted ACTI; all other E-chain picks
 * (door/cont/item/dialogue/book/creature fallthrough, dialogue-off,
 * beyond-base door reject) unchanged.
 *
 * <p>Batch next21 slice 1 — scripted-corpse offer + dead-creature
 * loot (parent-owned wiring; this file mirrors it, never claims it
 * exists; the block (p) derivation and creature-fallback rows do not
 * compile until it lands, the winner-1 and NPC-record regression rows
 * pin shapes that already compile): {@code NpcMannequin.CorpsePick}
 * gains a mutable {@code cellRef} stamped in {@code nearestCorpse}
 * (mirrors {@code ActorPick.cellRef}, NpcMannequin.java:6466 today);
 * the {@code EPick} derivation switch (CellSceneBuilder.java:172-186
 * today, no case 6, {@code default -> null}) gains
 * {@code case 6 -> r = corpse.cellRef}; {@code EsmCreature} gains
 * {@code inventoryCounts} and {@code scriptId} (mirroring
 * {@code EsmNpc.java:57} and {@code :26}); and the
 * {@code corpseContents} fallback (NpcMannequin.java:4810-4811 today,
 * {@code Map.of()} when {@code npcRecord} is null) reads
 * {@code creaRecord.inventoryCounts} when {@code npcRecord} is null.
 * Block (p) pins real {@code EPick} derivation over trivial
 * {@code SceneNode} fixtures (still no AABB scan; scan behavior is
 * GL-manual). Upstream anchors @ f4bec41: activation only queues
 * {@code OnActivate} (apps/openmw/mwworld/player.cpp:207), the
 * standard loot action runs through the activation gate
 * (apps/openmw/mwlua/worldbindings.cpp:256-266;
 * apps/openmw/mwworld/refdata.cpp:297-303) for NPCs and creatures
 * alike (apps/openmw/mwclass/npc.cpp:869-877;
 * apps/openmw/mwclass/creature.cpp:475-483), a script calling
 * {@code Activate} re-enters it
 * (apps/openmw/mwscript/interpretercontext.cpp:440-453), and creature
 * SCRI/NPCO are the load subrecords
 * (components/esm3/loadcrea.cpp:54-56,71-73; NPCO-only fill at
 * apps/openmw/mwclass/creature.cpp:172). Limitation: no test here
 * references the {@code nearestCorpse} creature-skip drop, the
 * {@code JvmMwApp} loot-below-scripted dispatch, the
 * {@code corpseForRef}/{@code activateRef} loopback,
 * {@code EsmFile.readCreature} NPCO/SCRI parsing, or
 * {@code AppWorld.scriptOf}'s creature branch — the AABB scans and
 * the ESM load need live scene/ESM state, so those stay GL-manual
 * (script suppresses -> no pane; script calls {@code Activate} ->
 * pane via loopback; unscripted corpse unchanged; empty/inventoried
 * creature panes; living-NPC dialogue/book regressions).
 *
 * <p>Batch next22 slice 1 — S4-actor telekinesis reject +
 * mannequin cap threading + {@code lookName} deletion
 * (parent-owned wiring; this file mirrors it, never claims it
 * exists; the {@code allowTelekinesisActor} predicate and the
 * block (q) EPick-demotion rows do not compile until it lands,
 * the {@code pickWinner} band rows pin arithmetic that already
 * compiles): {@code DoorSwing} gains
 * {@code public static boolean allowTelekinesisActor() { return false; }}
 * beside {@code allowTelekinesisDoor} (DoorSwing.java:64-66
 * today); the {@code EPick} constructor
 * (CellSceneBuilder.java:159-195 today, direct assignment at
 * :174) binds {@code pickWinner} to a local {@code w} and demotes
 * {@code w == 1 && actorDist > baseDist} /
 * {@code w == 6 && corpseDist > baseDist} (each gated on
 * {@code !allowTelekinesisActor()}) to {@code 0} with no re-pick
 * (switch unchanged, demoted 0 hits switch default null ref);
 * {@code scanE} (:1282-1291 today) threads its telekinesis cap
 * into {@code nearestPackages} / {@code nearestCorpse}, whose
 * signatures gain {@code float maxDist} replacing their internal
 * base-cap seeds (NpcMannequin.java:6435-6436 and :4764-4765
 * today); {@code lookName} (:6451-6471 today) is deleted dead.
 * Block (q) pins the predicate, the {@code pickWinner} band
 * arithmetic (still returning 1/6; the reject lives only in the
 * constructor), and the real {@code EPick} constructor reject
 * over trivial fixtures (no AABB scan; cap threading through
 * {@code scanE} -> mannequin scans needs a live
 * {@code LoadedCell}/scene and stays GL-manual — the stated
 * limitation of this suite). Upstream anchors @ f4bec41:
 * one focus raycast at base + telekinesis extension
 * (apps/openmw/mwworld/worldimp.cpp:916) returning empty focus
 * with no second raycast when the nearest hit is beyond base and
 * disallows telekinesis (:918-920, strict {@code >});
 * {@code Actor::allowTelekinesis} returns false unconditionally
 * (apps/openmw/mwclass/actor.cpp:60-63; npc/creature register
 * through {@code Actor}, corpses included, per
 * actor.hpp:19,55 / npc.hpp:15 / creature.hpp:15); class
 * default allows (apps/openmw/mwworld/class.hpp:312), so
 * door/container/item/activator rivals are unaffected by the
 * actor half. GL-manual half: extended actor/corpse nearest
 * with a rival behind it fires NOTHING (no re-pick); within-base
 * and {@code activateDist=500} controls unchanged; escort (R)
 * keeps its base cap unchanged.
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
 * {@code lookedBookItem}. The S4-actor half (beyond-base
 * living-actor/corpse reject plus mannequin cap threading) is
 * pinned by batch next22 slice 1 block (q) above (parent-owned
 * wiring, not yet landed). Still deferred: the tooltip name gate
 * on {@code nearestActi}; the 1-arg {@code nearest}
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

    // pickWinner encoding per contract: 0=none 1=actor 2=door 3=cont
    // 4=item 5=acti; 6-arg form adds 6=corpse (batch next20 slice 1).
    private static final int NONE = 0;
    private static final int ACTOR = 1;
    private static final int DOOR = 2;
    private static final int CONT = 3;
    private static final int ITEM = 4;
    private static final int ACTI = 5;
    private static final int CORPSE = 6;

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

    // ---- (o) Batch next20 slice 1: 6-arg pickWinner, corpse = 6 ----
    // Parent-owned wiring (see header): the 6-arg overload
    // pickWinner(doorDist, contDist, itemDist, actorDist, actiDist,
    // corpseDist) cascades actor (strict < all five rivals) / door
    // (<= cont/item/acti/corpse) / cont (<= item/acti/corpse) / item
    // (<= acti/corpse) / acti (finite && <= corpse) / corpse (finite),
    // and the 5-arg form delegates with corpseDist = +INF. These rows
    // do not compile until the parent lands the overload; they pin
    // only the float arithmetic, never the scanE bodies.
    // OpenMW apps/openmw/mwworld/worldimp.cpp:1703-1727 @ f4bec41: one
    // center raycast (:1717), nearest hit is the focus (:1719);
    // living NPCs and corpses are both Actor hits there, so nearest
    // must win (today the corpse reuses the actor slot at
    // CellSceneBuilder.java:1475 and always beats a living NPC).

    @Test
    void corpseStrictWinVsAllInf() {
        // Door/cont/item/actor/acti all +INF, corpse 60: branches 1-4
        // need a finite rival (all INF fails); branch 5 needs finite
        // acti (INF fails); final branch: corpse 60 finite => 6.
        assertEquals(CORPSE, CellSceneBuilder.pickWinner(INF, INF, INF, INF, INF, 60f));
    }

    @Test
    void corpseLosesToNearerDoor() {
        // Door 30 vs corpse 60, cont/item/actor/acti +INF: branch 1
        // fails (actor INF not finite); branch 2: door 30 finite &&
        // 30 <= INF (cont) && 30 <= INF (item) && 30 <= INF (acti) &&
        // 30 <= 60 (corpse) => 2 (!= 6).
        assertEquals(DOOR, CellSceneBuilder.pickWinner(30f, INF, INF, INF, INF, 60f));
    }

    @Test
    void corpseTieLossesToDoorContAndItem() {
        // Door tie at 50: branch 2: 50 finite && 50 <= INF x3 &&
        // 50 <= 50 (corpse) => 2 (!= 6). Corpse loses the tie.
        assertEquals(DOOR, CellSceneBuilder.pickWinner(50f, INF, INF, INF, INF, 50f));
        // Cont tie at 50: branch 2 skipped (door INF not finite);
        // branch 3: 50 <= INF (item) && 50 <= INF (acti) &&
        // 50 <= 50 (corpse) => 3 (!= 6).
        assertEquals(CONT, CellSceneBuilder.pickWinner(INF, 50f, INF, INF, INF, 50f));
        // Item tie at 50: branches 1-3 skipped (INF not finite);
        // branch 4: 50 <= INF (acti) && 50 <= 50 (corpse) => 4 (!= 6).
        assertEquals(ITEM, CellSceneBuilder.pickWinner(INF, INF, 50f, INF, INF, 50f));
    }

    @Test
    void corpseTieLossesToActi() {
        // Acti tie at 50 vs corpse 50, door/cont/item/actor +INF:
        // branches 1-4 skipped (INF not finite); branch 5: acti 50
        // finite && 50 <= 50 (corpse) => 5 (!= 6). Acti tie vs corpse
        // goes to the activator.
        assertEquals(ACTI, CellSceneBuilder.pickWinner(INF, INF, INF, INF, 50f, 50f));
    }

    @Test
    void livingStrictWinVsCorpse() {
        // Living actor 40 vs corpse 60, all other rivals +INF:
        // branch 1: 40 finite && 40 < INF (door) && 40 < INF (cont) &&
        // 40 < INF (item) && 40 < INF (acti) && 40 < 60 (corpse), all
        // true => 1. The nearer living NPC now beats the corpse.
        assertEquals(ACTOR, CellSceneBuilder.pickWinner(INF, INF, INF, 40f, INF, 60f));
    }

    @Test
    void livingEqualsCorpseTieGoesToCorpse() {
        // Living 50 == corpse 50 exactly, door/cont/item/acti +INF:
        // branch 1 needs strict 50 < 50 (corpse) false; branches 2-4
        // skipped (INF not finite); branch 5 skipped (acti INF not
        // finite); final branch: corpse 50 finite => 6. New tie pin:
        // exact equality goes to the corpse (practically unreachable,
        // two AABB ray hits at identical float dist).
        assertEquals(CORPSE, CellSceneBuilder.pickWinner(INF, INF, INF, 50f, INF, 50f));
    }

    @Test
    void corpseStrictWinVsLiving() {
        // Corpse 40 < living 60, all other rivals +INF: branch 1
        // needs 60 < 40 (corpse) false; branches 2-5 skipped (INF not
        // finite / actor slot is the living dist); final branch:
        // corpse 40 finite => 6.
        assertEquals(CORPSE, CellSceneBuilder.pickWinner(INF, INF, INF, 60f, INF, 40f));
    }

    @Test
    void sixArgAllInfPicksNone() {
        // All six slots +INF: branches 1-4 need a finite rival;
        // branch 5 needs finite acti; final branch needs finite
        // corpse; all fail => 0.
        assertEquals(NONE, CellSceneBuilder.pickWinner(INF, INF, INF, INF, INF, INF));
    }

    @Test
    void fiveArgDelegationNeverReturnsCorpse() {
        // 5-arg form delegates with corpseDist = +INF, so the final
        // finite-corpse branch is unreachable and winners stay in
        // 0..5 exactly as every row in blocks (a)-(n): actor strict
        // win 50 vs 100s => 1 (never 6).
        assertEquals(ACTOR, CellSceneBuilder.pickWinner(100f, 100f, 100f, 50f, 100f));
        // ACTI only, acti 150 finite => 5 (never 6).
        assertEquals(ACTI, CellSceneBuilder.pickWinner(INF, INF, INF, INF, 150f));
        // Actor/door exact tie at 50: branch 1 fails (50 < 50 door);
        // branch 2 => 2 (never 6).
        assertEquals(DOOR, CellSceneBuilder.pickWinner(50f, INF, INF, 50f, INF));
        // All five +INF => 0 (never 6).
        assertEquals(NONE, CellSceneBuilder.pickWinner(INF, INF, INF, INF, INF));
    }

    // ---- (p) Batch next21 slice 1: real EPick derivation + creature ----
    // corpseContents fallback. Parent-owned wiring (see header): the
    // stamped-corpse, unstamped-corpse and creature-fallback rows do
    // not compile until CorpsePick.cellRef, EPick case 6 and
    // EsmCreature.inventoryCounts / the corpseContents creature
    // fallback land; the winner-1 and NPC-record rows pin shapes
    // that already compile. These rows pin the real EPick constructor
    // derivation over trivial SceneNode fixtures, not any AABB scan.
    // OpenMW @ f4bec41: activation queues OnActivate only
    // (apps/openmw/mwworld/player.cpp:207) and the standard loot
    // action runs through the gate
    // (apps/openmw/mwlua/worldbindings.cpp:256-266), so winner 6 must
    // expose its ref to the scripted offer exactly like winners 1-5.

    @Test
    void winnerSixDerivationYieldsStampedCorpseRef() {
        ContainerOpen.Placed p = ContainerOpen.corpse(new SceneNode(), "x", "T", List.of());
        CellRef refA = new CellRef();
        refA.refId = "corpse_ref_01";
        NpcMannequin.CorpsePick cp = new NpcMannequin.CorpsePick(p, 50f);
        cp.cellRef = refA;
        CellSceneBuilder.EPick pick =
                new CellSceneBuilder.EPick(null, null, null, null, cp, null, 192f);
        // Hand arithmetic: door/cont/item/actor/acti null => +INF
        // dists; corpse 50 finite. 6-arg pickWinner: actor branch
        // needs a finite actor slot (INF fails), door/cont/item
        // branches need a finite rival (all INF fails), acti branch
        // needs finite acti (INF fails); final finite-corpse branch
        // 50 => 6. Derivation case 6: r = corpse.cellRef = refA.
        // corpsePlaced = winner 6 ? corpse.placed : null => p.
        assertEquals(CORPSE, pick.winner);
        assertSame(refA, pick.ref);
        assertSame(p, pick.corpsePlaced);
    }

    @Test
    void winnerSixUnstampedCorpseYieldsNullRef() {
        ContainerOpen.Placed p = ContainerOpen.corpse(new SceneNode(), "x", "T", List.of());
        NpcMannequin.CorpsePick cp = new NpcMannequin.CorpsePick(p, 50f);
        CellSceneBuilder.EPick pick =
                new CellSceneBuilder.EPick(null, null, null, null, cp, null, 192f);
        // Hand arithmetic: identical dists to the stamped row above
        // (rivals all +INF, corpse 50 finite) => final finite-corpse
        // branch => 6. Derivation case 6: r = corpse.cellRef, and
        // the unstamped field is null => ref null. corpsePlaced
        // still = corpse.placed => p.
        assertEquals(CORPSE, pick.winner);
        assertNull(pick.ref);
        assertSame(p, pick.corpsePlaced);
    }

    @Test
    void winnerOneRegressionRowKeepsRefAndNpcIdentity() {
        CellRef refA = new CellRef();
        refA.refId = "guard_01";
        EsmNpc npc = new EsmNpc();
        NpcMannequin.ActorPick ap = new NpcMannequin.ActorPick(50f, "t", npc);
        ap.cellRef = refA;
        CellSceneBuilder.EPick pick =
                new CellSceneBuilder.EPick(null, null, null, ap, null, null, 192f);
        // Hand arithmetic: actor 50 finite; door/cont/item/acti/
        // corpse all +INF (null picks). Actor branch: 50 finite &&
        // 50 < INF x5 => 1. Derivation case 1: r = actor.cellRef =
        // refA; npc exposed = actor.npc (identity).
        assertEquals(ACTOR, pick.winner);
        assertSame(refA, pick.ref);
        assertSame(npc, pick.npc);
        // Creature-shaped row: npc == null. Same dists => winner 1
        // as above; the exposed npc stays null (creatures yield null).
        NpcMannequin.ActorPick creatureAp = new NpcMannequin.ActorPick(50f, "t", null);
        creatureAp.cellRef = refA;
        CellSceneBuilder.EPick creaturePick =
                new CellSceneBuilder.EPick(null, null, null, creatureAp, null, null, 192f);
        assertEquals(ACTOR, creaturePick.winner);
        assertNull(creaturePick.npc);
    }

    @Test
    void corpseContentsCreatureFallbackExcludesGold() {
        // NpcActor ctor (NpcMannequin.java:7242-7249) assigns the
        // three args and iterates the bone map only, so the empty
        // map fixture is safe; storeSeeded stays false, so the
        // seeded-store path is skipped and the record fallback runs.
        NpcMannequin.NpcActor actor =
                new NpcMannequin.NpcActor(new SceneNode(), new SceneNode(), Map.of());
        EsmCreature crea = new EsmCreature();
        crea.inventoryCounts.put("sword", 1);
        crea.inventoryCounts.put("gold_001", 5);
        actor.creaRecord = crea;
        List<EsmObject.ContItem> contents = NpcMannequin.corpseContents(actor);
        // Hand count: fallback counts = {sword:1, gold_001:5} (2
        // entries, insertion order). sword: count 1 > 0 and not
        // gold => one ContItem(sword, 1). gold_001: excluded by the
        // "gold_001" guard => skipped. 2 - 1 gold = exactly 1 entry.
        assertEquals(1, contents.size());
        assertEquals("sword", contents.get(0).item);
        assertEquals(1, contents.get(0).count);
    }

    @Test
    void corpseContentsNpcRecordRegressionExcludesGold() {
        NpcMannequin.NpcActor actor =
                new NpcMannequin.NpcActor(new SceneNode(), new SceneNode(), Map.of());
        EsmNpc npc = new EsmNpc();
        npc.inventoryCounts.put("sword", 1);
        npc.inventoryCounts.put("gold_001", 5);
        actor.npcRecord = npc;
        List<EsmObject.ContItem> contents = NpcMannequin.corpseContents(actor);
        // Hand count: unchanged NPC shape — fallback counts =
        // npcRecord.inventoryCounts {sword:1, gold_001:5}; sword
        // kept as ContItem(sword, 1), gold_001 excluded by the same
        // guard. 2 - 1 gold = exactly 1 entry, [sword x1].
        assertEquals(1, contents.size());
        assertEquals("sword", contents.get(0).item);
        assertEquals(1, contents.get(0).count);
    }

    // ---- (q) Batch next22 slice 1: S4-actor telekinesis reject ----
    // Parent-owned wiring (see header): DoorSwing.allowTelekinesisActor
    // and the EPick constructor demotion do not exist yet, so the
    // predicate and EPick-direct rows below do not compile until the
    // parent lands them; the pickWinner band rows pin arithmetic that
    // already compiles (pickWinner itself is unchanged and still
    // returns 1/6 in the extended band; the reject lives only in the
    // EPick constructor, with no re-pick). Band example per contract:
    // base 192, magnitude 10 => cap 192 + 10 * 22 = 412 (the 412 row
    // in block (h) above). PickWinner arg order throughout this file:
    // (doorDist, contDist, itemDist, actorDist, actiDist, corpseDist).
    // EPick ctor arg order differs: (door, cont, item, actor, corpse,
    // acti, baseDist) -- corpse fifth, acti sixth, baseDist last.
    // OpenMW @ f4bec41: extended single raycast cap
    // (apps/openmw/mwworld/worldimp.cpp:916), beyond-base reject with
    // no second raycast iff dist > base && !allowTelekinesis (:918-920);
    // Actor allowTelekinesis false (apps/openmw/mwclass/actor.cpp:60-63).

    @Test
    void allowTelekinesisActorAlwaysFalse() {
        // No-arg mirror of upstream ignoring the pointer: false
        // unconditionally (actor.cpp:60-63 @ f4bec41).
        assertFalse(DoorSwing.allowTelekinesisActor());
    }

    @Test
    void bandActorAt300AloneWinsPickWinner() {
        // Door/cont/item/acti/corpse all +INF, actor 300:
        // actor branch 300 finite && 300 < INF x5 => 1. The
        // constructor conjunction is separate: 300 > 192 true &&
        // !allowTelekinesisActor() (false -> true) => demote (EPick
        // rows below); pickWinner alone still returns ACTOR.
        assertEquals(ACTOR, CellSceneBuilder.pickWinner(INF, INF, INF, 300f, INF, INF));
    }

    @Test
    void bandActorAt300BeatsDoorAt350InPickWinner() {
        // Door 350, actor 300, cont/item/acti/corpse +INF:
        // actor branch 300 < 350 (door) && 300 < INF x4 => 1.
        // Constructor then demotes (300 > 192) with no re-pick to
        // the door; pickWinner alone still returns ACTOR.
        assertEquals(ACTOR, CellSceneBuilder.pickWinner(350f, INF, INF, 300f, INF, INF));
    }

    @Test
    void bandCorpseAt300BeatsContAt350InPickWinner() {
        // Cont 350, corpse 300, door/item/actor/acti +INF:
        // actor branch needs finite actor (INF fails); door branch
        // needs finite door (INF fails); cont branch needs
        // 350 <= 300 (corpse) false; item/acti branches need a
        // finite rival (INF fails); final finite-corpse branch
        // 300 => 6. Constructor then demotes (300 > 192);
        // pickWinner alone still returns CORPSE.
        assertEquals(CORPSE, CellSceneBuilder.pickWinner(INF, 350f, INF, INF, INF, 300f));
    }

    @Test
    void bandActorAt412AloneWinsPickWinner() {
        // Band edge: base 192 + magnitude 10 * 22 = 412 cap.
        // Actor 412 alone (all rivals +INF): actor branch
        // 412 < INF x5 => 1. Kept by pickWinner at the cap edge;
        // the constructor conjunction (412 > 192) demotes it.
        assertEquals(ACTOR, CellSceneBuilder.pickWinner(INF, INF, INF, 412f, INF, INF));
    }

    @Test
    void bandActorAt192KeptByPickWinner() {
        // Actor 192 alone (all rivals +INF): actor branch
        // 192 < INF x5 => 1. Constructor conjunction at base:
        // 192 > 192 false => kept (strict > matches upstream
        // :918-920; == baseDist is kept).
        assertEquals(ACTOR, CellSceneBuilder.pickWinner(INF, INF, INF, 192f, INF, INF));
    }

    @Test
    void epickActorAt300Base192DemotesToNone() {
        EsmNpc npc = new EsmNpc();
        NpcMannequin.ActorPick ap = new NpcMannequin.ActorPick(300f, "t", npc);
        CellSceneBuilder.EPick pick =
                new CellSceneBuilder.EPick(null, null, null, ap, null, null, 192f);
        // Hand arithmetic: pickWinner pre-demotion: actor 300 alone
        // vs +INF rivals => w=1 (band row above). Conjunction:
        // w==1 && actorDist 300 > baseDist 192 (true) &&
        // !allowTelekinesisActor() (false -> true) => w=0. Switch
        // default => ref null; npc derivation winner==1 false =>
        // npc null (fixture npc is non-null, so null is the pin).
        assertEquals(NONE, pick.winner);
        assertNull(pick.ref);
        assertNull(pick.npc);
    }

    @Test
    void epickActorAt300PlusDoorAt350DemotesWithoutRepicks() {
        CellRef actorRef = new CellRef();
        actorRef.refId = "actor_ref_300";
        NpcMannequin.ActorPick ap = new NpcMannequin.ActorPick(300f, "t", new EsmNpc());
        ap.cellRef = actorRef;
        CellRef doorRef = new CellRef();
        doorRef.refId = "door_ref_350";
        DoorSwing.Placed doorPlaced = new DoorSwing.Placed(new SceneNode(), doorRef);
        doorPlaced.cellRef = doorRef;
        DoorSwing.Hit door = new DoorSwing.Hit(doorPlaced, 350f);
        CellSceneBuilder.EPick pick =
                new CellSceneBuilder.EPick(door, null, null, ap, null, null, 192f);
        // Hand arithmetic: door 350, actor 300, rest +INF =>
        // pickWinner w=1 (300 < 350, band row above). Conjunction:
        // 300 > 192 true && !allow -> true => w=0, no re-pick.
        // A re-pick would land on door 350 => winner 2 with
        // ref=doorRef; demotion lands on switch default => ref
        // null (both fixture refs are stamped non-null).
        assertEquals(NONE, pick.winner);
        assertNull(pick.ref);
    }

    @Test
    void epickStampedScriptedActorAt300RefNull() {
        CellRef refA = new CellRef();
        refA.refId = "scripted_actor_300";
        NpcMannequin.ActorPick ap = new NpcMannequin.ActorPick(300f, "t", new EsmNpc());
        ap.cellRef = refA;
        CellSceneBuilder.EPick pick =
                new CellSceneBuilder.EPick(null, null, null, ap, null, null, 192f);
        // Hand arithmetic: actor 300 alone => w=1 pre-demotion;
        // 300 > 192 && !allowTelekinesisActor() => w=0. Case 1
        // (r = actor.cellRef = refA) never runs post-demotion;
        // switch default => ref null despite the stamped scripted
        // offer ref.
        assertEquals(NONE, pick.winner);
        assertNull(pick.ref);
    }

    @Test
    void epickCorpseAt300Base192DemotesToNone() {
        ContainerOpen.Placed p = ContainerOpen.corpse(new SceneNode(), "x", "T", List.of());
        CellRef refA = new CellRef();
        refA.refId = "corpse_ref_300";
        NpcMannequin.CorpsePick cp = new NpcMannequin.CorpsePick(p, 300f);
        cp.cellRef = refA;
        CellSceneBuilder.EPick pick =
                new CellSceneBuilder.EPick(null, null, null, null, cp, null, 192f);
        // Hand arithmetic: corpse 300 alone (final finite-corpse
        // branch) => w=6 pre-demotion. Conjunction: w==6 &&
        // corpseDist 300 > baseDist 192 (true) &&
        // !allowTelekinesisActor() => w=0. Switch default => ref
        // null (stamped refA never exposed); corpsePlaced
        // derivation winner==6 false => null (fixture p non-null).
        assertEquals(NONE, pick.winner);
        assertNull(pick.ref);
        assertNull(pick.corpsePlaced);
    }

    @Test
    void epickCorpseAt300PlusContAt350DemotesToNone() {
        ContainerOpen.Placed p = ContainerOpen.corpse(new SceneNode(), "x", "T", List.of());
        NpcMannequin.CorpsePick cp = new NpcMannequin.CorpsePick(p, 300f);
        CellRef contRef = new CellRef();
        contRef.refId = "cont_ref_350";
        ContainerOpen.Placed contPlaced =
                new ContainerOpen.Placed(new SceneNode(), "cont_ref_350", null);
        contPlaced.cellRef = contRef;
        ContainerOpen.Hit cont = new ContainerOpen.Hit(contPlaced, 350f);
        CellSceneBuilder.EPick pick =
                new CellSceneBuilder.EPick(null, cont, null, null, cp, null, 192f);
        // Hand arithmetic: cont 350, corpse 300, rest +INF =>
        // pickWinner w=6 pre-demotion (band row above: cont branch
        // needs 350 <= 300 false, final branch 300 => 6).
        // Conjunction: 300 > 192 && !allow -> w=0, no re-pick to
        // the container. Switch default => ref null.
        assertEquals(NONE, pick.winner);
        assertNull(pick.ref);
    }

    @Test
    void epickActorAt192Base192KeptWinner1() {
        NpcMannequin.ActorPick ap = new NpcMannequin.ActorPick(192f, "t", new EsmNpc());
        CellSceneBuilder.EPick pick =
                new CellSceneBuilder.EPick(null, null, null, ap, null, null, 192f);
        // Hand arithmetic: actor 192 alone => w=1. Conjunction:
        // actorDist 192 > baseDist 192 false (strict >) => no
        // demotion, winner stays 1.
        assertEquals(ACTOR, pick.winner);
    }

    @Test
    void epickCorpseAt192Base192KeptWinner6() {
        ContainerOpen.Placed p = ContainerOpen.corpse(new SceneNode(), "x", "T", List.of());
        NpcMannequin.CorpsePick cp = new NpcMannequin.CorpsePick(p, 192f);
        CellSceneBuilder.EPick pick =
                new CellSceneBuilder.EPick(null, null, null, null, cp, null, 192f);
        // Hand arithmetic: corpse 192 alone => w=6. Conjunction:
        // corpseDist 192 > baseDist 192 false (strict >) => no
        // demotion, winner stays 6.
        assertEquals(CORPSE, pick.winner);
    }

    @Test
    void epickActorAt300Base500KeptWinner1() {
        // DebugVars.activateDist=500 override shape: baseDist 500.
        NpcMannequin.ActorPick ap = new NpcMannequin.ActorPick(300f, "t", new EsmNpc());
        CellSceneBuilder.EPick pick =
                new CellSceneBuilder.EPick(null, null, null, ap, null, null, 500f);
        // Hand arithmetic: actor 300 alone => w=1. Conjunction:
        // actorDist 300 > baseDist 500 false => no demotion,
        // winner stays 1 at extended range under the override.
        assertEquals(ACTOR, pick.winner);
    }
}

package io.github.jvmmw.render;

import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.EsmNpc;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Batch next21 slice 2 — aim tooltip on the {@code scanE} winner
 * (Area R2). Headless seam only, per contract: the real
 * {@code CellSceneBuilder.EPick} constructor (CellSceneBuilder.java:156-191
 * today) so the real {@code pickWinner} cascade (:1426-1450 today)
 * arbitrates every row, plus the parent-owned pure
 * {@code tooltipText} below. No {@code LoadedCell} is needed: the
 * {@code fnam} argument in tests is a {@code Map} lookup defaulting
 * to {@code ""} (contract). Trivial {@code SceneNode}s appear only
 * as {@code Placed} constructor arguments; no AABB scan runs here.
 *
 * <p>Parent-owned wiring under test (this file mirrors it, never
 * claims it exists in today's tree — verified by search: no
 * {@code tooltipText} and no {@code ActorPick.displayName} field
 * exist yet, so the rows touching them do not compile until the
 * parent lands them; the {@code EPick}/{@code pickWinner}/fixture
 * constructors used here exist today):
 * {@code NpcMannequin.ActorPick} ({@code NpcMannequin.java:6460-6473}
 * today) gains mutable {@code public String displayName = "";}
 * beside {@code cellRef} (:6466), stamped in
 * {@code nearestPackages} (:6386-6401 today) beside the
 * {@code cellRef} stamp (:6399) with {@code lookName}'s fallback
 * (:6419-6421 today: empty {@code displayName(actor, cell)} ->
 * {@code actor.placed.name}, null-safe {@code ""}); the
 * {@code AiPackage.format(id, name, ...)} argument (:6398) is
 * unchanged, so {@code ActorPick.text} stays the package log and
 * never the caption. {@code CellSceneBuilder} gains package-private
 * static pure {@code tooltipText(EPick, Function<String,String>)}
 * immediately after {@code pickWinner}: 1 ->
 * {@code actor.displayName} (null-safe {@code ""}); 2/3/4 ->
 * {@code nameOrId} of the door/cont/item {@code refId}
 * ({@code DoorSwing.java:78}, {@code ContainerOpen.java:51},
 * {@code ItemTake.java:39} today); 5 -> {@code ""} when acti or its
 * {@code cellRef} ({@code CellSceneBuilder.java:108} today) is null,
 * else {@code fnam.apply(cellRef.refId)} with NO id fallback; 6 ->
 * {@code corpse.placed.title} ({@code ContainerOpen.java:61} today,
 * null-safe {@code ""}); 0 -> {@code ""}. {@code nameOrId}:
 * fnam empty/null -> {@code refId}. {@code aimName} (:1370-1372
 * today) rewires to {@code tooltipText(scanE(...), fnamOf)}; that
 * body, {@code fnamOf}, and the {@code nearestPackages} stamp site
 * need live scene/LoadedCell state and stay GL-manual — unstamped/
 * null-stamped rows below pin only the field default and the
 * null-safe reads. {@code scanE}/{@code pickWinner}/{@code EPick}
 * are read, not edited, by the slice.
 *
 * <p>Upstream anchors @ f4bec41 (contract slice 2; parent confirms
 * exact paths/lines when writing production cites — filename probe
 * this session corrected two contract paths: {@code nameorid.hpp}
 * lives at {@code mwclass/}, focus update at
 * {@code apps/openmw/engine.cpp}): one focus raycast drives
 * activation and tooltip ({@code mwworld/worldimp.cpp:893-922,1673-1727},
 * focus update {@code engine.cpp:345-349}); no tooltip hides the
 * whole caption ({@code mwgui/tooltips.cpp:353-383}); activator
 * FNAM-or-nothing, {@code hasToolTip} gate
 * ({@code mwclass/activator.cpp:80-114}, gate :94-97, re-read);
 * {@code getNameOrId} fallback ({@code mwclass/nameorid.hpp:14-22},
 * re-read). Remaining contract anchors ({@code mwclass/door.cpp:103-106,262-287},
 * {@code mwclass/container.cpp:220-278},
 * {@code mwclass/npc.cpp:544-556,1014-1055},
 * {@code mwclass/creature.cpp:215-218,570-596},
 * {@code mwworld/weapon.cpp:52-55,144-152}) are carried per
 * contract without per-file re-read here.
 *
 * <p>GL-manual half, required at close-out (contract): stocked-cell
 * door/cont/item/ACTI captions; unnamed ACTI blank even with an NPC
 * behind it while E still script-offers; nearer door/cont/item/
 * acti/corpse replaces the NPC name, corpse name when the corpse
 * wins; beyond-base telekinesis door still captions (pre-existing
 * {@code scanE} behavior, upstream hides focus at
 * {@code worldimp.cpp:918-920} — R1 follow-up, not a pass condition
 * here, and deliberately not a headless row below); through-wall
 * names remain visible (no {@code blockedSegment} in {@code scanE}
 * — documented divergence from today's {@code lookName}
 * {@code NpcMannequin.java:6415} today); per-frame {@code scanE}
 * perf HUD delta recorded. Deferred: {@code lookName} deletion
 * (R1 batch), epsilon cache, hiding beyond-base
 * {@code !allowTelekinesis} captions (R1).
 */
class TooltipPickTest {

    private static CellRef ref(String refId) {
        CellRef ref = new CellRef();
        ref.refId = refId;
        return ref;
    }

    private static DoorSwing.Hit doorHit(String refId, float dist) {
        // Placed ctor (DoorSwing.java:94-105 today) copies refId from
        // the CellRef; Placed.cellRef stays null on a direct fixture.
        return new DoorSwing.Hit(new DoorSwing.Placed(new SceneNode(), ref(refId)), dist);
    }

    private static ContainerOpen.Hit contHit(String refId, float dist) {
        // Placed ctor (ContainerOpen.java:69-74 today) indexes the node.
        return new ContainerOpen.Hit(new ContainerOpen.Placed(new SceneNode(), refId, null), dist);
    }

    private static ItemTake.Hit itemHit(String refId, float dist) {
        // Placed ctor (ItemTake.java:49-56 today); unit arg null per contract.
        return new ItemTake.Hit(
            new ItemTake.Placed(new SceneNode(), refId, "WEAP", false, null, null), dist);
    }

    private static CellSceneBuilder.ActiPlaced acti(String refId, float dist) {
        CellSceneBuilder.ActiPlaced acti = new CellSceneBuilder.ActiPlaced(
            new SceneNode(), refId == null ? null : ref(refId));
        acti.dist = dist; // EPick reads acti.dist at construction (:169 today)
        return acti;
    }

    private static NpcMannequin.ActorPick actorPick(float dist, String displayName, boolean creature) {
        // text is the package log (NpcMannequin.java:6398 today), never
        // the caption; npc null is the creature shape (EPick.npc null).
        NpcMannequin.ActorPick pick = new NpcMannequin.ActorPick(
            dist, "PACKAGE LOG", creature ? null : new EsmNpc());
        pick.displayName = displayName;
        return pick;
    }

    private static NpcMannequin.CorpsePick corpsePick(String title, float dist) {
        ContainerOpen.Placed placed = ContainerOpen.corpse(
            new SceneNode(), "corpse_ref", title, List.of());
        return new NpcMannequin.CorpsePick(placed, dist);
    }

    private static CellSceneBuilder.EPick pick(DoorSwing.Hit door, ContainerOpen.Hit cont,
            ItemTake.Hit item, NpcMannequin.ActorPick actor,
            NpcMannequin.CorpsePick corpse, CellSceneBuilder.ActiPlaced acti) {
        return new CellSceneBuilder.EPick(door, cont, item, actor, corpse, acti,
            DoorSwing.MAX_ACTIVATE);
    }

    private static Function<String, String> fnam(Map<String, String> names) {
        return id -> names.getOrDefault(id, "");
    }

    // ---- Winner 1: displayName stamp, never the package-log text ----

    @Test
    void actorCaptionUsesDisplayNameNotPackageText() {
        // Sole candidate: 50 < INF x5 -> winner 1; case 1 reads the
        // displayName stamp, not ActorPick.text ("PACKAGE LOG" fixture).
        CellSceneBuilder.EPick pick = pick(null, null, null,
            actorPick(50f, "Sellus Gravius", false), null, null);
        assertEquals(1, pick.winner);
        assertEquals("Sellus Gravius", CellSceneBuilder.tooltipText(pick, fnam(Map.of())));
    }

    @Test
    void creatureCaptionUsesDisplayName() {
        // Creature shape: npc == null (EPick.npc null) but winner
        // still 1; the stamp carries the creature-branch name
        // (displayName NpcMannequin.java:6452-6454 today).
        CellSceneBuilder.EPick pick = pick(null, null, null,
            actorPick(50f, "Cliff Racer", true), null, null);
        assertEquals(1, pick.winner);
        assertEquals("Cliff Racer", CellSceneBuilder.tooltipText(pick, fnam(Map.of())));
    }

    @Test
    void unstampedActorDisplayNameShowsBlank() {
        // Field default "" (parent edit): no stamp -> blank caption.
        NpcMannequin.ActorPick actor = new NpcMannequin.ActorPick(50f, "PACKAGE LOG", new EsmNpc());
        CellSceneBuilder.EPick pick = pick(null, null, null, actor, null, null);
        assertEquals(1, pick.winner);
        assertEquals("", CellSceneBuilder.tooltipText(pick, fnam(Map.of())));
    }

    @Test
    void nullActorDisplayNameShowsBlank() {
        // Case-1 null-safe read specified in the parent edit.
        CellSceneBuilder.EPick pick = pick(null, null, null,
            actorPick(50f, null, false), null, null);
        assertEquals(1, pick.winner);
        assertEquals("", CellSceneBuilder.tooltipText(pick, fnam(Map.of())));
    }

    // ---- Nearer wins suppress/replace the actor caption ----

    @Test
    void nearerDoorSuppressesActorName() {
        // Actor 50 < door 30? no (strict) -> door finite:
        // 30 <= cont/item/acti/corpse INF -> winner 2, door FNAM.
        CellSceneBuilder.EPick pick = pick(doorHit("door_ref", 30f), null, null,
            actorPick(50f, "Sellus Gravius", false), null, null);
        assertEquals(2, pick.winner);
        assertEquals("Oak Door", CellSceneBuilder.tooltipText(pick,
            fnam(Map.of("door_ref", "Oak Door"))));
    }

    @Test
    void nearerActorKeepsCaptionAgainstFartherDoor() {
        // Actor 30 < door 50 strict (and < INF x3) -> winner 1.
        CellSceneBuilder.EPick pick = pick(doorHit("door_ref", 50f), null, null,
            actorPick(30f, "Sellus Gravius", false), null, null);
        assertEquals(1, pick.winner);
        assertEquals("Sellus Gravius", CellSceneBuilder.tooltipText(pick,
            fnam(Map.of("door_ref", "Oak Door"))));
    }

    @Test
    void namedActiShowsFnamAndSuppressesActor() {
        // Actor 50 < door/cont/item INF, acti 30? no; door/cont/item
        // absent (INF not finite); acti 30 <= corpse INF -> winner 5.
        CellSceneBuilder.EPick pick = pick(null, null, null,
            actorPick(50f, "Sellus Gravius", false), null, acti("acti_ref", 30f));
        assertEquals(5, pick.winner);
        assertEquals("Old shrine", CellSceneBuilder.tooltipText(pick,
            fnam(Map.of("acti_ref", "Old shrine"))));
    }

    @Test
    void unnamedActiShowsBlankAndSuppressesActor() {
        // Same arbitration -> winner 5; fnam miss -> "" with NO id
        // fallback (activator gate) and no actor name behind it.
        CellSceneBuilder.EPick pick = pick(null, null, null,
            actorPick(50f, "Sellus Gravius", false), null, acti("acti_ref", 30f));
        assertEquals(5, pick.winner);
        assertEquals("", CellSceneBuilder.tooltipText(pick, fnam(Map.of())));
    }

    @Test
    void actorNearerThanUnnamedActiKeepsCaption() {
        // Actor 30 < acti 50 strict -> winner 1; ACTI behind cannot blank it.
        CellSceneBuilder.EPick pick = pick(null, null, null,
            actorPick(30f, "Sellus Gravius", false), null, acti("acti_ref", 50f));
        assertEquals(1, pick.winner);
        assertEquals("Sellus Gravius", CellSceneBuilder.tooltipText(pick, fnam(Map.of())));
    }

    @Test
    void actiWithoutCellRefShowsBlank() {
        // Winner 5 with cellRef null: case-5 guard -> "" (no throw).
        CellSceneBuilder.EPick pick = pick(null, null, null,
            actorPick(50f, "Sellus Gravius", false), null, acti(null, 30f));
        assertEquals(5, pick.winner);
        assertEquals("", CellSceneBuilder.tooltipText(pick,
            fnam(Map.of("acti_ref", "Old shrine"))));
    }

    // ---- Ties per pickWinner (CellSceneBuilder.java:1426-1450 today) ----

    @Test
    void doorTieBeatsActor() {
        // Actor 50 < door 50? no (strict <) -> door 50 <= INF... -> 2.
        CellSceneBuilder.EPick pick = pick(doorHit("door_ref", 50f), null, null,
            actorPick(50f, "Sellus Gravius", false), null, null);
        assertEquals(2, pick.winner);
        assertEquals("Oak Door", CellSceneBuilder.tooltipText(pick,
            fnam(Map.of("door_ref", "Oak Door"))));
    }

    @Test
    void doorContainerTieGoesToDoor() {
        // Actor INF; door 50 <= cont 50 (<=) -> winner 2, door caption.
        CellSceneBuilder.EPick pick = pick(doorHit("door_ref", 50f),
            contHit("cont_ref", 50f), null, null, null, null);
        assertEquals(2, pick.winner);
        assertEquals("Oak Door", CellSceneBuilder.tooltipText(pick,
            fnam(Map.of("door_ref", "Oak Door", "cont_ref", "Chest"))));
    }

    @Test
    void containerItemTieGoesToContainer() {
        // Door INF (not finite); cont 50 <= item 50 -> winner 3.
        CellSceneBuilder.EPick pick = pick(null, contHit("cont_ref", 50f),
            itemHit("item_ref", 50f), null, null, null);
        assertEquals(3, pick.winner);
        assertEquals("Chest", CellSceneBuilder.tooltipText(pick,
            fnam(Map.of("cont_ref", "Chest", "item_ref", "Iron Dagger"))));
    }

    @Test
    void itemActiTieGoesToItem() {
        // Actor 80 < item 50? no; door/cont INF; item 50 <= acti 50 -> 4:
        // item FNAM, neither the ACTI FNAM nor the actor name behind.
        CellSceneBuilder.EPick pick = pick(null, null, itemHit("item_ref", 50f),
            actorPick(80f, "Sellus Gravius", false), null, acti("acti_ref", 50f));
        assertEquals(4, pick.winner);
        assertEquals("Iron Dagger", CellSceneBuilder.tooltipText(pick,
            fnam(Map.of("item_ref", "Iron Dagger", "acti_ref", "Old shrine"))));
    }

    @Test
    void actiCorpseTieGoesToActi() {
        // Actor/door/cont/item INF; acti 50 <= corpse 50 -> winner 5.
        CellSceneBuilder.EPick pick = pick(null, null, null, null,
            corpsePick("Sellus Gravius", 50f), acti("acti_ref", 50f));
        assertEquals(5, pick.winner);
        assertEquals("Old shrine", CellSceneBuilder.tooltipText(pick,
            fnam(Map.of("acti_ref", "Old shrine"))));
    }

    @Test
    void livingCorpseTieGoesToCorpse() {
        // Actor 50 < corpse 50? no (strict); door/cont/item/acti INF
        // (not finite); corpse finite -> winner 6 (next20 new tie).
        CellSceneBuilder.EPick pick = pick(null, null, null,
            actorPick(50f, "Living Name", false), corpsePick("Corpse Title", 50f), null);
        assertEquals(6, pick.winner);
        assertEquals("Corpse Title", CellSceneBuilder.tooltipText(pick, fnam(Map.of())));
    }

    // ---- Winner 6: corpse title ----

    @Test
    void corpseTitleOnWinner6() {
        // Actor 80 < corpse 50? no; acti INF; corpse finite -> winner 6.
        CellSceneBuilder.EPick pick = pick(null, null, null,
            actorPick(80f, "Sellus Gravius", false),
            corpsePick("Sellus Gravius", 50f), null);
        assertEquals(6, pick.winner);
        assertEquals("Sellus Gravius", CellSceneBuilder.tooltipText(pick, fnam(Map.of())));
    }

    @Test
    void nullCorpseTitleShowsBlank() {
        // Case-6 null-safe read: title nulled after corpse() -> "".
        ContainerOpen.Placed placed = ContainerOpen.corpse(
            new SceneNode(), "corpse_ref", "Sellus Gravius", List.of());
        placed.title = null;
        CellSceneBuilder.EPick pick = pick(null, null, null, null,
            new NpcMannequin.CorpsePick(placed, 50f), null);
        assertEquals(6, pick.winner);
        assertEquals("", CellSceneBuilder.tooltipText(pick, fnam(Map.of())));
    }

    // ---- nameOrId: FNAM wins, empty/null fnam falls back to refId ----

    @Test
    void unnamedDoorFallsBackToRefId() {
        CellSceneBuilder.EPick pick = pick(doorHit("door_ref", 50f), null, null, null, null, null);
        assertEquals(2, pick.winner);
        assertEquals("door_ref", CellSceneBuilder.tooltipText(pick, fnam(Map.of())));
    }

    @Test
    void unnamedContainerFallsBackToRefId() {
        CellSceneBuilder.EPick pick = pick(null, contHit("cont_ref", 50f), null, null, null, null);
        assertEquals(3, pick.winner);
        assertEquals("cont_ref", CellSceneBuilder.tooltipText(pick, fnam(Map.of())));
    }

    @Test
    void unnamedItemFallsBackToRefId() {
        CellSceneBuilder.EPick pick = pick(null, null, itemHit("item_ref", 50f), null, null, null);
        assertEquals(4, pick.winner);
        assertEquals("item_ref", CellSceneBuilder.tooltipText(pick, fnam(Map.of())));
    }

    @Test
    void namedContainerShowsFnam() {
        CellSceneBuilder.EPick pick = pick(null, contHit("cont_ref", 50f), null, null, null, null);
        assertEquals(3, pick.winner);
        assertEquals("Chest", CellSceneBuilder.tooltipText(pick,
            fnam(Map.of("cont_ref", "Chest"))));
    }

    @Test
    void namedItemShowsFnam() {
        CellSceneBuilder.EPick pick = pick(null, null, itemHit("item_ref", 50f), null, null, null);
        assertEquals(4, pick.winner);
        assertEquals("Iron Dagger", CellSceneBuilder.tooltipText(pick,
            fnam(Map.of("item_ref", "Iron Dagger"))));
    }

    @Test
    void fnamNullReturnFallsBackToRefId() {
        // nameOrId spec: fnam returning null falls back like empty.
        // (Null-return pinned only on the nameOrId arm; case 5 returns
        // fnam.apply directly, so no ACTI null-return row is pinned.)
        CellSceneBuilder.EPick pick = pick(doorHit("door_ref", 50f), null, null, null, null, null);
        assertEquals(2, pick.winner);
        assertEquals("door_ref", CellSceneBuilder.tooltipText(pick, id -> null));
    }

    // ---- Winner 0 ----

    @Test
    void winnerZeroShowsBlank() {
        // All candidates absent: every dist +INF -> winner 0 -> "".
        CellSceneBuilder.EPick pick = pick(null, null, null, null, null, null);
        assertEquals(0, pick.winner);
        assertEquals("", CellSceneBuilder.tooltipText(pick,
            fnam(Map.of("door_ref", "Oak Door"))));
    }
}

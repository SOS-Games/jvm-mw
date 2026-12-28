package io.github.jvmmw.render;

import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.esm.EsmNpc;
import io.github.jvmmw.save.ActorRespawnRules;
import io.github.jvmmw.save.CellRespawnState;
import io.github.jvmmw.save.CellStateRemainders;
import io.github.jvmmw.save.MovedRefBodies;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Batch BU placement join: a dead actor moved into this cell
 * (source {@code OBJE} + {@code MVRF} tag ->
 * {@code moveTo}, {@code cellstore.cpp:1050-1087,1089-1131,
 * 498-535 @ f4bec41}) comes back dead with its
 * {@code AFLG}/{@code DTIM} stamp (Batch BT capture, source
 * cell + DATA-pose takeKey), then the cell-load respawn pass
 * fires on it exactly as on a placed-ref corpse (Batch BS).
 * The actor write below is the documented integrator seam:
 * {@code MovedRefBodies.Appearance.restoredDeadState} supplies
 * the state, the consumer writes it in the BS branches.
 * GL-free synthetic actors, mirroring
 * {@link DeadStampPlacementTest}.
 */
class MovedDeadStampPlacementTest {

    private static final Predicate<String> ALL = key -> true;
    private static final MovedRefBodies.EsmResolver NO_ESM =
        (sourceCellKey, refIndex, refContentFile) -> Optional.empty();
    private static final String DATA_KEY = "42:dead_guard:1.0:2.0:3.0";

    private static EsmFile.LoadedCell interiorCell() {
        EsmFile.LoadedCell cell = new EsmFile.LoadedCell();
        cell.name = "crypt";
        cell.interior = true;
        return cell;
    }

    /** A freshly placed, living NPC actor (no death yet). */
    private static NpcMannequin.NpcActor placedNpc(int npcFlags, CellRef ref) {
        NpcMannequin.NpcActor actor = new NpcMannequin.NpcActor(
            new SceneNode(), new SceneNode(), Map.of());
        EsmNpc npc = new EsmNpc();
        npc.flags = npcFlags;
        actor.npcRecord = npc;
        actor.cellRef = ref;
        return actor;
    }

    /** Tag I:vault -> I:crypt (42/0), retained body at POS_ pose, one source stamp. */
    private static CellStateRemainders movedIn(CellStateRemainders.DeadStamp... stamps) {
        var tag = new CellStateRemainders.MovedRef("I:vault", "I:crypt", 42, 0);
        var body = new CellStateRemainders.MovedBody("I:vault", "I:crypt", 42, 0,
            "dead_guard", DATA_KEY, 7f, 8f, 9f, 0f, 0f, 0f, 1f, 1);
        return new CellStateRemainders(List.of(), List.of(), List.of(tag), List.of(),
            List.of(body), List.of(stamps));
    }

    private static CellStateRemainders.DeadStamp death() {
        return new CellStateRemainders.DeadStamp("I:vault", DATA_KEY, 42, 0,
            "dead_guard", true, true, 7.5f, 1234);
    }

    /** The integrator seam: BS branches fed by the BU restored state. */
    private static int applyMovedDeadState(List<NpcMannequin.NpcActor> actors,
                                           CellStateRemainders remainders) {
        if (actors == null || remainders == null) {
            return 0;
        }
        int restored = 0;
        for (MovedRefBodies.Appearance appearance :
                MovedRefBodies.forRefInCell("I:crypt", remainders)) {
            Optional<MovedRefBodies.RestoredDeadState> state =
                appearance.restoredDeadState(remainders);
            if (state.isEmpty()) {
                continue;
            }
            for (NpcMannequin.NpcActor actor : actors) {
                if (actor == null || actor.cellRef == null || actor.cellRef.deleted
                        || actor.cellRef.frmr != appearance.refIndex()) {
                    continue;
                }
                if (state.get().dead()) {
                    actor.dead = true;
                }
                if (state.get().timeOfDeath() != null) {
                    actor.timeOfDeath = state.get().timeOfDeath();
                }
                restored++;
            }
        }
        return restored;
    }

    @Test
    void deadMovedInActorRestoresDeadWithStampThenPassRespawns() {
        CellStateRemainders r = movedIn(death());
        EsmFile.LoadedCell cell = interiorCell();
        assertEquals(1, CellSceneBuilder.appendMovedRefsTo(
            cell, r, "I:crypt", ALL, NO_ESM));
        CellRef placed = cell.refs.get(0);
        // Effective-pose key: the BS target-cell + live-takeKey
        // lookup cannot see the source/DATA-keyed stamp.
        assertEquals("42:dead_guard:7.0:8.0:9.0", placed.takeKey());

        NpcMannequin.NpcActor actor = placedNpc(
            ActorRespawnRules.NPC_RESPAWN, placed);
        List<NpcMannequin.NpcActor> actors = new ArrayList<>(List.of(actor));

        // Placed-ref restore (BS) alone misses the moved-in corpse.
        assertEquals(0, CellSceneBuilder.applySavedDeadStampsOver(
            actors, r, "I:crypt"));
        assertFalse(actor.dead);
        assertNull(actor.timeOfDeath);

        // BU seam: source-keyed lookup restores dead + stamp.
        assertEquals(1, applyMovedDeadState(actors, r));
        assertTrue(actor.dead);
        assertEquals(new CellRespawnState.Stamp(7.5f, 1234), actor.timeOfDeath);

        // The respawn pass then fires on the restored stamp.
        assertEquals(1, CellSceneBuilder.runActorRespawnPassOver(
            actors, 7.5f, 1237, 72f, 72f, null));
        assertFalse(actor.dead);
        assertNull(actor.timeOfDeath);
        assertEquals(1, actor.cellRef.count);
    }

    @Test
    void liveMovedRefAndStampedAliveRowUnaffectedByKill() {
        // No stamp row: placement unchanged, actor stays alive/unstamped.
        CellStateRemainders live = movedIn();
        EsmFile.LoadedCell cell = interiorCell();
        assertEquals(1, CellSceneBuilder.appendMovedRefsTo(
            cell, live, "I:crypt", ALL, NO_ESM));
        NpcMannequin.NpcActor liveActor = placedNpc(
            ActorRespawnRules.NPC_RESPAWN, cell.refs.get(0));
        List<NpcMannequin.NpcActor> liveActors = new ArrayList<>(List.of(liveActor));
        assertEquals(0, applyMovedDeadState(liveActors, live));
        assertFalse(liveActor.dead);
        assertNull(liveActor.timeOfDeath);

        // Alive row carrying DTIM: stamped, not killed (BS mirror).
        CellStateRemainders stampedAlive = movedIn(
            new CellStateRemainders.DeadStamp("I:vault", DATA_KEY, 42, 0,
                "dead_guard", false, true, 9f, 40));
        NpcMannequin.NpcActor stampedActor = placedNpc(
            ActorRespawnRules.NPC_RESPAWN, cell.refs.get(0));
        List<NpcMannequin.NpcActor> stampedActors =
            new ArrayList<>(List.of(stampedActor));
        assertEquals(1, applyMovedDeadState(stampedActors, stampedAlive));
        assertFalse(stampedActor.dead);
        assertEquals(new CellRespawnState.Stamp(9f, 40), stampedActor.timeOfDeath);
    }

    @Test
    void absentAndMalformedRemaindersFailOpen() {
        NpcMannequin.NpcActor actor = placedNpc(0, null);
        List<NpcMannequin.NpcActor> actors = new ArrayList<>(List.of(actor));

        // Pre-v20 remainders (no stamps) and nulls restore nothing.
        var legacy = new CellStateRemainders(
            List.of(), List.of(),
            List.of(new CellStateRemainders.MovedRef("I:vault", "I:crypt", 42, 0)),
            List.of(), List.of(new CellStateRemainders.MovedBody("I:vault", "I:crypt",
                42, 0, "dead_guard", DATA_KEY, 7f, 8f, 9f, 0f, 0f, 0f, 1f, 1)));
        assertEquals(0, applyMovedDeadState(actors, legacy));
        assertEquals(0, applyMovedDeadState(actors, null));
        assertEquals(0, applyMovedDeadState(null, movedIn(death())));
        assertFalse(actor.dead);
        assertNull(actor.timeOfDeath);

        // Malformed stamp rows (null takeKey) match nothing, throw nothing.
        CellStateRemainders malformed = movedIn(new CellStateRemainders.DeadStamp(
            "I:vault", null, 42, 0, "dead_guard", true, true, 7.5f, 1234));
        assertEquals(0, applyMovedDeadState(actors, malformed));
        assertFalse(actor.dead);
    }
}

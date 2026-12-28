package io.github.jvmmw.render;

import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.EsmNpc;
import io.github.jvmmw.save.ActorRespawnRules;
import io.github.jvmmw.save.CellRespawnState;
import io.github.jvmmw.save.CellStateRemainders;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Placement restore of saved dead state: an actor freshly placed
 * from an ESM ref whose CSTA CreatureStats tail carried the
 * {@code AFLG} Dead bit + {@code DTIM} {@code mTimeOfDeath}
 * ({@code creaturestats.hpp:55}, {@code creaturestats.cpp:60-61,
 * 101-104 @ f4bec41}) comes back dead with the stamp, so the
 * cell-load actor respawn pass then respawns or clears it
 * exactly as an in-session kill would. GL-free synthetic actors,
 * mirroring {@link ActorRespawnPassTest}.
 */
class DeadStampPlacementTest {

    private static CellRef ref(int frmr, String refId, float x, float y, float z) {
        CellRef ref = new CellRef();
        ref.frmr = frmr;
        ref.refId = refId;
        ref.startPos[0] = x;
        ref.startPos[1] = y;
        ref.startPos[2] = z;
        return ref;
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

    private static CellStateRemainders remainders(CellStateRemainders.DeadStamp... stamps) {
        return new CellStateRemainders(List.of(), List.of(), List.of(), List.of(),
            List.of(), List.of(stamps));
    }

    @Test
    void deadActorPlacedDeadWithStampThenPassRespawnsOrClears() {
        CellStateRemainders.DeadStamp death = new CellStateRemainders.DeadStamp(
            "I:crypt", "700:dead_guard:1.0:2.0:3.0", 700, 2, "dead_guard",
            true, true, 7.5f, 1234);
        NpcMannequin.NpcActor flagged = placedNpc(
            ActorRespawnRules.NPC_RESPAWN, ref(700, "dead_guard", 1f, 2f, 3f));
        NpcMannequin.NpcActor unflagged = placedNpc(
            0x01, ref(700, "dead_guard", 1f, 2f, 3f));
        NpcMannequin.NpcActor alive = placedNpc(
            ActorRespawnRules.NPC_RESPAWN, ref(701, "live_guard", 4f, 5f, 6f));
        List<NpcMannequin.NpcActor> actors = new ArrayList<>(List.of(flagged, unflagged, alive));

        // Placement restore: both guards come back dead+stamped;
        // the ref with no row stays alive and unstamped.
        assertEquals(2, CellSceneBuilder.applySavedDeadStampsOver(
            actors, remainders(death), "I:crypt"));
        assertTrue(flagged.dead);
        assertEquals(new CellRespawnState.Stamp(7.5f, 1234), flagged.timeOfDeath);
        assertTrue(unflagged.dead);
        assertEquals(new CellRespawnState.Stamp(7.5f, 1234), unflagged.timeOfDeath);
        assertFalse(alive.dead);
        assertNull(alive.timeOfDeath);

        // The BR actor pass now fires with a null supplier: the
        // restored stamps drive it (due at 7.5h day 1237 inclusive).
        assertEquals(2, CellSceneBuilder.runActorRespawnPassOver(
            actors, 7.5f, 1237, 72f, 72f, null));
        assertFalse(flagged.dead);
        assertNull(flagged.timeOfDeath);
        assertEquals(1, flagged.cellRef.count);
        assertTrue(unflagged.cellRef.deleted);
        assertFalse(alive.dead);
        assertEquals(List.of(flagged, alive), actors);
    }

    @Test
    void deadWithoutDtimRestoresZeroStamp() {
        // Upstream writes DTIM only for a nonzero stamp
        // (creaturestats.cpp:251-252); load defaults 0/0
        // (:101-102), so a dead row without DTIM stamps 0/0.
        CellStateRemainders.DeadStamp death = new CellStateRemainders.DeadStamp(
            "I:crypt", "702:dead_no_stamp:7.0:8.0:9.0", 702, 2, "dead_no_stamp",
            true, false, 0f, 0);
        NpcMannequin.NpcActor actor = placedNpc(
            ActorRespawnRules.NPC_RESPAWN, ref(702, "dead_no_stamp", 7f, 8f, 9f));
        List<NpcMannequin.NpcActor> actors = new ArrayList<>(List.of(actor));

        assertEquals(1, CellSceneBuilder.applySavedDeadStampsOver(
            actors, remainders(death), "I:crypt"));
        assertTrue(actor.dead);
        assertEquals(new CellRespawnState.Stamp(0f, 0), actor.timeOfDeath);
    }

    @Test
    void stampedAliveRowStampsWithoutKilling() {
        CellStateRemainders.DeadStamp row = new CellStateRemainders.DeadStamp(
            "I:crypt", "703:stamped_alive:10.0:11.0:12.0", 703, 2, "stamped_alive",
            false, true, 9f, 40);
        NpcMannequin.NpcActor actor = placedNpc(
            ActorRespawnRules.NPC_RESPAWN, ref(703, "stamped_alive", 10f, 11f, 12f));
        List<NpcMannequin.NpcActor> actors = new ArrayList<>(List.of(actor));

        assertEquals(1, CellSceneBuilder.applySavedDeadStampsOver(
            actors, remainders(row), "I:crypt"));
        assertFalse(actor.dead);
        assertEquals(new CellRespawnState.Stamp(9f, 40), actor.timeOfDeath);
        // Alive with count > 0: the pass decides NONE upstream.
        assertEquals(0, CellSceneBuilder.runActorRespawnPassOver(
            actors, 9f, 500, 72f, 72f, null));
        assertFalse(actor.dead);
    }

    @Test
    void wrongCellDeletedRefAndNullsRestoreNothing() {
        CellStateRemainders.DeadStamp death = new CellStateRemainders.DeadStamp(
            "I:crypt", "700:dead_guard:1.0:2.0:3.0", 700, 2, "dead_guard",
            true, true, 7.5f, 1234);
        NpcMannequin.NpcActor actor = placedNpc(
            ActorRespawnRules.NPC_RESPAWN, ref(700, "dead_guard", 1f, 2f, 3f));
        List<NpcMannequin.NpcActor> actors = new ArrayList<>(List.of(actor));

        // A row for another cell never matches this placement.
        assertEquals(0, CellSceneBuilder.applySavedDeadStampsOver(
            actors, remainders(death), "I:other"));
        assertFalse(actor.dead);
        assertNull(actor.timeOfDeath);

        // Deleted refs are skipped (placement never creates them).
        actor.cellRef.deleted = true;
        assertEquals(0, CellSceneBuilder.applySavedDeadStampsOver(
            actors, remainders(death), "I:crypt"));
        assertFalse(actor.dead);
        actor.cellRef.deleted = false;

        // Pre-v20 remainders (five-list form) carry no stamps.
        var legacy = new CellStateRemainders(
            List.of(), List.of(), List.of(), List.of(), List.of());
        assertEquals(0, CellSceneBuilder.applySavedDeadStampsOver(
            actors, legacy, "I:crypt"));
        assertFalse(actor.dead);

        // Nulls fail open.
        assertEquals(0, CellSceneBuilder.applySavedDeadStampsOver(
            null, remainders(death), "I:crypt"));
        assertEquals(0, CellSceneBuilder.applySavedDeadStampsOver(
            actors, null, "I:crypt"));
        NpcMannequin.NpcActor refless = placedNpc(0, ref(700, "dead_guard", 1f, 2f, 3f));
        refless.cellRef = null;
        List<NpcMannequin.NpcActor> sparse = new ArrayList<>();
        sparse.add(null);
        sparse.add(refless);
        assertEquals(0, CellSceneBuilder.applySavedDeadStampsOver(
            sparse, remainders(death), "I:crypt"));
        assertFalse(actor.dead);
    }
}

package io.github.jvmmw.render;

import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.EsmNpc;
import io.github.jvmmw.save.ActorRespawnRules;
import io.github.jvmmw.save.CellRespawnState;
import io.github.jvmmw.resource.TestData;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Kill-time {@code mTimeOfDeath} stamping ({@code creaturestats.cpp:179-184}
 * @ f4bec41): {@code NpcMannequin.kill} stamps the actor from the wired
 * clock on the first transition to dead only -- the per-frame
 * vitals-dead path re-enters kill() and must not restamp. No clock (or
 * a stamp outside the {@code [0, 24)} hour invariant) leaves the actor
 * unstamped, so the respawn pass stays inert for it.
 */
class ActorDeathStampTest {
    private static final CellRespawnState.Stamp AT_KILL = new CellRespawnState.Stamp(7.5f, 1234);

    private static NpcMannequin.NpcActor actor() {
        NpcMannequin.NpcActor actor = new NpcMannequin.NpcActor(
            new SceneNode(), new SceneNode(), Map.of());
        CellRef ref = new CellRef();
        ref.refId = "victim";
        actor.cellRef = ref;
        return actor;
    }

    @Test
    void killStampsTimeOfDeathFromWiredClockOnce() {
        AtomicReference<CellRespawnState.Stamp> clock = new AtomicReference<>(AT_KILL);
        NpcMannequin mannequin = new NpcMannequin(TestData.testdataRoot());
        mannequin.setDeathStampSupplier(clock::get);

        NpcMannequin.NpcActor actor = actor();
        actor.vitals.damage(9999f);
        mannequin.kill(actor);
        assertTrue(actor.dead);
        assertEquals(AT_KILL, actor.timeOfDeath);

        // Clock advances; a re-entered kill on the corpse must not restamp.
        clock.set(new CellRespawnState.Stamp(9.0f, 1235));
        mannequin.kill(actor);
        assertEquals(AT_KILL, actor.timeOfDeath);
    }

    @Test
    void killWithoutClockOrWithBadHourLeavesNoStamp() {
        // No supplier wired: unstamped (the pass-inert default).
        NpcMannequin bare = new NpcMannequin(TestData.testdataRoot());
        NpcMannequin.NpcActor unstamped = actor();
        bare.kill(unstamped);
        assertTrue(unstamped.dead);
        assertNull(unstamped.timeOfDeath);

        // Supplier present but the hour breaks the TimeStamp invariant.
        for (float badHour : new float[] {Float.NaN, -1f, 24f}) {
            NpcMannequin mannequin = new NpcMannequin(TestData.testdataRoot());
            CellRespawnState.Stamp bad = new CellRespawnState.Stamp(badHour, 1234);
            mannequin.setDeathStampSupplier(() -> bad);
            NpcMannequin.NpcActor actor = actor();
            mannequin.kill(actor);
            assertNull(actor.timeOfDeath, "hour=" + badHour);
        }

        // Clearing the supplier stops stamping again.
        NpcMannequin clearedMannequin = new NpcMannequin(TestData.testdataRoot());
        clearedMannequin.setDeathStampSupplier(() -> AT_KILL);
        clearedMannequin.setDeathStampSupplier(null);
        NpcMannequin.NpcActor cleared = actor();
        clearedMannequin.kill(cleared);
        assertNull(cleared.timeOfDeath);
    }

    @Test
    void killStampsDrivePassEndToEnd() {
        // Real stamps from kill() (no supplier handed to the pass):
        // at 72h the flagged corpse respawns and the unflagged +
        // non-persistent corpse clears, while the persistent one
        // stays. One hour early nothing fires.
        NpcMannequin mannequin = new NpcMannequin(TestData.testdataRoot());
        mannequin.setDeathStampSupplier(() -> AT_KILL);

        NpcMannequin.NpcActor flagged = actor();
        flagged.npcRecord = npcWith(ActorRespawnRules.NPC_RESPAWN, 0);
        flagged.cellRef.count = 0;
        NpcMannequin.NpcActor clearing = actor();
        clearing.npcRecord = npcWith(0x01, 0);
        clearing.cellRef.count = 1;
        NpcMannequin.NpcActor keeper = actor();
        keeper.npcRecord = npcWith(0x01, EsmNpc.FLAG_PERSISTENT);
        keeper.cellRef.count = 1;

        mannequin.kill(flagged);
        mannequin.kill(clearing);
        mannequin.kill(keeper);
        assertEquals(AT_KILL, flagged.timeOfDeath);
        assertEquals(AT_KILL, clearing.timeOfDeath);
        assertEquals(AT_KILL, keeper.timeOfDeath);

        List<NpcMannequin.NpcActor> actors = new ArrayList<>(List.of(flagged, clearing, keeper));
        assertEquals(0, CellSceneBuilder.runActorRespawnPassOver(
            actors, 6.5f, 1237, 72f, 72f, null));
        assertTrue(flagged.dead);
        assertEquals(3, actors.size());

        assertEquals(2, CellSceneBuilder.runActorRespawnPassOver(
            actors, 7.5f, 1237, 72f, 72f, null));
        assertFalse(flagged.dead);
        assertNull(flagged.timeOfDeath);
        assertTrue(clearing.cellRef.deleted);
        assertTrue(keeper.dead);
        assertFalse(keeper.cellRef.deleted);
        assertEquals(List.of(flagged, keeper), actors);
    }

    private static EsmNpc npcWith(int flagByte, int recordFlags) {
        EsmNpc npc = new EsmNpc();
        npc.flags = flagByte;
        npc.recordFlags = recordFlags;
        return npc;
    }

}

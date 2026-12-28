package io.github.jvmmw.render;

import io.github.jvmmw.actor.EffectInstance;
import io.github.jvmmw.esm.AiPackage;
import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.EsmCreature;
import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.esm.EsmNpc;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.save.ActorRespawnRules;
import io.github.jvmmw.save.CellRespawnState;
import io.github.jvmmw.save.ContainerRespawnRules;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Slice A (Batch BP finding): {@link CellSceneBuilder#runActorRespawnPassOver}
 * over synthetic live actors (no GL). Death stamp 7.5h day 1234 at
 * the vanilla 72h/72h delays: due from 7.5h day 1237 inclusive,
 * undue one hour before. The pass is ungated: at that same
 * instant the container gate (4 months = 2880h,
 * {@code cellstore.cpp:1225} @ f4bec41) is nowhere near due,
 * yet a flagged dead actor respawns.
 */
class ActorRespawnPassTest {
    private static final CellRespawnState.Stamp DEATH = new CellRespawnState.Stamp(7.5f, 1234);
    private static final float DUE_HOUR = 7.5f;
    private static final int DUE_DAY = 1237;

    private static CellRef ref() {
        CellRef ref = new CellRef();
        ref.refId = "actor";
        return ref;
    }

    private static NpcMannequin.NpcActor npcActor(int npcFlags, int count) {
        NpcMannequin.NpcActor actor = new NpcMannequin.NpcActor(
            new SceneNode(), new SceneNode(), Map.of());
        EsmNpc npc = new EsmNpc();
        npc.flags = npcFlags;
        actor.npcRecord = npc;
        actor.cellRef = ref();
        actor.cellRef.count = count;
        actor.dead = true;
        actor.vitals.damage(9999f);
        actor.corpse = ContainerOpen.corpse(new SceneNode(), "actor", "Actor", List.of());
        return actor;
    }

    private static NpcMannequin.NpcActor creatureActor(int creatureFlags, int count) {
        NpcMannequin.NpcActor actor = npcActor(0, count);
        actor.creature = true;
        actor.npcRecord = null;
        EsmCreature crea = new EsmCreature();
        crea.flags = creatureFlags;
        actor.creaRecord = crea;
        return actor;
    }

    private static int run(List<NpcMannequin.NpcActor> actors, float nowHour, int nowDay) {
        return CellSceneBuilder.runActorRespawnPassOver(actors, nowHour, nowDay, 72f, 72f,
            ref -> DEATH);
    }

    @Test
    void flaggedDeadRespawnsExactlyWhenDueUngatedByCellStamp() {
        // The container gate at the same instant: a cell stamped at
        // the death instant is not container-due for 2880h. The
        // actor pass must not consult it (cellstore.cpp:1236-1254
        // @ f4bec41 sits outside the :1225 gate).
        CellRespawnState cellState = new CellRespawnState();
        cellState.stampNow("I:vault", DEATH.hour(), DEATH.day());
        assertFalse(ContainerRespawnRules.shouldRespawn(
            cellState, "I:vault", DUE_HOUR, DUE_DAY, 4));

        NpcMannequin.NpcActor actor = npcActor(ActorRespawnRules.NPC_RESPAWN, 0);
        List<NpcMannequin.NpcActor> actors = new ArrayList<>(List.of(actor));

        // One hour early: undue, untouched.
        assertEquals(0, run(actors, 6.5f, DUE_DAY));
        assertTrue(actor.dead);
        assertEquals(0f, actor.vitals.health, 0f);
        assertEquals(0, actor.cellRef.count);

        // At the boundary: respawned (count restored, vitals full,
        // corpse holder dropped as upstream drops custom data).
        assertEquals(1, run(actors, DUE_HOUR, DUE_DAY));
        assertFalse(actor.dead);
        assertEquals(actor.vitals.maxHealth(), actor.vitals.health, 0f);
        assertEquals(1, actor.cellRef.count);
        assertNull(actor.corpse);
        assertFalse(actor.cellRef.deleted);
        assertEquals(1, actors.size());
    }

    @Test
    void creatureFlagBitRoutesByKind() {
        // 0x02 is Respawn for creatures but Essential for NPCs;
        // 0x04 is Weapon for creatures but Respawn for NPCs.
        NpcMannequin.NpcActor npcEssential = npcActor(0x02, 1);
        NpcMannequin.NpcActor creaRespawn = creatureActor(0x02, 1);
        List<NpcMannequin.NpcActor> actors = new ArrayList<>(
            List.of(npcEssential, creaRespawn));

        assertEquals(2, run(actors, DUE_HOUR, DUE_DAY));
        // NPC cleared (unflagged for its kind), creature respawned.
        assertTrue(npcEssential.cellRef.deleted);
        assertFalse(creaRespawn.dead);
        assertFalse(creaRespawn.cellRef.deleted);
        assertEquals(List.of(creaRespawn), actors);
    }

    @Test
    void unflaggedDeadClearsWhenDueAndUndueKeepsCorpse() {
        NpcMannequin.NpcActor actor = npcActor(0x01, 1);
        List<NpcMannequin.NpcActor> actors = new ArrayList<>(List.of(actor));

        assertEquals(0, run(actors, 6.5f, DUE_DAY));
        assertFalse(actor.cellRef.deleted);
        assertEquals(1, actors.size());

        assertEquals(1, run(actors, DUE_HOUR, DUE_DAY));
        assertTrue(actor.cellRef.deleted);
        assertTrue(actors.isEmpty());
    }

    @Test
    void aliveActorsAreUntouched() {
        NpcMannequin.NpcActor actor = npcActor(ActorRespawnRules.NPC_RESPAWN, 1);
        actor.dead = false;
        actor.vitals.restore();
        List<NpcMannequin.NpcActor> actors = new ArrayList<>(List.of(actor));

        assertEquals(0, run(actors, DUE_HOUR, 2000));
        assertFalse(actor.dead);
        assertEquals(actor.vitals.maxHealth(), actor.vitals.health, 0f);
        assertEquals(1, actors.size());
    }

    @Test
    void secondRunAtSameInstantIsIdempotent() {
        NpcMannequin.NpcActor respawning = npcActor(ActorRespawnRules.NPC_RESPAWN, 0);
        NpcMannequin.NpcActor clearing = npcActor(0, 1);
        List<NpcMannequin.NpcActor> actors = new ArrayList<>(List.of(respawning, clearing));

        assertEquals(2, run(actors, DUE_HOUR, DUE_DAY));
        float health = respawning.vitals.health;
        assertEquals(0, run(actors, DUE_HOUR, DUE_DAY));
        assertEquals(health, respawning.vitals.health, 0f);
        assertEquals(1, respawning.cellRef.count);
        assertEquals(List.of(respawning), actors);

        // A deleted ref re-presented in a fresh list is skipped, not re-cleared.
        List<NpcMannequin.NpcActor> again = new ArrayList<>(List.of(clearing));
        assertEquals(0, run(again, DUE_HOUR, DUE_DAY));
        assertEquals(1, again.size());
    }

    @Test
    void nullsFailOpen() {
        NpcMannequin.NpcActor actor = npcActor(ActorRespawnRules.NPC_RESPAWN, 1);
        List<NpcMannequin.NpcActor> actors = new ArrayList<>(List.of(actor));

        assertEquals(0, CellSceneBuilder.runActorRespawnPassOver(
            null, DUE_HOUR, DUE_DAY, 72f, 72f, ref -> DEATH));
        assertEquals(0, CellSceneBuilder.runActorRespawnPassOver(
            actors, DUE_HOUR, DUE_DAY, 72f, 72f, null));
        assertEquals(0, run(actors, Float.NaN, DUE_DAY));
        assertTrue(actor.dead);
        assertEquals(1, actors.size());

        // Null function result (no death stamp tracked): never due.
        assertEquals(0, CellSceneBuilder.runActorRespawnPassOver(
            actors, DUE_HOUR, DUE_DAY, 72f, 72f, ref -> null));
        assertTrue(actor.dead);

        // Null entries and ref-less actors are skipped, not fatal.
        NpcMannequin.NpcActor refless = npcActor(ActorRespawnRules.NPC_RESPAWN, 1);
        refless.cellRef = null;
        List<NpcMannequin.NpcActor> sparse = new ArrayList<>();
        sparse.add(null);
        sparse.add(refless);
        sparse.add(actor);
        assertEquals(1, run(sparse, DUE_HOUR, DUE_DAY));
        assertFalse(actor.dead);
    }

    @Test
    void persistentUnflaggedCorpseIsNeverCleared() {
        // FLAG_Persistent (recordFlags 0x400, esmcommon.hpp:20 @
        // f4bec41) shields the corpse from clearCorpse forever
        // (cellstore.cpp:1146-1157 @ f4bec41); a flagged persistent
        // actor still respawns (no persistent gate on respawn).
        NpcMannequin.NpcActor keeper = npcActor(0x01, 1);
        keeper.npcRecord.recordFlags = EsmNpc.FLAG_PERSISTENT;
        NpcMannequin.NpcActor respawning = npcActor(ActorRespawnRules.NPC_RESPAWN, 1);
        respawning.npcRecord.recordFlags = EsmNpc.FLAG_PERSISTENT;
        NpcMannequin.NpcActor plain = npcActor(0x01, 1);
        List<NpcMannequin.NpcActor> actors = new ArrayList<>(
            List.of(keeper, respawning, plain));

        assertEquals(2, run(actors, DUE_HOUR, 2000));
        assertFalse(keeper.cellRef.deleted);
        assertTrue(keeper.dead);
        assertFalse(respawning.dead);
        assertFalse(respawning.cellRef.deleted);
        assertTrue(plain.cellRef.deleted);
        assertEquals(List.of(keeper, respawning), actors);
    }

    @Test
    void actorStampsFirePassWithNullSupplier() {
        // Kill-time stamps on the actors themselves (NpcActor.timeOfDeath)
        // drive the pass with no ref supplier at all: flagged respawns
        // (and the stamp clears), unflagged clears, unstamped is inert.
        NpcMannequin.NpcActor flagged = npcActor(ActorRespawnRules.NPC_RESPAWN, 0);
        flagged.timeOfDeath = DEATH;
        NpcMannequin.NpcActor unflagged = npcActor(0x01, 1);
        unflagged.timeOfDeath = DEATH;
        NpcMannequin.NpcActor unstamped = npcActor(ActorRespawnRules.NPC_RESPAWN, 1);
        List<NpcMannequin.NpcActor> actors = new ArrayList<>(
            List.of(flagged, unflagged, unstamped));

        assertEquals(2, CellSceneBuilder.runActorRespawnPassOver(
            actors, DUE_HOUR, DUE_DAY, 72f, 72f, null));
        assertFalse(flagged.dead);
        assertNull(flagged.timeOfDeath);
        assertTrue(unflagged.cellRef.deleted);
        assertTrue(unstamped.dead);
        assertFalse(unstamped.cellRef.deleted);
        assertEquals(List.of(flagged, unstamped), actors);
    }

    @Test
    void nullVitalsAndRecordsStillDecide() {
        // No vitals object: dead flag alone drives the decision and
        // the respawn apply guards the restore.
        NpcMannequin.NpcActor actor = npcActor(ActorRespawnRules.NPC_RESPAWN, 1);
        actor.vitals = null;
        List<NpcMannequin.NpcActor> actors = new ArrayList<>(List.of(actor));
        assertEquals(1, run(actors, DUE_HOUR, DUE_DAY));
        assertFalse(actor.dead);

        // No record at all: unflagged for both kinds, so a due
        // corpse clears rather than respawns.
        NpcMannequin.NpcActor bare = npcActor(0, 1);
        bare.npcRecord = null;
        bare.creaRecord = null;
        List<NpcMannequin.NpcActor> bareList = new ArrayList<>(List.of(bare));
        assertEquals(1, run(bareList, DUE_HOUR, DUE_DAY));
        assertTrue(bare.cellRef.deleted);
        assertTrue(bareList.isEmpty());
    }

    private static NpcMannequin.NpcActor levListActor(int creatureFlags, int count) {
        // The fused placeLevc shape: marker ref, concrete record.
        NpcMannequin.NpcActor actor = creatureActor(creatureFlags, count);
        actor.cellRef.refId = "ex_bittercoast_lev+0";
        actor.creaRecord.id = "slaughterfish";
        return actor;
    }

    @Test
    void levListSpawnLeavesListWhenDueWithoutDeletingMarker() {
        // Unflagged concrete creature: the actor branch would
        // clearCorpse-delete it; the marker branch instead
        // removes it for a fresh spawn (creaturelevlist.cpp:
        // 119-121 @ f4bec41 deletes the previous spawn first)
        // and leaves the marker ref live.
        NpcMannequin.NpcActor actor = levListActor(0, 1);
        List<NpcMannequin.NpcActor> actors = new ArrayList<>(List.of(actor));

        assertEquals(0, run(actors, 6.5f, DUE_DAY));
        assertEquals(1, actors.size());
        assertFalse(actor.cellRef.deleted);

        assertEquals(1, run(actors, DUE_HOUR, DUE_DAY));
        assertTrue(actors.isEmpty());
        assertFalse(actor.cellRef.deleted);
        assertTrue(actor.dead);
    }

    @Test
    void levListCountZeroSpawnsImmediatelyWithoutStamp() {
        // creaturelevlist.cpp:84-85 @ f4bec41: count 0 spawns on
        // no clock -- here with no stamp from either source and
        // the creature still alive.
        NpcMannequin.NpcActor actor = levListActor(0, 0);
        actor.dead = false;
        List<NpcMannequin.NpcActor> actors = new ArrayList<>(List.of(actor));

        assertEquals(1, CellSceneBuilder.runActorRespawnPassOver(
            actors, DUE_HOUR, DUE_DAY, 72f, 72f, ref -> null));
        assertTrue(actors.isEmpty());
        assertFalse(actor.cellRef.deleted);
    }

    @Test
    void levListAliveSpawnedActorIsUntouched() {
        NpcMannequin.NpcActor actor = levListActor(ActorRespawnRules.CREATURE_RESPAWN, 1);
        actor.dead = false;
        actor.vitals.restore();
        List<NpcMannequin.NpcActor> actors = new ArrayList<>(List.of(actor));

        assertEquals(0, run(actors, DUE_HOUR, 2000));
        assertFalse(actor.dead);
        assertEquals(1, actors.size());
    }

    @Test
    void movedHereActorClearsOnlyThroughOverload() {
        // The six-argument seam passes no moved set: a flagged
        // moved-in actor takes the full decision and respawns
        // in place (the origin-loop equivalent). The overload
        // with its frmr routes it to clear-only
        // (cellstore.cpp:1255-1277 @ f4bec41) -- even flagged.
        NpcMannequin.NpcActor own = npcActor(ActorRespawnRules.NPC_RESPAWN, 1);
        own.cellRef.frmr = 7;
        List<NpcMannequin.NpcActor> ownList = new ArrayList<>(List.of(own));
        assertEquals(1, run(ownList, DUE_HOUR, DUE_DAY));
        assertFalse(own.dead);
        assertFalse(own.cellRef.deleted);

        NpcMannequin.NpcActor moved = npcActor(ActorRespawnRules.NPC_RESPAWN, 1);
        moved.cellRef.frmr = 7;
        List<NpcMannequin.NpcActor> movedList = new ArrayList<>(List.of(moved));
        assertEquals(1, CellSceneBuilder.runActorRespawnPassOver(
            movedList, DUE_HOUR, DUE_DAY, 72f, 72f, ref -> DEATH, Set.of(7), null));
        assertTrue(moved.dead);
        assertTrue(moved.cellRef.deleted);
        assertTrue(movedList.isEmpty());

        // Undue moved corpses stay; a null set reads as the
        // six-argument form (full decision, respawn in place).
        NpcMannequin.NpcActor undue = npcActor(0, 1);
        undue.cellRef.frmr = 7;
        List<NpcMannequin.NpcActor> undueList = new ArrayList<>(List.of(undue));
        assertEquals(0, CellSceneBuilder.runActorRespawnPassOver(
            undueList, 6.5f, DUE_DAY, 72f, 72f, ref -> DEATH, Set.of(7), null));
        assertEquals(1, undueList.size());
        NpcMannequin.NpcActor nullSet = npcActor(ActorRespawnRules.NPC_RESPAWN, 1);
        nullSet.cellRef.frmr = 7;
        List<NpcMannequin.NpcActor> nullList = new ArrayList<>(List.of(nullSet));
        assertEquals(1, CellSceneBuilder.runActorRespawnPassOver(
            nullList, DUE_HOUR, DUE_DAY, 72f, 72f, ref -> DEATH, null, null));
        assertFalse(nullSet.dead);
    }

    @Test
    void respawnResetRebasesStatsLapsesEffectsAndFiresHook() {
        // Upstream drops custom data on respawn
        // (creature.cpp:864-866 / npc.cpp:1365-1367 @ f4bec41):
        // Java stats pools re-base from the record, live
        // effects lapse, and the reset hook fires once with the
        // ref. Undue: nothing touched, hook silent.
        NpcMannequin.NpcActor actor = npcActor(ActorRespawnRules.NPC_RESPAWN, 1);
        actor.npcRecord.attributes[0] = 50;
        actor.npcRecord.skills[3] = 40;
        actor.stats.attributes[0].setBase(50);
        actor.stats.attributes[0].damage(20f);
        actor.stats.attributes[0].setModifier(5f);
        actor.stats.skills[3].setBase(40);
        actor.stats.skills[3].setProgress(0.5f);
        actor.effects.add(new EffectInstance());
        List<CellRef> hooked = new ArrayList<>();
        List<NpcMannequin.NpcActor> actors = new ArrayList<>(List.of(actor));

        assertEquals(0, CellSceneBuilder.runActorRespawnPassOver(
            actors, 6.5f, DUE_DAY, 72f, 72f, ref -> DEATH, null, hooked::add));
        assertEquals(35f, actor.stats.attributes[0].getModified(), 0f);
        assertEquals(1, actor.effects.size());
        assertTrue(hooked.isEmpty());

        assertEquals(1, CellSceneBuilder.runActorRespawnPassOver(
            actors, DUE_HOUR, DUE_DAY, 72f, 72f, ref -> DEATH, null, hooked::add));
        assertFalse(actor.dead);
        assertEquals(50f, actor.stats.attributes[0].getModified(), 0f);
        assertEquals(0f, actor.stats.attributes[0].getDamage(), 0f);
        assertEquals(0f, actor.stats.attributes[0].getModifier(), 0f);
        assertEquals(40f, actor.stats.skills[3].getModified(), 0f);
        assertEquals(0f, actor.stats.skills[3].getProgress(), 0f);
        assertTrue(actor.effects.isEmpty());
        assertEquals(List.of(actor.cellRef), hooked);

        // A throwing hook is contained: the respawn still lands.
        NpcMannequin.NpcActor throwing = npcActor(ActorRespawnRules.NPC_RESPAWN, 1);
        List<NpcMannequin.NpcActor> throwingList = new ArrayList<>(List.of(throwing));
        assertEquals(1, CellSceneBuilder.runActorRespawnPassOver(
            throwingList, DUE_HOUR, DUE_DAY, 72f, 72f, ref -> DEATH, null,
            ref -> {
                throw new RuntimeException("hook boom");
            }));
        assertFalse(throwing.dead);
    }

    private static int run9(List<NpcMannequin.NpcActor> actors, float nowHour, int nowDay,
                            EsmFile.LoadedCell cell, Random rng) {
        return CellSceneBuilder.runActorRespawnPassOver(actors, nowHour, nowDay, 72f, 72f,
            ref -> DEATH, null, null, cell, rng);
    }

    @Test
    void respawnResetsPoseAndWanderToRecordOrigin() {
        // Slice B completion: upstream moves/rotates the respawned
        // actor back to its CellRef placement (creature.cpp:868-872
        // / npc.cpp:1369-1373 @ f4bec41) and drops custom data,
        // AI packages included. Java origin is the never-mutated
        // startPos/startRot; the runtime package stack re-copies
        // from the record with its timer re-armed. Undue: the
        // drifted pose and stack stay untouched.
        NpcMannequin.NpcActor actor = npcActor(ActorRespawnRules.NPC_RESPAWN, 1);
        actor.cellRef.startPos[0] = 100f;
        actor.cellRef.startPos[1] = 200f;
        actor.cellRef.startPos[2] = 300f;
        actor.cellRef.startRot[2] = 1.25f;
        actor.cellRef.pos[0] = 999f;
        actor.cellRef.pos[1] = 888f;
        actor.cellRef.pos[2] = 777f;
        actor.cellRef.rot[2] = 9f;
        actor.tesPos[0] = -50f;
        actor.tesPos[1] = -60f;
        actor.tesPos[2] = -70f;
        actor.spawnX = -50f;
        actor.spawnY = -60f;
        actor.spawnZ = -70f;
        actor.yaw = 3f;
        actor.walking = true;
        actor.moving = true;
        actor.travelWalk = true;
        actor.waypoints.add(new float[] {1f, 2f, 3f});
        actor.hoursLeft = 99f;
        actor.wanderDistance = 7;
        AiPackage recordWander = new AiPackage();
        recordWander.kind = AiPackage.Kind.WANDER;
        recordWander.distance = 256;
        recordWander.duration = 4;
        actor.npcRecord.packages.add(recordWander);
        AiPackage runtimeTravel = new AiPackage();
        runtimeTravel.kind = AiPackage.Kind.TRAVEL;
        actor.packages.add(runtimeTravel);
        List<NpcMannequin.NpcActor> actors = new ArrayList<>(List.of(actor));

        assertEquals(0, run9(actors, 6.5f, DUE_DAY, null, null));
        assertEquals(-50f, actor.tesPos[0], 0f);
        assertEquals(1, actor.packages.size());

        assertEquals(1, run9(actors, DUE_HOUR, DUE_DAY, null, null));
        assertFalse(actor.dead);
        assertEquals(100f, actor.tesPos[0], 0f);
        assertEquals(200f, actor.tesPos[1], 0f);
        assertEquals(300f, actor.tesPos[2], 0f);
        assertEquals(100f, actor.spawnX, 0f);
        assertEquals(200f, actor.spawnY, 0f);
        assertEquals(300f, actor.spawnZ, 0f);
        assertEquals(1.25f, actor.yaw, 0f);
        assertEquals(100f, actor.cellRef.pos[0], 0f);
        assertEquals(1.25f, actor.cellRef.rot[2], 0f);
        assertEquals(100f, actor.placed.local.val[12], 0f);
        assertEquals(200f, actor.placed.local.val[13], 0f);
        assertEquals(300f, actor.placed.local.val[14], 0f);
        assertFalse(actor.walking);
        assertFalse(actor.moving);
        assertFalse(actor.travelWalk);
        assertTrue(actor.waypoints.isEmpty());
        assertEquals(1, actor.packages.size());
        assertEquals(AiPackage.Kind.WANDER, actor.packages.get(0).kind);
        assertEquals(256, actor.wanderDistance);
        assertEquals(4f, actor.hoursLeft, 0f);
    }

    private static EsmObject object(String id, String rec, int weaponType) {
        EsmObject obj = new EsmObject();
        obj.id = id;
        obj.rec = rec;
        obj.weaponType = weaponType;
        return obj;
    }

    @Test
    void respawnReseedsNpcInventoryFromTemplate() {
        // Slice B completion: upstream discards the custom-data
        // inventory store on respawn (creature.cpp:866 /
        // npc.cpp:1367 @ f4bec41) and the template re-fills on
        // next access. Java: the nine-argument core re-seeds via
        // NpcMannequin.reseedActorStoreForRespawn when fed a cell;
        // the cell-less forms leave the drained store drained.
        // Undue: nothing re-seeds.
        EsmObject sword = object("iron_sword", "WEAP", 1);
        EsmObject bread = object("bread", "INGR", -1);
        EsmFile.LoadedCell cell = new EsmFile.LoadedCell();
        Map<String, EsmObject> objects = new HashMap<>();
        objects.put("iron_sword", sword);
        objects.put("bread", bread);
        cell.objects = objects;

        NpcMannequin.NpcActor actor = npcActor(ActorRespawnRules.NPC_RESPAWN, 1);
        actor.npcRecord.id = "guard";
        actor.npcRecord.inventory.add("iron_sword");
        actor.npcRecord.inventory.add("bread");
        actor.npcRecord.inventoryCounts.put("iron_sword", 1);
        actor.npcRecord.inventoryCounts.put("bread", 2);
        NpcMannequin.seedActorStore(actor.store,
            NpcMannequin.resolveInventory(actor.npcRecord, cell, new Random(1)),
            actor.npcRecord, cell);
        actor.storeSeeded = true;
        assertEquals(2, actor.store.remove("bread", 2));
        assertEquals(0, actor.store.count("bread"));
        List<NpcMannequin.NpcActor> actors = new ArrayList<>(List.of(actor));

        assertEquals(0, run9(actors, 6.5f, DUE_DAY, cell, new Random(7)));
        assertEquals(0, actor.store.count("bread"));

        assertEquals(1, run9(actors, DUE_HOUR, DUE_DAY, cell, new Random(7)));
        assertFalse(actor.dead);
        assertEquals(2, actor.store.count("bread"));
        assertEquals(1, actor.store.count("iron_sword"));
        assertTrue(actor.storeSeeded);
        assertEquals(2, actor.inventoryItems.size());
        assertTrue(actor.inventoryItems.contains(bread));
        assertNotNull(actor.weaponObj);
        assertEquals("iron_sword", actor.weaponObj.id);

        // Cell-less seam: pose resets but the drained store stays.
        NpcMannequin.NpcActor bare = npcActor(ActorRespawnRules.NPC_RESPAWN, 1);
        bare.npcRecord.id = "guard";
        bare.npcRecord.inventory.add("bread");
        bare.npcRecord.inventoryCounts.put("bread", 2);
        NpcMannequin.seedActorStore(bare.store,
            NpcMannequin.resolveInventory(bare.npcRecord, cell, new Random(1)),
            bare.npcRecord, cell);
        bare.storeSeeded = true;
        bare.store.remove("bread", 2);
        List<NpcMannequin.NpcActor> bareList = new ArrayList<>(List.of(bare));
        assertEquals(1, run(bareList, DUE_HOUR, DUE_DAY));
        assertFalse(bare.dead);
        assertEquals(0, bare.store.count("bread"));
    }

    @Test
    void creatureRespawnResetsPoseAndSkipsStoreReseed() {
        // Creature builds never seed a store (buildCreature), so
        // the re-seed is a guarded no-op for creatures even with a
        // cell fed; the pose reset still applies.
        EsmObject bread = object("bread", "INGR", -1);
        EsmFile.LoadedCell cell = new EsmFile.LoadedCell();
        cell.objects = Map.of("bread", bread);
        NpcMannequin.NpcActor actor = creatureActor(ActorRespawnRules.CREATURE_RESPAWN, 1);
        actor.cellRef.startPos[0] = 10f;
        actor.cellRef.startPos[1] = 20f;
        actor.cellRef.startPos[2] = 30f;
        actor.cellRef.startRot[2] = 0.5f;
        actor.tesPos[0] = -1f;
        actor.tesPos[1] = -2f;
        actor.tesPos[2] = -3f;
        actor.yaw = 2f;
        List<NpcMannequin.NpcActor> actors = new ArrayList<>(List.of(actor));

        assertEquals(1, run9(actors, DUE_HOUR, DUE_DAY, cell, new Random(3)));
        assertFalse(actor.dead);
        assertEquals(10f, actor.tesPos[0], 0f);
        assertEquals(20f, actor.tesPos[1], 0f);
        assertEquals(30f, actor.tesPos[2], 0f);
        assertEquals(0.5f, actor.yaw, 0f);
        assertFalse(actor.storeSeeded);
        assertEquals(0, actor.store.count("bread"));
    }
}

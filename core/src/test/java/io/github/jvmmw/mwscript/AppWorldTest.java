package io.github.jvmmw.mwscript;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jvmmw.actor.PlayerIdentity;
import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.EsmClass;
import io.github.jvmmw.esm.EsmCreature;
import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.esm.EsmNpc;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.EsmRace;
import io.github.jvmmw.esm.EsmScript;

/** AppWorld adapter checks (interpretercontext.cpp:253-438 @ f4bec41), fixtures from plain-field records. */
class AppWorldTest {

    private static CellRef ref(String refId) {
        CellRef ref = new CellRef();
        ref.refId = refId;
        return ref;
    }

    private static CellRef ref(String refId, String scriptId) {
        CellRef ref = ref(refId);
        ref.scriptId = scriptId;
        return ref;
    }

    /** Live cell sharing the EsmFile record maps, exactly as the loaders wire it. */
    private static EsmFile.LoadedCell cellOf(EsmFile esm) {
        EsmFile.LoadedCell cell = new EsmFile.LoadedCell();
        cell.objects = esm.objects;
        cell.npcs = esm.npcs;
        cell.creatures = esm.creatures;
        cell.races = esm.races;
        cell.classes = esm.classes;
        return cell;
    }

    private static void addScript(EsmFile esm, String id, String text) {
        EsmScript script = new EsmScript();
        script.id = id;
        script.text = text;
        esm.scripts.put(script.lowerId(), script);
    }

    private static MwScriptHost host(EsmFile esm, MwGlobalsStore globals, InterpreterContextImpl.World world) {
        return MwScriptHost.create(esm, globals, null, world, null, null, null);
    }

    @Test
    void resolveExplicitSkipsDeletedAndFarTileRefs() {
        EsmFile esm = new EsmFile();
        EsmFile.LoadedCell cell = cellOf(esm);
        CellRef deleted = ref("statue");
        deleted.deleted = true;
        CellRef far = ref("statue");
        CellRef near = ref("STATUE");
        cell.refs.add(deleted);
        cell.refs.add(far);
        cell.refs.add(near);
        EsmFile.GridTile farTile = new EsmFile.GridTile();
        farTile.far = true;
        farTile.refStart = 0;
        farTile.refs = 2;
        EsmFile.GridTile nearTile = new EsmFile.GridTile();
        nearTile.refStart = 2;
        nearTile.refs = 1;
        cell.tiles.add(farTile);
        cell.tiles.add(nearTile);
        AppWorld world = new AppWorld(() -> cell, new PlayerIdentity(), null);

        // Case-insensitive, first live match; active-only excludes the far tile (mask [f,t,t] minus deleted).
        assertSame(far, world.resolveExplicit("statue", false));
        assertSame(near, world.resolveExplicit("statue", true));
        assertNull(world.resolveExplicit("missing", false));
        assertEquals("statue", world.idOf(far));
        assertNull(world.idOf(new Object()));

        AppWorld noCell = new AppWorld(() -> null, null, null);
        assertNull(noCell.resolveExplicit("statue", false));
    }

    @Test
    void scriptOfPrefersRefThenRecordElseEmpty() {
        EsmFile esm = new EsmFile();
        EsmNpc npc = new EsmNpc();
        npc.id = "someone";
        npc.scriptId = "npcscript";
        esm.npcs.put("someone", npc);
        EsmObject obj = new EsmObject();
        obj.id = "chest";
        obj.scriptId = "objectscript";
        esm.objects.put("chest", obj);
        EsmCreature creature = new EsmCreature();
        creature.id = "rat";
        esm.creatures.put("rat", creature);
        AppWorld world = new AppWorld(() -> cellOf(esm), new PlayerIdentity(), null);

        assertEquals("refscript", world.scriptOf(ref("someone", "refscript")));
        assertEquals("npcscript", world.scriptOf(ref("SOMEONE")));
        assertEquals("objectscript", world.scriptOf(ref("chest")));
        assertEquals("", world.scriptOf(ref("rat")));
        assertEquals("", world.scriptOf(ref("unknown")));
        assertEquals("", world.scriptOf(null));
        assertEquals("", world.scriptOf(new Object()));
    }

    @Test
    void npcRaceClassAndActorNameUseDisplayNamesWithIdFallback() {
        EsmFile esm = new EsmFile();
        EsmRace race = new EsmRace();
        race.id = "Dark Elf";
        race.displayName = "Dunmer";
        esm.races.put("dark elf", race);
        EsmClass clazz = new EsmClass();
        clazz.id = "agent";
        clazz.displayName = "Agent";
        esm.classes.put("agent", clazz);
        EsmNpc npc = new EsmNpc();
        npc.id = "someone";
        npc.name = "Someone";
        npc.race = "Dark Elf";
        npc.classId = "agent";
        esm.npcs.put("someone", npc);
        EsmNpc plain = new EsmNpc();
        plain.id = "plain";
        plain.race = "nord";
        plain.classId = "warrior";
        esm.npcs.put("plain", plain);
        AppWorld world = new AppWorld(() -> cellOf(esm), new PlayerIdentity(), null);

        assertEquals("Dunmer", world.getNPCRace(ref("someone")));
        assertEquals("Agent", world.getNPCClass(ref("someone")));
        assertEquals("Someone", world.getActorName(ref("someone")));
        // No race/class records: the raw ids from the NPC record are the fallback.
        assertEquals("nord", world.getNPCRace(ref("plain")));
        assertEquals("warrior", world.getNPCClass(ref("plain")));
        assertNull(world.getNPCRace(ref("unknown")));
        assertNull(world.getNPCClass(null));
        assertNull(world.getActorName(new Object()));
    }

    @Test
    void pcIdentityComesFromPlayerIdentity() {
        EsmFile esm = new EsmFile();
        EsmRace race = new EsmRace();
        race.id = "Dark Elf";
        race.displayName = "Dunmer";
        esm.races.put("dark elf", race);
        PlayerIdentity player = new PlayerIdentity();
        player.name = "Nerevarine";
        player.raceId = "Dark Elf";
        EsmClass clazz = new EsmClass();
        clazz.id = "agent";
        clazz.displayName = "Agent";
        player.clazz = clazz;
        AppWorld world = new AppWorld(() -> cellOf(esm), player, null);

        assertEquals("Nerevarine", world.getPCName());
        assertEquals("Dunmer", world.getPCRace());
        assertEquals("Agent", world.getPCClass());
        assertEquals(0, world.getPCBounty());

        AppWorld noPlayer = new AppWorld(() -> null, null, null);
        assertNull(noPlayer.getPCName());
        assertNull(noPlayer.getPCRace());
        assertNull(noPlayer.getPCClass());
        assertNull(noPlayer.getCurrentCellName());
    }

    @Test
    void contextFallbacksYieldPercentNoneAndZero() {
        EsmFile esm = new EsmFile();
        addScript(esm, "framed", "Begin framed\nshort x\nEnd\n");
        EsmFile.LoadedCell cell = cellOf(esm);
        CellRef ref = ref("someone", "framed");
        cell.refs.add(ref);
        AppWorld world = new AppWorld(() -> cell, new PlayerIdentity(), null);
        MwScriptHost host = host(esm, new MwGlobalsStore(Map.of(), Map.of()), world);
        InterpreterContextImpl context = host.contextFor(host.localsForRef(ref), ref);

        // Unbacked faction/rank/binding/bounty surface through the context fallbacks.
        assertEquals("%", context.getNPCFaction());
        assertEquals("%", context.getNPCRank());
        assertEquals("%", context.getPCRank());
        assertEquals("%", context.getPCNextRank());
        assertEquals("None", context.getActionBinding("open"));
        assertEquals(0, context.getPCBounty());
    }

    @Test
    void memberLocalsThrowsUntilHostSlotFilledThenDelegates() {
        EsmFile esm = new EsmFile();
        addScript(esm, "framed", "Begin framed\nshort x\nEnd\n");
        EsmFile.LoadedCell cell = cellOf(esm);
        CellRef ref = ref("someone", "framed");
        cell.refs.add(ref);
        MwScriptHost[] slot = new MwScriptHost[1];
        AppWorld world = new AppWorld(() -> cell, new PlayerIdentity(), r -> {
            if (slot[0] == null) {
                throw new IllegalStateException("world not available in this context");
            }
            return slot[0].localsForRef(r);
        });
        IllegalStateException thrown =
            assertThrows(IllegalStateException.class, () -> world.memberLocals(ref));
        assertEquals("world not available in this context", thrown.getMessage());

        slot[0] = host(esm, new MwGlobalsStore(Map.of(), Map.of()), world);
        assertSame(slot[0].localsForRef(ref), world.memberLocals(ref));

        AppWorld noSupplier = new AppWorld(() -> cell, new PlayerIdentity(), null);
        assertThrows(IllegalStateException.class, () -> noSupplier.memberLocals(ref));
    }

    @Test
    void framedAndBodyOnlyRunThroughAppWorld() {
        EsmFile esm = new EsmFile();
        addScript(esm, "framed", "Begin framed\nshort x\nset x to 5\nEnd\n");
        addScript(esm, "bodyonly", "short x\nset x to 6\n");
        EsmFile.LoadedCell cell = cellOf(esm);
        CellRef framedRef = ref("framedref", "framed");
        CellRef bodyRef = ref("bodyref", "bodyonly");
        cell.refs.add(framedRef);
        cell.refs.add(bodyRef);
        MwScriptHost[] slot = new MwScriptHost[1];
        AppWorld world = new AppWorld(() -> cell, new PlayerIdentity(), r -> slot[0].localsForRef(r));
        MwScriptHost host = host(esm, new MwGlobalsStore(Map.of(), Map.of()), world);
        slot[0] = host;

        Locals framedLocals = host.localsForRef(framedRef);
        assertTrue(host.manager().run("framed", host.contextFor(framedLocals, framedRef)));
        assertEquals(5, framedLocals.mShorts[0]);

        Locals bodyLocals = host.localsForRef(bodyRef);
        assertTrue(host.manager().run("bodyonly", host.contextFor(bodyLocals, bodyRef)));
        assertEquals(6, bodyLocals.mShorts[0]);
        assertSame(framedRef, world.resolveExplicit("FRAMEDREF", false));
        assertEquals("framed", world.scriptOf(framedRef));
    }

    @Test
    void globalScriptIncrementsGlobalSeededFromCellGlobals() {
        // Seed counter = 41 ('l') from the cell globals; main runs counter + 1 -> 42.
        EsmFile esm = new EsmFile();
        addScript(esm, "main", "Begin main\nset counter to counter + 1\nEnd\n");
        EsmFile.LoadedCell cell = cellOf(esm);
        cell.globals = Map.of("counter", 41.0f);
        AppWorld world = new AppWorld(() -> cell, new PlayerIdentity(), null);
        MwGlobalsStore globals = new MwGlobalsStore(new HashMap<>(cell.globals), Map.of("counter", 'l'));
        MwScriptHost host = host(esm, globals, world);

        host.manager().getGlobalScripts().addStartup();
        host.manager().runGlobalScripts();
        assertEquals(42, globals.getInt("counter"));
        assertEquals('l', globals.getGlobalType("counter"));
    }

    @Test
    void memberWriteThroughAppWorldDelegatesToOwnerLocals() {
        EsmFile esm = new EsmFile();
        addScript(esm, "ownerscript", "Begin ownerscript\nlong score\nEnd\n");
        addScript(esm, "writer", "Begin writer\nset someone.score to 7\nEnd\n");
        addScript(esm, "reader", "Begin reader\nlong seen\nset seen to someone.score\nEnd\n");
        // The explicit id must be an ESM record id for the compiler's isId check;
        // AppWorld resolves it against the live cell at compile and run time.
        EsmNpc someone = new EsmNpc();
        someone.id = "someone";
        esm.npcs.put("someone", someone);
        EsmFile.LoadedCell cell = cellOf(esm);
        CellRef ownerRef = ref("someone", "ownerscript");
        CellRef writerRef = ref("writerref", "writer");
        CellRef readerRef = ref("readerref", "reader");
        cell.refs.add(ownerRef);
        cell.refs.add(writerRef);
        cell.refs.add(readerRef);
        MwScriptHost[] slot = new MwScriptHost[1];
        AppWorld world = new AppWorld(() -> cell, new PlayerIdentity(), r -> slot[0].localsForRef(r));
        MwScriptHost host = host(esm, new MwGlobalsStore(Map.of(), Map.of()), world);
        slot[0] = host;

        // Member syntax is the dot (S_member); the store lands in the owner locals.
        assertTrue(host.manager().run("writer", host.contextFor(host.localsForRef(writerRef), writerRef)));
        assertEquals(7, host.localsForRef(ownerRef).mLongs[0]);

        Locals readerLocals = host.localsForRef(readerRef);
        assertTrue(host.manager().run("reader", host.contextFor(readerLocals, readerRef)));
        assertEquals(7, readerLocals.mLongs[0]);
    }
}

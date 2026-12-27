package io.github.jvmmw.luasvc;

import io.github.jvmmw.actor.Spells;
import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.EsmCreature;
import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.esm.EsmNpc;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.EsmPathgrid;
import io.github.jvmmw.esm.EsmSpell;
import io.github.jvmmw.lua.CellBindings;
import io.github.jvmmw.lua.CoreBindings;
import io.github.jvmmw.lua.MagicBindings;
import io.github.jvmmw.lua.WorldBindings;
import io.github.jvmmw.render.ClearCycle;
import io.github.jvmmw.settings.SettingsCatalog;
import io.github.jvmmw.settings.SettingsStore;
import io.github.jvmmw.world.DateTimeManager;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Adapter seams over fixture ESM/cell/spell state (headless). */
class LuaServiceAdaptersTest {

    @Test
    void coreSeamSuppliersAndGmstNil() {
        CoreBindings.CoreSeam seam = LuaServiceAdapters.coreSeam(null,
                () -> 12.5, () -> 3.25, () -> 2.0, () -> true, () -> 0.016,
                id -> "x".equals(id) ? 0.5 : null);
        assertEquals(12.5, seam.gameTime(), 0.0);
        assertEquals(3.25, seam.simulationTime(), 0.0);
        assertEquals(2.0, seam.simulationTimeScale(), 0.0);
        assertTrue(seam.worldPaused());
        assertEquals(0.016, seam.realFrameDuration(), 0.0);
        assertEquals(0.5, seam.gmst("x"));
        // No GMST store exists yet: a miss stays nil (corebindings.cpp:125-145).
        assertNull(seam.gmst("missing"));
        // Difficulty is parent-composed via withSettingsStore; adapter default is 0.
        assertEquals(0, seam.gameDifficulty());
    }

    @Test
    void coreSeamSetterOverloadAppliesFiniteOnly() {
        double[] clock = {3.25};
        CoreBindings.CoreSeam seam = LuaServiceAdapters.coreSeam(null,
                null, () -> clock[0], t -> clock[0] = t, null, null, null, null);
        seam.setSimulationTime(44.5);
        // Setter wrote the backing clock the getter supplier reads.
        assertEquals(44.5, seam.simulationTime(), 0.0);
        // Non-finite restores are dropped (fail-open).
        seam.setSimulationTime(Double.NaN);
        seam.setSimulationTime(Double.POSITIVE_INFINITY);
        assertEquals(44.5, seam.simulationTime(), 0.0);
        // The pre-existing 7-arg factory stays getter-only: no-op setter.
        CoreBindings.CoreSeam legacy = LuaServiceAdapters.coreSeam(null,
                null, () -> clock[0], null, null, null, null);
        legacy.setSimulationTime(1.0);
        assertEquals(44.5, legacy.simulationTime(), 0.0);
    }

    @Test
    void coreSeamNullSuppliersFallBackToDefaults() {
        CoreBindings.CoreSeam seam = LuaServiceAdapters.coreSeam(null, null, null, null, null, null, null);
        assertEquals(0.0, seam.gameTime(), 0.0);
        assertEquals(0.0, seam.simulationTime(), 0.0);
        assertEquals(1.0, seam.simulationTimeScale(), 0.0);
        assertFalse(seam.worldPaused());
        assertEquals(0.0, seam.realFrameDuration(), 0.0);
        assertNull(seam.gmst("anything"));
    }

    private static EsmFile fixtureEsm() {
        EsmFile esm = new EsmFile();
        esm.npcs.put("guard1", new EsmNpc());
        esm.creatures.put("rat1", new EsmCreature());
        EsmObject statue = new EsmObject();
        statue.id = "statue1";
        statue.rec = "STAT";
        esm.objects.put("statue1", statue);
        EsmSpell fireball = new EsmSpell();
        fireball.id = "fireball";
        fireball.name = "Fireball";
        fireball.type = EsmSpell.TYPE_SPELL;
        fireball.storedCost = 42;
        fireball.effects.add(new EsmEffect(14, -1, -1, 2, 0, 0, 5, 10));
        esm.spells.put("fireball", fireball);
        return esm;
    }

    private static CellRef ref(String id) {
        CellRef ref = new CellRef();
        ref.refId = id;
        return ref;
    }

    @Test
    void cellWaterLevelMinusOneIsNullAndFieldsMirror() {
        EsmFile.LoadedCell cell = new EsmFile.LoadedCell();
        cell.name = "Seyda Neen";
        cell.interior = false;
        cell.gridX = 2;
        cell.gridY = -3;
        cell.waterLevel = -1f;
        cell.hasWater = true;
        LuaHandleRegistry handles = new LuaHandleRegistry();
        CellBindings.Callbacks cb = LuaServiceAdapters.cellCallbacks(() -> cell, handles, fixtureEsm());
        long handle = handles.registerLoadedCell(cell);
        assertEquals("Seyda Neen", cb.name(handle));
        assertEquals("Seyda Neen", cb.displayName(handle));
        assertEquals(2, cb.gridX(handle));
        assertEquals(-3, cb.gridY(handle));
        assertTrue(cb.isExterior(handle));
        assertTrue(cb.hasWater(handle));
        // waterLevel -1 means the record carries none: nil upstream.
        assertNull(cb.waterLevel(handle));
        cell.waterLevel = 128.5f;
        assertEquals(128.5, cb.waterLevel(handle), 0.0);
        // Unknown handle: empty defaults, never throws.
        assertEquals("", cb.name(999));
        assertEquals(0, cb.gridX(999));
    }

    @Test
    void cellPathGridOffsetsExteriorTileOrigins() {
        EsmFile.LoadedCell cell = new EsmFile.LoadedCell();
        cell.interior = false;
        EsmFile.GridTile tile = new EsmFile.GridTile();
        tile.gridX = 2;
        tile.gridY = 3;
        tile.pathgrid = new EsmPathgrid();
        EsmPathgrid.Point a = new EsmPathgrid.Point();
        a.x = 100;
        a.y = 200;
        a.z = 30;
        a.autogenerated = 0;
        EsmPathgrid.Point b = new EsmPathgrid.Point();
        b.x = 400;
        b.y = 500;
        b.z = 60;
        b.autogenerated = 1;
        tile.pathgrid.points.add(a);
        tile.pathgrid.points.add(b);
        EsmPathgrid.Edge edge = new EsmPathgrid.Edge();
        edge.v0 = 0;
        edge.v1 = 1;
        tile.pathgrid.edges.add(edge);
        cell.tiles.add(tile);
        LuaHandleRegistry handles = new LuaHandleRegistry();
        CellBindings.Callbacks cb = LuaServiceAdapters.cellCallbacks(() -> cell, handles, fixtureEsm());
        long handle = handles.registerLoadedCell(cell);
        CellBindings.PathGrid grid = cb.pathGrid(handle);
        assertEquals(2, grid.points.size());
        // Origin rule (PathgridDebug): x = 2*8192 + 100, y = 3*8192 + 200.
        assertEquals(16484.0, grid.points.get(0).relativePosition[0], 0.0);
        assertEquals(24776.0, grid.points.get(0).relativePosition[1], 0.0);
        assertEquals(30.0, grid.points.get(0).relativePosition[2], 0.0);
        assertTrue(grid.points.get(0).autoGenerated);
        assertFalse(grid.points.get(1).autoGenerated);
        assertEquals(1, grid.edges.size());
        assertEquals(0, grid.edges.get(0)[0]);
        assertEquals(1, grid.edges.get(0)[1]);
    }

    @Test
    void cellGetAllFiltersByTypeAndSkipsDeleted() {
        EsmFile esm = fixtureEsm();
        EsmFile.LoadedCell cell = new EsmFile.LoadedCell();
        cell.interior = true;
        cell.refs.add(ref("guard1"));
        cell.refs.add(ref("rat1"));
        cell.refs.add(ref("statue1"));
        CellRef deleted = ref("guard1");
        deleted.deleted = true;
        cell.refs.add(deleted);
        LuaHandleRegistry handles = new LuaHandleRegistry();
        CellBindings.Callbacks cb = LuaServiceAdapters.cellCallbacks(() -> cell, handles, esm);
        long handle = handles.registerLoadedCell(cell);
        List<Map<String, Object>> all = cb.getAll(handle, null);
        assertEquals(3, all.size());
        assertEquals("NPC", all.get(0).get("type"));
        assertEquals("Creature", all.get(1).get("type"));
        assertEquals("Static", all.get(2).get("type"));
        List<Map<String, Object>> npcs = cb.getAll(handle, "NPC");
        assertEquals(1, npcs.size());
        assertEquals("guard1", npcs.get(0).get("recordId"));
        assertTrue(((Number) npcs.get(0).get("handle")).longValue() > 1);
        assertTrue(cb.knownType("NPC"));
        assertFalse(cb.knownType("NoSuchType"));
    }

    @Test
    void magicRecordsAndSpellOpsDelegateToSpells() {
        EsmFile esm = fixtureEsm();
        Spells spells = new Spells();
        MagicBindings.Callbacks cb = LuaServiceAdapters.magicCallbacks(esm, handle -> spells);
        Map<String, Object> record = cb.spellRecord("Fireball");
        assertEquals("fireball", record.get("id"));
        assertEquals(42, record.get("cost"));
        assertNull(cb.spellRecord("nosuch"));
        assertEquals(EsmSpell.TYPE_SPELL, cb.spellType("fireball"));
        assertEquals(0, cb.spellType("nosuch"));
        assertEquals(143, cb.effectTypes().size());
        assertEquals("WaterBreathing", cb.effectTypes().get(0)[0]);

        cb.spellsAdd(7, "fireball");
        assertTrue(spells.hasSpell("fireball"));
        assertEquals(1, cb.actorSpells(7).size());
        cb.setSelectedSpell(7, "fireball");
        assertEquals("fireball", cb.selectedSpell(7).get("id"));
        // Removing the selected spell clears the selection (Spells.remove).
        cb.spellsRemove(7, "fireball");
        assertFalse(spells.hasSpell("fireball"));
        assertNull(cb.selectedSpell(7));
        cb.spellsAdd(7, "fireball");
        cb.spellsClear(7);
        assertEquals(0, cb.actorSpells(7).size());
    }

    @Test
    void magicNullSpellsOfKeepsDefaults() {
        MagicBindings.Callbacks cb = LuaServiceAdapters.magicCallbacks(fixtureEsm(), null);
        assertFalse(cb.isActor(1));
        assertTrue(cb.actorSpells(1).isEmpty());
        assertNull(cb.selectedSpell(1));
        cb.spellsAdd(1, "fireball"); // no-op, must not throw
    }

    @Test
    void worldAdvanceRoutesToCalendarElseClearCycle() {
        DateTimeManager calendar = new DateTimeManager();
        calendar.setup(13f, 42, 15, 0, 427, 30f);
        EsmFile.LoadedCell cell = new EsmFile.LoadedCell();
        cell.name = "Balmora";
        cell.interior = true;
        WorldBindings.Callbacks withCalendar =
                LuaServiceAdapters.worldCallbacks(new ClearCycle(), () -> cell, calendar);
        // 13 + 30 = 43h: 1 day, hour 19; daysPassed 42 + 1 = 43 (datetimemanager.cpp:146-160).
        withCalendar.advanceTime(30);
        assertEquals(19f, calendar.getGameHour(), 0.0f);
        assertEquals(43, calendar.getDaysPassed());

        ClearCycle cycle = new ClearCycle();
        WorldBindings.Callbacks withCycle =
                LuaServiceAdapters.worldCallbacks(cycle, () -> cell, null);
        withCycle.advanceTime(2.5);
        assertEquals(15.5f, cycle.hour, 0.0f);
        assertEquals(2.5f, cycle.hoursPassed, 0.0f);

        assertEquals("Balmora", withCycle.cellByName("balmora").get("name"));
        assertNull(withCycle.cellByName("Elsewhere"));
        assertEquals(1, withCycle.cells().size());
    }

    @Test
    void uiSeamBacksFontFromStoreAndDelegatesRest() {
        SettingsStore store = new SettingsStore(SettingsCatalog.slice1());
        boolean[] hud = { false };
        io.github.jvmmw.lua.UiBindings.UiSeam seam = LuaServiceAdapters.uiSeam(store,
                new io.github.jvmmw.lua.UiBindings.UiSeam() {
                    @Override
                    public boolean hudVisible() {
                        return hud[0];
                    }
                });
        // Catalog defaults: GUI/font size 16, GUI/menu transparency 0.84.
        assertEquals(16, seam.defaultFontSize());
        assertEquals(0.84, seam.menuTransparency(), 0.001);
        assertFalse(seam.hudVisible());
        io.github.jvmmw.lua.UiBindings.UiSeam bare = LuaServiceAdapters.uiSeam(null, null);
        assertEquals(16, bare.defaultFontSize());
        assertTrue(bare.hudVisible());
    }
}

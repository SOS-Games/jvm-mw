package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Multi-file merged load ({@code EsmFile.loadAll}): a synthetic master
 * plus override plugin in saved load order. Later records win by key
 * and DELE records erase; CELL identity/data come from the last file
 * defining the cell while refs union across files (moved refs
 * newer-wins); LAND winners supply extraction by grid with LTEX
 * resolved per owning file; MGEF indexes win per INDX with the array
 * grown past the vanilla table.
 */
class EfMergeLoadTest {
    private static void recHeader(ByteArrayOutputStream out, String name, int size) {
        byte[] n = name.getBytes(StandardCharsets.US_ASCII);
        out.write(n, 0, 4);
        byte[] h = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN).putInt(size).array();
        out.write(h, 0, h.length);
    }

    private static void sub(ByteArrayOutputStream out, String name, byte[] data) {
        byte[] n = name.getBytes(StandardCharsets.US_ASCII);
        out.write(n, 0, 4);
        byte[] h = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(data.length).array();
        out.write(h, 0, h.length);
        out.write(data, 0, data.length);
    }

    private static byte[] record(String name, byte[] subs) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        recHeader(out, name, subs.length);
        out.write(subs, 0, subs.length);
        return out.toByteArray();
    }

    private static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : parts) {
            out.write(part, 0, part.length);
        }
        return out.toByteArray();
    }

    private static byte[] str(String s) {
        return (s + "\0").getBytes(StandardCharsets.US_ASCII);
    }

    /** One content file: TES3 header record followed by the given records. */
    private static byte[] contentFile(byte[]... records) {
        byte[][] parts = new byte[records.length + 1][];
        parts[0] = record("TES3", new byte[0]);
        System.arraycopy(records, 0, parts, 1, records.length);
        return concat(parts);
    }

    private static byte[] statRecord(String id, String fnam) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", str(id));
        sub(subs, "FNAM", str(fnam));
        return record("STAT", subs.toByteArray());
    }

    private static byte[] npcRecord(String id, String fnam) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", str(id));
        sub(subs, "FNAM", str(fnam));
        return record("NPC_", subs.toByteArray());
    }

    private static byte[] spellRecord(String id, String fnam, int cost) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", str(id));
        sub(subs, "FNAM", str(fnam));
        sub(subs, "SPDT", ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(0, 0).putInt(4, cost).putInt(8, 0).array());
        return record("SPEL", subs.toByteArray());
    }

    private static byte[] gmstRecord(String name, float value) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", str(name));
        sub(subs, "FLTV", ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putFloat(0, value).array());
        return record("GMST", subs.toByteArray());
    }

    private static byte[] mgefRecord(int index, String name, float baseCost) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "INDX", ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(0, index).array());
        sub(subs, "NAME", str(name));
        sub(subs, "MEDT", ByteBuffer.allocate(36).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(0, 2).putFloat(4, baseCost).array());
        return record("MGEF", subs.toByteArray());
    }

    private static byte[] ltexRecord(int index, String texture) {
        return ltexRecordNamed("ltex_" + index, index, texture);
    }

    private static byte[] ltexRecordNamed(String name, int index, String texture) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", str(name));
        sub(subs, "INTV", ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(0, index).array());
        sub(subs, "DATA", str(texture));
        return record("LTEX", subs.toByteArray());
    }

    private static byte[] deleSubBytes() {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "DELE", new byte[4]);
        return subs.toByteArray();
    }

    private static byte[] deleRecord(String rec, byte[]... nameLikeSubs) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        for (byte[] part : nameLikeSubs) {
            subs.write(part, 0, part.length);
        }
        byte[] dele = deleSubBytes();
        subs.write(dele, 0, dele.length);
        return record(rec, subs.toByteArray());
    }

    private static byte[] nameSub(String subName, String value) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, subName, str(value));
        return subs.toByteArray();
    }

    private static void plainRef(ByteArrayOutputStream subs, int frmr, String refId, float x) {
        sub(subs, "FRMR", ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(0, frmr).array());
        sub(subs, "NAME", str(refId));
        ByteBuffer data = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN);
        data.putFloat(0, x);
        sub(subs, "DATA", data.array());
    }

    private static byte[] cellRecord(String name, int flags, int gridX, int gridY, byte[]... refs) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", str(name));
        sub(subs, "DATA", ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(0, flags).putInt(4, gridX).putInt(8, gridY).array());
        for (byte[] ref : refs) {
            subs.write(ref, 0, ref.length);
        }
        return record("CELL", subs.toByteArray());
    }

    /** MVRF pair: moved ref (raw FRMR incl. optional parent-file high byte) into {@code targetCell}. */
    private static byte[] movedRefBytes(int frmrRaw, String targetCell, String refId, float x) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "MVRF", ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(0, frmrRaw).array());
        sub(subs, "CNDT", str(targetCell));
        plainRef(subs, frmrRaw, refId, x);
        return subs.toByteArray();
    }

    private static byte[] refBytes(int frmr, String refId, float x) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        plainRef(subs, frmr, refId, x);
        return subs.toByteArray();
    }

    /** LAND with only an INTV grid (and a WNAM first byte when {@code wnamFirst} &gt;= 0). */
    private static byte[] landRecord(int gridX, int gridY, int wnamFirst) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "INTV", ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(0, gridX).putInt(4, gridY).array());
        if (wnamFirst >= 0) {
            byte[] wnam = new byte[LandRecord.NUM_WNAM];
            wnam[0] = (byte) wnamFirst;
            sub(subs, "WNAM", wnam);
        }
        return record("LAND", subs.toByteArray());
    }

    /** LAND with an INTV grid and a uniform VTEX index. */
    private static byte[] landVtexRecord(int gridX, int gridY, int vtex) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "INTV", ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(0, gridX).putInt(4, gridY).array());
        ByteBuffer vtexData = ByteBuffer.allocate(LandRecord.NUM_TEXTURES * 2).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < LandRecord.NUM_TEXTURES; i++) {
            vtexData.putShort(i * 2, (short) vtex);
        }
        sub(subs, "VTEX", vtexData.array());
        return record("LAND", subs.toByteArray());
    }

    private static byte[] masterFile() {
        return contentFile(
            statRecord("shared_stat", "Master Rock"),
            statRecord("master_only_stat", "Master Only"),
            npcRecord("shared_npc", "Master Npc"),
            spellRecord("shared_spell", "Master Spell", 10),
            gmstRecord("fMergeTest", 1.5f),
            mgefRecord(14, "FireDamage", 3.0f),
            ltexRecord(5, "master.dds"),
            cellRecord("Merge Cell", 1, 0, 0,
                refBytes(1, "master_ref_a", 0f), refBytes(2, "master_ref_b", 10f)),
            cellRecord("Master Only Cell", 1, 0, 0,
                refBytes(1, "only_ref_a", 0f), refBytes(2, "only_ref_b", 30f)),
            cellRecord("", 0, 0, 0, refBytes(1, "master_ext_ref", 0f)),
            landRecord(0, 0, -1));
    }

    private static byte[] pluginFile() {
        return contentFile(
            statRecord("shared_stat", "Override Rock"),
            npcRecord("shared_npc", "Override Npc"),
            spellRecord("shared_spell", "Override Spell", 77),
            gmstRecord("fMergeTest", 2.5f),
            mgefRecord(14, "FireDamage", 9.0f),
            mgefRecord(200, "ModEffect", 4.0f),
            ltexRecord(5, "plugin.dds"),
            // FRMR high byte 1 = master slot 0 (loadcell.cpp:19-37 @ f4bec41):
            // this ref overwrites the master's ref 1 in place.
            cellRecord("Merge Cell", 1, 0, 0, refBytes((1 << 24) | 1, "plugin_ref", 5f)),
            cellRecord("Plugin Only Cell", 1, 0, 0, refBytes(1, "plugin_only_ref", 0f)),
            cellRecord("", 0, 0, 0, refBytes(1, "plugin_ext_ref", 0f)),
            landRecord(0, 0, 42));
    }

    private static EsmFile merged() {
        return EsmFile.loadAll(List.of(new EsmReader(masterFile()), new EsmReader(pluginFile())));
    }

    @Test
    void laterFileWinsObjectsNpcsSpellsAndGmsts() {
        EsmFile file = merged();
        assertEquals("Override Rock", file.objects.get("shared_stat").name);
        assertEquals("Master Only", file.objects.get("master_only_stat").name);
        assertEquals("Override Npc", file.npcs.get("shared_npc").name);
        assertEquals("Override Spell", file.spells.get("shared_spell").name);
        assertEquals(77, file.spells.get("shared_spell").storedCost);
        assertEquals(2.5f, (Float) file.gmsts.get("fmergetest"), 0.0f);
        assertEquals("plugin.dds", file.landTextures.get(5));
    }

    @Test
    void interiorCellRefsUnionWithInPlaceReplace() {
        EsmFile file = merged();
        EsmFile.LoadedCell cell = file.loadInterior("Merge Cell");
        // Union across files: plugin frmr 1 replaces master frmr 1 in place;
        // master frmr 2 survives (upstream context merge, store.cpp:643-724).
        assertEquals(2, cell.refs.size());
        assertEquals("plugin_ref", cell.refs.get(0).refId);
        assertEquals(5.0f, cell.refs.get(0).pos[0], 0.0f);
        assertEquals("master_ref_b", cell.refs.get(1).refId);
        // Extraction shares the merged maps, so overrides ride along.
        assertEquals("Override Rock", cell.objects.get("shared_stat").name);
        assertEquals(2.5f, (Float) cell.gmsts.get("fmergetest"), 0.0f);
        // A second extraction does not re-append leased refs or lose union refs.
        EsmFile.LoadedCell again = file.loadInterior("Merge Cell");
        assertEquals(2, again.refs.size());
        assertEquals("plugin_ref", again.refs.get(0).refId);
    }

    @Test
    void exteriorCellRefsUnionAndLandLaterWins() {
        EsmFile file = merged();
        EsmFile.LoadedCell ext = file.loadExterior(0, 0, 0);
        assertEquals(2, ext.refs.size());
        assertEquals("master_ext_ref", ext.refs.get(0).refId);
        assertEquals("plugin_ext_ref", ext.refs.get(1).refId);
        assertNotNull(ext.land);
        assertEquals(42, ext.land.wnam[0]);
        assertEquals("plugin.dds", ext.landTextures.get(5));
    }

    @Test
    void magicEffectIndexGrowsAndLaterWins() {
        EsmFile file = merged();
        assertEquals(201, file.magicEffectsByIndex.length);
        EsmMagicEffect fire = file.magicEffectsByIndex[14];
        assertNotNull(fire);
        assertEquals(9.0f, fire.baseCost, 0.0f);
        assertEquals(0x1F0, fire.flags);
        EsmMagicEffect mod = file.magicEffectsByIndex[200];
        assertNotNull(mod);
        assertEquals("ModEffect", mod.id);
        assertEquals(0, mod.flags);
        assertEquals(mod, file.magicEffects.get("modeffect"));
    }

    @Test
    void interiorListingFromMergedSet() {
        EsmFile file = merged();
        List<EsmFile.InteriorSummary> list = file.listInteriors();
        assertEquals(List.of("Merge Cell", "Master Only Cell", "Plugin Only Cell"),
            list.stream().map(s -> s.name).toList());
        assertEquals(2, list.get(0).refs);
        assertEquals(2, list.get(1).refs);
        assertEquals(30.0f, list.get(1).span, 0.0f);
        assertEquals(1, list.get(2).refs);
    }

    @Test
    void loadAllPathsOpensEachFileInOrder(@TempDir Path dir) throws Exception {
        Path master = dir.resolve("merge_master.esm");
        Path plugin = dir.resolve("merge_plugin.esp");
        Files.write(master, masterFile());
        Files.write(plugin, pluginFile());
        EsmFile file = EsmFile.loadAllPaths(List.of(master, plugin));
        assertEquals("Override Rock", file.objects.get("shared_stat").name);
        assertEquals("plugin_ref", file.loadInterior("Merge Cell").refs.get(0).refId);
        assertEquals(2, file.loadInterior("Merge Cell").refs.size());
    }

    @Test
    void loadAllPathsNamesBadPluginFile(@TempDir Path dir) throws Exception {
        Path master = dir.resolve("merge_master.esm");
        Path broken = dir.resolve("broken_plugin.esp");
        Files.write(master, masterFile());
        // STAT whose NAME subrecord header claims 100 bytes over a 2-byte tail.
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        subs.write("NAME".getBytes(StandardCharsets.US_ASCII));
        subs.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(100).array());
        subs.write(new byte[] {'x', 0});
        Files.write(broken, contentFile(record("STAT", subs.toByteArray())));
        IllegalStateException ex = assertThrows(IllegalStateException.class,
            () -> EsmFile.loadAllPaths(List.of(master, broken)));
        assertTrue(ex.getMessage().contains("broken_plugin.esp"), ex.getMessage());
    }

    @Test
    void movedRefNewerWinsAndOriginExcludesIt() {
        byte[] master = contentFile(
            cellRecord("Move Cell", 1, 0, 0, refBytes(1, "stay_ref", 0f)),
            cellRecord("", 0, 0, 0, movedRefBytes(7, "Move Cell", "leased_v1", 1f)));
        // Plugin MVRF high byte 1 = parent slot 1 (the master above): same adjusted ref.
        byte[] plugin = contentFile(
            cellRecord("", 0, 0, 0, movedRefBytes((1 << 24) | 7, "Move Cell", "leased_v2", 2f)));
        EsmFile file = EsmFile.loadAll(List.of(new EsmReader(master), new EsmReader(plugin)));
        EsmFile.LoadedCell target = file.loadInterior("Move Cell");
        assertEquals(2, target.refs.size());
        assertEquals("stay_ref", target.refs.get(0).refId);
        assertEquals("leased_v2", target.refs.get(1).refId);
        assertEquals(2.0f, target.refs.get(1).pos[0], 0.0f);
        // Origin cell never lists the moved ref (leased exactly once, in target).
        assertEquals(0, file.loadExterior(0, 0, 0).refs.size());
    }

    @Test
    void movedRefTargetChangeWipesOldLease() {
        byte[] master = contentFile(
            cellRecord("Move Cell", 1, 0, 0),
            cellRecord("Other Cell", 1, 0, 0),
            cellRecord("", 0, 0, 0, movedRefBytes(7, "Move Cell", "leased_v1", 1f)));
        byte[] plugin = contentFile(
            cellRecord("", 0, 0, 0, movedRefBytes((1 << 24) | 7, "Other Cell", "leased_v2", 2f)));
        EsmFile file = EsmFile.loadAll(List.of(new EsmReader(master), new EsmReader(plugin)));
        assertEquals(0, file.loadInterior("Move Cell").refs.size());
        EsmFile.LoadedCell other = file.loadInterior("Other Cell");
        assertEquals(1, other.refs.size());
        assertEquals("leased_v2", other.refs.get(0).refId);
    }

    @Test
    void deleErasesEarlierRecords() {
        byte[] master = contentFile(
            statRecord("keep_stat", "Keep"),
            statRecord("shared_stat", "Master Rock"),
            npcRecord("shared_npc", "Master Npc"),
            spellRecord("shared_spell", "Master Spell", 10),
            gmstRecord("fMergeTest", 1.5f),
            mgefRecord(14, "FireDamage", 3.0f),
            cellRecord("Merge Cell", 1, 0, 0, refBytes(1, "master_ref", 0f)));
        byte[] plugin = contentFile(
            deleRecord("STAT", nameSub("NAME", "shared_stat")),
            deleRecord("NPC_", nameSub("NAME", "shared_npc")),
            deleRecord("SPEL", nameSub("NAME", "shared_spell")),
            deleRecord("GMST", nameSub("NAME", "fMergeTest")),
            deleRecord("MGEF", mgefIndexNameSubs(14, "FireDamage")),
            deleRecord("CELL", nameSub("NAME", "Merge Cell"),
                cellDataSubs(1, 0, 0)));
        EsmFile file = EsmFile.loadAll(List.of(new EsmReader(master), new EsmReader(plugin)));
        assertTrue(file.objects.containsKey("keep_stat"));
        assertNull(file.objects.get("shared_stat"));
        assertNull(file.npcs.get("shared_npc"));
        assertNull(file.spells.get("shared_spell"));
        assertNull(file.gmsts.get("fmergetest"));
        assertNull(file.magicEffects.get("firedamage"));
        assertNull(file.magicEffectsByIndex[14]);
        assertThrows(IllegalStateException.class, () -> file.loadInterior("Merge Cell"));
    }

    private static byte[] ltexNameIndexSubs(String name, int index) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", str(name));
        sub(subs, "INTV", ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(0, index).array());
        return subs.toByteArray();
    }

    private static byte[] mgefIndexNameSubs(int index, String name) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "INDX", ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(0, index).array());
        sub(subs, "NAME", str(name));
        return subs.toByteArray();
    }

    private static byte[] cellDataSubs(int flags, int gridX, int gridY) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "DATA", ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(0, flags).putInt(4, gridX).putInt(8, gridY).array());
        return subs.toByteArray();
    }

    @Test
    void deleInBaseFileStoresNothing() {
        byte[] base = contentFile(
            deleRecord("STAT", nameSub("NAME", "gone_stat")),
            statRecord("live_stat", "Live"));
        EsmFile file = EsmFile.loadAll(List.of(new EsmReader(base)));
        assertNull(file.objects.get("gone_stat"));
        assertEquals("Live", file.objects.get("live_stat").name);
    }

    @Test
    void ltexResolvesPerOwningFile() {
        byte[] master = contentFile(
            ltexRecordNamed("ltex_a", 5, "master.dds"),
            landVtexRecord(0, 0, 5),
            cellRecord("", 0, 0, 0));
        byte[] plugin = contentFile(
            ltexRecordNamed("ltex_b", 5, "plugin.dds"),
            landVtexRecord(1, 0, 5),
            cellRecord("", 0, 1, 0));
        EsmFile file = EsmFile.loadAll(List.of(new EsmReader(master), new EsmReader(plugin)));
        assertEquals("master.dds", file.landTexturesForFile(0).get(5));
        assertEquals("plugin.dds", file.landTexturesForFile(1).get(5));
        // Flat compatibility map stays later-wins by index.
        assertEquals("plugin.dds", file.landTextures.get(5));
        EsmFile.LoadedCell ext = file.loadExterior(0, 0, 0);
        EsmFile.GridTile centerTile = ext.tiles.stream()
            .filter(t -> t.gridX == 0 && t.gridY == 0).findFirst().orElseThrow();
        EsmFile.GridTile eastTile = ext.tiles.stream()
            .filter(t -> t.gridX == 1 && t.gridY == 0).findFirst().orElseThrow();
        assertEquals("master.dds", centerTile.landTextures.get(5));
        assertEquals("plugin.dds", eastTile.landTextures.get(5));
    }

    @Test
    void ltexPathLaterWinsByName() {
        byte[] master = contentFile(ltexRecordNamed("ltex_a", 5, "a.dds"));
        byte[] plugin = contentFile(ltexRecordNamed("ltex_a", 5, "b.dds"));
        EsmFile file = EsmFile.loadAll(List.of(new EsmReader(master), new EsmReader(plugin)));
        // Upstream mStatic is keyed by LTEX NAME: file 0's index now yields file 1's path.
        assertEquals("b.dds", file.landTexturesForFile(0).get(5));
        assertEquals("b.dds", file.landTextures.get(5));
    }

    @Test
    void ltexDeleErasesFlatMapByIndexOnly() {
        byte[] master = contentFile(
            ltexRecord(0, "tex0.dds"),
            ltexRecord(1, "tex1.dds"),
            ltexRecord(2, "tex2.dds"));
        byte[] plugin = contentFile(
            deleRecord("LTEX", ltexNameIndexSubs("ltex_1", 1)));
        EsmFile file = EsmFile.loadAll(List.of(new EsmReader(master), new EsmReader(plugin)));
        // Flat compat map: DELE erases exactly index 1; 0 and 2 survive.
        assertEquals(2, file.landTextures.size());
        assertEquals("tex0.dds", file.landTextures.get(0));
        assertNull(file.landTextures.get(1));
        assertEquals("tex2.dds", file.landTextures.get(2));
        // Per-file view agrees: the deleted id no longer resolves.
        assertNull(file.landTexturesForFile(0).get(1));
        assertEquals("tex0.dds", file.landTexturesForFile(0).get(0));
    }

    @Test
    void ltexOverwriteReplacesFlatTextureByIndex() {
        byte[] master = contentFile(
            ltexRecord(0, "tex0.dds"),
            ltexRecord(1, "tex1.dds"),
            ltexRecord(2, "tex2.dds"));
        byte[] plugin = contentFile(ltexRecord(1, "tex1_new.dds"));
        EsmFile file = EsmFile.loadAll(List.of(new EsmReader(master), new EsmReader(plugin)));
        assertEquals(3, file.landTextures.size());
        assertEquals("tex0.dds", file.landTextures.get(0));
        assertEquals("tex1_new.dds", file.landTextures.get(1));
        assertEquals("tex2.dds", file.landTextures.get(2));
    }
}

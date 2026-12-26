package io.github.jvmmw.debug;

import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.esm.EsmReader;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ProbeContent} merged seam: with a synthetic master plus
 * override plugin bound, probes see later-wins records, plugin DELE
 * erasure, and unioned CELL refs; unbound, no merged file is reported
 * (the single-base-file fallback needs real testdata, so it stays
 * unexercised here). Byte builders mirror EfMergeLoadTest.
 */
class ProbeContentTest {

    @AfterEach
    void reset() {
        ProbeContent.clear();
    }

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

    private static byte[] spellRecord(String id, String fnam, int cost) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", str(id));
        sub(subs, "FNAM", str(fnam));
        sub(subs, "SPDT", ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(0, 0).putInt(4, cost).putInt(8, 0).array());
        return record("SPEL", subs.toByteArray());
    }

    private static byte[] nameSub(String subName, String value) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, subName, str(value));
        return subs.toByteArray();
    }

    private static byte[] deleRecord(String rec, byte[]... nameLikeSubs) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        for (byte[] part : nameLikeSubs) {
            subs.write(part, 0, part.length);
        }
        sub(subs, "DELE", new byte[4]);
        return record(rec, subs.toByteArray());
    }

    private static void plainRef(ByteArrayOutputStream subs, int frmr, String refId, float x) {
        sub(subs, "FRMR", ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(0, frmr).array());
        sub(subs, "NAME", str(refId));
        ByteBuffer data = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN);
        data.putFloat(0, x);
        sub(subs, "DATA", data.array());
    }

    private static byte[] refBytes(int frmr, String refId, float x) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        plainRef(subs, frmr, refId, x);
        return subs.toByteArray();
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

    private static byte[] masterFile() {
        return contentFile(
            statRecord("shared_stat", "Master Rock"),
            statRecord("gone_stat", "Gone Rock"),
            spellRecord("shared_spell", "Master Spell", 10),
            cellRecord("Merge Cell", 1, 0, 0,
                refBytes(1, "master_ref", 0f), refBytes(2, "keep_ref", 10f)),
            cellRecord("", 0, 0, 0, refBytes(1, "master_ext_ref", 0f)));
    }

    private static byte[] pluginFile() {
        return contentFile(
            statRecord("shared_stat", "Override Rock"),
            deleRecord("STAT", nameSub("NAME", "gone_stat")),
            spellRecord("shared_spell", "Override Spell", 77),
            // FRMR high byte 1 = master slot 0: replaces master ref 1 in place.
            cellRecord("Merge Cell", 1, 0, 0, refBytes((1 << 24) | 1, "plugin_ref", 5f)),
            cellRecord("", 0, 0, 0, refBytes(1, "plugin_ext_ref", 0f)));
    }

    private static EsmFile bindMerged() {
        EsmFile merged = EsmFile.loadAll(List.of(
            new EsmReader(masterFile()), new EsmReader(pluginFile())));
        ProbeContent.bind(merged);
        return merged;
    }

    @Test
    void unboundReportsNoMergedFile() {
        assertNull(ProbeContent.merged());
    }

    @Test
    void boundInteriorSeesOverrideDeleteAndUnionRefs() throws Exception {
        bindMerged();
        EsmFile.LoadedCell cell = ProbeContent.interior("Merge Cell");
        // Hand-computed union: plugin replaces master frmr 1, master frmr 2 survives.
        assertEquals(2, cell.refs.size());
        assertEquals("plugin_ref", cell.refs.get(0).refId);
        assertEquals(5.0f, cell.refs.get(0).pos[0], 0.0f);
        assertEquals("keep_ref", cell.refs.get(1).refId);
        assertEquals(10.0f, cell.refs.get(1).pos[0], 0.0f);
        // Later plugin record wins; plugin DELE erases the master STAT.
        assertEquals("Override Rock", cell.objects.get("shared_stat").name);
        assertNull(cell.objects.get("gone_stat"));
    }

    @Test
    void boundFileExteriorAndListingReadMerged() throws Exception {
        EsmFile merged = bindMerged();
        assertSame(merged, ProbeContent.file());
        assertEquals(77, ProbeContent.file().spells.get("shared_spell").storedCost);
        EsmFile.LoadedCell ext = ProbeContent.exterior(0, 0);
        assertEquals(2, ext.refs.size());
        assertEquals("master_ext_ref", ext.refs.get(0).refId);
        assertEquals("plugin_ext_ref", ext.refs.get(1).refId);
        List<EsmFile.InteriorSummary> interiors = ProbeContent.interiors();
        assertEquals(List.of("Merge Cell"),
            interiors.stream().map(s -> s.name).toList());
        assertEquals(2, interiors.get(0).refs);
        assertTrue(ProbeContent.merged() == merged);
    }

    @Test
    void bindNullClearsBackToUnbound() {
        bindMerged();
        ProbeContent.bind(null);
        assertNull(ProbeContent.merged());
    }
}

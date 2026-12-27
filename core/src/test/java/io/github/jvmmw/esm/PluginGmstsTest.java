package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** OpenMW content GMST merge (PluginGmsts) on synthetic plugins. */
class PluginGmstsTest {

    @Test
    void collectParsesFloatIntString() throws IOException {
        Map<String, Object> into = new LinkedHashMap<>();
        byte[] plugin = plugin(
            gmstFloat("fBaseRunMultiplier", 3.0f),
            gmstInt("iCrimeThreshold", 42),
            gmstStr("sTest", "hello"));
        int merged = PluginGmsts.collectGmsts(new ByteArrayInputStream(plugin), into);
        assertEquals(3, merged);
        assertEquals(3.0f, into.get("fbaserunmultiplier"));
        assertEquals(42, into.get("icrimethreshold"));
        assertEquals("hello", into.get("stest"));
    }

    @Test
    void laterRecordWins() throws IOException {
        Map<String, Object> into = new LinkedHashMap<>();
        PluginGmsts.collectGmsts(new ByteArrayInputStream(plugin(gmstFloat("fX", 1.95f))), into);
        PluginGmsts.collectGmsts(new ByteArrayInputStream(plugin(gmstFloat("fX", 3.0f))), into);
        assertEquals(3.0f, into.get("fx"));
    }

    @Test
    void applyOverridesMergesInContentOrder(@TempDir Path tmp) throws IOException {
        Path dataDir = Files.createDirectories(tmp.resolve("data"));
        Files.write(dataDir.resolve("Morrowind.esm"), plugin(gmstFloat("fBaseRunMultiplier", 1.75f)));
        Files.write(dataDir.resolve("rebalance.omwaddon"), plugin(
            gmstFloat("fBaseRunMultiplier", 1.95f), gmstFloat("fEncumbranceStrMult", 10f)));
        Files.write(dataDir.resolve("runspeed.esp"), plugin(gmstFloat("fBaseRunMultiplier", 3.0f)));
        Files.write(dataDir.resolve("notes.omwscripts"), plugin(gmstFloat("fBaseRunMultiplier", 9f)));
        Path cfg = tmp.resolve("openmw.cfg");
        String cfgText = "# comment\n"
            + "data=\"" + dataDir + "\"\n"
            + "content=Morrowind.esm\n"
            + "content=rebalance.omwaddon\n"
            + "content=notes.omwscripts\n"
            + "content=runspeed.esp\n"
            + "content=missing.esm\n";
        Files.writeString(cfg, cfgText);
        Map<String, Object> gmsts = new LinkedHashMap<>();
        gmsts.put("fbaserunmultiplier", 1.75f);
        PluginGmsts.Result result = PluginGmsts.applyOverrides(gmsts, cfg,
            List.of(tmp.resolve("unused")), dataDir.resolve("Morrowind.esm"));
        // Base Morrowind.esm skipped by path; omwscripts and missing ignored.
        assertEquals(3.0f, gmsts.get("fbaserunmultiplier"));
        assertEquals(10f, gmsts.get("fencumbrancestrmult"));
        assertEquals(2, result.files());
        assertEquals(3, result.settings());
    }

    @Test
    void orderedNamesLaterWinsBothDirections(@TempDir Path tmp) throws IOException {
        Path dataDir = Files.createDirectories(tmp.resolve("data"));
        Files.write(dataDir.resolve("first.esm"), plugin(gmstFloat("fX", 1f)));
        Files.write(dataDir.resolve("second.esp"), plugin(gmstFloat("fX", 2f)));
        Map<String, Object> forward = new LinkedHashMap<>();
        PluginGmsts.Result r1 = PluginGmsts.applyOverrides(forward,
            List.of("first.esm", "second.esp"), List.of(dataDir), null);
        assertEquals(2f, forward.get("fx"));
        assertEquals(2, r1.files());
        assertEquals(2, r1.settings());
        Map<String, Object> reverse = new LinkedHashMap<>();
        PluginGmsts.applyOverrides(reverse,
            List.of("second.esp", "first.esm"), List.of(dataDir), null);
        assertEquals(1f, reverse.get("fx"));
    }

    @Test
    void orderedNamesOmwgameParticipates(@TempDir Path tmp) throws IOException {
        Path dataDir = Files.createDirectories(tmp.resolve("data"));
        Files.write(dataDir.resolve("base.esm"), plugin(gmstFloat("fX", 1f)));
        Files.write(dataDir.resolve("game.omwgame"), plugin(gmstFloat("fX", 7f)));
        Map<String, Object> gmsts = new LinkedHashMap<>();
        PluginGmsts.Result result = PluginGmsts.applyOverrides(gmsts,
            List.of("base.esm", "game.omwgame"), List.of(dataDir), null);
        assertEquals(7f, gmsts.get("fx"));
        assertEquals(2, result.files());
        // The cfg entry point delegates to the same merge, so a
        // cfg content= .omwgame participates there too.
        Path cfg = tmp.resolve("openmw.cfg");
        Files.writeString(cfg, "data=\"" + dataDir + "\"\ncontent=game.omwgame\n");
        Map<String, Object> viaCfg = new LinkedHashMap<>();
        PluginGmsts.applyOverrides(viaCfg, cfg, List.of(), null);
        assertEquals(7f, viaCfg.get("fx"));
    }

    @Test
    void orderedNamesUnresolvedSkipped(@TempDir Path tmp) throws IOException {
        Path dataDir = Files.createDirectories(tmp.resolve("data"));
        Files.write(dataDir.resolve("real.esp"), plugin(gmstFloat("fX", 5f)));
        Files.write(dataDir.resolve("notes.omwscripts"), plugin(gmstFloat("fX", 9f)));
        Map<String, Object> gmsts = new LinkedHashMap<>();
        // Missing dir tolerated; missing.esm / notes.omwscripts skipped;
        // null and blank names skipped; real.esp still merges.
        java.util.List<String> names = new java.util.ArrayList<>(
            List.of("missing.esm", "notes.omwscripts", " ", "real.esp"));
        names.add(null);
        PluginGmsts.Result result = PluginGmsts.applyOverrides(gmsts, names,
            List.of(tmp.resolve("no-such-dir"), dataDir), null);
        assertEquals(5f, gmsts.get("fx"));
        assertEquals(1, result.files());
        assertEquals(1, result.settings());
        // Null / empty inputs merge nothing.
        Map<String, Object> untouched = new LinkedHashMap<>();
        assertEquals(0, PluginGmsts.applyOverrides(untouched, (List<String>) null, List.of(dataDir), null).files());
        assertEquals(0, PluginGmsts.applyOverrides(untouched, List.of(), List.of(dataDir), null).files());
        assertEquals(0, PluginGmsts.applyOverrides(untouched,
            List.of("real.esp"), null, null).files());
        assertTrue(untouched.isEmpty());
    }

    @Test
    void orderedNamesSkipFileNotRewalked(@TempDir Path tmp) throws IOException {
        Path dataDir = Files.createDirectories(tmp.resolve("data"));
        Files.write(dataDir.resolve("base.esm"), plugin(gmstFloat("fX", 1f)));
        Files.write(dataDir.resolve("mod.esp"), plugin(gmstFloat("fX", 2f)));
        Map<String, Object> gmsts = new LinkedHashMap<>();
        gmsts.put("fx", 1f);
        PluginGmsts.Result result = PluginGmsts.applyOverrides(gmsts,
            List.of("base.esm", "mod.esp"), List.of(dataDir), dataDir.resolve("base.esm"));
        assertEquals(2f, gmsts.get("fx"));
        assertEquals(1, result.files());
    }

    @Test
    void contentListParsesContentLines(@TempDir Path tmp) throws IOException {
        Path cfg = tmp.resolve("openmw.cfg");
        Files.writeString(cfg, "# comment\n"
            + "data=\"D:\\some\\data\"\n"
            + "content=Morrowind.esm\n"
            + "[Game]\n"
            + "content=Tribunal.esm\n"
            + "encoding=win1252\n"
            + "content=RunSpeed3x.omwaddon\n");
        assertEquals(List.of("Morrowind.esm", "Tribunal.esm", "RunSpeed3x.omwaddon"),
            PluginGmsts.contentList(cfg));
        assertTrue(PluginGmsts.contentList(tmp.resolve("absent.cfg")).isEmpty());
    }

    @Test
    void missingCfgIsNoop(@TempDir Path tmp) {
        Map<String, Object> gmsts = new LinkedHashMap<>();
        PluginGmsts.Result result = PluginGmsts.applyOverrides(gmsts, tmp.resolve("no.cfg"), List.of(), null);
        assertTrue(gmsts.isEmpty());
        assertEquals(0, result.files());
        assertEquals(0, result.settings());
    }

    @Test
    void dataDirsParsesPathsInOrder(@TempDir Path tmp) throws IOException {
        Path cfg = tmp.resolve("openmw.cfg");
        Files.writeString(cfg, "data=\"D:\\mods\\one\"\ndata=D:/mods/two\ncontent=Morrowind.esm\n");
        assertEquals(List.of(Path.of("D:\\mods\\one"), Path.of("D:/mods/two")), PluginGmsts.dataDirs(cfg));
        assertTrue(PluginGmsts.dataDirs(tmp.resolve("absent.cfg")).isEmpty());
    }

    @Test
    void deleErasesSetting() throws IOException {
        Map<String, Object> into = new LinkedHashMap<>();
        into.put("fx", 1f);
        PluginGmsts.WalkStats stats = new PluginGmsts.WalkStats();
        PluginGmsts.walkGmsts(new ByteArrayInputStream(plugin(gmstDelete("fX"))), into, stats);
        assertFalse(into.containsKey("fx"));
        assertEquals(0, stats.merged);
        assertEquals(1, stats.deleted);
        assertFalse(stats.partial);
        // The compat entry point agrees: no put counted, key gone.
        Map<String, Object> again = new LinkedHashMap<>();
        again.put("fx", 1f);
        assertEquals(0, PluginGmsts.collectGmsts(new ByteArrayInputStream(plugin(gmstDelete("fX"))), again));
        assertFalse(again.containsKey("fx"));
    }

    @Test
    void deleThenLaterRecordReadds() throws IOException {
        Map<String, Object> into = new LinkedHashMap<>();
        into.put("fx", 1f);
        // Same plugin: DELE record first, then a put record re-adds.
        PluginGmsts.collectGmsts(
            new ByteArrayInputStream(plugin(gmstDelete("fX"), gmstFloat("fX", 2f))), into);
        assertEquals(2f, into.get("fx"));
        // Later plugin: DELE erases, then a still-later put re-adds.
        PluginGmsts.collectGmsts(new ByteArrayInputStream(plugin(gmstDelete("fX"))), into);
        assertFalse(into.containsKey("fx"));
        PluginGmsts.collectGmsts(new ByteArrayInputStream(plugin(gmstFloat("fX", 3f))), into);
        assertEquals(3f, into.get("fx"));
    }

    @Test
    void deleAbsentKeyIsCountedNoop() throws IOException {
        Map<String, Object> into = new LinkedHashMap<>();
        PluginGmsts.WalkStats stats = new PluginGmsts.WalkStats();
        PluginGmsts.walkGmsts(new ByteArrayInputStream(plugin(gmstDelete("fAbsent"))), into, stats);
        assertTrue(into.isEmpty());
        assertEquals(0, stats.merged);
        assertEquals(1, stats.deleted);
        assertFalse(stats.partial);
    }

    @Test
    void deleWinsOverValueInSameRecord() throws IOException {
        // Mirrors EsmFile.readGmst: deleted is checked before seen.
        Map<String, Object> into = new LinkedHashMap<>();
        into.put("fx", 1f);
        PluginGmsts.WalkStats stats = new PluginGmsts.WalkStats();
        PluginGmsts.walkGmsts(new ByteArrayInputStream(plugin(gmstDeleteWithFloat("fX", 9f))), into, stats);
        assertFalse(into.containsKey("fx"));
        assertEquals(0, stats.merged);
        assertEquals(1, stats.deleted);
    }

    @Test
    void corruptSizeStopsWalkKeepsEarlierSettings() throws IOException {
        Map<String, Object> into = new LinkedHashMap<>();
        PluginGmsts.WalkStats stats = new PluginGmsts.WalkStats();
        PluginGmsts.walkGmsts(new ByteArrayInputStream(
            plugin(gmstFloat("fKept", 1f), recordHeader("GMST", -1))), into, stats);
        assertEquals(1f, into.get("fkept"));
        assertEquals(1, stats.merged);
        assertEquals(0, stats.deleted);
        assertTrue(stats.partial);
    }

    @Test
    void truncatedGmstBodyKeepsEarlierSettings() throws IOException {
        Map<String, Object> into = new LinkedHashMap<>();
        PluginGmsts.WalkStats stats = new PluginGmsts.WalkStats();
        PluginGmsts.walkGmsts(new ByteArrayInputStream(
            plugin(gmstFloat("fKept", 1f), truncatedGmst("fTrunc", 2f))), into, stats);
        assertEquals(1f, into.get("fkept"));
        assertFalse(into.containsKey("ftrunc"));
        assertEquals(1, stats.merged);
        assertTrue(stats.partial);
    }

    @Test
    void truncatedHeaderTailIsPartialCleanEofIsNot() throws IOException {
        byte[] clean = plugin(gmstFloat("fX", 1f));
        Map<String, Object> into = new LinkedHashMap<>();
        PluginGmsts.WalkStats stats = new PluginGmsts.WalkStats();
        PluginGmsts.walkGmsts(new ByteArrayInputStream(clean), into, stats);
        assertEquals(1, stats.merged);
        assertFalse(stats.partial);
        // Five stray bytes after the last record: short header at EOF.
        byte[] tailed = Arrays.copyOf(clean, clean.length + 5);
        Map<String, Object> into2 = new LinkedHashMap<>();
        PluginGmsts.WalkStats stats2 = new PluginGmsts.WalkStats();
        PluginGmsts.walkGmsts(new ByteArrayInputStream(tailed), into2, stats2);
        assertEquals(1f, into2.get("fx"));
        assertEquals(1, stats2.merged);
        assertTrue(stats2.partial);
    }

    @Test
    void truncatedSkipIsPartial() throws IOException {
        // Non-GMST record claims 100 body bytes; only 10 follow.
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        bytes.write(plugin(gmstFloat("fKept", 1f)));
        bytes.write(recordHeader("STAT", 100));
        bytes.write(new byte[10]);
        Map<String, Object> into = new LinkedHashMap<>();
        PluginGmsts.WalkStats stats = new PluginGmsts.WalkStats();
        PluginGmsts.walkGmsts(new ByteArrayInputStream(bytes.toByteArray()), into, stats);
        assertEquals(1f, into.get("fkept"));
        assertEquals(1, stats.merged);
        assertTrue(stats.partial);
    }

    @Test
    void oversizedGmstSkippedCleanly() throws IOException {
        // GMST body over the 1 MiB parse cap is skipped whole (never
        // applied); the following record still merges, no partial.
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(subrecord("NAME", "fBig\0".getBytes(StandardCharsets.UTF_8)));
        body.write(subrecord("FLTV", leInt(Float.floatToRawIntBits(9f))));
        body.write(subrecord("PAD_", new byte[1024 * 1024]));
        Map<String, Object> into = new LinkedHashMap<>();
        PluginGmsts.WalkStats stats = new PluginGmsts.WalkStats();
        PluginGmsts.walkGmsts(new ByteArrayInputStream(
            plugin(record("GMST", body.toByteArray()), gmstFloat("fAfter", 2f))), into, stats);
        assertFalse(into.containsKey("fbig"));
        assertEquals(2f, into.get("fafter"));
        assertEquals(1, stats.merged);
        assertFalse(stats.partial);
    }

    @Test
    void applyOverridesSurfacesDeletedAndPartial(@TempDir Path tmp) throws IOException {
        Path dataDir = Files.createDirectories(tmp.resolve("data"));
        // corrupt.esp: one good put, then a corrupt-size record stops it.
        Files.write(dataDir.resolve("corrupt.esp"),
            plugin(gmstFloat("fKept", 1f), recordHeader("GMST", -1)));
        // later.esp: DELEs fKept, puts fLater; applies despite corrupt.esp.
        Files.write(dataDir.resolve("later.esp"),
            plugin(gmstDelete("fKept"), gmstFloat("fLater", 5f)));
        Map<String, Object> gmsts = new LinkedHashMap<>();
        PluginGmsts.Result result = PluginGmsts.applyOverrides(gmsts,
            List.of("corrupt.esp", "later.esp"), List.of(dataDir), null);
        assertFalse(gmsts.containsKey("fkept"));
        assertEquals(5f, gmsts.get("flater"));
        assertEquals(2, result.files());
        assertEquals(2, result.settings());
        assertEquals(1, result.deleted());
        assertEquals(1, result.partialFiles());
    }

    @Test
    void cleanMergeReportsNoDeletedOrPartial(@TempDir Path tmp) throws IOException {
        Path dataDir = Files.createDirectories(tmp.resolve("data"));
        Files.write(dataDir.resolve("clean.esp"), plugin(gmstFloat("fX", 1f)));
        Map<String, Object> gmsts = new LinkedHashMap<>();
        PluginGmsts.Result result = PluginGmsts.applyOverrides(gmsts,
            List.of("clean.esp"), List.of(dataDir), null);
        assertEquals(1, result.files());
        assertEquals(1, result.settings());
        assertEquals(0, result.deleted());
        assertEquals(0, result.partialFiles());
    }

    // Synthetic ESM bytes: 16-byte record headers, 8-byte subrecord headers.
    private static byte[] plugin(byte[]... records) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(record("TES3", new byte[0]));
        for (byte[] r : records) {
            out.write(r);
        }
        return out.toByteArray();
    }

    private static byte[] gmstFloat(String name, float value) throws IOException {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(subrecord("NAME", (name + "\0").getBytes(StandardCharsets.UTF_8)));
        body.write(subrecord("FLTV", leInt(Float.floatToRawIntBits(value))));
        return record("GMST", body.toByteArray());
    }

    private static byte[] gmstInt(String name, int value) throws IOException {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(subrecord("NAME", (name + "\0").getBytes(StandardCharsets.UTF_8)));
        body.write(subrecord("INTV", leInt(value)));
        return record("GMST", body.toByteArray());
    }

    private static byte[] gmstStr(String name, String value) throws IOException {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(subrecord("NAME", (name + "\0").getBytes(StandardCharsets.UTF_8)));
        body.write(subrecord("STRV", (value + "\0").getBytes(StandardCharsets.UTF_8)));
        return record("GMST", body.toByteArray());
    }

    private static byte[] record(String type, byte[] body) {
        ByteBuffer out = ByteBuffer.allocate(16 + body.length).order(ByteOrder.LITTLE_ENDIAN);
        out.put(type.getBytes(StandardCharsets.US_ASCII));
        out.putInt(body.length);
        out.position(16);
        out.put(body);
        return out.array();
    }

    private static byte[] subrecord(String type, byte[] body) {
        ByteBuffer out = ByteBuffer.allocate(8 + body.length).order(ByteOrder.LITTLE_ENDIAN);
        out.put(type.getBytes(StandardCharsets.US_ASCII));
        out.putInt(body.length);
        out.put(body);
        return out.array();
    }

    private static byte[] gmstDelete(String name) throws IOException {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(subrecord("NAME", (name + "\0").getBytes(StandardCharsets.UTF_8)));
        body.write(subrecord("DELE", new byte[0]));
        return record("GMST", body.toByteArray());
    }

    private static byte[] gmstDeleteWithFloat(String name, float value) throws IOException {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(subrecord("NAME", (name + "\0").getBytes(StandardCharsets.UTF_8)));
        body.write(subrecord("FLTV", leInt(Float.floatToRawIntBits(value))));
        body.write(subrecord("DELE", new byte[0]));
        return record("GMST", body.toByteArray());
    }

    /** A GMST record whose body is cut two bytes short of its header size. */
    private static byte[] truncatedGmst(String name, float value) throws IOException {
        byte[] full = gmstFloat(name, value);
        return Arrays.copyOf(full, full.length - 2);
    }

    private static byte[] recordHeader(String type, int size) {
        ByteBuffer out = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN);
        out.put(type.getBytes(StandardCharsets.US_ASCII));
        out.putInt(size);
        return out.array();
    }

    private static byte[] leInt(int value) {
        return ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array();
    }
}

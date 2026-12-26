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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

    private static byte[] leInt(int value) {
        return ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array();
    }
}

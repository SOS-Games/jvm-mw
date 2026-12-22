package io.github.jvmmw.save;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Synthetic {@code .omwsave} conversion tests: hand-built TES3-stream
 * bytes mirroring the OpenMW writers (savedgame.cpp, player.cpp,
 * inventorystate.cpp, npcstats.cpp, creaturestats.cpp, statstate.cpp
 * @ f4bec41) convert to the expected snapshot fields.
 */
class OmwSaveConverterTest {
    @TempDir
    Path tempDir;

    // ---- minimal TES3-stream builder (16-byte record headers) ----

    private static void le32(ByteArrayOutputStream out, int value) {
        out.write(value & 0xff);
        out.write((value >>> 8) & 0xff);
        out.write((value >>> 16) & 0xff);
        out.write((value >>> 24) & 0xff);
    }

    private static byte[] le32(int value) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        le32(out, value);
        return out.toByteArray();
    }

    private static byte[] lef(float value) {
        return le32(Float.floatToIntBits(value));
    }

    private static byte[] led(double value) {
        long bits = Double.doubleToLongBits(value);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        le32(out, (int) bits);
        le32(out, (int) (bits >>> 32));
        return out.toByteArray();
    }

    private static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : parts) {
            out.writeBytes(part);
        }
        return out.toByteArray();
    }

    private static byte[] sub(String name, byte[] payload) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(name.getBytes(StandardCharsets.US_ASCII));
        le32(out, payload.length);
        out.writeBytes(payload);
        return out.toByteArray();
    }

    private static byte[] record(String type, byte[]... subs) {
        byte[] payload = concat(subs);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(type.getBytes(StandardCharsets.US_ASCII));
        le32(out, payload.length);
        le32(out, 0);
        le32(out, 0);
        out.writeBytes(payload);
        return out.toByteArray();
    }

    private static byte[] refString(String value) {
        byte[] text = value.getBytes(StandardCharsets.UTF_8);
        byte[] out = new byte[1 + text.length];
        out[0] = 2;
        System.arraycopy(text, 0, out, 1, text.length);
        return out;
    }

    private static byte[] refGenerated(long value) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(4);
        le32(out, (int) value);
        le32(out, (int) (value >>> 32));
        return out.toByteArray();
    }

    private static byte[] refExtCell(int x, int y) {
        return concat(new byte[] {6}, le32(x), le32(y));
    }

    private static byte[] stat(float base) {
        return sub("STBA", lef(base));
    }

    private static byte[] dynStat(float base, float current) {
        return concat(sub("STBA", lef(base)), sub("STCU", lef(current)));
    }

    private static byte[] syntheticSave() {
        byte[] tes3 = record("TES3",
            sub("FORM", le32(37)),
            sub("HEDR", new byte[20]),
            sub("MAST", "Morrowind.esm".getBytes(StandardCharsets.UTF_8)),
            sub("DATA", new byte[8]));
        byte[] tstm = concat(lef(12.5f), le32(1), le32(2), le32(400));
        byte[] save = record("SAVE",
            sub("PLNA", "Tester".getBytes(StandardCharsets.UTF_8)),
            sub("PLLE", le32(5)),
            sub("PLCL", refString("Mage")),
            sub("PLCN", "Mage".getBytes(StandardCharsets.UTF_8)),
            sub("PLCE", "Ascadian Isles Region".getBytes(StandardCharsets.UTF_8)),
            sub("TSTM", tstm),
            sub("TIME", led(3600.0)),
            sub("DESC", "test".getBytes(StandardCharsets.UTF_8)),
            sub("CDAY", le32(9)),
            sub("CHLT", lef(80f)),
            sub("MHLT", lef(100f)));
        byte[] play = buildPlay();
        byte[] glob = record("GLOB",
            sub("NAME", refString("test_global")),
            sub("FLTV", lef(2.5f)));
        byte[] jourQuest = record("JOUR",
            sub("JETY", le32(2)),
            sub("YETO", refString("a1_test")),
            sub("YEIN", refString("info_1")),
            sub("TEXT", "Hello there".getBytes(StandardCharsets.UTF_8)));
        byte[] jourTopic = record("JOUR",
            sub("JETY", le32(1)),
            sub("YETO", refString("greeting")),
            sub("TEXT", "hi".getBytes(StandardCharsets.UTF_8)));
        ByteArrayOutputStream wthrPayload = new ByteArrayOutputStream();
        wthrPayload.writeBytes(sub("CREG", refString("Ascadian Isles Region")));
        wthrPayload.writeBytes(sub("TMPS", lef(0f)));
        wthrPayload.writeBytes(sub("FAST", new byte[] {0}));
        wthrPayload.writeBytes(sub("WUPD", lef(6.25f)));
        wthrPayload.writeBytes(sub("TRFC", lef(0.5f)));
        wthrPayload.writeBytes(sub("CWTH", le32(3)));
        wthrPayload.writeBytes(sub("NWTH", le32(-1)));
        wthrPayload.writeBytes(sub("QWTH", le32(2)));
        wthrPayload.writeBytes(sub("RGNN", refString("Ascadian Isles Region")));
        wthrPayload.writeBytes(sub("RGNW", le32(3)));
        for (int chance : new int[] {45, 45, 0, 0, 5, 5, 0, 0, 0, 0}) {
            wthrPayload.writeBytes(sub("RGNC", new byte[] {(byte) chance}));
        }
        byte[] wthr = record("WTHR", wthrPayload.toByteArray());
        return concat(tes3, save, play, glob, jourQuest, jourTopic, wthr);
    }

    private static byte[] buildPlay() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(sub("FRMR", concat(le32(1), le32(-1))));
        out.writeBytes(sub("NAME", refString("player")));
        out.writeBytes(sub("DATA", new byte[24]));
        out.writeBytes(sub("POS_", concat(
            lef(1000f), lef(2000f), lef(300f), lef(0f), lef(0f), lef(-1f))));
        out.writeBytes(sub("ICNT", le32(2)));
        // Entry 0: plain string id, charge int 7, count 1 (worn).
        out.writeBytes(sub("FRMR", concat(le32(10), le32(-1))));
        out.writeBytes(sub("NAME", refString("iron sword")));
        out.writeBytes(sub("INTV", le32(7)));
        // Entry 1: generated RefId (unresolvable, dropped).
        out.writeBytes(sub("FRMR", concat(le32(11), le32(-1))));
        out.writeBytes(sub("NAME", refGenerated(42L)));
        // EQIP: one pair (entry 0, slot 10).
        out.writeBytes(sub("EQIP", concat(le32(1), le32(0), le32(10))));
        // NpcStats: one faction, then 27 skills.
        out.writeBytes(sub("FACT", refString("fighters guild")));
        out.writeBytes(sub("FARA", le32(2)));
        for (int s = 0; s < 27; s++) {
            out.writeBytes(stat(10f + s));
        }
        // CreatureStats: 8 attributes, health/magicka/fatigue dynamics.
        for (int a = 0; a < 8; a++) {
            out.writeBytes(stat(40f + a));
        }
        out.writeBytes(dynStat(100f, 80f));
        out.writeBytes(dynStat(50f, 40f));
        out.writeBytes(dynStat(200f, 150f));
        out.writeBytes(sub("SPEL", refString("fire bite")));
        // Player tail: exterior cell id before LKEP, then SIGN etc.
        out.writeBytes(sub("NAME", refExtCell(0, -9)));
        out.writeBytes(sub("LKEP", new byte[24]));
        out.writeBytes(sub("SIGN", refString("the lover")));
        out.writeBytes(sub("CURD", le32(3)));
        out.writeBytes(sub("PAYD", le32(-1)));
        byte[] wwat = new byte[32];
        byte[] wwsk = new byte[108];
        for (int k = 0; k < 8; k++) {
            System.arraycopy(lef(1f), 0, wwat, 4 * k, 4);
        }
        for (int k = 0; k < 27; k++) {
            System.arraycopy(lef(2f), 0, wwsk, 4 * k, 4);
        }
        out.writeBytes(sub("WWAT", wwat));
        out.writeBytes(sub("WWSK", wwsk));
        return record("PLAY", out.toByteArray());
    }

    private static byte[] syntheticPlugin() {
        return concat(
            record("TES3", sub("HEDR", new byte[20])),
            record("NPC_",
                sub("NAME", "player".getBytes(StandardCharsets.UTF_8)),
                sub("RNAM", "Dark Elf".getBytes(StandardCharsets.UTF_8)),
                sub("BNAM", "head_1".getBytes(StandardCharsets.UTF_8)),
                sub("KNAM", "hair_1".getBytes(StandardCharsets.UTF_8)),
                sub("CNAM", "Mage".getBytes(StandardCharsets.UTF_8)),
                sub("ANAM", new byte[] {1})));
    }

    @Test
    void convertsSyntheticSave() throws IOException {
        OmwSaveConverter.PlayerBase base = new OmwSaveConverter.PlayerBase(
            "Dark Elf", "", true, "head_1", "hair_1", "Mage");
        var result = OmwSaveConverter.convert(syntheticSave(), base);
        SaveSnapshot s = result.snapshot();

        assertEquals("Tester", s.header().playerName());
        assertEquals(5, s.header().playerLevel());
        assertEquals("Mage", s.header().playerClassName());
        assertEquals("Dark Elf", s.header().playerRaceId());
        assertTrue(s.header().playerFemale());
        assertEquals("head_1", s.header().playerHeadId());
        assertEquals("the lover", s.header().playerBirthsignId());
        assertEquals(12.5f, s.header().gameHour(), 0.001f);
        assertEquals(400, s.header().epochYear());
        assertEquals(3600.0, s.header().timePlayedSeconds(), 0.001);
        assertEquals(80f, s.header().currentHealth(), 0.001f);
        assertEquals(100f, s.header().maximumHealth(), 0.001f);
        assertEquals(List.of("Morrowind.esm"), s.header().contentFiles());

        assertEquals(1000f, s.feetX(), 0.001f);
        assertEquals(2000f, s.feetY(), 0.001f);
        assertEquals(300f, s.feetZ(), 0.001f);
        // yaw = degrees(-1 rad) + 180 = 122.7042; pitch from rot x = 0.
        assertEquals(122.7042f, s.yaw(), 0.01f);
        assertEquals(0f, s.pitch(), 0.001f);
        assertEquals(SaveSnapshot.CellDescriptor.exterior(0, -9), s.cell());

        assertEquals(1, s.inventory().items().size());
        assertEquals("iron sword", s.inventory().items().get(0).recordId());
        assertEquals(7, s.inventory().items().get(0).chargeInt());
        assertEquals(Map.of(10, 0), s.wornByInventoryIndex());

        assertEquals(27, s.skills().size());
        assertEquals(13f, s.skills().get(3).base(), 0.001f);
        assertEquals(8, s.attributes().size());
        assertEquals(40f, s.attributes().get(0).base(), 0.001f);
        assertEquals(80f, s.vitals().health(), 0.001f);
        assertEquals(40f, s.vitals().magicka(), 0.001f);
        assertEquals(150f, s.vitals().fatigue(), 0.001f);
        assertEquals(100f, s.vitals().baseHealth(), 0.001f);

        assertEquals(2, s.factionRanks().get("fighters guild"));
        assertEquals(3, s.currentCrimeId());
        assertEquals(-1, s.paidCrimeId());
        assertEquals(java.util.List.of("fire bite"), s.spells());
        assertEquals(2.5f, s.scriptGlobals().get("test_global"), 0.001f);
        assertEquals(1, s.journalEntries().size());
        assertEquals("a1_test", s.journalEntries().get(0).questId);
        assertEquals("Hello there", s.journalEntries().get(0).text);
        assertTrue(s.knownTopics().contains("greeting"));
        assertEquals(3, s.weather().current());
        assertEquals(2, s.weather().queued());
        assertEquals(-1, s.weather().next());
        assertEquals(0.5f, s.weather().factor(), 0.001f);
        assertEquals("Ascadian Isles Region", s.weather().currentRegion());
        assertEquals(6.25f, s.weather().updateTimerHours(), 0.001f);
        assertEquals(1, s.weather().regions().size());
        assertEquals(3, s.weather().regions().get(0).weather());
        assertEquals(45, s.weather().regions().get(0).chances().get(0));
        assertEquals(10, s.weather().regions().get(0).chances().size());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("items kept=1 skipped=1")));
    }

    @Test
    void scansPlayerBaseFromPluginBytes() throws IOException {
        Path esm = tempDir.resolve("synthetic.esm");
        Files.write(esm, syntheticPlugin());
        OmwSaveConverter.PlayerBase base = OmwSaveConverter.scanPlayerBase(esm);
        assertEquals("Dark Elf", base.raceId());
        assertEquals("head_1", base.headId());
        assertEquals("hair_1", base.hairId());
        assertEquals("Mage", base.classId());
        assertTrue(base.female());
    }
}

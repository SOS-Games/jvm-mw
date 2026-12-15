package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** DIAL/INFO/SCVR/GLOB and NPC dialogue fields from hand-built plugin bytes. */
class DialParseTest {
    private static void recHeader(ByteArrayOutputStream out, String name, int size) {
        byte[] n = name.getBytes(StandardCharsets.US_ASCII);
        out.write(n, 0, 4);
        byte[] h = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(size).array();
        out.write(h, 0, h.length);
    }

    private static void sub(ByteArrayOutputStream out, String name, byte[] data) {
        byte[] n = name.getBytes(StandardCharsets.US_ASCII);
        out.write(n, 0, 4);
        byte[] h = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(data.length).array();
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

    private static byte[] i32(int v) {
        return ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array();
    }

    private static byte[] i16(int v) {
        return ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort((short) v).array();
    }

    private static byte[] f32(float v) {
        return ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putFloat(v).array();
    }

    private static byte[] exteriorCell() {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", new byte[1]);
        sub(subs, "DATA", new byte[12]);
        return record("CELL", subs.toByteArray());
    }

    private static byte[] infoData(int disposition, int rank, int gender, int pcRank) {
        ByteBuffer buf = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(0);
        buf.putInt(disposition);
        buf.put((byte) rank);
        buf.put((byte) gender);
        buf.put((byte) pcRank);
        return buf.array();
    }

    private static byte[] greetingInfo() {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "INAM", str("info1"));
        sub(subs, "ONAM", str("some npc"));
        sub(subs, "NAME", str("Hello there."));
        sub(subs, "BNAM", str("setstage x 10"));
        sub(subs, "DATA", infoData(35, 2, 1, -1));
        sub(subs, "SCVR", str("04JX3myquest"));
        sub(subs, "INTV", i32(10));
        sub(subs, "SCVR", str("01063"));
        sub(subs, "INTV", i32(5));
        sub(subs, "SCVR", str("02fX2MyGlobal"));
        sub(subs, "FLTV", f32(1.5f));
        sub(subs, "SCVR", str("ZZZZZ"));
        return record("INFO", subs.toByteArray());
    }

    private static byte[] dial(String id, int type) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", str(id));
        sub(subs, "DATA", new byte[] {(byte) type});
        return record("DIAL", subs.toByteArray());
    }

    private static byte[] npdt52(int level, int health, int disposition, int reputation, int rank) {
        ByteBuffer buf = ByteBuffer.allocate(52).order(ByteOrder.LITTLE_ENDIAN);
        buf.putShort(0, (short) level);
        buf.put(8, (byte) 44);
        buf.put(9, (byte) 51);
        buf.put(34, (byte) 27);
        buf.putShort(38, (short) health);
        buf.putShort(40, (short) 50);
        buf.putShort(42, (short) 60);
        buf.put(44, (byte) disposition);
        buf.put(45, (byte) reputation);
        buf.put(46, (byte) rank);
        buf.putInt(48, 250);
        return buf.array();
    }

    private static byte[] aidt(int hello, int fight, int flee, int alarm) {
        return aidt(hello, fight, flee, alarm, 0);
    }

    private static byte[] aidt(int hello, int fight, int flee, int alarm, int services) {
        ByteBuffer buf = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN);
        buf.putShort(0, (short) hello);
        buf.put(2, (byte) fight);
        buf.put(3, (byte) flee);
        buf.put(4, (byte) alarm);
        buf.putInt(8, services);
        return buf.array();
    }

    private static byte[] npc(String id, byte[] npdt, boolean withClassFaction) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", str(id));
        sub(subs, "FNAM", str("Some NPC"));
        sub(subs, "RNAM", str("Nord"));
        if (withClassFaction) {
            sub(subs, "CNAM", str("guard"));
            sub(subs, "ANAM", str("legion"));
        }
        sub(subs, "NPDT", npdt);
        sub(subs, "AIDT", aidt(250, 80, 20, 40));
        sub(subs, "FLAG", i32(1));
        return record("NPC_", subs.toByteArray());
    }

    @Test
    void dialInfoAndConditionsParse() {
        byte[] data = concat(
            record("TES3", new byte[0]),
            dial("Greeting", EsmDial.TYPE_GREETING),
            greetingInfo(),
            dial("my topic", EsmDial.TYPE_TOPIC),
            exteriorCell());
        EsmFile.LoadedCell cell = EsmFile.loadExterior(new EsmReader(data), 0, 0);
        EsmDial greeting = cell.dials.get("greeting");
        assertNotNull(greeting);
        assertEquals(EsmDial.TYPE_GREETING, greeting.type);
        assertEquals(1, greeting.infos.size());
        EsmDialInfo info = greeting.infos.get(0);
        assertEquals("info1", info.id);
        assertEquals("some npc", info.actor);
        assertEquals("Hello there.", info.response);
        assertEquals("setstage x 10", info.resultScript);
        assertEquals(35, info.disposition);
        assertEquals(2, info.rank);
        assertEquals(1, info.gender);
        assertEquals(-1, info.pcRank);
        assertEquals(3, info.conditions.size());
        EsmDialCondition journal = info.conditions.get(0);
        assertEquals(76, journal.function);
        assertEquals('3', journal.comparison);
        assertEquals("myquest", journal.variable);
        assertEquals(10f, journal.value);
        assertFalse(journal.floatValue);
        EsmDialCondition level = info.conditions.get(1);
        assertEquals(6, level.function);
        assertEquals("", level.variable);
        assertEquals(5f, level.value);
        EsmDialCondition global = info.conditions.get(2);
        assertEquals(74, global.function);
        assertEquals("MyGlobal", global.variable);
        assertTrue(global.floatValue);
        assertEquals(1.5f, global.value);
        assertNotNull(cell.dials.get("my topic"));
        assertEquals(0, cell.dials.get("my topic").infos.size());
    }

    @Test
    void globDefaultsParse() {
        ByteArrayOutputStream floatGlob = new ByteArrayOutputStream();
        sub(floatGlob, "NAME", str("myglob"));
        sub(floatGlob, "FLTV", f32(2.5f));
        ByteArrayOutputStream shortGlob = new ByteArrayOutputStream();
        sub(shortGlob, "NAME", str("otherglob"));
        sub(shortGlob, "SHRT", i16(-3));
        byte[] data = concat(
            record("TES3", new byte[0]),
            record("GLOB", floatGlob.toByteArray()),
            record("GLOB", shortGlob.toByteArray()),
            exteriorCell());
        EsmFile.LoadedCell cell = EsmFile.loadExterior(new EsmReader(data), 0, 0);
        assertEquals(2.5f, cell.globals.get("myglob"));
        assertEquals(-3f, cell.globals.get("otherglob"));
    }

    @Test
    void npcDialogueFieldsParse52() {
        byte[] data = concat(
            record("TES3", new byte[0]),
            npc("some npc", npdt52(7, 100, 66, 10, 3), true),
            exteriorCell());
        EsmFile.LoadedCell cell = EsmFile.loadExterior(new EsmReader(data), 0, 0);
        EsmNpc npc = cell.npcs.get("some npc");
        assertNotNull(npc);
        assertEquals("guard", npc.classId);
        assertEquals("legion", npc.factionId);
        assertEquals(7, npc.level);
        assertEquals(100, npc.health);
        assertEquals(66, npc.disposition);
        assertEquals(10, npc.reputation);
        assertEquals(3, npc.rank);
        assertEquals(250, npc.aiHello);
        assertEquals(80, npc.aiFight);
        assertEquals(20, npc.aiFlee);
        assertEquals(40, npc.aiAlarm);
    }

    @Test
    void npcDialogueFieldsParse12() {
        ByteBuffer npdt = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN);
        npdt.putShort(0, (short) 3);
        npdt.put(2, (byte) 55);
        npdt.put(3, (byte) 5);
        npdt.put(4, (byte) 1);
        byte[] data = concat(
            record("TES3", new byte[0]),
            npc("auto npc", npdt.array(), false),
            exteriorCell());
        EsmFile.LoadedCell cell = EsmFile.loadExterior(new EsmReader(data), 0, 0);
        EsmNpc npc = cell.npcs.get("auto npc");
        assertNotNull(npc);
        assertEquals(3, npc.level);
        assertEquals(55, npc.disposition);
        assertEquals(5, npc.reputation);
        assertEquals(1, npc.rank);
        assertFalse(npc.hasStats);
    }

    @Test
    void merchantDataParse() {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", str("trader test"));
        sub(subs, "RNAM", str("Nord"));
        sub(subs, "NPDT", npdt52(5, 80, 40, 3, 1));
        sub(subs, "AIDT", aidt(100, 30, 70, 60, 0x27FF));
        ByteBuffer npco1 = ByteBuffer.allocate(36).order(ByteOrder.LITTLE_ENDIAN);
        npco1.putInt(3);
        byte[] id1 = "iron dagger\0".getBytes(StandardCharsets.US_ASCII);
        npco1.put(id1, 0, id1.length);
        sub(subs, "NPCO", npco1.array());
        ByteBuffer npco2 = ByteBuffer.allocate(36).order(ByteOrder.LITTLE_ENDIAN);
        npco2.putInt(1);
        byte[] id2 = "gold_001\0".getBytes(StandardCharsets.US_ASCII);
        npco2.put(id2, 0, id2.length);
        sub(subs, "NPCO", npco2.array());
        byte[] data = concat(record("TES3", new byte[0]), record("NPC_", subs.toByteArray()), exteriorCell());
        EsmFile.LoadedCell cell = EsmFile.loadExterior(new EsmReader(data), 0, 0);
        EsmNpc npc = cell.npcs.get("trader test");
        assertNotNull(npc);
        assertEquals(250, npc.gold);
        assertEquals(0x27FF, npc.services);
        assertEquals(44, npc.personality);
        assertEquals(51, npc.luck);
        assertEquals(27, npc.mercantile);
        assertEquals(3, npc.inventoryCounts.get("iron dagger"));
        assertEquals(1, npc.inventoryCounts.get("gold_001"));
    }

    private static byte[] valuedRecord(String rec, String id, String dataSub, byte[] dataBytes) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", str(id));
        sub(subs, "FNAM", str("Thing"));
        sub(subs, dataSub, dataBytes);
        return record(rec, subs.toByteArray());
    }

    @Test
    void itemValuesParse() {
        byte[] weap = valuedRecord("WEAP", "iron dagger", "WPDT",
            ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN).putFloat(1.5f).putInt(4, 123).array());
        byte[] misc = valuedRecord("MISC", "gold_001", "MCDT",
            ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN).putFloat(0.1f).putInt(4, 1).array());
        byte[] appa = valuedRecord("APPA", "mortar", "AADT",
            ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN).putInt(12, 55).array());
        byte[] lock = valuedRecord("LOCK", "lockpick", "LKDT",
            ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN).putFloat(0.5f).putInt(4, 9).array());
        byte[] data = concat(record("TES3", new byte[0]), weap, misc, appa, lock, exteriorCell());
        EsmFile.LoadedCell cell = EsmFile.loadExterior(new EsmReader(data), 0, 0);
        assertEquals(123, cell.objects.get("iron dagger").value);
        assertEquals(1, cell.objects.get("gold_001").value);
        assertEquals(55, cell.objects.get("mortar").value);
        assertEquals(9, cell.objects.get("lockpick").value);
    }

    @Test
    void infoWithoutDialIsIgnored() {
        byte[] data = concat(
            record("TES3", new byte[0]),
            greetingInfo(),
            exteriorCell());
        EsmFile.LoadedCell cell = EsmFile.loadExterior(new EsmReader(data), 0, 0);
        assertTrue(cell.dials.isEmpty());
    }
}

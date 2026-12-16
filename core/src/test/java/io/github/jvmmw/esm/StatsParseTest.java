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

/** NPC NPDT attribute/skill bytes plus SKIL and CLAS records, from hand-built plugin bytes. */
class StatsParseTest {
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

    private static byte[] exteriorCell() {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", new byte[1]);
        sub(subs, "DATA", new byte[12]);
        return record("CELL", subs.toByteArray());
    }

    /** 52-byte NPDT: attributes 41..48, skills 11..37, so each slot reads back its index. */
    private static byte[] npdt52() {
        ByteBuffer buf = ByteBuffer.allocate(52).order(ByteOrder.LITTLE_ENDIAN);
        buf.putShort(0, (short) 9);
        for (int i = 0; i < 8; i++) {
            buf.put(2 + i, (byte) (41 + i));
        }
        for (int i = 0; i < 27; i++) {
            buf.put(10 + i, (byte) (11 + i));
        }
        buf.putShort(38, (short) 120);
        buf.putShort(40, (short) 60);
        buf.putShort(42, (short) 90);
        buf.put(44, (byte) 66);
        buf.put(45, (byte) 10);
        buf.put(46, (byte) 3);
        buf.putInt(48, 250);
        return buf.array();
    }

    private static byte[] npdt12() {
        ByteBuffer buf = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN);
        buf.putShort(0, (short) 4);
        buf.put(2, (byte) 55);
        buf.put(3, (byte) 5);
        buf.put(4, (byte) 1);
        buf.putInt(8, 175);
        return buf.array();
    }

    private static byte[] npc(String id, byte[] npdt) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", str(id));
        sub(subs, "RNAM", str("Nord"));
        sub(subs, "NPDT", npdt);
        return record("NPC_", subs.toByteArray());
    }

    private static byte[] skil(String id, int index, int attribute, int specialization) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", str(id));
        sub(subs, "INDX", i32(index));
        ByteBuffer skdt = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN);
        skdt.putInt(0, attribute);
        skdt.putInt(4, specialization);
        skdt.putFloat(8, 1.0f);
        skdt.putFloat(12, 0.5f);
        skdt.putFloat(16, 2.0f);
        skdt.putFloat(20, 1.5f);
        sub(subs, "SKDT", skdt.array());
        return record("SKIL", subs.toByteArray());
    }

    private static byte[] clas(String id) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", str(id));
        ByteBuffer cldt = ByteBuffer.allocate(60).order(ByteOrder.LITTLE_ENDIAN);
        cldt.putInt(0, 0);
        cldt.putInt(4, 5);
        cldt.putInt(8, 1);
        int[][] pairs = {{1, 5}, {8, 0}, {2, 3}, {21, 23}, {19, 10}};
        for (int slot = 0; slot < pairs.length; slot++) {
            cldt.putInt(12 + slot * 8, pairs[slot][0]);
            cldt.putInt(16 + slot * 8, pairs[slot][1]);
        }
        cldt.putInt(52, 1);
        cldt.putInt(56, 0x1FF);
        sub(subs, "CLDT", cldt.array());
        return record("CLAS", subs.toByteArray());
    }

    @Test
    void npdt52FillsAttributesAndSkills() {
        byte[] data = concat(
            record("TES3", new byte[0]),
            npc("stats npc", npdt52()),
            exteriorCell());
        EsmFile.LoadedCell cell = EsmFile.loadExterior(new EsmReader(data), 0, 0);
        EsmNpc npc = cell.npcs.get("stats npc");
        assertNotNull(npc);
        assertFalse(npc.autocalc);
        assertTrue(npc.hasStats);
        assertEquals(9, npc.level);
        for (int i = 0; i < 8; i++) {
            assertEquals(41 + i, npc.attributes[i], "attribute " + i);
        }
        for (int i = 0; i < 27; i++) {
            assertEquals(11 + i, npc.skills[i], "skill " + i);
        }
        assertEquals(47, npc.personality);
        assertEquals(48, npc.luck);
        assertEquals(35, npc.mercantile);
        assertEquals(npc.skills[24], npc.mercantile);
        assertEquals(120, npc.health);
        assertEquals(250, npc.gold);
    }

    @Test
    void npdt12MarksAutocalcAndZeroes() {
        byte[] data = concat(
            record("TES3", new byte[0]),
            npc("auto npc", npdt12()),
            exteriorCell());
        EsmFile.LoadedCell cell = EsmFile.loadExterior(new EsmReader(data), 0, 0);
        EsmNpc npc = cell.npcs.get("auto npc");
        assertNotNull(npc);
        assertTrue(npc.autocalc);
        assertFalse(npc.hasStats);
        assertEquals(4, npc.level);
        assertEquals(55, npc.disposition);
        assertEquals(5, npc.reputation);
        assertEquals(1, npc.rank);
        assertEquals(175, npc.gold);
        assertEquals(-1, npc.mercantile);
        for (int value : npc.attributes) {
            assertEquals(0, value);
        }
        for (int value : npc.skills) {
            assertEquals(0, value);
        }
    }

    @Test
    void skilParse() {
        byte[] data = concat(
            record("TES3", new byte[0]),
            skil("Mercantile", 24, 6, 2),
            skil("Block", 0, 3, 0),
            exteriorCell());
        EsmFile.LoadedCell cell = EsmFile.loadExterior(new EsmReader(data), 0, 0);
        EsmSkill mercantile = cell.skills.get("mercantile");
        assertNotNull(mercantile);
        assertEquals("Mercantile", mercantile.id);
        assertEquals(24, mercantile.index);
        assertEquals(6, mercantile.attribute);
        assertEquals(2, mercantile.specialization);
        EsmSkill block = cell.skills.get("block");
        assertNotNull(block);
        assertEquals(0, block.index);
        assertEquals(3, block.attribute);
        assertEquals(0, block.specialization);
    }

    @Test
    void skilByIndexViaLoad() {
        byte[] data = concat(
            record("TES3", new byte[0]),
            skil("Mercantile", 24, 6, 2),
            exteriorCell());
        EsmFile file = EsmFile.load(new EsmReader(data));
        assertNotNull(file.skillsByIndex[24]);
        assertEquals("Mercantile", file.skillsByIndex[24].id);
        assertEquals(6, file.skillsByIndex[24].attribute);
    }

    @Test
    void clasParse() {
        byte[] data = concat(
            record("TES3", new byte[0]),
            clas("Warrior"),
            exteriorCell());
        EsmFile.LoadedCell cell = EsmFile.loadExterior(new EsmReader(data), 0, 0);
        EsmClass cls = cell.classes.get("warrior");
        assertNotNull(cls);
        assertEquals("Warrior", cls.id);
        assertEquals(0, cls.favoredAttributes[0]);
        assertEquals(5, cls.favoredAttributes[1]);
        assertEquals(1, cls.specialization);
        assertEquals(1, cls.skillAt(0, false));
        assertEquals(5, cls.skillAt(0, true));
        assertEquals(8, cls.skillAt(1, false));
        assertEquals(0, cls.skillAt(1, true));
        assertEquals(2, cls.skillAt(2, false));
        assertEquals(3, cls.skillAt(2, true));
        assertEquals(21, cls.skillAt(3, false));
        assertEquals(23, cls.skillAt(3, true));
        assertEquals(19, cls.skillAt(4, false));
        assertEquals(10, cls.skillAt(4, true));
        assertEquals(-1, cls.skillAt(5, true));
        assertEquals(-1, cls.skillAt(-1, false));
        assertEquals(1, cls.playable);
        assertTrue(cls.isPlayable());
        assertEquals(0x1FF, cls.services);
    }
}

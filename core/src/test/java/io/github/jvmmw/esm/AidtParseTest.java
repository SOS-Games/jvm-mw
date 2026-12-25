package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** AIDT row parsing (aipackage.hpp:15-23 @ f4bec41) from hand-built bytes. */
class AidtParseTest {
    private static void recHeader(ByteArrayOutputStream out, String name, int size) {
        byte[] n = name.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        out.write(n, 0, 4);
        ByteBuffer b = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(size);
        b.putInt(0);
        b.putInt(0);
        byte[] h = b.array();
        out.write(h, 0, h.length);
    }

    private static void sub(ByteArrayOutputStream out, String name, byte[] data) {
        byte[] n = name.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        out.write(n, 0, 4);
        ByteBuffer b = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(data.length);
        out.write(b.array(), 0, 4);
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

    private static byte[] exteriorCellSubs() {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", new byte[1]);
        ByteBuffer data = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN);
        sub(subs, "DATA", data.array());
        return subs.toByteArray();
    }

    // hello (u16), fight, flee, alarm (u8 each), padding (3), services (i32).
    private static byte[] aidt(int hello, int fight, int flee, int alarm, int services) {
        ByteBuffer b = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN);
        b.putShort(0, (short) hello);
        b.put(2, (byte) fight);
        b.put(3, (byte) flee);
        b.put(4, (byte) alarm);
        b.putInt(8, services);
        return b.array();
    }

    private static byte[] creatureSubs(boolean withAidData) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", "testcrea\0".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        sub(subs, "NPDT", new byte[96]);
        sub(subs, "FLAG", ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(0).array());
        if (withAidData) {
            sub(subs, "AIDT", aidt(1234, 77, 55, 66, 0x1234));
        }
        return subs.toByteArray();
    }

    private static byte[] npcSubs() {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", "testnpc\0".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        sub(subs, "NPDT", new byte[12]);
        sub(subs, "FLAG", ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(0).array());
        sub(subs, "AIDT", aidt(4321, 44, 33, 22, 7));
        return subs.toByteArray();
    }

    @Test
    void creatureAidDataParsesFullRow() {
        byte[] data = concat(
            record("TES3", new byte[0]),
            record("CREA", creatureSubs(true)),
            record("CELL", exteriorCellSubs()));
        EsmCreature crea = EsmFile.loadExterior(new EsmReader(data), 0, 0)
            .creatures.get("testcrea");
        assertNotNull(crea);
        assertTrue(crea.hasAidData);
        assertEquals(1234, crea.aiHello);
        assertEquals(77, crea.aiFight);
        assertEquals(55, crea.aiFlee);
        assertEquals(66, crea.aiAlarm);
        assertEquals(0x1234, crea.services);
    }

    @Test
    void creatureWithoutAidDataKeepsSentinels() {
        byte[] data = concat(
            record("TES3", new byte[0]),
            record("CREA", creatureSubs(false)),
            record("CELL", exteriorCellSubs()));
        EsmCreature crea = EsmFile.loadExterior(new EsmReader(data), 0, 0)
            .creatures.get("testcrea");
        assertNotNull(crea);
        assertFalse(crea.hasAidData);
        assertEquals(-1, crea.aiHello);
        assertEquals(-1, crea.aiFlee);
        assertEquals(0, crea.aiFight);
    }

    @Test
    void npcAidDataParsesFullRow() {
        byte[] data = concat(
            record("TES3", new byte[0]),
            record("NPC_", npcSubs()),
            record("CELL", exteriorCellSubs()));
        EsmNpc npc = EsmFile.loadExterior(new EsmReader(data), 0, 0)
            .npcs.get("testnpc");
        assertNotNull(npc);
        assertEquals(4321, npc.aiHello);
        assertEquals(44, npc.aiFight);
        assertEquals(33, npc.aiFlee);
        assertEquals(22, npc.aiAlarm);
        assertEquals(7, npc.services);
    }
}

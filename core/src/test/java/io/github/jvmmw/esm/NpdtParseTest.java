package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** NPDT pool parsing from hand-built plugin bytes. No game data needed. */
class NpdtParseTest {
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

    private static byte[] npcSubs(boolean fullStats) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", "testnpc\0".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        if (fullStats) {
            ByteBuffer npdt = ByteBuffer.allocate(52).order(ByteOrder.LITTLE_ENDIAN);
            npdt.putShort(38, (short) 123);
            npdt.putShort(40, (short) 45);
            npdt.putShort(42, (short) 67);
            sub(subs, "NPDT", npdt.array());
        } else {
            sub(subs, "NPDT", new byte[12]);
        }
        sub(subs, "FLAG", ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(0).array());
        return subs.toByteArray();
    }

    private static byte[] creatureSubs() {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", "testcrea\0".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        ByteBuffer npdt = ByteBuffer.allocate(96).order(ByteOrder.LITTLE_ENDIAN);
        npdt.putInt(40, 321);
        npdt.putInt(44, 22);
        npdt.putInt(48, 33);
        npdt.putInt(52, 11);
        npdt.putInt(56, 55);
        npdt.putInt(60, 66);
        npdt.putInt(64, 77);
        sub(subs, "NPDT", npdt.array());
        sub(subs, "FLAG", ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(0).array());
        return subs.toByteArray();
    }

    @Test
    void npcPoolsParseFromThe52ByteForm() {
        byte[] data = concat(
            record("TES3", new byte[0]),
            record("NPC_", npcSubs(true)),
            record("CELL", exteriorCellSubs()));
        EsmFile.LoadedCell cell = EsmFile.loadExterior(new EsmReader(data), 0, 0);
        EsmNpc npc = cell.npcs.get("testnpc");
        assertNotNull(npc);
        assertTrue(npc.hasStats);
        assertEquals(123, npc.health);
        assertEquals(45, npc.magicka);
        assertEquals(67, npc.fatigue);
    }

    @Test
    void autocalculatedNpcHasNoStats() {
        byte[] data = concat(
            record("TES3", new byte[0]),
            record("NPC_", npcSubs(false)),
            record("CELL", exteriorCellSubs()));
        EsmFile.LoadedCell cell = EsmFile.loadExterior(new EsmReader(data), 0, 0);
        EsmNpc npc = cell.npcs.get("testnpc");
        assertNotNull(npc);
        assertFalse(npc.hasStats);
    }

    @Test
    void creaturePoolsParseFromIntFields() {
        byte[] data = concat(
            record("TES3", new byte[0]),
            record("CREA", creatureSubs()),
            record("CELL", exteriorCellSubs()));
        EsmFile.LoadedCell cell = EsmFile.loadExterior(new EsmReader(data), 0, 0);
        EsmCreature crea = cell.creatures.get("testcrea");
        assertNotNull(crea);
        assertTrue(crea.hasStats);
        assertEquals(321, crea.health);
        assertEquals(22, crea.magicka);
        assertEquals(33, crea.fatigue);
        assertEquals(11, crea.soul);
        assertEquals(55, crea.combat);
        assertEquals(66, crea.magic);
        assertEquals(77, crea.stealth);
    }
}

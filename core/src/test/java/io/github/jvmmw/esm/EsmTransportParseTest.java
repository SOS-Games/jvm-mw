package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** CREA AIDT services and NPC/CREA transport destinations from hand-built plugin bytes. */
class EsmTransportParseTest {
    private static void recHeader(ByteArrayOutputStream out, String name, int size) {
        byte[] n = name.getBytes(StandardCharsets.US_ASCII);
        out.write(n, 0, 4);
        ByteBuffer b = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(size);
        b.putInt(0);
        b.putInt(0);
        byte[] h = b.array();
        out.write(h, 0, h.length);
    }

    private static void sub(ByteArrayOutputStream out, String name, byte[] data) {
        byte[] n = name.getBytes(StandardCharsets.US_ASCII);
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

    private static byte[] str(String s) {
        return (s + "\0").getBytes(StandardCharsets.US_ASCII);
    }

    private static byte[] i32(int v) {
        return ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array();
    }

    private static byte[] aidt(int services) {
        ByteBuffer buf = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN);
        buf.putShort(0, (short) 100);
        buf.put(2, (byte) 30);
        buf.put(3, (byte) 20);
        buf.put(4, (byte) 10);
        buf.putInt(8, services);
        return buf.array();
    }

    private static byte[] dodt(float x, float y, float z, float rx, float ry, float rz) {
        ByteBuffer buf = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN);
        buf.putFloat(0, x);
        buf.putFloat(4, y);
        buf.putFloat(8, z);
        buf.putFloat(12, rx);
        buf.putFloat(16, ry);
        buf.putFloat(20, rz);
        return buf.array();
    }

    private static byte[] exteriorCell() {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", new byte[1]);
        sub(subs, "DATA", new byte[12]);
        return record("CELL", subs.toByteArray());
    }

    @Test
    void npcTransportParsesInFileOrder() {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", str("boatman test"));
        sub(subs, "NPDT", new byte[52]);
        sub(subs, "FLAG", i32(0));
        sub(subs, "DODT", dodt(100f, 200f, 300f, 0f, 0f, 1.5f));
        sub(subs, "DNAM", str("Balmora, South Wall"));
        sub(subs, "DODT", dodt(-50f, 60f, 70f, 0.25f, 0.5f, 0.75f));
        sub(subs, "DNAM", str("Vivec, Foreign Quarter"));
        byte[] data = concat(record("TES3", new byte[0]), record("NPC_", subs.toByteArray()), exteriorCell());
        EsmFile.LoadedCell cell = EsmFile.loadExterior(new EsmReader(data), 0, 0);
        EsmNpc npc = cell.npcs.get("boatman test");
        assertNotNull(npc);
        assertEquals(2, npc.transport.size());
        EsmNpc.TransportDest first = npc.transport.get(0);
        assertEquals(100f, first.pos[0], 0.001f);
        assertEquals(200f, first.pos[1], 0.001f);
        assertEquals(300f, first.pos[2], 0.001f);
        assertEquals(0f, first.rot[0], 0.001f);
        assertEquals(1.5f, first.rot[2], 0.001f);
        assertEquals("Balmora, South Wall", first.cellName);
        EsmNpc.TransportDest second = npc.transport.get(1);
        assertEquals(-50f, second.pos[0], 0.001f);
        assertEquals(0.5f, second.rot[1], 0.001f);
        assertEquals("Vivec, Foreign Quarter", second.cellName);
    }

    @Test
    void creatureServicesAndTransportParse() {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", str("silt strider test"));
        sub(subs, "NPDT", new byte[96]);
        sub(subs, "FLAG", i32(0));
        sub(subs, "AIDT", aidt(0x27FF));
        sub(subs, "DODT", dodt(1f, 2f, 3f, 0f, 0f, 0f));
        sub(subs, "DNAM", str("Ald-ruhn"));
        byte[] data = concat(record("TES3", new byte[0]), record("CREA", subs.toByteArray()), exteriorCell());
        EsmFile.LoadedCell cell = EsmFile.loadExterior(new EsmReader(data), 0, 0);
        EsmCreature crea = cell.creatures.get("silt strider test");
        assertNotNull(crea);
        assertEquals(0x27FF, crea.services);
        assertEquals(1, crea.transport.size());
        assertEquals(2f, crea.transport.get(0).pos[1], 0.001f);
        assertEquals("Ald-ruhn", crea.transport.get(0).cellName);
    }

    @Test
    void orphanDnamIsSkipped() {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", str("orphan test"));
        sub(subs, "NPDT", new byte[52]);
        sub(subs, "FLAG", i32(0));
        sub(subs, "DNAM", str("Nowhere"));
        byte[] data = concat(record("TES3", new byte[0]), record("NPC_", subs.toByteArray()), exteriorCell());
        EsmFile.LoadedCell cell = EsmFile.loadExterior(new EsmReader(data), 0, 0);
        EsmNpc npc = cell.npcs.get("orphan test");
        assertNotNull(npc);
        assertTrue(npc.transport.isEmpty());
    }
}

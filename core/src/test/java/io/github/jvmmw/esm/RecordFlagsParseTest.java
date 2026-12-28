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

/**
 * Record-header {@code FLAG_Persistent} plumbing (upstream
 * {@code mRecordFlags}, {@code loadnpc.cpp:37} / {@code loadcrea.cpp:21}
 * @ f4bec41; bit {@code 0x400}, {@code esmcommon.hpp:20}): the header
 * flags ride onto {@code recordFlags} and drive {@code persistent()},
 * while the {@code FLAG} subrecord byte (Female/Respawn/...) never
 * does -- persistence is {@code npc.cpp:435} / {@code creature.cpp:618},
 * not the NPDT flags byte.
 */
class RecordFlagsParseTest {
    private static void recHeader(ByteArrayOutputStream out, String name, int size, int flags) {
        byte[] n = name.getBytes(StandardCharsets.US_ASCII);
        out.write(n, 0, 4);
        ByteBuffer b = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(size);
        b.putInt(0);
        b.putInt(flags);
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

    private static byte[] record(String name, int headerFlags, byte[] subs) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        recHeader(out, name, subs.length, headerFlags);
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

    private static byte[] npcSubs(int flagByte) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", "testnpc\0".getBytes(StandardCharsets.US_ASCII));
        sub(subs, "NPDT", new byte[12]);
        sub(subs, "FLAG", ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(flagByte).array());
        return subs.toByteArray();
    }

    private static byte[] creatureSubs(int flagByte) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", "testcrea\0".getBytes(StandardCharsets.US_ASCII));
        sub(subs, "NPDT", new byte[96]);
        sub(subs, "FLAG", ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(flagByte).array());
        return subs.toByteArray();
    }

    private static EsmFile.LoadedCell load(byte[] actorRecord) {
        byte[] data = concat(
            record("TES3", 0, new byte[0]),
            actorRecord,
            record("CELL", 0, exteriorCellSubs()));
        return EsmFile.loadExterior(new EsmReader(data), 0, 0);
    }

    @Test
    void npcPersistentComesFromHeaderNotFlagByte() {
        // FLAG byte all-on (Female|Essential|Respawn|Base|Autocalc) with
        // a clean header: not persistent, header kept verbatim.
        EsmNpc plain = load(record("NPC_", 0, npcSubs(0x1F))).npcs.get("testnpc");
        assertNotNull(plain);
        assertEquals(0, plain.recordFlags);
        assertFalse(plain.persistent());
        assertEquals(0x1F, plain.flags);

        // Persistent header bit set, FLAG byte clean: persistent.
        EsmNpc persistent = load(record("NPC_", EsmNpc.FLAG_PERSISTENT, npcSubs(0))).npcs.get("testnpc");
        assertNotNull(persistent);
        assertEquals(EsmNpc.FLAG_PERSISTENT, persistent.recordFlags);
        assertTrue(persistent.persistent());
    }

    @Test
    void creaturePersistentComesFromHeaderNotFlagByte() {
        EsmCreature plain = load(record("CREA", 0, creatureSubs(0xFF))).creatures.get("testcrea");
        assertNotNull(plain);
        assertEquals(0, plain.recordFlags);
        assertFalse(plain.persistent());
        assertEquals(0xFF, plain.flags);

        EsmCreature persistent = load(record("CREA", EsmCreature.FLAG_PERSISTENT, creatureSubs(0))).creatures.get("testcrea");
        assertNotNull(persistent);
        assertEquals(EsmCreature.FLAG_PERSISTENT, persistent.recordFlags);
        assertTrue(persistent.persistent());
    }
}

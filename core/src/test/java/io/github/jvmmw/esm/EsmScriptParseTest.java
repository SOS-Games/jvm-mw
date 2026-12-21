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

/** SCPT header/varnames/text and NPC SCRI from hand-built plugin bytes (loadscpt.cpp @ f4bec41). */
class EsmScriptParseTest {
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

    private static byte[] exteriorCell() {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", new byte[1]);
        sub(subs, "DATA", new byte[12]);
        return record("CELL", subs.toByteArray());
    }

    @Test
    void scptAndNpcScriptParse() throws Exception {
        ByteArrayOutputStream scriptSubs = new ByteArrayOutputStream();
        ByteArrayOutputStream schd = new ByteArrayOutputStream();
        byte[] id = "companion share test".getBytes(StandardCharsets.US_ASCII);
        schd.write(id, 0, id.length);
        schd.write(new byte[32 - id.length], 0, 32 - id.length);
        schd.write(concat(i32(2), i32(1), i32(1), i32(0), i32(0)));
        sub(scriptSubs, "SCHD", schd.toByteArray());
        sub(scriptSubs, "SCVR", "state\0minimumprofit\0ratio\0".getBytes(StandardCharsets.US_ASCII));
        sub(scriptSubs, "SCDT", new byte[] {1, 2, 3, 4});
        sub(scriptSubs, "SCTX", str("begin companion share test\nend companion share test"));

        ByteArrayOutputStream npcSubs = new ByteArrayOutputStream();
        sub(npcSubs, "NAME", str("companion npc"));
        sub(npcSubs, "NPDT", new byte[52]);
        sub(npcSubs, "FLAG", i32(0));
        sub(npcSubs, "SCRI", str("companion share test"));

        byte[] data = concat(record("TES3", new byte[0]),
            record("SCPT", scriptSubs.toByteArray()),
            record("NPC_", npcSubs.toByteArray()),
            exteriorCell());
        EsmFile.LoadedCell cell = EsmFile.loadExterior(new EsmReader(data), 0, 0);

        EsmScript script = cell.scripts.get("companion share test");
        assertNotNull(script);
        assertEquals("companion share test", script.id);
        assertEquals(2, script.numShorts);
        assertEquals(1, script.numLongs);
        assertEquals(1, script.numFloats);
        assertTrue(script.declaresVar("minimumprofit"));
        assertTrue(script.declaresVar("MINIMUMPROFIT"));
        assertTrue(script.declaresVar("state"));
        assertFalse(script.declaresVar("onpchitme"));
        assertTrue(script.text.contains("begin companion share test"));

        EsmNpc npc = cell.npcs.get("companion npc");
        assertNotNull(npc);
        assertEquals("companion share test", npc.scriptId);
    }

    @Test
    void sscrStartupIdsParseInOrderWithDelete() throws Exception {
        // OpenMW components/esm3/loadsscr.cpp:8-42 @ f4bec41: NAME ids in
        // file order; a DELE row removes its id from the store.
        ByteArrayOutputStream first = new ByteArrayOutputStream();
        sub(first, "NAME", str("boot_one"));
        sub(first, "DATA", str(""));
        ByteArrayOutputStream second = new ByteArrayOutputStream();
        sub(second, "NAME", str("boot_two"));
        sub(second, "DATA", str("x"));
        ByteArrayOutputStream deleted = new ByteArrayOutputStream();
        sub(deleted, "NAME", str("boot_one"));
        sub(deleted, "DELE", str(""));

        byte[] data = concat(record("TES3", new byte[0]),
            record("SSCR", first.toByteArray()),
            record("SSCR", second.toByteArray()),
            record("SSCR", deleted.toByteArray()));
        EsmFile file = EsmFile.load(new EsmReader(data));
        assertEquals(java.util.List.of("boot_two"), file.startupScripts);
    }
}

package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** CONT NPCO contents and FNAM parsing from hand-built plugin bytes. */
class ContContentsTest {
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

    private static byte[] exteriorCellSubs() {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", new byte[1]);
        sub(subs, "DATA", new byte[12]);
        return subs.toByteArray();
    }

    private static byte[] npco(int count, String item) {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        byte[] c = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(count).array();
        data.write(c, 0, c.length);
        byte[] id = (item + "\0").getBytes(StandardCharsets.US_ASCII);
        data.write(id, 0, id.length);
        return data.toByteArray();
    }

    private static byte[] contSubs() {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", "testchest\0".getBytes(StandardCharsets.US_ASCII));
        sub(subs, "FNAM", "Old Chest\0".getBytes(StandardCharsets.US_ASCII));
        sub(subs, "NPCO", npco(3, "gold_001"));
        sub(subs, "NPCO", npco(1, "iron dagger"));
        return subs.toByteArray();
    }

    @Test
    void containerContentsAndNameParse() {
        byte[] data = concat(
            record("TES3", new byte[0]),
            record("CONT", contSubs()),
            record("CELL", exteriorCellSubs()));
        EsmFile.LoadedCell cell = EsmFile.loadExterior(new EsmReader(data), 0, 0);
        EsmObject chest = cell.objects.get("testchest");
        assertNotNull(chest);
        assertEquals("Old Chest", chest.name);
        assertEquals(2, chest.contents.size());
        assertEquals("gold_001", chest.contents.get(0).item);
        assertEquals(3, chest.contents.get(0).count);
        assertEquals("iron dagger", chest.contents.get(1).item);
        assertEquals(1, chest.contents.get(1).count);
    }
}

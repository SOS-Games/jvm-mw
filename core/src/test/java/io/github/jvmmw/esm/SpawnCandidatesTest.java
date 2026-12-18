package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Arrival-door candidates for interior spawns, from hand-built plugin bytes.
 * Regression: the first inbound door for the Census and Excise Office
 * (PrisonMarker) hangs over a void in the data, so the viewer walks every
 * candidate to the first spawn with ground under it.
 */
class SpawnCandidatesTest {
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

    private static byte[] cstring(String s) {
        return (s + "\0").getBytes(StandardCharsets.US_ASCII);
    }

    private static byte[] cellData(int flags, int gx, int gy) {
        return ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(flags).putInt(gx).putInt(gy).array();
    }

    private static byte[] floats(float... values) {
        ByteBuffer b = ByteBuffer.allocate(4 * values.length).order(ByteOrder.LITTLE_ENDIAN);
        for (float v : values) {
            b.putFloat(v);
        }
        return b.array();
    }

    private static void doorRef(ByteArrayOutputStream subs, int frmr, String refId,
                                float[] destPos, float destYaw) {
        sub(subs, "FRMR", ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(frmr).array());
        sub(subs, "NAME", cstring(refId));
        sub(subs, "DATA", floats(100f, 200f, 300f, 0f, 0f, 0f));
        sub(subs, "DODT", floats(destPos[0], destPos[1], destPos[2], 0f, 0f, destYaw));
        sub(subs, "DNAM", cstring("Test Cell"));
    }

    @Test
    void interiorKeepsEveryArrivalDoorInFileOrder() {
        ByteArrayOutputStream originSubs = new ByteArrayOutputStream();
        sub(originSubs, "NAME", cstring("Origin Cell"));
        sub(originSubs, "DATA", cellData(0, 0, 0));
        doorRef(originSubs, 1, "door_a", new float[] {-67f, 341f, 192f}, 3.1f);
        doorRef(originSubs, 2, "door_b", new float[] {-48f, -135f, 270f}, 1.57f);

        ByteArrayOutputStream testSubs = new ByteArrayOutputStream();
        sub(testSubs, "NAME", cstring("Test Cell"));
        sub(testSubs, "DATA", cellData(1, 0, 0));

        byte[] data = concat(
            record("TES3", new byte[0]),
            record("CELL", originSubs.toByteArray()),
            record("CELL", testSubs.toByteArray()));
        EsmFile.LoadedCell cell = EsmFile.loadInterior(new EsmReader(data), "Test Cell");

        assertNotNull(cell);
        assertTrue(cell.hasSpawn);
        assertEquals(2, cell.spawnCandidates.size());
        assertEquals("door_a", cell.spawnCandidates.get(0).refId);
        assertEquals("door_b", cell.spawnCandidates.get(1).refId);
        assertEquals(-48f, cell.spawnCandidates.get(1).destPos[0], 1e-6);
        // Legacy first-candidate spawn stays the default spawnPos.
        assertEquals(-67f, cell.spawnPos[0], 1e-6);
        assertEquals(341f, cell.spawnPos[1], 1e-6);
    }
}

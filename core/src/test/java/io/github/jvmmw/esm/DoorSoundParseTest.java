package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * DOOR SNAM/ANAM parse into {@code EsmObject.doorOpenSound} /
 * {@code doorCloseSound} and the pure playback-choice rules.
 *
 * <p>Upstream anchors @ f4bec41: loaddoor.cpp:32-37 (SNAM open,
 * ANAM close RefIds); door.cpp:112-113,197,213-228 (playback
 * choice and offsets). Fixtures reuse the EsmSoundParseTest
 * synthetic builders driving the real
 * {@code EsmFile.load(new EsmReader(bytes))}.
 */
class DoorSoundParseTest {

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

    private static byte[] subBytes(String name, byte[] data) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        sub(out, name, data);
        return out.toByteArray();
    }

    private static EsmFile load(byte[]... records) {
        byte[][] parts = new byte[records.length + 1][];
        parts[0] = record("TES3", new byte[0]);
        System.arraycopy(records, 0, parts, 1, records.length);
        return EsmFile.load(new EsmReader(concat(parts)));
    }

    private static byte[] doorRecord(String id, String... soundSubs) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", str(id));
        sub(subs, "MODL", str("d\\door.nif"));
        for (String pair : soundSubs) {
            String[] kv = pair.split("=", 2);
            sub(subs, kv[0], str(kv[1]));
        }
        return record("DOOR", subs.toByteArray());
    }

    @Test
    void doorSnamAnamParseIntoOpenAndCloseSoundIds() {
        EsmFile file = load(doorRecord("Oak Door",
            "SNAM=Door Open Sound", "ANAM=Door Close Sound"));
        EsmObject door = file.objects.get("oak door");
        assertNotNull(door);
        assertEquals("DOOR", door.rec);
        assertEquals("Door Open Sound", door.doorOpenSound);
        assertEquals("Door Close Sound", door.doorCloseSound);
    }

    @Test
    void doorWithoutSoundsKeepsEmptyIds() {
        EsmFile file = load(doorRecord("Silent Door"));
        EsmObject door = file.objects.get("silent door");
        assertNotNull(door);
        assertEquals("", door.doorOpenSound);
        assertEquals("", door.doorCloseSound);
    }

    @Test
    void doorWithOnlySnamKeepsCloseEmpty() {
        EsmFile file = load(doorRecord("Half Door", "SNAM=Only Open"));
        EsmObject door = file.objects.get("half door");
        assertNotNull(door);
        assertEquals("Only Open", door.doorOpenSound);
        assertEquals("", door.doorCloseSound);
    }

    @Test
    void nonDoorSnamAnamAreNotRetainedAndNextRecordParses() {
        ByteArrayOutputStream statSubs = new ByteArrayOutputStream();
        sub(statSubs, "NAME", str("Stone Statue"));
        sub(statSubs, "SNAM", str("Door Open Sound"));
        sub(statSubs, "ANAM", str("Door Close Sound"));
        EsmFile file = load(record("STAT", statSubs.toByteArray()),
            doorRecord("Oak Door", "SNAM=Door Open Sound"));
        EsmObject stat = file.objects.get("stone statue");
        assertNotNull(stat);
        assertEquals("", stat.doorOpenSound);
        assertEquals("", stat.doorCloseSound);
        assertNotNull(file.objects.get("oak door"),
            "following DOOR record still parses after skipped SNAM/ANAM");
    }

    @Test
    void copyRetainsDoorSounds() {
        EsmObject door = new EsmObject();
        door.rec = "DOOR";
        door.doorOpenSound = "Door Open Sound";
        door.doorCloseSound = "Door Close Sound";
        EsmObject copy = door.copy("copy door");
        assertEquals("Door Open Sound", copy.doorOpenSound);
        assertEquals("Door Close Sound", copy.doorCloseSound);
    }

    @Test
    void doorSoundIdTeleportAndOpeningUseOpenElseClose() {
        // door.cpp:197,213-228 @ f4bec41.
        EsmObject door = new EsmObject();
        door.doorOpenSound = "Open";
        door.doorCloseSound = "Close";
        assertEquals("Open", door.doorSoundId(true, true));
        assertEquals("Open", door.doorSoundId(true, false),
            "teleport doors always use the open sound");
        assertEquals("Open", door.doorSoundId(false, true));
        assertEquals("Close", door.doorSoundId(false, false));
    }

    @Test
    void doorSoundOffsetMatchesSwingFraction() {
        // door.cpp:218-226 @ f4bec41, 90 degrees per second.
        float quarter = (float) (Math.PI * 0.5 * 0.25);
        float half = (float) (Math.PI * 0.5 * 0.5);
        float full = (float) (Math.PI * 0.5);
        assertEquals(0f, EsmObject.doorSoundOffset(true, 0f), 1e-6);
        assertEquals(0.25f, EsmObject.doorSoundOffset(true, quarter), 1e-6);
        assertEquals(1f, EsmObject.doorSoundOffset(true, full), 1e-6);
        assertEquals(1f, EsmObject.doorSoundOffset(false, 0f), 1e-6);
        assertEquals(0.5f, EsmObject.doorSoundOffset(false, half), 1e-6);
        assertEquals(0f, EsmObject.doorSoundOffset(false, full), 1e-6);
        assertEquals(0f, EsmObject.doorSoundOffset(false, full * 2f), 1e-6,
            "closing offset clamps at zero past full swing");
    }
}

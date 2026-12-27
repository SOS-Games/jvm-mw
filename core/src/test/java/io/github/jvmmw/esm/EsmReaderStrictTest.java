package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Strict unknown-subrecord tracking on {@link EsmReader}: default
 * lenient ({@code false}) keeps today's skip-silently behavior;
 * strict mode records the first unknown tag per record without
 * throwing, mirroring upstream {@code esm.fail("Unknown subrecord")}
 * (loadsndg.cpp:39-41, loaddoor.cpp:42-44, loadland.cpp:127-129
 * @ f4bec41) as an inspectable counter/list instead of a failed load.
 * Wired reader family: {@code SNDG} ({@code readSoundGen} default arm).
 * Fixture builders mirror EsmSoundParseTest.
 */
class EsmReaderStrictTest {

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

    private static byte[] intSub(String name, int value) {
        return subBytes(name, ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(value).array());
    }

    private static byte[] soundGenRecord(String id, byte[]... extraSubs) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", str(id));
        sub(subs, "DATA", ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(3).array());
        for (byte[] extra : extraSubs) {
            subs.write(extra, 0, extra.length);
        }
        return record("SNDG", subs.toByteArray());
    }

    private static EsmReader strictReader(byte[]... records) {
        byte[][] parts = new byte[records.length + 1][];
        parts[0] = record("TES3", new byte[0]);
        System.arraycopy(records, 0, parts, 1, records.length);
        EsmReader reader = new EsmReader(concat(parts));
        reader.setStrictSubrecords(true);
        return reader;
    }

    @Test
    void lenientByDefaultCountsNothingAndStillParses() {
        byte[][] parts = {
            record("TES3", new byte[0]),
            soundGenRecord("guard", subBytes("XXXX", str("junk")))
        };
        EsmReader reader = new EsmReader(concat(parts));
        assertFalse(reader.isStrictSubrecords());
        EsmFile file = EsmFile.load(reader);
        assertEquals(0, reader.getUnknownSubrecordCount());
        assertEquals(List.of(), reader.getUnknownSubrecords());
        CombatSoundRules.SoundGen gen = file.soundGens.get("guard");
        assertNotNull(gen);
        assertEquals(3, gen.type());
    }

    @Test
    void strictRecordsUnknownTagOncePerRecordAndDoesNotThrow() {
        EsmReader reader = strictReader(soundGenRecord("guard",
            subBytes("XXXX", str("junk")), subBytes("YYYY", str("more junk"))));
        assertTrue(reader.isStrictSubrecords());
        EsmFile file = EsmFile.load(reader);
        // Two unknown subs in one record: first tag only, counted once.
        assertEquals(1, reader.getUnknownSubrecordCount());
        assertEquals(List.of("XXXX"), reader.getUnknownSubrecords());
        // Strict mode records only; the row still parses and stores.
        CombatSoundRules.SoundGen gen = file.soundGens.get("guard");
        assertNotNull(gen);
        assertEquals(3, gen.type());
    }

    @Test
    void strictCountsEachOffendingRecordSeparately() {
        EsmReader reader = strictReader(
            soundGenRecord("guard", subBytes("XXXX", str("junk"))),
            soundGenRecord("rat", subBytes("ZZZZ", str("junk"))));
        EsmFile.load(reader);
        assertEquals(2, reader.getUnknownSubrecordCount());
        assertEquals(List.of("XXXX", "ZZZZ"), reader.getUnknownSubrecords());
    }

    @Test
    void strictCountsNothingForKnownSubrecords() {
        EsmReader reader = strictReader(soundGenRecord("guard",
            subBytes("CNAM", str("guard creature")),
            subBytes("SNAM", str("sound")), intSub("DATA", 3)));
        EsmFile.load(reader);
        assertEquals(0, reader.getUnknownSubrecordCount());
        assertEquals(List.of(), reader.getUnknownSubrecords());
    }
}

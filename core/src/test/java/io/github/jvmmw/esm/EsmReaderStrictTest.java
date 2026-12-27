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
 * Wired reader families: {@code SNDG} ({@code readSoundGen}), {@code readObject}
 * and {@code readLand} second loop (Batch AS), plus every remaining
 * default/else skip in EsmFile readers (Batch W3: PGRD, CREA, LEVC/LEVI
 * post-INDX, MGEF, SPEL, SOUN, REGN, FACT, ENCH, NPC_, SCPT, SSCR, DIAL,
 * INFO, GLOB, GMST, RACE, BSGN, SKIL, CLAS, BODY, LTEX). Upstream spot-checks
 * @ f4bec41 beyond the AS three: loadsoun.cpp:44, loadpgrd.cpp:135 and
 * loadlevlist.cpp:67 also fail {@code "Unknown subrecord"}; GLOB/GMST fail
 * via Variant::read {@code "invalid subrecord"} (variant.cpp:113).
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

    // ---- Batch W3: remaining EsmFile reader families ----

    private static byte[] unknownSub() {
        return subBytes("XXXX", str("junk"));
    }

    private static byte[] namedRecord(String rec, String id, byte[]... extraSubs) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", str(id));
        for (byte[] extra : extraSubs) {
            subs.write(extra, 0, extra.length);
        }
        return record(rec, subs.toByteArray());
    }

    private static byte[] floatSub(String name, float value) {
        return subBytes(name, ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
            .putFloat(value).array());
    }

    private static byte[] u16Sub(String name, int value) {
        return subBytes(name, ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN)
            .putShort((short) value).array());
    }

    private static byte[] scriptRecord(String id, byte[]... extraSubs) {
        ByteBuffer schd = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        schd.put(id.getBytes(StandardCharsets.US_ASCII));
        schd.position(32);
        schd.putInt(0).putInt(0).putInt(0);
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        subs.write(subBytes("SCHD", schd.array()), 0, 52);
        for (byte[] extra : extraSubs) {
            subs.write(extra, 0, extra.length);
        }
        return record("SCPT", subs.toByteArray());
    }

    private static byte[] infoRecord(byte[]... extraSubs) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "INAM", str("i1"));
        for (byte[] extra : extraSubs) {
            subs.write(extra, 0, extra.length);
        }
        return record("INFO", subs.toByteArray());
    }

    private static byte[] levRecord(String rec, String entryTag, String id) {
        return namedRecord(rec, id, intSub("DATA", 0), subBytes("NNAM", new byte[] {0}),
            intSub("INDX", 1), subBytes(entryTag, str("entry1")), u16Sub("INTV", 3),
            unknownSub());
    }

    @Test
    void strictNotesUnknownOncePerRecordInEveryRemainingFamily() {
        EsmReader reader = strictReader(
            namedRecord("PGRD", "g1", unknownSub()),
            namedRecord("CREA", "c1", unknownSub()),
            namedRecord("MGEF", "m1", intSub("INDX", 90), unknownSub()),
            namedRecord("SPEL", "s1", unknownSub()),
            namedRecord("SOUN", "so1", unknownSub(), subBytes("FNAM", str("fx.wav")),
                subBytes("DATA", new byte[] {100, 1, 2})),
            namedRecord("REGN", "r1", subBytes("FNAM", str("R1")),
                subBytes("WEAT", new byte[10]), unknownSub()),
            namedRecord("FACT", "f1", unknownSub()),
            namedRecord("ENCH", "e1", subBytes("ENDT", new byte[16]), unknownSub()),
            namedRecord("NPC_", "n1", unknownSub()),
            scriptRecord("script1", subBytes("SCTX", str("begin end")), unknownSub()),
            namedRecord("SSCR", "startup1", unknownSub()),
            namedRecord("DIAL", "d1", subBytes("DATA", new byte[] {1}), unknownSub()),
            // QSTN is a known INFO tag (skipped payload): XXXX must be the noted tag.
            infoRecord(subBytes("QSTN", new byte[0]), unknownSub()),
            // FNAM is the known GLOB type string: XXXX must be the noted tag.
            namedRecord("GLOB", "glob1", subBytes("FNAM", str("f")), floatSub("FLTV", 1.5f),
                unknownSub()),
            namedRecord("GMST", "gm1", subBytes("STRV", str("x")), unknownSub()),
            namedRecord("RACE", "ra1", unknownSub()),
            namedRecord("BSGN", "b1", unknownSub()),
            // DESC is a known SKIL tag: XXXX must be the noted tag.
            namedRecord("SKIL", "sk1", intSub("INDX", 5), subBytes("DESC", str("desc")),
                unknownSub()),
            namedRecord("CLAS", "cl1", unknownSub()),
            namedRecord("BODY", "bo1", unknownSub()),
            levRecord("LEVC", "CNAM", "lv1"),
            levRecord("LEVI", "INAM", "li1"),
            namedRecord("LTEX", "lt1", intSub("INTV", 7), unknownSub()));
        EsmFile file = EsmFile.load(reader);
        // 23 records above, one unknown each: every family notes exactly once.
        assertEquals(23, reader.getUnknownSubrecordCount());
        assertEquals(23, reader.getUnknownSubrecords().size());
        assertTrue(reader.getUnknownSubrecords().stream().allMatch("XXXX"::equals));
        // Lenient-shaped results still parse past the unknown subs.
        assertNotNull(file.sounds.get("so1"));
        assertEquals(100, file.sounds.get("so1").volume);
        assertEquals(1.5f, file.globals.get("glob1"));
        assertNotNull(file.regions.get("r1"));
        assertTrue(file.startupScripts.contains("startup1"));
        assertEquals(1, file.levc.get("lv1").entries.size());
        assertEquals(1, file.levi.get("li1").entries.size());
    }

    @Test
    void knownTagsSkippedByNewArmsAreNotNoted() {
        // Upstream-known tags Java does not store (Batch W3 skip arms):
        // CREA CNAM/INDX, MGEF DESC, REGN CNAM, GLOB FNAM, SKIL DESC,
        // plus the pre-existing SCPT SCDT known skip.
        EsmReader reader = strictReader(
            namedRecord("CREA", "c2", subBytes("CNAM", str("orig")), intSub("INDX", 3)),
            namedRecord("MGEF", "m2", intSub("INDX", 91), subBytes("DESC", str("d"))),
            namedRecord("REGN", "r2", subBytes("CNAM", new byte[4])),
            namedRecord("GLOB", "glob2", subBytes("FNAM", str("f")), floatSub("FLTV", 2f)),
            namedRecord("SKIL", "sk2", intSub("INDX", 6), subBytes("DESC", str("d"))),
            scriptRecord("script2", subBytes("SCDT", new byte[] {1, 2, 3})));
        EsmFile.load(reader);
        assertEquals(0, reader.getUnknownSubrecordCount());
        assertEquals(List.of(), reader.getUnknownSubrecords());
    }

    @Test
    void levUnknownBeforeIndxIsIgnoreRestAndNotNoted() {
        // loadlevlist.cpp:59-63 @ f4bec41: before INDX the rest of the
        // record is ignored without failing; only post-INDX unknowns fail.
        EsmReader reader = strictReader(
            namedRecord("LEVC", "lv0", intSub("DATA", 0), unknownSub(), intSub("INDX", 1),
                subBytes("CNAM", str("entry1")), u16Sub("INTV", 3)),
            namedRecord("LEVI", "li0", intSub("DATA", 0), unknownSub(), intSub("INDX", 1),
                subBytes("INAM", str("entry1")), u16Sub("INTV", 3)));
        EsmFile file = EsmFile.load(reader);
        assertEquals(0, reader.getUnknownSubrecordCount());
        assertNotNull(file.levc.get("lv0"));
        assertEquals(0, file.levc.get("lv0").entries.size());
        assertNotNull(file.levi.get("li0"));
        assertEquals(0, file.levi.get("li0").entries.size());
    }

    @Test
    void lenientCountsNothingInNewFamiliesEither() {
        byte[][] parts = {
            record("TES3", new byte[0]),
            namedRecord("SOUN", "so9", unknownSub(), subBytes("DATA", new byte[] {7, 0, 0})),
            namedRecord("REGN", "r9", unknownSub()),
            namedRecord("GLOB", "glob9", subBytes("FNAM", str("f")), floatSub("FLTV", 3f),
                unknownSub())
        };
        EsmReader reader = new EsmReader(concat(parts));
        assertFalse(reader.isStrictSubrecords());
        EsmFile file = EsmFile.load(reader);
        assertEquals(0, reader.getUnknownSubrecordCount());
        assertEquals(7, file.sounds.get("so9").volume);
        assertEquals(3f, file.globals.get("glob9"));
    }
}

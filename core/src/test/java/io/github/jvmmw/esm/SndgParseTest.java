package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Discovery-sweep slice: SNDG parse into {@code EsmFile.soundGens}
 * and {@code LoadedCell.soundGens} rows that
 * {@link CombatSoundRules#resolveSoundGen} consumes.
 *
 * <p>Upstream anchors @ f4bec41: loadsndg.cpp:9-49
 * (NAME/DATA/CNAM/SNAM/DELE load; missing NAME/DATA fails at
 * :45-48) and loadsndg.hpp:26-39 (type enum 0..7, mType int32).
 * CombatSoundRules.java:77-85 documents the SoundGen shape this
 * parser fills. Java house style tolerates missing NAME/DATA
 * without failing the load (a row without DATA is not stored),
 * matching the SOUN/GLOB readers.
 */
class SndgParseTest {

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

    private static byte[] intBytes(int v) {
        return ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array();
    }

    private static EsmFile load(byte[]... records) {
        byte[][] parts = new byte[records.length + 1][];
        parts[0] = record("TES3", new byte[0]);
        System.arraycopy(records, 0, parts, 1, records.length);
        return EsmFile.load(new EsmReader(concat(parts)));
    }

    private static byte[] sndgRecord(String id, Integer type, String cnam, String snam,
                                     byte[]... extraSubs) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        if (id != null) {
            sub(subs, "NAME", str(id));
        }
        if (type != null) {
            sub(subs, "DATA", intBytes(type));
        }
        if (cnam != null) {
            sub(subs, "CNAM", str(cnam));
        }
        if (snam != null) {
            sub(subs, "SNAM", str(snam));
        }
        for (byte[] extra : extraSubs) {
            subs.write(extra, 0, extra.length);
        }
        return record("SNDG", subs.toByteArray());
    }

    private static List<CombatSoundRules.SoundGen> rows(EsmFile file) {
        return new ArrayList<>(file.soundGens.values());
    }

    @Test
    void parsesAllSubsLowercaseKeyAndResolverHits() {
        EsmFile file = load(sndgRecord("RatMoanGen", CombatSoundRules.SNDG_MOAN,
            "rat", "rat moan"));
        CombatSoundRules.SoundGen row = file.soundGens.get("ratmoangen");
        assertNotNull(row);
        assertNull(file.soundGens.get("RatMoanGen"), "soundGens keys are lowercase");
        assertEquals("RatMoanGen", row.id());
        assertEquals("rat", row.creature());
        assertEquals(CombatSoundRules.SNDG_MOAN, row.type());
        assertEquals("rat moan", row.sound());
        assertEquals("rat moan", CombatSoundRules.resolveSoundGen(
            rows(file), "rat", null, CombatSoundRules.SNDG_MOAN, new Random(1)));
        assertEquals("", CombatSoundRules.resolveSoundGen(
            rows(file), "wolf", null, CombatSoundRules.SNDG_MOAN, new Random(1)));
    }

    @Test
    void missingCnamIsFallbackRow() {
        EsmFile file = load(sndgRecord("AnyRoar", CombatSoundRules.SNDG_ROAR,
            null, "any roar"));
        CombatSoundRules.SoundGen row = file.soundGens.get("anyroar");
        assertNotNull(row);
        assertEquals("", row.creature());
        assertEquals("any roar", CombatSoundRules.resolveSoundGen(
            rows(file), "wolf", null, CombatSoundRules.SNDG_ROAR, new Random(1)));
    }

    @Test
    void deleErasesEarlierRowAndResyncs() {
        EsmFile file = load(
            sndgRecord("DoomedGen", CombatSoundRules.SNDG_LAND, "rat", "rat land"),
            sndgRecord("DoomedGen", null, null, null, subBytes("DELE", new byte[0])),
            sndgRecord("KeptGen", CombatSoundRules.SNDG_SCREAM, "rat", "rat scream"));
        assertNull(file.soundGens.get("doomedgen"));
        assertNotNull(file.soundGens.get("keptgen"));
        assertEquals(1, file.soundGens.size());
    }

    @Test
    void missingDataIsNotStoredAndNextRecordParses() {
        EsmFile file = load(
            sndgRecord("BareGen", null, "rat", "rat moan"),
            sndgRecord("KeptGen", CombatSoundRules.SNDG_MOAN, "rat", "rat moan"));
        assertEquals(1, file.soundGens.size());
        assertNull(file.soundGens.get("baregen"));
        assertNotNull(file.soundGens.get("keptgen"));
    }

    @Test
    void laterRecordSameIdWins() {
        EsmFile file = load(
            sndgRecord("RatGen", CombatSoundRules.SNDG_MOAN, "rat", "old moan"),
            sndgRecord("RatGen", CombatSoundRules.SNDG_MOAN, "rat", "new moan"));
        assertEquals(1, file.soundGens.size());
        assertEquals("new moan", file.soundGens.get("ratgen").sound());
    }

    @Test
    void unknownSubrecordIsSkipped() {
        EsmFile file = load(sndgRecord("RatGen", CombatSoundRules.SNDG_MOAN,
            "rat", "rat moan", subBytes("XXXX", str("junk"))));
        CombatSoundRules.SoundGen row = file.soundGens.get("ratgen");
        assertNotNull(row);
        assertEquals("rat moan", row.sound());
    }
}

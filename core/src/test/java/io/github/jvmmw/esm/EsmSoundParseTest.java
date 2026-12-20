package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Batch-next10 slice 1: SOUN parse into the parent-owned
 * {@code EsmFile.sounds} map and raw {@code EsmSound} fields.
 *
 * <p>Upstream anchors @ f4bec41: loadsoun.hpp:15-30 (SOUNstruct);
 * loadsoun.cpp:16-53 (NAME/FNAM/DATA/DELE load) and :69-77
 * (blank defaults volume 128, minRange 0, maxRange 255);
 * soundbuffer.cpp:181 (pow10 volume decode), :182-196 (ranges).
 *
 * <p>Parent-owned wiring this file targets (does not compile
 * until it lands): new {@code EsmSound} (id, sound, raw volume,
 * minRange, maxRange, decodedVolume()); {@code EsmFile.sounds}
 * beside {@code spells}; SOUN dispatch beside SPEL in all three
 * loaders and {@code readSound} mirroring {@code readSpell}
 * (NAME/FNAM via getHString, DATA as 3x getU8 guarded by
 * leftSub + skipRestOfSub, DELE/unknown subs skipped,
 * lowercase-key put). Parse fixtures reuse the MagicParseTest
 * synthetic builders (recHeader/sub/record/concat) driving the
 * real EsmFile.load(new EsmReader(bytes)).
 *
 * <p>Limitation notes (contract deferred halves): parse and raw
 * decode only here. OpenAL distance attenuation/fade, pitch,
 * GMST default min/max values, and master/sfx volume factors
 * are deferred (decoded-only gain is the documented
 * divergence); range remapping at play time is not covered.
 * Java house style tolerates missing NAME/DATA and DELE
 * without failing the load, where upstream loadsoun.cpp:49-52
 * fails missing NAME, and missing DATA unless DELE; the DELE
 * case below pins only that tolerance and resync.
 */
class EsmSoundParseTest {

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

    private static byte[] dataSub(int volume, int minRange, int maxRange) {
        return subBytes("DATA", new byte[] {(byte) volume, (byte) minRange, (byte) maxRange});
    }

    private static byte[] soundRecord(String id, String fnam, byte[]... extraSubs) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        if (id != null) {
            sub(subs, "NAME", str(id));
        }
        if (fnam != null) {
            sub(subs, "FNAM", str(fnam));
        }
        for (byte[] extra : extraSubs) {
            subs.write(extra, 0, extra.length);
        }
        return record("SOUN", subs.toByteArray());
    }

    private static double decoded(int volume) {
        return Math.pow(10.0, (volume / 255.0 * 3348.0 - 3348.0) / 2000.0);
    }

    @Test
    void soundParsesLowercaseKeyRawFieldsAndDecodedVolumeOne() {
        EsmFile file = load(soundRecord("LockedDoor", "fx/lockdoor.wav",
            dataSub(255, 10, 200)));
        EsmSound sound = file.sounds.get("lockeddoor");
        assertNotNull(sound);
        assertNull(file.sounds.get("LockedDoor"), "sounds keys are lowercase");
        assertEquals("LockedDoor", sound.id);
        assertEquals("fx/lockdoor.wav", sound.sound);
        assertEquals(255, sound.volume);
        assertEquals(10, sound.minRange);
        assertEquals(200, sound.maxRange);
        assertEquals(1.0, sound.decodedVolume(), 1e-6);
    }

    @Test
    void sound128DecodesWithPow10Formula() {
        EsmFile file = load(soundRecord("Disarm Trap", "fx/disarm.wav",
            dataSub(128, 0, 0)));
        EsmSound sound = file.sounds.get("disarm trap");
        assertNotNull(sound);
        assertEquals("Disarm Trap", sound.id);
        assertEquals("fx/disarm.wav", sound.sound);
        assertEquals(128, sound.volume);
        assertEquals(0, sound.minRange);
        assertEquals(0, sound.maxRange);
        assertEquals(decoded(128), sound.decodedVolume(), 1e-6);
    }

    @Test
    void missingDataKeepsBlankDefaults() {
        // No DATA subrecord: tolerated in Java house style, the
        // blank values from loadsoun.cpp:69-77 @ f4bec41 stand.
        EsmFile file = load(soundRecord("Bare Sound", "fx/bare.wav"));
        EsmSound sound = file.sounds.get("bare sound");
        assertNotNull(sound);
        assertEquals("Bare Sound", sound.id);
        assertEquals("fx/bare.wav", sound.sound);
        assertEquals(128, sound.volume);
        assertEquals(0, sound.minRange);
        assertEquals(255, sound.maxRange);
        assertEquals(decoded(128), sound.decodedVolume(), 1e-6);
    }

    @Test
    void deleRecordLoadsAndFollowingSoundStillParses() {
        // DELE is skipped without failing the load
        // (loadsoun.cpp:39-42 @ f4bec41); the next record resyncs.
        EsmFile file = load(
            soundRecord("Doomed Sound", null, subBytes("DELE", new byte[0])),
            soundRecord("LockedDoor", "fx/lockdoor.wav", dataSub(255, 10, 200)));
        EsmSound sound = file.sounds.get("lockeddoor");
        assertNotNull(sound);
        assertEquals("fx/lockdoor.wav", sound.sound);
        assertEquals(255, sound.volume);
    }

    @Test
    void missingNameIsToleratedAndNotStored() {
        EsmFile file = load(
            soundRecord(null, "fx/nameless.wav", dataSub(255, 10, 200)),
            soundRecord("LockedDoor", "fx/lockdoor.wav", dataSub(255, 10, 200)));
        assertEquals(1, file.sounds.size());
        assertNull(file.sounds.get(""));
        assertNotNull(file.sounds.get("lockeddoor"));
    }

    @Test
    void unknownSubrecordIsSkipped() {
        EsmFile file = load(soundRecord("LockedDoor", "fx/lockdoor.wav",
            subBytes("XXXX", str("junk")), dataSub(255, 10, 200)));
        EsmSound sound = file.sounds.get("lockeddoor");
        assertNotNull(sound);
        assertEquals("fx/lockdoor.wav", sound.sound);
        assertEquals(255, sound.volume);
        assertEquals(10, sound.minRange);
        assertEquals(200, sound.maxRange);
    }
}

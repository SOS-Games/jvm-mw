package io.github.jvmmw.save;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Hand-computed TES3 {@code FORM} gate fixtures: the same minimal
 * {@code PLAY} record (wide FRMR + NAME + DATA/POS_ + 27 skill
 * STBA + 8 attribute STBA + 3 dynamic STBA/STCU) under each format
 * version. Upstream loads 5..37 ({@code formatversion.hpp:34,36}
 * {@code @ f4bec41}), but converted layouts vary below 31, so
 * 31..37 converts and everything else is refused before a snapshot.
 */
class OmwSaveConverterVersionGateTest {

    private static void le32(ByteArrayOutputStream out, int value) {
        out.write(value & 0xff);
        out.write((value >>> 8) & 0xff);
        out.write((value >>> 16) & 0xff);
        out.write((value >>> 24) & 0xff);
    }

    private static byte[] le32(int value) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        le32(out, value);
        return out.toByteArray();
    }

    private static byte[] lef(float value) {
        return le32(Float.floatToIntBits(value));
    }

    private static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : parts) {
            out.writeBytes(part);
        }
        return out.toByteArray();
    }

    private static byte[] sub(String name, byte[] payload) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(name.getBytes(StandardCharsets.US_ASCII));
        le32(out, payload.length);
        out.writeBytes(payload);
        return out.toByteArray();
    }

    private static byte[] record(String type, byte[]... subs) {
        byte[] payload = concat(subs);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(type.getBytes(StandardCharsets.US_ASCII));
        le32(out, payload.length);
        le32(out, 0);
        le32(out, 0);
        out.writeBytes(payload);
        return out.toByteArray();
    }

    private static byte[] refUnsized(String value) {
        byte[] text = value.getBytes(StandardCharsets.UTF_8);
        byte[] out = new byte[1 + text.length];
        out[0] = 2;
        System.arraycopy(text, 0, out, 1, text.length);
        return out;
    }

    private static byte[] playRecord() {
        ByteArrayOutputStream play = new ByteArrayOutputStream();
        play.writeBytes(sub("FRMR", concat(le32(1), le32(-1))));
        play.writeBytes(sub("NAME", refUnsized("player")));
        play.writeBytes(sub("DATA", new byte[24]));
        play.writeBytes(sub("POS_", new byte[24]));
        for (int s = 0; s < 27; s++) {
            play.writeBytes(sub("STBA", lef(10f)));
        }
        for (int a = 0; a < 8; a++) {
            play.writeBytes(sub("STBA", lef(40f)));
        }
        for (int d = 0; d < 3; d++) {
            play.writeBytes(sub("STBA", lef(50f)));
            play.writeBytes(sub("STCU", lef(45f)));
        }
        return record("PLAY", play.toByteArray());
    }

    private static byte[] saveWithVersion(int version) {
        return concat(record("TES3", sub("FORM", le32(version))), playRecord());
    }

    @Test
    void gateConstantsPinUpstreamRange() {
        assertEquals(31, OmwSaveConverter.MIN_SUPPORTED_FORMAT_VERSION);
        assertEquals(37, OmwSaveConverter.MAX_SUPPORTED_FORMAT_VERSION);
        assertEquals(SaveFormat.OPENMW_CURRENT_FORMAT_VERSION,
            OmwSaveConverter.MAX_SUPPORTED_FORMAT_VERSION);
    }

    @Test
    void acceptsEveryVersionFrom31To37() throws IOException {
        for (int version = 31; version <= 37; version++) {
            var result = OmwSaveConverter.convert(
                saveWithVersion(version), OmwSaveConverter.PlayerBase.empty());
            assertNotNull(result.snapshot(), "version " + version);
            assertEquals(27, result.snapshot().skills().size(), "version " + version);
            int pinned = version;
            assertTrue(result.notes().stream()
                    .anyMatch(n -> n.contains("formatVersion=" + pinned)),
                "version " + version + " notes: " + result.notes());
        }
    }

    @Test
    void refusesVersion30JustBelowGate() {
        IOException error = assertThrows(IOException.class,
            () -> OmwSaveConverter.convert(saveWithVersion(30),
                OmwSaveConverter.PlayerBase.empty()));
        assertTrue(error.getMessage().contains("version 30"), error.getMessage());
        assertTrue(error.getMessage().contains("31..37"), error.getMessage());
    }

    @Test
    void refusesOlderDifferentialVersions() {
        // 5 upstream min, 7 packed creature flags, 10 int stats,
        // 18 no WWAT/WWSK, 23 plain RefIds, 24 PLCE RefId,
        // 26 SPAC/CIDX cell ids.
        for (int version : new int[] {5, 7, 10, 18, 23, 24, 26}) {
            IOException error = assertThrows(IOException.class,
                () -> OmwSaveConverter.convert(saveWithVersion(version),
                    OmwSaveConverter.PlayerBase.empty()),
                "version " + version);
            assertTrue(error.getMessage().contains("version " + version),
                error.getMessage());
        }
    }

    @Test
    void refusesFutureZeroAndMissingForm() {
        assertThrows(IOException.class,
            () -> OmwSaveConverter.convert(saveWithVersion(38),
                OmwSaveConverter.PlayerBase.empty()));
        assertThrows(IOException.class,
            () -> OmwSaveConverter.convert(saveWithVersion(0),
                OmwSaveConverter.PlayerBase.empty()));
        byte[] missingForm = concat(record("TES3"), playRecord());
        IOException error = assertThrows(IOException.class,
            () -> OmwSaveConverter.convert(missingForm,
                OmwSaveConverter.PlayerBase.empty()));
        assertTrue(error.getMessage().contains("version 0"), error.getMessage());
    }
}

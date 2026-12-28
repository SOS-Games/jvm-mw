package io.github.jvmmw.save;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * DTIM capture: the per-ref CreatureStats tail of a {@code CSTA}
 * ref carries the {@code AFLG} Dead bit ({@code 0x0001},
 * {@code creaturestats.hpp:55 @ f4bec41}) and the {@code DTIM}
 * {@code mTimeOfDeath} stamp (float hour + int32 day,
 * {@code timestamp.cpp:9}; load defaults 0/0,
 * {@code creaturestats.cpp:101-104}). The converter used to skip
 * that tail wholesale; now a dead bit or a well-formed
 * {@code DTIM} captures a {@link CellStateRemainders.DeadStamp}
 * row keyed like the other remainder sinks, and the rest of the
 * tail (and the following ref) still parses.
 */
class OmwSaveConverterDtimTest {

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

    private static byte[] obje() {
        return sub("OBJE", le32(0));
    }

    private static byte[] frmWide(int index, int content) {
        return sub("FRMR", concat(le32(index), le32(content)));
    }

    private static byte[] data(float x, float y, float z) {
        return sub("DATA", concat(lef(x), lef(y), lef(z), lef(0f), lef(0f), lef(0f)));
    }

    private static byte[] dtime(float hour, int day) {
        return sub("DTIM", concat(lef(hour), le32(day)));
    }

    private static byte[] csta(byte[]... subs) {
        return record("CSTA", subs);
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

    private static byte[] tes3() {
        return record("TES3", sub("FORM", le32(37)));
    }

    @Test
    void deadBitAndDtimCapturedFromRefTail() throws IOException {
        // dead_guard: AFLG Dead|Died (0x5) + DTIM 7.5h day 1234,
        // junk tail subs around them. live_guard: AFLG TalkedTo
        // only (0x10), no DTIM -> no row. dead_no_stamp: AFLG Dead
        // only -> row with hasTimeOfDeath false (upstream 0/0).
        // stamped_alive: DTIM only -> row, dead false.
        byte[] cell = csta(
            sub("NAME", refUnsized("crypt")),
            sub("HFOW", le32(0)),
            obje(),
            frmWide(700, 2),
            sub("NAME", refUnsized("dead_guard")),
            sub("NAM9", le32(1)),
            data(1f, 2f, 3f),
            sub("ENAB", le32(1)),
            sub("GOLD", le32(25)),
            sub("AFLG", le32(0x0005)),
            dtime(7.5f, 1234),
            sub("SPEL", refUnsized("firebite")),
            obje(),
            frmWide(701, 2),
            sub("NAME", refUnsized("live_guard")),
            sub("NAM9", le32(1)),
            data(4f, 5f, 6f),
            sub("ENAB", le32(1)),
            sub("AFLG", le32(0x0010)),
            obje(),
            frmWide(702, 2),
            sub("NAME", refUnsized("dead_no_stamp")),
            sub("NAM9", le32(1)),
            data(7f, 8f, 9f),
            sub("AFLG", le32(0x0001)),
            obje(),
            frmWide(703, 2),
            sub("NAME", refUnsized("stamped_alive")),
            sub("NAM9", le32(1)),
            data(10f, 11f, 12f),
            dtime(9f, 40));
        byte[] save = concat(tes3(), playRecord(), cell);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());

        assertEquals(List.of(
                new CellStateRemainders.DeadStamp("I:crypt",
                    "700:dead_guard:1.0:2.0:3.0", 700, 2, "dead_guard",
                    true, true, 7.5f, 1234),
                new CellStateRemainders.DeadStamp("I:crypt",
                    "702:dead_no_stamp:7.0:8.0:9.0", 702, 2, "dead_no_stamp",
                    true, false, 0f, 0),
                new CellStateRemainders.DeadStamp("I:crypt",
                    "703:stamped_alive:10.0:11.0:12.0", 703, 2, "stamped_alive",
                    false, true, 9f, 40)),
            result.cellRemainders().deadStamps());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("cellSkipped=0")));
        // Section lookup keys on cell + DATA-pose takeKey.
        assertTrue(CellStateRemainderSection.deadStampFor(
            result.cellRemainders(), "I:crypt",
            "700:dead_guard:1.0:2.0:3.0").isPresent());
        assertTrue(CellStateRemainderSection.deadStampFor(
            result.cellRemainders(), "I:other",
            "700:dead_guard:1.0:2.0:3.0").isEmpty());
    }

    @Test
    void shortTailSubsDoNotCapture() throws IOException {
        // Malformed AFLG (<4 bytes) and DTIM (<8 bytes) capture
        // nothing and do not disturb the boundary skip.
        byte[] cell = csta(
            sub("NAME", refUnsized("crypt")),
            sub("HFOW", le32(0)),
            obje(),
            frmWide(710, 2),
            sub("NAME", refUnsized("broken_guard")),
            sub("NAM9", le32(1)),
            data(1f, 1f, 1f),
            sub("AFLG", new byte[] {1}),
            sub("DTIM", lef(7.5f)));
        byte[] save = concat(tes3(), playRecord(), cell);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());

        assertTrue(result.cellRemainders().deadStamps().isEmpty());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("cellSkipped=0")));
    }
}

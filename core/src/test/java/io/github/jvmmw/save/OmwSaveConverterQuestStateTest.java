package io.github.jvmmw.save;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Hand-computed {@code QUES} conversion fixture: QuestState is
 * YETO topic RefId + QSTA int32 index + QFIN uchar finished
 * ({@code queststate.cpp:9-21 @ f4bec41}, types at
 * {@code queststate.hpp:16-18}); the converter must land the index
 * in {@link SaveSnapshot#journalStages()} (lowercased keys, matching
 * the native convention), count finished quests, and drop
 * malformed/short records fail-open.
 */
class OmwSaveConverterQuestStateTest {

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

    private static byte[] refString(String value) {
        byte[] text = value.getBytes(StandardCharsets.UTF_8);
        byte[] out = new byte[1 + text.length];
        out[0] = 2;
        System.arraycopy(text, 0, out, 1, text.length);
        return out;
    }

    private static byte[] refFormId(int index, int content) {
        return concat(new byte[] {3}, le32(index), le32(content));
    }

    private static byte[] quest(byte[] yeto, byte[] qsta, byte[] qfin) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (yeto != null) {
            out.writeBytes(sub("YETO", yeto));
        }
        if (qsta != null) {
            out.writeBytes(sub("QSTA", qsta));
        }
        if (qfin != null) {
            out.writeBytes(sub("QFIN", qfin));
        }
        return record("QUES", out.toByteArray());
    }

    private static byte[] playRecord() {
        ByteArrayOutputStream play = new ByteArrayOutputStream();
        play.writeBytes(sub("FRMR", concat(le32(1), le32(-1))));
        play.writeBytes(sub("NAME", refString("player")));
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

    private static byte[] syntheticSave() {
        byte[] tes3 = record("TES3", sub("FORM", le32(37)));
        // a1_test: stage 30, finished. A2_Test: stage 10 (key lowercases).
        // fresh_quest: stage 0 kept. dup_quest: last record (stage 7) wins.
        byte[] q1 = quest(refString("a1_test"), le32(30), new byte[] {1});
        byte[] q2 = quest(refString("A2_Test"), le32(10), new byte[] {0});
        byte[] q3 = quest(refString("fresh_quest"), le32(0), null);
        byte[] q4 = quest(refString("dup_quest"), le32(3), new byte[] {0});
        byte[] q5 = quest(refString("dup_quest"), le32(7), new byte[] {1});
        // Malformed (fail-open drops): no QSTA, short QSTA, no YETO,
        // non-string (FormId) YETO.
        byte[] bad1 = quest(refString("no_stage"), null, new byte[] {0});
        byte[] bad2 = quest(refString("short_stage"), new byte[] {1, 2}, new byte[] {0});
        byte[] bad3 = quest(null, le32(5), new byte[] {0});
        byte[] bad4 = quest(refFormId(1, 0), le32(5), new byte[] {0});
        return concat(tes3, playRecord(), q1, q2, q3, q4, q5, bad1, bad2, bad3, bad4);
    }

    @Test
    void convertsQuestStagesSkippingMalformed() throws IOException {
        var result = OmwSaveConverter.convert(
            syntheticSave(), OmwSaveConverter.PlayerBase.empty());
        SaveSnapshot s = result.snapshot();

        assertEquals(Map.of("a1_test", 30, "a2_test", 10, "fresh_quest", 0, "dup_quest", 7),
            s.journalStages());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("quests=4")));
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("questSkipped=4")));
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("questsFinished=2")));

        // Native sink round-trips the converted stages unchanged.
        SaveSnapshot roundTripped = SaveFormat.deserialize(SaveFormat.serialize(s));
        assertEquals(Map.of("a1_test", 30, "a2_test", 10, "fresh_quest", 0, "dup_quest", 7),
            roundTripped.journalStages());
    }

    @Test
    void absentQuestRecordsYieldEmptyStages() throws IOException {
        byte[] tes3 = record("TES3", sub("FORM", le32(37)));
        byte[] save = concat(tes3, playRecord());
        var result = OmwSaveConverter.convert(
            save, OmwSaveConverter.PlayerBase.empty());
        assertEquals(Map.of(), result.snapshot().journalStages());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("questSkipped=0")));
    }
}

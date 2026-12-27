package io.github.jvmmw.save;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Hand-computed {@code DIAS} conversion fixture: DialogueState is
 * TOPI topic RefIds, then FACT{REA2 RefId + INTV int32} groups
 * ({@code dialoguestate.cpp:9-26 @ f4bec41}); ids are lowercase
 * ({@code dialoguestate.hpp:18,22}), written once after the
 * JOUR/QUES records ({@code statemanagerimp.cpp:313-314}), so DIAS
 * topics merge after JOUR-derived ones. The converter must land
 * both in {@link SaveSnapshot#knownTopics()} /
 * {@link SaveSnapshot#changedFactionReactions()} and drop
 * malformed/short pieces fail-open.
 */
class OmwSaveConverterDialogueStateTest {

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

    private static byte[] topi(String topic) {
        return sub("TOPI", refString(topic));
    }

    private static byte[] fact(String faction) {
        return sub("FACT", refString(faction));
    }

    private static byte[] rea2(String faction) {
        return sub("REA2", refString(faction));
    }

    private static byte[] intv(int value) {
        return sub("INTV", le32(value));
    }

    private static byte[] dias(byte[]... subs) {
        return record("DIAS", subs);
    }

    private static byte[] jourTopic(String topic) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(sub("JETY", le32(1)));
        out.writeBytes(sub("YETO", refString(topic)));
        out.writeBytes(sub("TEXT", "hi".getBytes(StandardCharsets.UTF_8)));
        return record("JOUR", out.toByteArray());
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

    private static byte[] tes3() {
        return record("TES3", sub("FORM", le32(37)));
    }

    @Test
    void convertsDialogueStateMergingJourTopics() throws IOException {
        // JOUR topic first (mixed case lowercases into the sink);
        // DIAS topics follow in file order, the duplicate merges.
        byte[] dias = dias(
            topi("Meyena"),
            topi("greeting"),
            topi("stuff"),
            fact("Fighters Guild"),
            rea2("Mages Guild"), intv(13),
            rea2("thieves guild"), intv(-5),
            fact("mages guild"),
            rea2("fighters guild"), intv(7));
        byte[] save = concat(tes3(), playRecord(), jourTopic("Greeting"), dias);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());
        SaveSnapshot s = result.snapshot();

        assertEquals(List.of("greeting", "meyena", "stuff"), s.knownTopics());
        Map<String, Map<String, Integer>> expected = Map.of(
            "fighters guild", Map.of("mages guild", 13, "thieves guild", -5),
            "mages guild", Map.of("fighters guild", 7));
        assertEquals(expected, s.changedFactionReactions());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("factionReactions=3")));
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("dialogueSkipped=0")));

        // Native sink round-trips the converted state (topics sort
        // on write, so compare as a set).
        SaveSnapshot roundTripped = SaveFormat.deserialize(SaveFormat.serialize(s));
        assertEquals(Set.of("greeting", "meyena", "stuff"),
            Set.copyOf(roundTripped.knownTopics()));
        assertEquals(expected, roundTripped.changedFactionReactions());
    }

    @Test
    void duplicatePairsAndRecordsLastWins() throws IOException {
        byte[] first = dias(
            topi("t1"),
            fact("f1"), rea2("f2"), intv(1), rea2("f3"), intv(2));
        byte[] second = dias(
            topi("t2"),
            fact("f1"), rea2("f2"), intv(9),
            fact("f4"), rea2("f5"), intv(3), rea2("f5"), intv(4));
        byte[] save = concat(tes3(), playRecord(), first, second);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());
        SaveSnapshot s = result.snapshot();

        assertEquals(List.of("t1", "t2"), s.knownTopics());
        assertEquals(Map.of(
                "f1", Map.of("f2", 9, "f3", 2),
                "f4", Map.of("f5", 4)),
            s.changedFactionReactions());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("factionReactions=3")));
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("dialogueSkipped=0")));
    }

    @Test
    void dropsMalformedDialogueStateFailOpen() throws IOException {
        // Hand-counted drops: FormId TOPI (1), empty TOPI (2),
        // orphan INTV (3), REA2 flushed by next FACT (4), short
        // INTV (5), pair under FormId FACT (6), FormId REA2 pair
        // (7), trailing REA2 without INTV (8). The one valid pair
        // and topic survive.
        byte[] dias = dias(
            sub("TOPI", refFormId(1, 0)),
            topi(""),
            topi("kept_topic"),
            intv(5),
            fact("good_faction"),
            rea2("good_other"), intv(11),
            rea2("no_value"),
            fact("next_faction"),
            rea2("short_value"), sub("INTV", new byte[] {1, 2}),
            sub("FACT", refFormId(2, 0)),
            rea2("orphan_other"), intv(3),
            sub("REA2", refFormId(3, 0)), intv(4),
            fact("tail_faction"),
            rea2("tail_other"));
        byte[] save = concat(tes3(), playRecord(), dias);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());
        SaveSnapshot s = result.snapshot();

        assertEquals(List.of("kept_topic"), s.knownTopics());
        assertEquals(Map.of("good_faction", Map.of("good_other", 11)),
            s.changedFactionReactions());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("factionReactions=1")));
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("dialogueSkipped=8")));
    }

    @Test
    void absentDialogueStateYieldsEmptyState() throws IOException {
        byte[] save = concat(tes3(), playRecord());
        var result = OmwSaveConverter.convert(
            save, OmwSaveConverter.PlayerBase.empty());
        assertEquals(List.of(), result.snapshot().knownTopics());
        assertEquals(Map.of(), result.snapshot().changedFactionReactions());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("factionReactions=0")));
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("dialogueSkipped=0")));
    }
}

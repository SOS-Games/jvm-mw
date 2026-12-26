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
 * Hand-computed {@code FARE} conversion fixture: per-faction
 * reputation is int32 written only when nonzero
 * ({@code npcstats.cpp:93-94 @ f4bec41}, type at
 * {@code npcstats.hpp:27}); the converter must land it in
 * {@link SaveSnapshot#factionReputations()} and skip zero/absent.
 */
class OmwSaveConverterFactionReputationTest {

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

    private static byte[] faction(String id, Integer expelled, Integer rank, Integer rep) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(sub("FACT", refString(id)));
        if (expelled != null) {
            out.writeBytes(sub("FAEX", le32(expelled)));
        }
        if (rank != null) {
            out.writeBytes(sub("FARA", le32(rank)));
        }
        if (rep != null) {
            out.writeBytes(sub("FARE", le32(rep)));
        }
        return out.toByteArray();
    }

    private static byte[] syntheticSave() {
        byte[] tes3 = record("TES3", sub("FORM", le32(37)));
        ByteArrayOutputStream play = new ByteArrayOutputStream();
        play.writeBytes(sub("FRMR", concat(le32(1), le32(-1))));
        play.writeBytes(sub("NAME", refString("player")));
        play.writeBytes(sub("DATA", new byte[24]));
        byte[] pos = new byte[24];
        play.writeBytes(sub("POS_", pos));
        // NpcStats factions (upstream write order FAEX, FARA, FARE):
        // fighters: rank 2, rep 17. mages: rank 0, rep -5 (negative kept).
        // thieves: expelled, rank 1, no FARE. zero guild: FARE 0 only.
        play.writeBytes(faction("fighters guild", null, 2, 17));
        play.writeBytes(faction("mages guild", null, 0, -5));
        play.writeBytes(faction("thieves guild", 1, 1, null));
        play.writeBytes(faction("zero guild", null, null, 0));
        for (int s = 0; s < 27; s++) {
            play.writeBytes(sub("STBA", lef(10f)));
        }
        // CreatureStats: 8 attributes, health/magicka/fatigue dynamics.
        for (int a = 0; a < 8; a++) {
            play.writeBytes(sub("STBA", lef(40f)));
        }
        for (int d = 0; d < 3; d++) {
            play.writeBytes(sub("STBA", lef(50f)));
            play.writeBytes(sub("STCU", lef(45f)));
        }
        return concat(tes3, record("PLAY", play.toByteArray()));
    }

    @Test
    void convertsFactionReputationsSkippingZeroAndAbsent() throws IOException {
        var result = OmwSaveConverter.convert(
            syntheticSave(), OmwSaveConverter.PlayerBase.empty());
        SaveSnapshot s = result.snapshot();

        assertEquals(Map.of("fighters guild", 17, "mages guild", -5),
            s.factionReputations());
        assertEquals(Map.of("fighters guild", 2, "mages guild", 0, "thieves guild", 1),
            s.factionRanks());
        assertEquals(Set.of("thieves guild"), s.expelledFactions());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("factionReps=2")));

        // Native sink round-trips the converted reputations unchanged.
        SaveSnapshot roundTripped = SaveFormat.deserialize(SaveFormat.serialize(s));
        assertEquals(Map.of("fighters guild", 17, "mages guild", -5),
            roundTripped.factionReputations());
        assertEquals(List.of(), roundTripped.journalEntries());
    }
}

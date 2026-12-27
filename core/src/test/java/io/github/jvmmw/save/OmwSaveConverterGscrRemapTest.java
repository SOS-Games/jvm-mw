package io.github.jvmmw.save;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Batch AW W3 converter fixture: a save whose {@code TES3 MAST}
 * order is Morrowind(0), Tribunal(1) carries a {@code GSCR} ticker
 * targeting {@code FRMR(42, 1)}. With a reversed local load order
 * the converter must remap the target content file to local index
 * 0 ({@code statemanagerimp.cpp:80-99,468-470} +
 * {@code globalscript.cpp:25-29 @ f4bec41}); with the plugin missing
 * locally the target clears fail-open while the row survives; with
 * no local order (the two-arg convert) the raw save indices and
 * notes stay byte-identical.
 */
class OmwSaveConverterGscrRemapTest {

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

    private static byte[] nameSub(String id) {
        return sub("NAME", refString(id));
    }

    private static byte[] frmSub(int index, int contentFile) {
        return sub("FRMR", concat(le32(index), le32(contentFile)));
    }

    private static byte[] gscr(byte[]... subs) {
        return record("GSCR", subs);
    }

    private static byte[] playRecord() {
        ByteArrayOutputStream play = new ByteArrayOutputStream();
        play.writeBytes(sub("FRMR", concat(le32(1), le32(-1))));
        play.writeBytes(sub("NAME", refString("player")));
        play.writeBytes(sub("DATA", new byte[24]));
        play.writeBytes(sub("POS_", new byte[24]));
        for (int s = 0; s < 27; s++) {
            play.writeBytes(sub("STBA", concat(le32(Float.floatToIntBits(10f)))));
        }
        for (int a = 0; a < 8; a++) {
            play.writeBytes(sub("STBA", concat(le32(Float.floatToIntBits(40f)))));
        }
        for (int d = 0; d < 3; d++) {
            play.writeBytes(sub("STBA", concat(le32(Float.floatToIntBits(50f)))));
            play.writeBytes(sub("STCU", concat(le32(Float.floatToIntBits(45f)))));
        }
        return record("PLAY", play.toByteArray());
    }

    private static byte[] tes3WithMasters() {
        return record("TES3",
            sub("FORM", le32(37)),
            sub("MAST", "Morrowind.esm".getBytes(StandardCharsets.UTF_8)),
            sub("MAST", "Tribunal.esm".getBytes(StandardCharsets.UTF_8)));
    }

    private static byte[] ticker(int index, int contentFile) {
        return gscr(
            nameSub("Ticker"),
            concat(sub("LOCA", "x".getBytes(StandardCharsets.UTF_8)),
                sub("INTV", le32(5))),
            sub("RUN_", le32(1)),
            sub("TARG", refString("Door_01")),
            frmSub(index, contentFile));
    }

    private static final List<ScriptStateSection.SavedVar> X_VAR =
        List.of(new ScriptStateSection.SavedVar("x", (byte) 1, 5, 0f));

    @Test
    void remapsFrmrThroughLocalOrder() throws IOException {
        byte[] save = concat(tes3WithMasters(), playRecord(), ticker(42, 1));

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty(),
            List.of("Tribunal.esm", "Morrowind.esm"));

        assertEquals(
            List.of(new ScriptStateSection.SavedGlobal("ticker", true, "door_01", 42, 0, X_VAR)),
            result.snapshot().globalScripts());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("globalScriptRemapped=1")));
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("globalScriptUnmapped=0")));
    }

    @Test
    void unmappedPluginClearsTargetFailOpen() throws IOException {
        byte[] save = concat(tes3WithMasters(), playRecord(), ticker(42, 1));

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty(),
            List.of("Morrowind.esm"));

        assertEquals(
            List.of(new ScriptStateSection.SavedGlobal("ticker", true, "", 0, -1, X_VAR)),
            result.snapshot().globalScripts());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("globalScriptRemapped=0")));
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("globalScriptUnmapped=1")));
    }

    @Test
    void gatedOffKeepsRawIndicesAndNotesByteIdentical() throws IOException {
        byte[] save = concat(tes3WithMasters(), playRecord(), ticker(42, 1));
        var twoArg = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());
        var nullLocal = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty(), null);
        var emptyLocal = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty(), List.of());

        List<ScriptStateSection.SavedGlobal> raw =
            List.of(new ScriptStateSection.SavedGlobal("ticker", true, "door_01", 42, 1, X_VAR));
        assertEquals(raw, twoArg.snapshot().globalScripts());
        assertEquals(raw, nullLocal.snapshot().globalScripts());
        assertEquals(raw, emptyLocal.snapshot().globalScripts());
        assertEquals(twoArg.notes(), nullLocal.notes());
        assertEquals(twoArg.notes(), emptyLocal.notes());
    }

    @Test
    void generatedRefUntouchedWhenGatedOn() throws IOException {
        byte[] spawned = gscr(nameSub("spawned"), frmSub(7, -1));
        byte[] save = concat(tes3WithMasters(), playRecord(), ticker(42, 1), spawned);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty(),
            List.of("Tribunal.esm", "Morrowind.esm"));

        assertEquals(List.of(
                new ScriptStateSection.SavedGlobal("ticker", true, "door_01", 42, 0, X_VAR),
                new ScriptStateSection.SavedGlobal("spawned", false, "", 7, -1, List.of())),
            result.snapshot().globalScripts());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("globalScriptRemapped=1")));
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("globalScriptUnmapped=0")));
    }
}

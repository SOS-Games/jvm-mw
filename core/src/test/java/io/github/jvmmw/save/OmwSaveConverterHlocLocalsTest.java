package io.github.jvmmw.save;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Hand-computed per-ref {@code HLOC} locals fixtures (Batch AW):
 * the 1-byte {@code HLOC} flag plus {@code LOCA} rows
 * ({@code objectstate.cpp:22-26,57-61} +
 * {@code locals.cpp:9-20 @ f4bec41}; plain-string name + one
 * Format_Local value sub {@code INTV}/{@code FLTV}/{@code STTV},
 * {@code variant.cpp:132-151}), parsed verbatim into
 * {@link CellRefScriptLocals} on {@code Result.refScriptLocals()}.
 * No script id lives in the save (upstream resolves it from the
 * ref's class, {@code livecellref.cpp:71-83}), so entries key on
 * cellKey + takeKey like the other sinks. Well-formed saves keep
 * byte-identical notes; malformed rows drop and count only in the
 * conditional {@code hlocSkipped} note.
 */
class OmwSaveConverterHlocLocalsTest {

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

    private static byte[] le16(int value) {
        return new byte[] {(byte) value, (byte) (value >>> 8)};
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

    private static byte[] hloc(int flag) {
        return sub("HLOC", new byte[] {(byte) flag});
    }

    private static byte[] locaInt(String varName, int value) {
        return concat(sub("LOCA", varName.getBytes(StandardCharsets.UTF_8)),
            sub("INTV", le32(value)));
    }

    private static byte[] locaFloat(String varName, float value) {
        return concat(sub("LOCA", varName.getBytes(StandardCharsets.UTF_8)),
            sub("FLTV", lef(value)));
    }

    private static byte[] locaShort(String varName, int value) {
        return concat(sub("LOCA", varName.getBytes(StandardCharsets.UTF_8)),
            sub("STTV", le16(value)));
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
    void localsPreservedVerbatimMultipleRefsSorted() throws IOException {
        // File order beta then alpha; the holder sorts by cellKey
        // like the disabled/lock sinks. ENAB 0 right after the
        // beta HLOC block still lands in the disabled sink.
        byte[] beta = csta(
            sub("NAME", refUnsized("beta")),
            sub("HFOW", le32(0)),
            obje(),
            frmWide(5, 0),
            sub("NAME", refUnsized("scripted_door")),
            data(1f, 2f, 3f),
            hloc(1),
            locaShort("count", -3),
            locaInt("total", 400),
            locaFloat("rate", 2.5f),
            sub("ENAB", le32(0)));
        byte[] alpha = csta(
            sub("NAME", refUnsized("alpha")),
            sub("HFOW", le32(0)),
            obje(),
            frmWide(9, 2),
            sub("NAME", refUnsized("scripted_chest")),
            data(4f, 5f, 6f),
            hloc(1),
            locaInt("stage", 11),
            locaFloat("", 1.5f));
        byte[] save = concat(tes3(), playRecord(), beta, alpha);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());

        assertEquals(List.of(
                new CellRefScriptLocals.Entry("I:alpha",
                    "9:scripted_chest:4.0:5.0:6.0", 9, 2, "scripted_chest",
                    List.of(
                        new ScriptStateSection.SavedVar("stage", (byte) 1, 11, 0f),
                        new ScriptStateSection.SavedVar("", (byte) 2, 0, 1.5f))),
                new CellRefScriptLocals.Entry("I:beta",
                    "5:scripted_door:1.0:2.0:3.0", 5, 0, "scripted_door",
                    List.of(
                        new ScriptStateSection.SavedVar("count", (byte) 0, -3, 0f),
                        new ScriptStateSection.SavedVar("total", (byte) 1, 400, 0f),
                        new ScriptStateSection.SavedVar("rate", (byte) 2, 0, 2.5f)))),
            result.refScriptLocals().entries());
        assertEquals(List.of(new PlacedEnabledByCellSection.PlacedEnabledByCell(
                "I:beta", "5:scripted_door:1.0:2.0:3.0")),
            result.snapshot().placedEnabledByCell());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("cells=2")));
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("cellSkipped=0")));
        assertTrue(result.notes().stream().noneMatch(n -> n.contains("hlocSkipped")));
    }

    @Test
    void deletedRefLocalsCapturedVerbatim() throws IOException {
        byte[] cell = csta(
            sub("NAME", refUnsized("vault")),
            sub("HFOW", le32(0)),
            obje(),
            frmWide(7, 0),
            sub("NAME", refUnsized("gone_chest")),
            sub("DELE", new byte[0]),
            data(4f, 5f, 6f),
            hloc(1),
            locaInt("x", 1));
        byte[] save = concat(tes3(), playRecord(), cell);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());

        assertEquals(List.of(new CellRefScriptLocals.Entry("I:vault",
                "7:gone_chest:4.0:5.0:6.0", 7, 0, "gone_chest",
                List.of(new ScriptStateSection.SavedVar("x", (byte) 1, 1, 0f)))),
            result.refScriptLocals().entries());
        assertEquals(1, result.cellRemainders().deletedRefs().size());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("cellDeleted=1")));
    }

    @Test
    void malformedRowsFailOpenGoodVarsAndEnabSurvive() throws IOException {
        // Hand-counted hlocSkipped: short INTV (1), dangling LOCA
        // right before ENAB (2; ENAB is not eaten and still
        // disables the ref), unknown badtype value (3; its ref
        // keeps a present-but-empty entry). cellSkipped stays 0:
        // HLOC malformation never touches the AS counts.
        byte[] cell = csta(
            sub("NAME", refUnsized("vault")),
            sub("HFOW", le32(0)),
            obje(),
            frmWide(9, 0),
            sub("NAME", refUnsized("chest_1")),
            data(4f, 5f, 6f),
            hloc(1),
            locaInt("good", 11),
            sub("LOCA", "shortint".getBytes(StandardCharsets.UTF_8)),
            sub("INTV", new byte[] {1, 2}),
            sub("LOCA", "dangling".getBytes(StandardCharsets.UTF_8)),
            sub("ENAB", le32(0)),
            obje(),
            frmWide(10, 0),
            sub("NAME", refUnsized("chest_2")),
            data(7f, 8f, 9f),
            hloc(1),
            sub("LOCA", "badtype".getBytes(StandardCharsets.UTF_8)),
            sub("XXXX", le32(1)));
        byte[] save = concat(tes3(), playRecord(), cell);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());

        assertEquals(List.of(
                new CellRefScriptLocals.Entry("I:vault",
                    "10:chest_2:7.0:8.0:9.0", 10, 0, "chest_2", List.of()),
                new CellRefScriptLocals.Entry("I:vault",
                    "9:chest_1:4.0:5.0:6.0", 9, 0, "chest_1",
                    List.of(new ScriptStateSection.SavedVar("good", (byte) 1, 11, 0f)))),
            result.refScriptLocals().entries());
        assertEquals(List.of(new PlacedEnabledByCellSection.PlacedEnabledByCell(
                "I:vault", "9:chest_1:4.0:5.0:6.0")),
            result.snapshot().placedEnabledByCell());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("hlocSkipped=3")));
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("cellSkipped=0")));
    }

    @Test
    void zeroFlagHlocDiscardedButRowsConsumed() throws IOException {
        // Upstream writes HLOC only when nonzero and loads locals
        // only then (objectstate.cpp:25-26,57-61); a 0 flag counts
        // once, its LOCA row is consumed and dropped, and the
        // following ENAB still disables the ref.
        byte[] cell = csta(
            sub("NAME", refUnsized("vault")),
            sub("HFOW", le32(0)),
            obje(),
            frmWide(9, 0),
            sub("NAME", refUnsized("chest_1")),
            data(4f, 5f, 6f),
            hloc(0),
            locaInt("x", 1),
            sub("ENAB", le32(0)));
        byte[] save = concat(tes3(), playRecord(), cell);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());

        assertEquals(CellRefScriptLocals.empty(), result.refScriptLocals());
        assertEquals(List.of(new PlacedEnabledByCellSection.PlacedEnabledByCell(
                "I:vault", "9:chest_1:4.0:5.0:6.0")),
            result.snapshot().placedEnabledByCell());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("hlocSkipped=1")));
    }

    @Test
    void emptyHlocBlockKeepsEntryWithNoVariables() throws IOException {
        byte[] cell = csta(
            sub("NAME", refUnsized("vault")),
            sub("HFOW", le32(0)),
            obje(),
            frmWide(3, 1),
            sub("NAME", refUnsized("plain_ref")),
            data(0f, 0f, 0f),
            hloc(1));
        byte[] save = concat(tes3(), playRecord(), cell);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());

        assertEquals(List.of(new CellRefScriptLocals.Entry("I:vault",
                "3:plain_ref:0.0:0.0:0.0", 3, 1, "plain_ref", List.of())),
            result.refScriptLocals().entries());
        assertTrue(result.notes().stream().noneMatch(n -> n.contains("hlocSkipped")));
    }

    @Test
    void absentHlocYieldsEmptyHolderAndByteIdenticalNotes() throws IOException {
        byte[] cell = csta(
            sub("NAME", refUnsized("vault")),
            sub("HFOW", le32(0)),
            obje(),
            frmWide(9, 0),
            sub("NAME", refUnsized("chest_1")),
            data(4f, 5f, 6f),
            sub("ENAB", le32(0)));
        byte[] save = concat(tes3(), playRecord(), cell);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());

        assertEquals(CellRefScriptLocals.empty(), result.refScriptLocals());
        assertTrue(result.notes().stream()
            .anyMatch(n -> n.equals("cells=1 disabledRefs=1 placedLocks=0"
                + " cellSkipped=0 cellDeleted=0 cellSpawned=0 cellMoved=0 cellFog=0")));
        assertTrue(result.notes().stream().noneMatch(n -> n.contains("hlocSkipped")));

        var noCsta = OmwSaveConverter.convert(
            concat(tes3(), playRecord()), OmwSaveConverter.PlayerBase.empty());
        assertEquals(CellRefScriptLocals.empty(), noCsta.refScriptLocals());
    }

    @Test
    void auxConstructorsDefaultToEmptyLocals() throws IOException {
        var result = OmwSaveConverter.convert(
            concat(tes3(), playRecord()), OmwSaveConverter.PlayerBase.empty());

        var twoArg = new OmwSaveConverter.Result(result.snapshot(), result.notes());
        assertEquals(CellRefScriptLocals.empty(), twoArg.refScriptLocals());
        assertEquals(CellStateRemainders.empty(), twoArg.cellRemainders());

        var threeArg = new OmwSaveConverter.Result(
            result.snapshot(), result.notes(), CellStateRemainders.empty());
        assertEquals(CellRefScriptLocals.empty(), threeArg.refScriptLocals());

        var nulls = new OmwSaveConverter.Result(
            result.snapshot(), result.notes(), null, null);
        assertEquals(CellRefScriptLocals.empty(), nulls.refScriptLocals());
        assertEquals(CellStateRemainders.empty(), nulls.cellRemainders());
    }

    @Test
    void entryDefensivelyCopiesVariables() {
        List<ScriptStateSection.SavedVar> vars = new ArrayList<>(List.of(
            new ScriptStateSection.SavedVar("x", (byte) 1, 1, 0f)));
        var entry = new CellRefScriptLocals.Entry(
            "I:vault", "1:r:0.0:0.0:0.0", 1, 0, "r", vars);
        vars.clear();
        assertEquals(List.of(new ScriptStateSection.SavedVar("x", (byte) 1, 1, 0f)),
            entry.variables());
    }
}

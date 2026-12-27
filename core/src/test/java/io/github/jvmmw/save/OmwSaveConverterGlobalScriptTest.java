package io.github.jvmmw.save;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Hand-computed {@code GSCR} conversion fixture: GlobalScript is
 * NAME script RefId, LOCA locals (plain-string name + one Format_Local
 * Variant value sub: INTV int32, FLTV float, STTV int16;
 * {@code globalscript.cpp:11-30}, {@code locals.cpp:9-20},
 * {@code variant.cpp:132-151 @ f4bec41}), optional RUN_ int32,
 * optional TARG RefId, optional wide FRMR FormId (index +
 * contentFile). The converter must land rows in
 * {@link SaveSnapshot#globalScripts()} (lowercased ids, last record
 * wins per id) and drop malformed pieces fail-open. SavedVar type
 * tags mirror the native sink: 0 short, 1 int, 2 float
 * ({@code ScriptStateSection}).
 */
class OmwSaveConverterGlobalScriptTest {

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

    private static byte[] nameSub(String id) {
        return sub("NAME", refString(id));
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

    private static byte[] runSub(int value) {
        return sub("RUN_", le32(value));
    }

    private static byte[] targSub(String targetId) {
        return sub("TARG", refString(targetId));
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
    void convertsGlobalScriptsWithLocalsTargetAndRunning() throws IOException {
        // Ticker: mixed-case NAME/TARG lowercase into the sink; the
        // short local is a signed int16 (-3), int 400, float 2.5.
        // main: bare record (not running, no target, no locals).
        byte[] ticker = gscr(
            nameSub("Ticker"),
            locaShort("count", -3),
            locaInt("total", 400),
            locaFloat("rate", 2.5f),
            runSub(1),
            targSub("Door_01"),
            frmSub(42, 0));
        byte[] main = gscr(nameSub("main"));
        byte[] save = concat(tes3(), playRecord(), ticker, main);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());
        SaveSnapshot s = result.snapshot();

        List<ScriptStateSection.SavedGlobal> expected = List.of(
            new ScriptStateSection.SavedGlobal("ticker", true, "door_01", 42, 0, List.of(
                new ScriptStateSection.SavedVar("count", (byte) 0, -3, 0f),
                new ScriptStateSection.SavedVar("total", (byte) 1, 400, 0f),
                new ScriptStateSection.SavedVar("rate", (byte) 2, 0, 2.5f))),
            new ScriptStateSection.SavedGlobal("main", false, "", 0, -1, List.of()));
        assertEquals(expected, s.globalScripts());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("globalScripts=2")));
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("globalScriptSkipped=0")));

        // Native sink round-trips the converted rows unchanged.
        SaveSnapshot roundTripped = SaveFormat.deserialize(SaveFormat.serialize(s));
        assertEquals(expected, roundTripped.globalScripts());
    }

    @Test
    void duplicateRecordLastWinsKeepsFirstPosition() throws IOException {
        // alpha v1 (running, x=1), beta, alpha v2 (case-variant NAME,
        // not running, x=2): one alpha row at the first position
        // carrying the last record's state (QUES map idiom).
        byte[] alpha1 = gscr(nameSub("alpha"), locaInt("x", 1), runSub(1));
        byte[] beta = gscr(nameSub("beta"));
        byte[] alpha2 = gscr(nameSub("ALPHA"), locaInt("x", 2));
        byte[] save = concat(tes3(), playRecord(), alpha1, beta, alpha2);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());

        assertEquals(List.of(
                new ScriptStateSection.SavedGlobal("alpha", false, "", 0, -1,
                    List.of(new ScriptStateSection.SavedVar("x", (byte) 1, 2, 0f))),
                new ScriptStateSection.SavedGlobal("beta", false, "", 0, -1, List.of())),
            result.snapshot().globalScripts());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("globalScripts=2")));
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("globalScriptSkipped=0")));
    }

    @Test
    void dropsMalformedGlobalScriptsFailOpen() throws IOException {
        // Hand-counted drops: FormId NAME record (1), NAME-less
        // record (2), unknown local value sub (3), short INTV (4),
        // short RUN_ (5), FormId TARG (6), short FRMR (7), dangling
        // LOCA with no value sub (8). The good locals (incl. the
        // empty-name legacy row) survive on the one kept record.
        byte[] formIdName = gscr(sub("NAME", refFormId(1, 0)), locaInt("x", 1));
        byte[] nameless = gscr(runSub(1));
        byte[] partial = gscr(
            nameSub("partial"),
            locaInt("good", 11),
            sub("LOCA", "badtype".getBytes(StandardCharsets.UTF_8)),
            sub("XXXX", le32(1)),
            sub("LOCA", "shortint".getBytes(StandardCharsets.UTF_8)),
            sub("INTV", new byte[] {1, 2}),
            locaFloat("", 1.5f),
            sub("RUN_", new byte[] {1, 0}),
            sub("TARG", refFormId(9, 0)),
            sub("FRMR", le32(7)),
            sub("LOCA", "dangling".getBytes(StandardCharsets.UTF_8)));
        byte[] save = concat(tes3(), playRecord(), formIdName, nameless, partial);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());
        SaveSnapshot s = result.snapshot();

        assertEquals(List.of(
                new ScriptStateSection.SavedGlobal("partial", false, "", 0, -1, List.of(
                    new ScriptStateSection.SavedVar("good", (byte) 1, 11, 0f),
                    new ScriptStateSection.SavedVar("", (byte) 2, 0, 1.5f)))),
            s.globalScripts());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("globalScripts=1")));
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("globalScriptSkipped=8")));
    }

    @Test
    void absentGlobalScriptRecordsYieldEmptyState() throws IOException {
        byte[] save = concat(tes3(), playRecord());
        var result = OmwSaveConverter.convert(
            save, OmwSaveConverter.PlayerBase.empty());
        assertEquals(List.of(), result.snapshot().globalScripts());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("globalScripts=0")));
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("globalScriptSkipped=0")));
    }
}

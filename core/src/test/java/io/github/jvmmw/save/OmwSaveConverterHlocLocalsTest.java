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
 * conditional {@code hlocSkipped} note. Batch AX W2 extends the
 * same fixtures to {@code PLAY}-self (cellKey {@code PLAY}, CSTA
 * takeKey form) and inventory items (cellKey {@code PLAY},
 * {@code inv<keptIndex>:refId}).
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

    private static byte[] refGenerated(long value) {
        return concat(new byte[] {4}, le32((int) value), le32((int) (value >>> 32)));
    }

    private static byte[] statsTail() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (int s = 0; s < 27; s++) {
            out.writeBytes(sub("STBA", lef(10f)));
        }
        for (int a = 0; a < 8; a++) {
            out.writeBytes(sub("STBA", lef(40f)));
        }
        for (int d = 0; d < 3; d++) {
            out.writeBytes(sub("STBA", lef(50f)));
            out.writeBytes(sub("STCU", lef(45f)));
        }
        return out.toByteArray();
    }

    // PLAY record with a known self identity (FRMR 1 wide,
    // DATA pose 1,2,3) plus caller subs between DATA and the
    // npc/creature stat tail: self HLOC block, POS_, ICNT,
    // inventory entries, in file order.
    private static byte[] playCustom(byte[]... middle) {
        ByteArrayOutputStream play = new ByteArrayOutputStream();
        play.writeBytes(frmWide(1, -1));
        play.writeBytes(sub("NAME", refUnsized("player")));
        play.writeBytes(data(1f, 2f, 3f));
        for (byte[] part : middle) {
            play.writeBytes(part);
        }
        play.writeBytes(statsTail());
        return record("PLAY", play.toByteArray());
    }

    private static byte[] invItem(int frmrIndex, int content, byte[] namePayload,
                                  byte[]... rest) {
        return concat(frmWide(frmrIndex, content),
            sub("NAME", namePayload), concat(rest));
    }

    private static byte[] posSub(float x, float y, float z) {
        return sub("POS_", concat(lef(x), lef(y), lef(z), lef(0f), lef(0f), lef(0f)));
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

    // ---- Batch AX W2: PLAY-self and inventory-item HLOC ----

    @Test
    void playSelfAndInventoryHlocPreservedVerbatim() throws IOException {
        // Player self (player.cpp:11-12 + objectstate.cpp:20-26
        // @ f4bec41) keys PLAY + CSTA takeKey form; the scripted
        // ring is the second KEPT inventory item (open index 2,
        // generated entry between them drops), so it keys
        // inv1:... -- the kept-index keying openToKept already
        // uses for worn links. POS_ after the self HLOC block and
        // the stat tail still parse.
        byte[] play = playCustom(
            hloc(1),
            locaInt("level", 7),
            locaFloat("favor", 1.25f),
            posSub(10f, 20f, 30f),
            sub("ICNT", le32(3)),
            invItem(10, -1, refUnsized("plain_potion"), sub("INTV", le32(3))),
            invItem(11, -1, refGenerated(42L)),
            invItem(12, 0, refUnsized("scripted_ring"),
                sub("INTV", le32(9)),
                hloc(1),
                locaShort("slot", 2),
                locaInt("power", 55)));
        byte[] save = concat(tes3(), play);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());

        assertEquals(List.of(
                new CellRefScriptLocals.Entry("PLAY",
                    "1:player:1.0:2.0:3.0", 1, -1, "player",
                    List.of(
                        new ScriptStateSection.SavedVar("level", (byte) 1, 7, 0f),
                        new ScriptStateSection.SavedVar("favor", (byte) 2, 0, 1.25f))),
                new CellRefScriptLocals.Entry("PLAY",
                    "inv1:scripted_ring", 12, 0, "scripted_ring",
                    List.of(
                        new ScriptStateSection.SavedVar("slot", (byte) 0, 2, 0f),
                        new ScriptStateSection.SavedVar("power", (byte) 1, 55, 0f)))),
            result.refScriptLocals().entries());
        assertEquals(10f, result.snapshot().feetX(), 0.001f);
        assertEquals(20f, result.snapshot().feetY(), 0.001f);
        assertEquals(2, result.snapshot().inventory().items().size());
        assertEquals("plain_potion",
            result.snapshot().inventory().items().get(0).recordId());
        assertEquals("scripted_ring",
            result.snapshot().inventory().items().get(1).recordId());
        assertEquals(9, result.snapshot().inventory().items().get(1).chargeInt());
        assertEquals(27, result.snapshot().skills().size());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("items kept=2 skipped=1")));
        assertTrue(result.notes().stream().noneMatch(n -> n.contains("hlocSkipped")));
    }

    @Test
    void malformedPlayAndInventoryHlocFailsOpen() throws IOException {
        // Hand-counted hlocSkipped=2, CSTA-identical: short INTV in
        // the self block (consumed, good row survives, POS_ still
        // captured) and a dangling inventory LOCA right before
        // ENAB (ENAB not eaten, item kept with its good row).
        byte[] play = playCustom(
            hloc(1),
            locaInt("good", 11),
            sub("LOCA", "shortint".getBytes(StandardCharsets.UTF_8)),
            sub("INTV", new byte[] {1, 2}),
            posSub(10f, 20f, 30f),
            sub("ICNT", le32(1)),
            invItem(20, 0, refUnsized("scripted_charm"),
                hloc(1),
                locaFloat("luck", 2f),
                sub("LOCA", "dangling".getBytes(StandardCharsets.UTF_8)),
                sub("ENAB", le32(1))));
        byte[] save = concat(tes3(), play);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());

        assertEquals(List.of(
                new CellRefScriptLocals.Entry("PLAY",
                    "1:player:1.0:2.0:3.0", 1, -1, "player",
                    List.of(new ScriptStateSection.SavedVar("good", (byte) 1, 11, 0f))),
                new CellRefScriptLocals.Entry("PLAY",
                    "inv0:scripted_charm", 20, 0, "scripted_charm",
                    List.of(new ScriptStateSection.SavedVar("luck", (byte) 2, 0, 2f)))),
            result.refScriptLocals().entries());
        assertEquals(10f, result.snapshot().feetX(), 0.001f);
        assertEquals(1, result.snapshot().inventory().items().size());
        assertEquals(27, result.snapshot().skills().size());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("hlocSkipped=2")));
    }

    @Test
    void zeroFlagInventoryHlocDiscardedButItemKept() throws IOException {
        byte[] play = playCustom(
            posSub(10f, 20f, 30f),
            sub("ICNT", le32(1)),
            invItem(21, 0, refUnsized("scripted_boots"),
                hloc(0),
                locaInt("x", 1)));
        byte[] save = concat(tes3(), play);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());

        assertEquals(CellRefScriptLocals.empty(), result.refScriptLocals());
        assertEquals(1, result.snapshot().inventory().items().size());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("hlocSkipped=1")));
    }

    @Test
    void hlocOnDroppedInventoryItemDiscardedAndCounted() throws IOException {
        // Generated RefId entry: the converter already drops it
        // (skippedItems); its valid HLOC rows parse but form no
        // entry and count once.
        byte[] play = playCustom(
            posSub(10f, 20f, 30f),
            sub("ICNT", le32(1)),
            invItem(22, -1, refGenerated(7L),
                hloc(1),
                locaInt("x", 1)));
        byte[] save = concat(tes3(), play);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());

        assertEquals(CellRefScriptLocals.empty(), result.refScriptLocals());
        assertEquals(0, result.snapshot().inventory().items().size());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("items kept=0 skipped=1")));
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("hlocSkipped=1")));
    }

    @Test
    void absentPlayInventoryHlocYieldsEmptyHolderAndUnchangedNotes() throws IOException {
        byte[] play = playCustom(
            posSub(10f, 20f, 30f),
            sub("ICNT", le32(1)),
            invItem(10, -1, refUnsized("plain_potion"), sub("INTV", le32(3))));
        byte[] save = concat(tes3(), play);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());

        assertEquals(CellRefScriptLocals.empty(), result.refScriptLocals());
        assertEquals(1, result.snapshot().inventory().items().size());
        assertTrue(result.notes().stream()
            .anyMatch(n -> n.equals("items kept=1 skipped=0 worn=0")));
        assertTrue(result.notes().stream()
            .anyMatch(n -> n.equals("cells=0 disabledRefs=0 placedLocks=0"
                + " cellSkipped=0 cellDeleted=0 cellSpawned=0 cellMoved=0 cellFog=0")));
        assertTrue(result.notes().stream().noneMatch(n -> n.contains("hlocSkipped")));
    }
}

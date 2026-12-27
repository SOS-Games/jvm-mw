package io.github.jvmmw.save;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Hand-computed {@code CSTA} remainder fixtures (Batch AV):
 * deleted ({@code NAM9} 0 / {@code DELE}) and spawned (content
 * file -1) refs, {@code MVRF} moved tags, and the per-cell scalars
 * {@code WLVL}/{@code HFOW}/{@code RESP}/{@code BOUN}/{@code ANGL}/
 * {@code CNTR}/{@code FTEX} ({@code cellstate.cpp:9-31},
 * {@code timestamp.cpp:9}, {@code fogstate.cpp:59-87},
 * {@code cellstore.cpp:1029-1093 @ f4bec41}), parsed verbatim
 * into {@link CellStateRemainders}. The AS-era disabled/lock
 * sinks and notes counts ({@code cellDeleted} etc.) must stay
 * byte-identical; malformed pieces drop and count as skipped.
 */
class OmwSaveConverterCstaRemaindersTest {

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

    private static byte[] refSized(String value) {
        byte[] text = value.getBytes(StandardCharsets.UTF_8);
        return concat(new byte[] {1}, le32(text.length), text);
    }

    private static byte[] refExtCell(int x, int y) {
        return concat(new byte[] {6}, le32(x), le32(y));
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
    void deletedRefsPreservedVerbatimBothFormsSorted() throws IOException {
        // File order zeta then alpha; the holder sorts by cellKey
        // like the disabled/lock sinks. ENAB 0 on the NAM9 ref must
        // not leak into the disabled sink (AS classification kept).
        byte[] zeta = csta(
            sub("NAME", refUnsized("zeta")),
            sub("HFOW", le32(0)),
            obje(),
            frmWide(7, 0),
            sub("NAME", refUnsized("taken_scroll")),
            sub("DELE", new byte[0]),
            data(4f, 5f, 6f));
        byte[] alpha = csta(
            sub("NAME", refUnsized("alpha")),
            sub("HFOW", le32(0)),
            obje(),
            frmWide(11, 2),
            sub("NAME", refUnsized("gone_chest")),
            sub("NAM9", le32(0)),
            data(1f, -2f, 3f),
            sub("ENAB", le32(0)));
        byte[] save = concat(tes3(), playRecord(), zeta, alpha);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());

        assertEquals(List.of(
                new CellStateRemainders.DeletedRef("I:alpha",
                    "11:gone_chest:1.0:-2.0:3.0", 11, 2, "gone_chest",
                    1f, -2f, 3f, false, 0),
                new CellStateRemainders.DeletedRef("I:zeta",
                    "7:taken_scroll:4.0:5.0:6.0", 7, 0, "taken_scroll",
                    4f, 5f, 6f, true, 1)),
            result.cellRemainders().deletedRefs());
        assertEquals(List.of(), result.snapshot().placedEnabledByCell());
        assertEquals(List.of(), result.cellRemainders().spawnedRefs());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("cells=2")));
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("cellDeleted=2")));
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("cellSkipped=0")));
    }

    @Test
    void spawnedRefPreservedVerbatim() throws IOException {
        byte[] cell = csta(
            sub("NAME", refUnsized("crypt")),
            sub("HFOW", le32(0)),
            obje(),
            frmWide(900, -1),
            sub("NAME", refUnsized("spawned_rat")),
            sub("NAM9", le32(3)),
            data(1f, 2f, 3f),
            sub("ENAB", le32(0)));
        byte[] save = concat(tes3(), playRecord(), cell);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());

        assertEquals(List.of(new CellStateRemainders.SpawnedRef(
                "I:crypt", "900:spawned_rat:1.0:2.0:3.0", 900, -1,
                "spawned_rat", 1f, 2f, 3f, 3)),
            result.cellRemainders().spawnedRefs());
        assertEquals(List.of(), result.cellRemainders().deletedRefs());
        assertEquals(List.of(), result.snapshot().placedEnabledByCell());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("cellSpawned=1")));
    }

    @Test
    void movedRefsPreservedVerbatimBothTargetForms() throws IOException {
        byte[] cell = csta(
            sub("NAME", refUnsized("some interior")),
            sub("HFOW", le32(0)),
            obje(),
            frmWide(7, 0),
            sub("NAME", refUnsized("wanderer")),
            data(0f, 0f, 0f),
            sub("MVRF", concat(le32(42), le32(3))),
            sub("NAME", refExtCell(5, -2)),
            sub("MVRF", concat(le32(43), le32(-1))),
            sub("NAME", refSized("target vault")));
        byte[] save = concat(tes3(), playRecord(), cell);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());

        assertEquals(List.of(
                new CellStateRemainders.MovedRef("I:some interior", "E:5,-2", 42, 3),
                new CellStateRemainders.MovedRef("I:some interior", "I:target vault", 43, -1)),
            result.cellRemainders().movedRefs());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("cellMoved=2")));
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("cellSkipped=0")));
    }

    @Test
    void waterRespawnAndFogPreservedVerbatim() throws IOException {
        byte[] cell = csta(
            sub("NAME", refUnsized("vault")),
            sub("WLVL", lef(-123.5f)),
            sub("HFOW", le32(1)),
            sub("RESP", concat(lef(7.5f), le32(1234))),
            sub("BOUN", concat(lef(-10f), lef(-20f), lef(30f), lef(40f))),
            sub("ANGL", lef(1.25f)),
            sub("CNTR", concat(lef(3.5f), lef(-4.5f))),
            sub("FTEX", concat(le32(2), le32(-3), new byte[] {1, 2, 3, 4})),
            sub("FTEX", concat(le32(0), le32(0))));
        byte[] save = concat(tes3(), playRecord(), cell);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());

        assertEquals(List.of(new CellStateRemainders.CellScalars(
                "I:vault",
                true, -123.5f,
                true, 1,
                true, 7.5f, 1234,
                true, -10f, -20f, 30f, 40f,
                true, 1.25f,
                true, 3.5f, -4.5f,
                List.of(
                    new CellStateRemainders.FogTexture(2, -3, new byte[] {1, 2, 3, 4}),
                    new CellStateRemainders.FogTexture(0, 0, new byte[0])))),
            result.cellRemainders().cells());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("cellFog=1")));
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("cellSkipped=0")));
    }

    @Test
    void exteriorRespawnOnlyKeepsAbsentFlagsFalse() throws IOException {
        byte[] cell = csta(
            sub("NAME", refExtCell(-1, 4)),
            sub("RESP", concat(lef(0.5f), le32(9))));
        byte[] save = concat(tes3(), playRecord(), cell);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());

        assertEquals(List.of(new CellStateRemainders.CellScalars(
                "E:-1,4",
                false, 0f,
                false, 0,
                true, 0.5f, 9,
                false, 0f, 0f, 0f, 0f,
                false, 0f,
                false, 0f, 0f,
                List.of())),
            result.cellRemainders().cells());
    }

    @Test
    void malformedPiecesFailOpenAndGoodRefSurvives() throws IOException {
        // Skipped pieces: WLVL, HFOW, RESP, BOUN, FTEX, MVRF = 6.
        // The AS cellMoved count still increments for the MVRF tag
        // (its count point is unconditional); only the set drops it.
        byte[] cell = csta(
            sub("NAME", refUnsized("vault")),
            sub("WLVL", new byte[] {1, 2}),
            sub("HFOW", new byte[] {1, 2}),
            sub("RESP", lef(1f)),
            sub("BOUN", lef(1f)),
            sub("FTEX", le32(0)),
            obje(),
            frmWide(9, 0),
            sub("NAME", refUnsized("chest_1")),
            data(4f, 5f, 6f),
            sub("ENAB", le32(0)),
            sub("MVRF", le32(7)),
            sub("NAME", refExtCell(0, 0)));
        byte[] save = concat(tes3(), playRecord(), cell);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());

        assertEquals(List.of(new PlacedEnabledByCellSection.PlacedEnabledByCell(
                "I:vault", "9:chest_1:4.0:5.0:6.0")),
            result.snapshot().placedEnabledByCell());
        assertEquals(CellStateRemainders.empty(), result.cellRemainders());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("cells=1")));
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("cellSkipped=6")));
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("cellMoved=1")));
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("cellFog=0")));
    }

    @Test
    void absentCstaYieldsEmptyRemaindersAndAuxConstructorDefaults() throws IOException {
        byte[] save = concat(tes3(), playRecord());
        var result = OmwSaveConverter.convert(
            save, OmwSaveConverter.PlayerBase.empty());
        assertEquals(CellStateRemainders.empty(), result.cellRemainders());

        var aux = new OmwSaveConverter.Result(result.snapshot(), result.notes());
        assertEquals(CellStateRemainders.empty(), aux.cellRemainders());
        assertEquals(result.snapshot(), aux.snapshot());
    }

    @Test
    void fogTextureDefensivelyCopiesImage() {
        byte[] image = {9, 8, 7};
        var tex = new CellStateRemainders.FogTexture(1, 2, image);
        image[0] = 0;
        assertArrayEquals(new byte[] {9, 8, 7}, tex.imageData());
    }
}


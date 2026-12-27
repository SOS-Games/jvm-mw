package io.github.jvmmw.save;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Hand-computed {@code CSTA} conversion fixtures: NAME cellId
 * (interior string / exterior grid at format 37), CellState subs
 * (WLVL/HFOW/RESP, {@code cellstate.cpp:23-31 @ f4bec41}), then
 * OBJE ref groups (wide FRMR + NAME + loadData subs + ENAB tail,
 * {@code cellstore.cpp:146-175,1029-1044} +
 * {@code objectstate.cpp:14-51,53-80 @ f4bec41}) and MVRF tags.
 * Disabled ({@code ENAB} 0) and lock slices
 * ({@code FLTV/KNAM/TNAM/UNAM}, {@code cellref.cpp:231-245}) land
 * in the by-cell sinks keyed by cellKey + takeKey form
 * ({@code frmr:refId:pos}); deleted (NAM9 0), spawned (content
 * file -1), moved and fog pieces are counted only.
 */
class OmwSaveConverterCellStateTest {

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
    void convertsDisabledInteriorRef() throws IOException {
        byte[] cell = csta(
            sub("NAME", refSized("Balmora, Guild of Mages")),
            sub("WLVL", lef(0f)),
            sub("HFOW", le32(0)),
            sub("RESP", concat(lef(3.25f), le32(9))),
            obje(),
            frmWide(101, 0),
            sub("NAME", refUnsized("door_1")),
            data(1.5f, -2.25f, 3.0f),
            sub("ENAB", le32(0)));
        byte[] save = concat(tes3(), playRecord(), cell);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());
        SaveSnapshot s = result.snapshot();

        List<PlacedEnabledByCellSection.PlacedEnabledByCell> expected = List.of(
            new PlacedEnabledByCellSection.PlacedEnabledByCell(
                "I:Balmora, Guild of Mages", "101:door_1:1.5:-2.25:3.0"));
        assertEquals(expected, s.placedEnabledByCell());
        assertEquals(List.of(), s.placedLocksByCell());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("cells=1")));
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("disabledRefs=1")));
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("cellSkipped=0")));

        SaveSnapshot roundTripped = SaveFormat.deserialize(SaveFormat.serialize(s));
        assertEquals(expected, roundTripped.placedEnabledByCell());
    }

    @Test
    void convertsLockedExteriorRefWithZeroLock() throws IOException {
        // ZeroLock (Integer.MAX_VALUE) is the save encoding of a
        // locked level 0 (cellref.cpp:13,231-239 @ f4bec41); locked
        // derives from the raw FLTV being positive (cellref.cpp:160-163).
        byte[] cell = csta(
            sub("NAME", refExtCell(2, -3)),
            sub("HFOW", le32(0)),
            obje(),
            frmWide(55, 0),
            sub("NAME", refUnsized("exterior_door")),
            sub("FLTV", le32(Integer.MAX_VALUE)),
            sub("KNAM", refUnsized("iron_key")),
            sub("UNAM", new byte[] {1}),
            data(100f, 200f, 300f));
        byte[] save = concat(tes3(), playRecord(), cell);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());
        SaveSnapshot s = result.snapshot();

        List<PlacedLockByCellSection.PlacedLockByCell> expected = List.of(
            new PlacedLockByCellSection.PlacedLockByCell("E:2,-3",
                "55:exterior_door:100.0:200.0:300.0",
                Integer.MAX_VALUE, true, "iron_key", "", 1));
        assertEquals(expected, s.placedLocksByCell());
        assertEquals(List.of(), s.placedEnabledByCell());

        SaveSnapshot roundTripped = SaveFormat.deserialize(SaveFormat.serialize(s));
        assertEquals(expected, roundTripped.placedLocksByCell());
    }

    @Test
    void countsDeletedSpawnedMovedAndFogWithoutSinks() throws IOException {
        byte[] cell = csta(
            sub("NAME", refUnsized("some interior")),
            sub("HFOW", le32(1)),
            sub("FTEX", concat(le32(0), le32(0), new byte[] {9, 9})),
            obje(),
            frmWide(7, 0),
            sub("NAME", refUnsized("taken_scroll")),
            sub("NAM9", le32(0)),
            data(0f, 0f, 0f),
            obje(),
            frmWide(900, -1),
            sub("NAME", refUnsized("spawned_rat")),
            data(1f, 2f, 3f),
            sub("ENAB", le32(0)),
            sub("MVRF", concat(le32(7), le32(0))),
            sub("NAME", refExtCell(0, 0)));
        byte[] save = concat(tes3(), playRecord(), cell);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());
        SaveSnapshot s = result.snapshot();

        assertEquals(List.of(), s.placedEnabledByCell());
        assertEquals(List.of(), s.placedLocksByCell());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("cells=1")));
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("cellDeleted=1")));
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("cellSpawned=1")));
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("cellMoved=1")));
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("cellFog=1")));
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("cellSkipped=0")));
    }

    @Test
    void dropsBadCellAndBadRefFailOpen() throws IOException {
        // Hand-counted drops: FormId cell NAME record (1), short
        // wide FRMR ref (2). The good ref after the bad one survives.
        byte[] badCell = csta(
            sub("NAME", concat(new byte[] {3}, le32(1), le32(0))),
            obje(),
            frmWide(1, 0),
            sub("NAME", refUnsized("door_1")),
            data(1f, 1f, 1f),
            sub("ENAB", le32(0)));
        byte[] mixed = csta(
            sub("NAME", refUnsized("vault")),
            sub("HFOW", le32(0)),
            obje(),
            sub("FRMR", le32(5)),
            sub("NAME", refUnsized("broken_ref")),
            data(2f, 2f, 2f),
            obje(),
            frmWide(9, 0),
            sub("NAME", refUnsized("chest_1")),
            data(4f, 5f, 6f),
            sub("ENAB", le32(0)));
        byte[] save = concat(tes3(), playRecord(), badCell, mixed);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());
        SaveSnapshot s = result.snapshot();

        assertEquals(List.of(new PlacedEnabledByCellSection.PlacedEnabledByCell(
                "I:vault", "9:chest_1:4.0:5.0:6.0")),
            s.placedEnabledByCell());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("cells=2")));
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("cellSkipped=2")));
    }

    @Test
    void blankLockSliceEmitsNoLockRecordButTrapDoes() throws IOException {
        byte[] cell = csta(
            sub("NAME", refUnsized("crypt")),
            sub("HFOW", le32(0)),
            obje(),
            frmWide(3, 0),
            sub("NAME", refUnsized("plain_rock")),
            data(0f, 0f, 0f),
            obje(),
            frmWide(4, 0),
            sub("NAME", refUnsized("trapped_chest")),
            sub("TNAM", refUnsized("spike_trap")),
            data(7f, 8f, 9f));
        byte[] save = concat(tes3(), playRecord(), cell);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());
        SaveSnapshot s = result.snapshot();

        assertEquals(List.of(), s.placedEnabledByCell());
        assertEquals(List.of(new PlacedLockByCellSection.PlacedLockByCell("I:crypt",
                "4:trapped_chest:7.0:8.0:9.0", 0, false, "", "spike_trap", -1)),
            s.placedLocksByCell());
    }

    @Test
    void absentCellStateRecordsYieldEmpty() throws IOException {
        byte[] save = concat(tes3(), playRecord());
        var result = OmwSaveConverter.convert(
            save, OmwSaveConverter.PlayerBase.empty());
        assertEquals(List.of(), result.snapshot().placedEnabledByCell());
        assertEquals(List.of(), result.snapshot().placedLocksByCell());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("cells=0")));
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("cellSkipped=0")));
    }
}

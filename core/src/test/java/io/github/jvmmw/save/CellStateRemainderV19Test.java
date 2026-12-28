package io.github.jvmmw.save;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Batch BC W1: converter capture of spawned rot/{@code XSCL} scale
 * (clamped 0.5-2, {@code cellref.cpp:83-87,196-199 @ f4bec41}) and
 * the {@code POS_} effective pose ({@code objectstate.cpp:40-41}),
 * retained changed moved-ref bodies keyed to their {@code MVRF}
 * tags, and the gated v19 tail (pre-v19 reads keep rot 0 / scale 1
 * and no moved bodies). Fixture builders mirror
 * {@link OmwSaveConverterCstaRemaindersTest}.
 */
class CellStateRemainderV19Test {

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

    private static byte[] pose6(float x, float y, float z, float rx, float ry, float rz) {
        return concat(lef(x), lef(y), lef(z), lef(rx), lef(ry), lef(rz));
    }

    private static byte[] data6(float x, float y, float z, float rx, float ry, float rz) {
        return sub("DATA", pose6(x, y, z, rx, ry, rz));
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
    void spawnedCapturesDataRotXsclAndPosOverride() throws IOException {
        // DATA pose (1,2,3)/rot(0.1,0.2,0.3) + XSCL 1.5, then POS_
        // live pose (7,8,9)/rot(0.4,0.5,0.6): retained pose is the
        // POS_ override (objectstate.cpp:40-41); takeKey stays the
        // DATA-pose identity.
        byte[] cell = csta(
            sub("NAME", refUnsized("crypt")),
            sub("HFOW", le32(0)),
            obje(),
            frmWide(900, -1),
            sub("NAME", refUnsized("spawned_rat")),
            sub("NAM9", le32(3)),
            sub("XSCL", lef(1.5f)),
            data6(1f, 2f, 3f, 0.1f, 0.2f, 0.3f),
            sub("ENAB", le32(1)),
            sub("POS_", pose6(7f, 8f, 9f, 0.4f, 0.5f, 0.6f)));
        byte[] save = concat(tes3(), playRecord(), cell);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());

        assertEquals(List.of(new CellStateRemainders.SpawnedRef(
                "I:crypt", "900:spawned_rat:1.0:2.0:3.0", 900, -1, "spawned_rat",
                7f, 8f, 9f, 0.4f, 0.5f, 0.6f, 1.5f, 3)),
            result.cellRemainders().spawnedRefs());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("cellSpawned=1")));
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("cellSkipped=0")));
        // Synthesis uses the real rot/scale, start pose == live pose.
        var body = SpawnedRefBodies.synthesize(
            result.cellRemainders().spawnedRefs().get(0), key -> true);
        assertTrue(body.isPresent());
        assertEquals(0.4f, body.get().ref().rot[0]);
        assertEquals(0.5f, body.get().ref().startRot[1]);
        assertEquals(0.6f, body.get().ref().rot[2]);
        assertEquals(1.5f, body.get().ref().scale);
        assertEquals(7f, body.get().ref().pos[0]);
    }

    @Test
    void xsclClampedAtCaptureAndOnRecord() throws IOException {
        // No POS_: retained pose is DATA (pos + rot verbatim).
        byte[] cell = csta(
            sub("NAME", refUnsized("crypt")),
            sub("HFOW", le32(0)),
            obje(),
            frmWide(901, -1),
            sub("NAME", refUnsized("big_rat")),
            sub("XSCL", lef(3.5f)),
            data6(1f, 1f, 1f, 0.1f, 0f, 0f),
            obje(),
            frmWide(902, -1),
            sub("NAME", refUnsized("small_rat")),
            sub("XSCL", lef(0.1f)),
            data6(2f, 2f, 2f, 0f, 0f, 0f));
        byte[] save = concat(tes3(), playRecord(), cell);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());
        var spawned = result.cellRemainders().spawnedRefs();
        assertEquals(2, spawned.size());
        assertEquals(2.0f, spawned.get(0).scale());
        assertEquals(0.1f, spawned.get(0).rotX());
        assertEquals(1f, spawned.get(0).posX());
        assertEquals(0.5f, spawned.get(1).scale());

        assertEquals(2.0f, new CellStateRemainders.SpawnedRef("I:c", "t", 1, -1, "x",
            0f, 0f, 0f, 0f, 0f, 0f, 3.5f, 1).scale());
        assertEquals(1f, new CellStateRemainders.SpawnedRef("I:c", "t", 1, -1, "x",
            0f, 0f, 0f, 0f, 0f, 0f, Float.NaN, 1).scale());
        assertEquals(0.5f, new CellStateRemainders.MovedBody("I:a", "I:b", 1, 0, "x", "t",
            0f, 0f, 0f, 0f, 0f, 0f, 0.1f, 1).scale());
        // Legacy constructor keeps blank() defaults.
        var legacy = new CellStateRemainders.SpawnedRef("I:c", "t", 1, -1, "x",
            0f, 0f, 0f, 1);
        assertEquals(0f, legacy.rotX());
        assertEquals(1f, legacy.scale());
    }

    @Test
    void movedBodyRetainedKeyedToTagAndResolves() throws IOException {
        // Changed content-file body (frm 42/3, POS_ override) saved
        // before its MVRF tag in the source CSTA; second tag has
        // no body (unchanged move) and stays ESM-owed.
        byte[] cell = csta(
            sub("NAME", refUnsized("some interior")),
            sub("HFOW", le32(0)),
            obje(),
            frmWide(42, 3),
            sub("NAME", refUnsized("wanderer")),
            sub("XSCL", lef(0.75f)),
            data6(4f, 5f, 6f, 0f, 0f, 1.25f),
            sub("ENAB", le32(1)),
            sub("POS_", pose6(9f, 9f, 9f, 0f, 0f, 2.5f)),
            sub("MVRF", concat(le32(42), le32(3))),
            sub("NAME", refExtCell(5, -2)),
            sub("MVRF", concat(le32(44), le32(0))),
            sub("NAME", refSized("target vault")));
        byte[] save = concat(tes3(), playRecord(), cell);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());
        var remainders = result.cellRemainders();
        assertEquals(List.of(new CellStateRemainders.MovedBody(
                "I:some interior", "E:5,-2", 42, 3, "wanderer",
                "42:wanderer:4.0:5.0:6.0",
                9f, 9f, 9f, 0f, 0f, 2.5f, 0.75f, 1)),
            remainders.movedBodies());
        assertEquals(2, remainders.movedRefs().size());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("cellMoved=2")));
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("cellSkipped=0")));

        var resolved = MovedRefBodies.forRefInCell("E:5,-2", remainders);
        assertEquals(1, resolved.size());
        var appearance = resolved.get(0);
        assertTrue(appearance.bodyResolved());
        assertFalse(appearance.needsEsmResolution());
        assertEquals("wanderer", appearance.refId());
        assertEquals(9f, appearance.posX());
        assertEquals(2.5f, appearance.rotZ());
        assertEquals(0.75f, appearance.scale());
        assertEquals("wanderer", appearance.movedBody().refId());
        assertNull(appearance.spawnedBody());
        var ref = appearance.toRef(key -> key.equals("wanderer"));
        assertTrue(ref.isPresent());
        assertEquals(42, ref.get().frmr);
        assertEquals(2.5f, ref.get().rot[2]);
        assertEquals(0.75f, ref.get().scale);
        assertTrue(appearance.toRef(key -> false).isEmpty());

        var unresolved = MovedRefBodies.forRefInCell("I:target vault", remainders);
        assertEquals(1, unresolved.size());
        assertFalse(unresolved.get(0).bodyResolved());
        assertTrue(unresolved.get(0).needsEsmResolution());
        assertNull(unresolved.get(0).movedBody());
        assertTrue(unresolved.get(0).toRef(key -> true).isEmpty());
    }

    private static CellStateRemainders widenedSample() {
        return new CellStateRemainders(
            List.of(new CellStateRemainders.DeletedRef("I:alpha",
                "11:gone_chest:1.0:-2.0:3.0", 11, 2, "gone_chest", 1f, -2f, 3f, false, 0)),
            List.of(new CellStateRemainders.SpawnedRef("I:crypt",
                "900:spawned_rat:1.0:2.0:3.0", 900, -1, "spawned_rat",
                1f, 2f, 3f, 0.1f, 0.2f, 0.3f, 1.5f, 3)),
            List.of(new CellStateRemainders.MovedRef("I:some interior", "E:5,-2", 42, 3)),
            List.of(),
            List.of(new CellStateRemainders.MovedBody("I:some interior", "E:5,-2", 42, 3,
                "wanderer", "42:wanderer:4.0:5.0:6.0",
                9f, 9f, 9f, 0f, 0f, 2.5f, 0.75f, 1)));
    }

    @Test
    void v19RoundTripPreservesPoseAndMovedBodies() throws IOException {
        SaveSnapshot snapshot = SaveSnapshot.builder(
                SaveFormat.Header.builder().description("V19").build())
            .cellRemainders(widenedSample())
            .build();
        byte[] bytes = SaveFormat.serialize(snapshot);
        assertEquals(20, bytes[7]);
        SaveSnapshot restored = SaveFormat.deserialize(bytes);
        assertEquals(widenedSample(), restored.cellRemainders());
        assertTrue(Arrays.equals(bytes, SaveFormat.serialize(restored)));
        assertTrue(CellStateRemainderSection.movedBodyFor(
            restored.cellRemainders(), "I:some interior", 42, 3).isPresent());
        assertTrue(CellStateRemainderSection.movedBodyFor(
            restored.cellRemainders(), "I:some interior", 42, -1).isEmpty());
        assertTrue(CellStateRemainderSection.movedBodyFor(
            null, "I:some interior", 42, 3).isEmpty());
    }

    @Test
    void v18LegacyReadsDefaultsAndNoBodies() throws IOException {
        // Section-level: the v18 body alone carries no rot/scale
        // and no moved bodies.
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(baos);
        CellStateRemainderSection.write(out, widenedSample());
        out.flush();
        CellStateRemainders legacy = CellStateRemainderSection.read(
            new DataInputStream(new ByteArrayInputStream(baos.toByteArray())));
        assertEquals(1, legacy.spawnedRefs().size());
        assertEquals(0f, legacy.spawnedRefs().get(0).rotX());
        assertEquals(0f, legacy.spawnedRefs().get(0).rotZ());
        assertEquals(1f, legacy.spawnedRefs().get(0).scale());
        assertTrue(legacy.movedBodies().isEmpty());
        assertEquals(1, legacy.movedRefs().size());

        // Format-level prefix property: same bytes stamped v18
        // stop after the v18 section with the same defaults.
        SaveSnapshot snapshot = SaveSnapshot.builder(
                SaveFormat.Header.builder().description("V18").build())
            .cellRemainders(widenedSample())
            .build();
        byte[] v18 = SaveFormat.serialize(snapshot);
        v18[7] = 18;
        SaveSnapshot loaded = SaveFormat.deserialize(v18);
        assertEquals(legacy.spawnedRefs(), loaded.cellRemainders().spawnedRefs());
        assertTrue(loaded.cellRemainders().movedBodies().isEmpty());
        assertEquals(1, loaded.cellRemainders().movedRefs().size());
    }

    @Test
    void emptyRemaindersWriteZeroV19Counts() throws IOException {
        byte[] bytes = SaveFormat.serialize(SaveSnapshot.builder(
            SaveFormat.Header.builder().description("Empty19").build()).build());
        int length = bytes.length;
        assertArrayEquals(new byte[8], Arrays.copyOfRange(bytes, length - 8, length));
        assertEquals(CellStateRemainders.empty(),
            SaveFormat.deserialize(bytes).cellRemainders());
    }
}

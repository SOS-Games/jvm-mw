package io.github.jvmmw.save;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * PLAY MARK + creature-levlist SPAW/RESP capture: the
 * {@code PLAY} tail after {@code LKEP} carries the optional
 * {@code MARK} Position composite plus the marked cell id
 * ({@code Player::load}, {@code player.cpp:18-20} @ f4bec41;
 * save {@code :91-95}), now populated into
 * {@link SaveSnapshot#markedPosition()}. Each {@code CSTA}
 * creature-levlist marker's tail carries {@code SPAW} (spawned
 * actor FormId; wide at format &gt;34, bare index at &lt;=34,
 * {@code creaturelevliststate.cpp:13-22} +
 * {@code formatversion.hpp:31 @ f4bec41}) and {@code RESP}
 * ({@code mSpawn} bool), now captured verbatim into
 * {@link CellStateRemainders#levListStates()} so the respawn
 * pass can feed {@code spawnPending} to
 * {@link ActorRespawnRules#decideLevList}. The {@code PLAY}-record
 * {@code ObjectState} tails (player self, inventory items) carry
 * no such row: upstream loads inventory items as plain
 * {@code ObjectState} ({@code inventorystate.cpp:37-40 @ f4bec41};
 * {@code mItems} is a {@code vector<ObjectState>}
 * {@code inventorystate.hpp:20}, sliced on save
 * {@code inventorystate.cpp:132-135}) and the player as
 * {@code NpcState} ({@code player.cpp:11-12} +
 * {@code npcstate.cpp:6-18} @ f4bec41); the levlist tail runs
 * only for placed {@code CSTA} markers
 * ({@code cellstore.cpp:120-124,221-224} @ f4bec41), markers are
 * non-storable ({@code containerstore.hpp:252-258} @ f4bec41),
 * and an in-inventory ref saves no {@code DATA} pose
 * ({@code cellref.cpp:247-249} @ f4bec41) for the row's takeKey.
 * Stray {@code SPAW}/{@code RESP} subs there are exact-skipped
 * by size in load order so the following boundary stays correct;
 * no row is captured and the notes counts are unchanged.
 */
class OmwSaveConverterMarkLevListTest {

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

    private static byte[] markPayload(float x, float y, float z,
                                      float rotX, float rotY, float rotZ) {
        return concat(lef(x), lef(y), lef(z), lef(rotX), lef(rotY), lef(rotZ));
    }

    private static byte[] playRecord(byte[]... tailSubs) {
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
        for (byte[] tailSub : tailSubs) {
            play.writeBytes(tailSub);
        }
        return record("PLAY", play.toByteArray());
    }

    private static byte[] tes3(int formatVersion) {
        return record("TES3", sub("FORM", le32(formatVersion)));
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

    // PLAY record with caller subs between the self POS_ and the
    // npc/creature stat tail: self-tail extras, ICNT, inventory
    // items, in file order (mirrors the HLOC locals fixture).
    // Self POS_ pose is (10,20,30) so capture stays observable.
    private static byte[] playWithInventory(byte[]... middle) {
        ByteArrayOutputStream play = new ByteArrayOutputStream();
        play.writeBytes(sub("FRMR", concat(le32(1), le32(-1))));
        play.writeBytes(sub("NAME", refString("player")));
        play.writeBytes(sub("DATA", new byte[24]));
        play.writeBytes(sub("POS_", markPayload(10f, 20f, 30f, 0f, 0f, 0f)));
        for (byte[] part : middle) {
            play.writeBytes(part);
        }
        play.writeBytes(statsTail());
        return record("PLAY", play.toByteArray());
    }

    private static byte[] invItem(int frmrIndex, int content, String refId,
                                  byte[]... rest) {
        return concat(frmWide(frmrIndex, content),
            sub("NAME", refString(refId)), concat(rest));
    }

    private static byte[] save37(byte[]... tailSubs) {
        return concat(tes3(37), playRecord(tailSubs));
    }

    @Test
    void interiorMarkCapturedIntoSnapshotTail() throws IOException {
        // Player in exterior cell (0,-9); mark in an interior.
        // MARK floats: pos (100,200,300), rot (0.1,0.2,0.7) --
        // only rotZ rides the Java tail.
        byte[] save = save37(
            sub("NAME", refExtCell(0, -9)),
            sub("LKEP", new byte[24]),
            sub("MARK", markPayload(100f, 200f, 300f, 0.1f, 0.2f, 0.7f)),
            sub("NAME", refString("Balmora, Guild of Mages")),
            sub("SIGN", refString("the lover")));

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());

        assertEquals(new MarkedPositionSection.Tail(true, 100f, 200f, 300f, 0.7f,
                "Balmora, Guild of Mages", "", true, 0, 0),
            result.snapshot().markedPosition());
        // The player cell itself still comes from before LKEP.
        assertEquals(SaveSnapshot.CellDescriptor.exterior(0, -9),
            result.snapshot().cell());
        assertTrue(result.notes().stream().noneMatch(n -> n.contains("markSkipped")));
    }

    @Test
    void exteriorMarkCapturedIntoSnapshotTail() throws IOException {
        byte[] save = save37(
            sub("NAME", refExtCell(1, 2)),
            sub("LKEP", new byte[24]),
            sub("MARK", markPayload(-500f, 9000f, 120f, 0f, 0f, -1.25f)),
            sub("NAME", refExtCell(2, -3)),
            sub("SIGN", refString("the lover")));

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());

        assertEquals(new MarkedPositionSection.Tail(true, -500f, 9000f, 120f, -1.25f,
                "", "", false, 2, -3),
            result.snapshot().markedPosition());
    }

    @Test
    void absentMarkReadsNoMarkDefault() throws IOException {
        byte[] save = save37(
            sub("NAME", refExtCell(0, -9)),
            sub("LKEP", new byte[24]),
            sub("SIGN", refString("the lover")));

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());

        assertEquals(MarkedPositionSection.Tail.defaults(),
            result.snapshot().markedPosition());
        assertTrue(result.notes().stream().noneMatch(n -> n.contains("markSkipped")));
        assertTrue(result.notes().stream().noneMatch(n -> n.contains("levListStates")));
    }

    @Test
    void malformedMarkDropsToDefaultAndCounts() throws IOException {
        // Short MARK composite (8 of 24 bytes).
        byte[] shortSave = save37(
            sub("NAME", refExtCell(0, -9)),
            sub("LKEP", new byte[24]),
            sub("MARK", concat(lef(100f), lef(200f))),
            sub("NAME", refString("somewhere")),
            sub("SIGN", refString("the lover")));
        var shortResult = OmwSaveConverter.convert(
            shortSave, OmwSaveConverter.PlayerBase.empty());
        assertEquals(MarkedPositionSection.Tail.defaults(),
            shortResult.snapshot().markedPosition());
        assertTrue(shortResult.notes().stream().anyMatch(n -> n.contains("markSkipped=1")));

        // Well-formed MARK but no NAME cell id after it.
        byte[] cellMissingSave = save37(
            sub("NAME", refExtCell(0, -9)),
            sub("LKEP", new byte[24]),
            sub("MARK", markPayload(100f, 200f, 300f, 0f, 0f, 0.5f)),
            sub("SIGN", refString("the lover")));
        var cellMissingResult = OmwSaveConverter.convert(
            cellMissingSave, OmwSaveConverter.PlayerBase.empty());
        assertEquals(MarkedPositionSection.Tail.defaults(),
            cellMissingResult.snapshot().markedPosition());
        assertTrue(cellMissingResult.notes().stream()
            .anyMatch(n -> n.contains("markSkipped=1")));
    }

    @Test
    void wideSpawAndRespCapturedPerMarker() throws IOException {
        // Format 37: SPAW is the wide FormId (index+content).
        // marker_a: SPAW + RESP true. marker_b: RESP false only.
        // marker_c: SPAW only (absent RESP reads pending false).
        // marker_d: no levlist tail -> no row. A plain ref after
        // the markers still parses.
        byte[] cell = record("CSTA",
            sub("NAME", refString("crypt")),
            sub("HFOW", le32(0)),
            obje(), frmWide(700, 2), sub("NAME", refString("lev_creature_a")),
            sub("NAM9", le32(1)), data(1f, 2f, 3f), sub("ENAB", le32(1)),
            sub("SPAW", concat(le32(555), le32(3))),
            sub("RESP", new byte[] {1}),
            obje(), frmWide(701, 2), sub("NAME", refString("lev_creature_b")),
            sub("NAM9", le32(1)), data(4f, 5f, 6f), sub("ENAB", le32(1)),
            sub("RESP", new byte[] {0}),
            obje(), frmWide(702, 2), sub("NAME", refString("lev_creature_c")),
            sub("NAM9", le32(1)), data(7f, 8f, 9f), sub("ENAB", le32(1)),
            sub("SPAW", concat(le32(777), le32(-1))),
            obje(), frmWide(703, 2), sub("NAME", refString("plain_guard")),
            sub("NAM9", le32(1)), data(10f, 11f, 12f), sub("ENAB", le32(1)));
        byte[] save = concat(save37(), cell);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());

        assertEquals(List.of(
                new CellStateRemainders.LevListState("I:crypt",
                    "700:lev_creature_a:1.0:2.0:3.0", 700, 2, "lev_creature_a",
                    true, 555, 3, true),
                new CellStateRemainders.LevListState("I:crypt",
                    "701:lev_creature_b:4.0:5.0:6.0", 701, 2, "lev_creature_b",
                    false, 0, -1, false),
                new CellStateRemainders.LevListState("I:crypt",
                    "702:lev_creature_c:7.0:8.0:9.0", 702, 2, "lev_creature_c",
                    true, 777, -1, false)),
            result.cellRemainders().levListStates());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("cellSkipped=0")));
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("levListStates=3")));
        // Respawn-pass feed: stored mSpawn drives spawnPending;
        // an absent row reads false exactly as today.
        var remainders = result.cellRemainders();
        assertTrue(CellStateRemainderSection.spawnPendingFor(
            remainders, "I:crypt", "700:lev_creature_a:1.0:2.0:3.0"));
        assertFalse(CellStateRemainderSection.spawnPendingFor(
            remainders, "I:crypt", "701:lev_creature_b:4.0:5.0:6.0"));
        assertFalse(CellStateRemainderSection.spawnPendingFor(
            remainders, "I:crypt", "703:plain_guard:10.0:11.0:12.0"));
        assertEquals(ActorRespawnRules.LevListDecision.NONE,
            ActorRespawnRules.decideLevList(
                CellStateRemainderSection.spawnPendingFor(
                    remainders, "I:crypt", "700:lev_creature_a:1.0:2.0:3.0"),
                false, 0, false, Float.NaN, 0, Float.NaN, 0, 72f, 72f));
        assertEquals(ActorRespawnRules.LevListDecision.SPAWN,
            ActorRespawnRules.decideLevList(
                CellStateRemainderSection.spawnPendingFor(
                    remainders, "I:crypt", "701:lev_creature_b:4.0:5.0:6.0"),
                false, 0, false, Float.NaN, 0, Float.NaN, 0, 72f, 72f));
    }

    @Test
    void narrowSpawAtFormat34ReadsIndexOnly() throws IOException {
        // Format <=34: SPAW is a bare int32 index
        // (creaturelevliststate.cpp:13-16); contentFile stays -1.
        byte[] cell = record("CSTA",
            sub("NAME", refString("crypt")),
            sub("HFOW", le32(0)),
            obje(), frmWide(710, 1), sub("NAME", refString("lev_creature_old")),
            sub("NAM9", le32(1)), data(1f, 1f, 1f), sub("ENAB", le32(1)),
            sub("SPAW", le32(888)),
            sub("RESP", new byte[] {1}));
        byte[] save = concat(tes3(34), playRecord(), cell);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());

        assertEquals(List.of(
                new CellStateRemainders.LevListState("I:crypt",
                    "710:lev_creature_old:1.0:1.0:1.0", 710, 1, "lev_creature_old",
                    true, 888, -1, true)),
            result.cellRemainders().levListStates());
    }

    @Test
    void shortSpawDoesNotCaptureOrBreakBoundary() throws IOException {
        // Format 37 SPAW needs 8 bytes; a 4-byte SPAW captures
        // nothing and the following ref still parses.
        byte[] cell = record("CSTA",
            sub("NAME", refString("crypt")),
            sub("HFOW", le32(0)),
            obje(), frmWide(720, 2), sub("NAME", refString("lev_creature_broken")),
            sub("NAM9", le32(1)), data(1f, 1f, 1f), sub("ENAB", le32(1)),
            sub("SPAW", le32(999)),
            obje(), frmWide(721, 2), sub("NAME", refString("lev_creature_ok")),
            sub("NAM9", le32(1)), data(2f, 2f, 2f), sub("ENAB", le32(1)),
            sub("RESP", new byte[] {1}));
        byte[] save = concat(save37(), cell);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());

        assertEquals(List.of(
                new CellStateRemainders.LevListState("I:crypt",
                    "721:lev_creature_ok:2.0:2.0:2.0", 721, 2, "lev_creature_ok",
                    false, 0, -1, true)),
            result.cellRemainders().levListStates());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("cellSkipped=0")));
    }

    @Test
    void wideSpawRespOnInventoryItemSkipsExactNoRow() throws IOException {
        // Format 37 inventory item carrying a stray wide SPAW +
        // RESP tail (creaturelevliststate.cpp:29-33 shape): the
        // ObjectState tail skips them by size, captures no
        // LevListState row, and the next item + stat tail still
        // parse at the right boundary (notes unchanged).
        byte[] play = playWithInventory(
            sub("ICNT", le32(2)),
            invItem(30, 0, "lev_creature_inv",
                sub("NAM9", le32(1)), sub("ENAB", le32(1)),
                sub("SPAW", concat(le32(555), le32(3))),
                sub("RESP", new byte[] {1})),
            invItem(31, 0, "plain_potion", sub("INTV", le32(3))));
        byte[] save = concat(tes3(37), play);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());

        assertEquals(2, result.snapshot().inventory().items().size());
        assertEquals("lev_creature_inv",
            result.snapshot().inventory().items().get(0).recordId());
        assertEquals("plain_potion",
            result.snapshot().inventory().items().get(1).recordId());
        assertEquals(3, result.snapshot().inventory().items().get(1).chargeInt());
        assertEquals(27, result.snapshot().skills().size());
        assertTrue(result.cellRemainders().levListStates().isEmpty());
        assertTrue(result.notes().stream()
            .anyMatch(n -> n.equals("items kept=2 skipped=0 worn=0")));
        assertTrue(result.notes().stream()
            .noneMatch(n -> n.contains("levListStates")));
    }

    @Test
    void narrowSpawOnInventoryItemAtFormat34SkipsExactNoRow() throws IOException {
        // Format <=34: SPAW is the bare int32 index
        // (creaturelevliststate.cpp:13-16); skipped by size, the
        // following item still parses, and no row is captured.
        byte[] play = playWithInventory(
            sub("ICNT", le32(2)),
            invItem(30, 0, "lev_creature_inv",
                sub("SPAW", le32(888)),
                sub("RESP", new byte[] {1})),
            invItem(31, 0, "plain_potion", sub("INTV", le32(3))));
        byte[] save = concat(tes3(34), play);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());

        assertEquals(2, result.snapshot().inventory().items().size());
        assertEquals("plain_potion",
            result.snapshot().inventory().items().get(1).recordId());
        assertEquals(3, result.snapshot().inventory().items().get(1).chargeInt());
        assertEquals(27, result.snapshot().skills().size());
        assertTrue(result.cellRemainders().levListStates().isEmpty());
        assertTrue(result.notes().stream().noneMatch(n -> n.contains("levListStates")));
    }

    @Test
    void respOnlyOnInventoryItemSkipsExactNoRow() throws IOException {
        // RESP without SPAW: load peeks SPAW absent then reads RESP
        // (creaturelevliststate.cpp:18-22); the skip mirrors that
        // order and the following item still parses.
        byte[] play = playWithInventory(
            sub("ICNT", le32(2)),
            invItem(30, 0, "lev_creature_inv",
                sub("RESP", new byte[] {1})),
            invItem(31, 0, "plain_potion", sub("INTV", le32(3))));
        byte[] save = concat(tes3(37), play);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());

        assertEquals(2, result.snapshot().inventory().items().size());
        assertEquals("plain_potion",
            result.snapshot().inventory().items().get(1).recordId());
        assertTrue(result.cellRemainders().levListStates().isEmpty());
        assertTrue(result.notes().stream().noneMatch(n -> n.contains("levListStates")));
    }

    @Test
    void spawRespOnPlayerSelfTailSkipsExactNoRow() throws IOException {
        // Player self is NpcState (player.cpp:11-12 +
        // npcstate.cpp:6-18 @ f4bec41): a stray wide SPAW + RESP
        // after its ObjectState tail skips exact; the POS_ pose,
        // inventory and stat tail still parse, no row captured.
        byte[] play = playWithInventory(
            sub("SPAW", concat(le32(555), le32(3))),
            sub("RESP", new byte[] {1}),
            sub("ICNT", le32(1)),
            invItem(31, 0, "plain_potion", sub("INTV", le32(3))));
        byte[] save = concat(tes3(37), play);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());

        assertEquals(10f, result.snapshot().feetX(), 0.001f);
        assertEquals(20f, result.snapshot().feetY(), 0.001f);
        assertEquals(30f, result.snapshot().feetZ(), 0.001f);
        assertEquals(1, result.snapshot().inventory().items().size());
        assertEquals(27, result.snapshot().skills().size());
        assertTrue(result.cellRemainders().levListStates().isEmpty());
        assertTrue(result.notes().stream()
            .anyMatch(n -> n.equals("items kept=1 skipped=0 worn=0")));
        assertTrue(result.notes().stream().noneMatch(n -> n.contains("levListStates")));
    }

    @Test
    void levListStatesSurviveV19V20SectionReads() throws IOException {
        var row = new CellStateRemainders.LevListState("I:crypt",
            "700:lev_creature_a:1.0:2.0:3.0", 700, 2, "lev_creature_a",
            true, 555, 3, true);
        var base = new CellStateRemainders(List.of(), List.of(), List.of(), List.of(),
            List.of(), List.of(), List.of(row));
        // Legacy six-list form reads no levlist states.
        assertTrue(new CellStateRemainders(List.of(), List.of(), List.of(), List.of(),
            List.of(), List.of()).levListStates().isEmpty());

        ByteArrayOutputStream v19Bytes = new ByteArrayOutputStream();
        CellStateRemainderSection.writeV19(new DataOutputStream(v19Bytes), base);
        var afterV19 = CellStateRemainderSection.readV19(
            new DataInputStream(new ByteArrayInputStream(v19Bytes.toByteArray())), base);
        assertEquals(List.of(row), afterV19.levListStates());

        ByteArrayOutputStream v20Bytes = new ByteArrayOutputStream();
        CellStateRemainderSection.writeV20(new DataOutputStream(v20Bytes), base);
        var afterV20 = CellStateRemainderSection.readV20(
            new DataInputStream(new ByteArrayInputStream(v20Bytes.toByteArray())), base);
        assertEquals(List.of(row), afterV20.levListStates());
        assertTrue(CellStateRemainderSection.levListStateFor(
            afterV20, "I:crypt", "700:lev_creature_a:1.0:2.0:3.0").isPresent());
        assertEquals(List.of(row),
            CellStateRemainderSection.levListStatesFor(afterV20, "I:crypt"));
    }
}

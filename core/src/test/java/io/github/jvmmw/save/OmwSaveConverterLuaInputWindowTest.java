package io.github.jvmmw.save;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Hand-computed {@code LUAM}/{@code INPU}/window fixtures (Batch
 * AY W2). Upstream writes the Lua-manager record at
 * {@code luamanagerimp.cpp:728-741} (read {@code :743-771 @ f4bec41}):
 * {@code LUAW} double, wide {@code FRMR}, {@code LUAP} paths, global
 * {@code LuaScripts} ({@code luascripts.cpp:193-210}), {@code LUAE}
 * events ({@code luaevents.cpp:101-114}); the {@code LUAS} payload
 * is a path string at format {@code <=36} and an int32 id at 37
 * ({@code luascripts.cpp:169-176}, {@code formatversion.hpp:33-34}).
 * {@code INPU} is control toggles only
 * ({@code controlswitch.cpp:51-65}); {@code GMAP}/{@code KEYS}/
 * {@code ASPL}/{@code MARK} are window state
 * ({@code windowmanagerimp.cpp:2017-2036}). All are captured
 * verbatim into {@link LuaInputWindowSaveState}; malformed pieces
 * drop fail-open and count as skipped, and an absent record leaves
 * the holder empty and the notes untouched. Per-ref {@code LUAS}
 * blocks inside {@code ObjectState} tails (CSTA refs, the PLAY
 * player self ref and its inventory items) are captured the same
 * way into {@code refScripts}, keyed like the HLOC locals; the
 * timer-bearing block must still be consumed whole so the
 * {@code ENAB}/{@code POS_} tail stays synced (Batch AZ W2).
 */
class OmwSaveConverterLuaInputWindowTest {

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

    private static byte[] le64(double value) {
        long bits = Double.doubleToLongBits(value);
        return concat(le32((int) bits), le32((int) (bits >>> 32)));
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

    private static byte[] frmWide(int index, int content) {
        return sub("FRMR", concat(le32(index), le32(content)));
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

    private static byte[] tes3(int version) {
        return record("TES3", sub("FORM", le32(version)));
    }

    private static byte[] timerSub(int type, double time) {
        return sub("LUAT", concat(new byte[] {(byte) type}, le64(time)));
    }

    @Test
    void luam37DecodedVerbatimAndInputWindowRaw() throws IOException {
        byte[] scriptBlob = {0, 7, 'x', 0, 9};
        byte[] timerArg = {5, 5};
        byte[] luam = record("LUAM",
            sub("LUAW", le64(123.5)),
            frmWide(42, -1),
            sub("LUAP", "scripts/global/a.lua".getBytes(StandardCharsets.UTF_8)),
            sub("LUAP", "scripts/global/b.lua".getBytes(StandardCharsets.UTF_8)),
            sub("LUAS", le32(1)),
            sub("LUAD", scriptBlob),
            timerSub(1, 7.25),
            sub("LUAC", "onTimer".getBytes(StandardCharsets.UTF_8)),
            sub("LUAD", timerArg),
            sub("LUAS", le32(0)),
            sub("LUAE", "globalEvent".getBytes(StandardCharsets.UTF_8)),
            frmWide(0, -1),
            sub("LUAD", new byte[] {3}),
            sub("LUAE", "localEvent".getBytes(StandardCharsets.UTF_8)),
            frmWide(7, 2));
        byte[] inpu = record("INPU", sub("SWCH", new byte[] {1, 2, 3}));
        byte[] gmap = record("GMAP", sub("MAP1", new byte[] {9, 8, 7}));
        byte[] keys = record("KEYS", sub("KEY1", new byte[] {4}));
        byte[] aspl = record("ASPL", sub("ID__", refSized("spell_x")));
        byte[] mark = record("MARK", sub("NAME", refUnsized("mark1")));
        byte[] save = concat(tes3(37), playRecord(), luam, inpu, gmap, keys, aspl, mark);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());
        var state = result.luaInputWindow();

        assertTrue(state.hasSimulationTime());
        assertEquals(123.5, state.simulationTime());
        assertTrue(state.hasLastGeneratedRef());
        assertEquals(42, state.lastGeneratedRefIndex());
        assertEquals(-1, state.lastGeneratedRefContentFile());
        assertEquals(List.of("scripts/global/a.lua", "scripts/global/b.lua"), state.scriptPaths());
        assertEquals(2, state.globalScripts().size());
        var first = state.globalScripts().get(0);
        assertNull(first.scriptPath());
        assertEquals(1, first.scriptId());
        assertArrayEquals(scriptBlob, first.data());
        assertEquals(1, first.timers().size());
        var timer = first.timers().get(0);
        assertEquals(1, timer.type());
        assertEquals(7.25, timer.time());
        assertEquals("onTimer", timer.callbackName());
        assertArrayEquals(timerArg, timer.callbackArgument());
        var second = state.globalScripts().get(1);
        assertEquals(0, second.scriptId());
        assertEquals(0, second.data().length);
        assertTrue(second.timers().isEmpty());
        assertEquals(2, state.events().size());
        var globalEvent = state.events().get(0);
        assertEquals("globalEvent", globalEvent.name());
        assertTrue(globalEvent.hasDestRef());
        assertEquals(0, globalEvent.destRefIndex());
        assertEquals(-1, globalEvent.destRefContentFile());
        assertArrayEquals(new byte[] {3}, globalEvent.data());
        var localEvent = state.events().get(1);
        assertEquals("localEvent", localEvent.name());
        assertEquals(7, localEvent.destRefIndex());
        assertEquals(2, localEvent.destRefContentFile());
        assertEquals(0, localEvent.data().length);

        assertEquals(1, state.inputRecords().size());
        assertEquals("INPU", state.inputRecords().get(0).type());
        assertEquals("SWCH", state.inputRecords().get(0).subs().get(0).name());
        assertArrayEquals(new byte[] {1, 2, 3}, state.inputRecords().get(0).subs().get(0).data());
        assertEquals(4, state.windowRecords().size());
        assertEquals("GMAP", state.windowRecords().get(0).type());
        assertArrayEquals(new byte[] {9, 8, 7}, state.windowRecords().get(0).subs().get(0).data());
        assertEquals("KEYS", state.windowRecords().get(1).type());
        assertEquals("ASPL", state.windowRecords().get(2).type());
        assertArrayEquals(refSized("spell_x"), state.windowRecords().get(2).subs().get(0).data());
        assertEquals("MARK", state.windowRecords().get(3).type());
        assertArrayEquals(refUnsized("mark1"), state.windowRecords().get(3).subs().get(0).data());

        // Native luaState is a different wire (native save v13 tail);
        // the LUAM import must not populate it implicitly.
        assertTrue(result.snapshot().luaState().isEmpty());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains(
            "luaManager paths=2 scripts=2 events=2 inputRecords=1 windowRecords=4")),
            "notes: " + result.notes());
    }

    @Test
    void luam36LuasIsPathString() throws IOException {
        byte[] luam = record("LUAM",
            sub("LUAW", le64(1.0)),
            frmWide(3, -1),
            sub("LUAS", "scripts/global/a.lua".getBytes(StandardCharsets.UTF_8)),
            sub("LUAD", new byte[] {1}));
        byte[] save = concat(tes3(36), playRecord(), luam);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());
        var scripts = result.luaInputWindow().globalScripts();

        assertEquals(1, scripts.size());
        assertEquals("scripts/global/a.lua", scripts.get(0).scriptPath());
        assertNull(scripts.get(0).scriptId());
        assertArrayEquals(new byte[] {1}, scripts.get(0).data());
    }

    @Test
    void absentRecordsLeaveEmptyHolderAndNotesUntouched() throws IOException {
        byte[] save = concat(tes3(37), playRecord());

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());

        assertEquals(LuaInputWindowSaveState.empty(), result.luaInputWindow());
        assertTrue(result.luaInputWindow().isEmpty());
        assertFalse(result.notes().stream().anyMatch(n -> n.contains("luaManager")),
            "notes: " + result.notes());
        var twoArg = new OmwSaveConverter.Result(result.snapshot(), result.notes());
        assertEquals(LuaInputWindowSaveState.empty(), twoArg.luaInputWindow());
    }

    @Test
    void unknownTopLevelRecordSkippedFailOpen() throws IOException {
        byte[] save = concat(tes3(37), playRecord(),
            record("ZZZZ", sub("JUNK", new byte[] {1})));

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());

        assertNotNull(result.snapshot());
        assertEquals(27, result.snapshot().skills().size());
        assertTrue(result.luaInputWindow().isEmpty());
    }

    @Test
    void malformedLuamPiecesDropFailOpenAndCount() throws IOException {
        byte[] luam = record("LUAM",
            sub("LUAW", le32(7)),
            sub("FRMR", le32(9)),
            sub("LUAP", "ok.lua".getBytes(StandardCharsets.UTF_8)),
            sub("LUAS", le32(3)),
            sub("LUAT", new byte[] {1, 2}));
        byte[] save = concat(tes3(37), playRecord(), luam);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());
        var state = result.luaInputWindow();

        assertNotNull(result.snapshot());
        assertFalse(state.hasSimulationTime());
        assertFalse(state.hasLastGeneratedRef());
        assertEquals(List.of("ok.lua"), state.scriptPaths());
        assertEquals(1, state.globalScripts().size());
        assertEquals(3, state.globalScripts().get(0).scriptId());
        assertEquals(1, state.globalScripts().get(0).timers().size());
        assertEquals("", state.globalScripts().get(0).timers().get(0).callbackName());
        // short LUAW + short FRMR + short LUAT + missing LUAC.
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("luaManagerSkipped=4")),
            "notes: " + result.notes());
    }

    @Test
    void perRefLuaTimersCapturedAndKeepEnabledTailSynced() throws IOException {
        // ObjectState tail order (objectstate.cpp:53-80 @ f4bec41):
        // loadData, HLOC, LuaScripts, ENAB. A timer-bearing LUAS
        // block must be consumed whole so ENAB 0 still lands in
        // the disabled sink, and the block is captured verbatim.
        byte[] csta = record("CSTA",
            sub("NAME", refUnsized("alpha")),
            sub("HFOW", le32(0)),
            sub("OBJE", le32(0)),
            frmWide(11, 2),
            sub("NAME", refUnsized("timer_chest")),
            sub("DATA", concat(lef(1f), lef(-2f), lef(3f), lef(0f), lef(0f), lef(0f))),
            sub("LUAS", le32(0)),
            sub("LUAD", new byte[] {7}),
            timerSub(1, 2.5),
            sub("LUAC", "tick".getBytes(StandardCharsets.UTF_8)),
            sub("LUAD", new byte[] {8}),
            sub("ENAB", le32(0)));
        byte[] save = concat(tes3(37), playRecord(), csta);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());

        assertEquals(
            List.of(new PlacedEnabledByCellSection.PlacedEnabledByCell(
                "I:alpha", "11:timer_chest:1.0:-2.0:3.0")),
            result.snapshot().placedEnabledByCell());
        var refScripts = result.luaInputWindow().refScripts();
        assertEquals(1, refScripts.size());
        var entry = refScripts.get(0);
        assertEquals("I:alpha", entry.cellKey());
        assertEquals("11:timer_chest:1.0:-2.0:3.0", entry.takeKey());
        assertEquals(11, entry.refIndex());
        assertEquals(2, entry.refContentFile());
        assertEquals("timer_chest", entry.refId());
        assertEquals(1, entry.scripts().size());
        var script = entry.scripts().get(0);
        assertNull(script.scriptPath());
        assertEquals(0, script.scriptId());
        assertArrayEquals(new byte[] {7}, script.data());
        assertEquals(1, script.timers().size());
        var timer = script.timers().get(0);
        assertEquals(1, timer.type());
        assertEquals(2.5, timer.time());
        assertEquals("tick", timer.callbackName());
        assertArrayEquals(new byte[] {8}, timer.callbackArgument());
        assertFalse(result.notes().stream().anyMatch(n -> n.contains("luaManager")),
            "notes: " + result.notes());
    }

    @Test
    void cstaWithoutLuaLeavesRefScriptsEmptyAndNotesUntouched() throws IOException {
        byte[] csta = record("CSTA",
            sub("NAME", refUnsized("alpha")),
            sub("HFOW", le32(0)),
            sub("OBJE", le32(0)),
            frmWide(11, 2),
            sub("NAME", refUnsized("plain_chest")),
            sub("DATA", concat(lef(1f), lef(-2f), lef(3f), lef(0f), lef(0f), lef(0f))),
            sub("ENAB", le32(0)));
        byte[] save = concat(tes3(37), playRecord(), csta);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());

        assertEquals(LuaInputWindowSaveState.empty(), result.luaInputWindow());
        assertTrue(result.luaInputWindow().isEmpty());
        assertEquals(
            List.of(new PlacedEnabledByCellSection.PlacedEnabledByCell(
                "I:alpha", "11:plain_chest:1.0:-2.0:3.0")),
            result.snapshot().placedEnabledByCell());
        assertFalse(result.notes().stream().anyMatch(n -> n.contains("luaManager")),
            "notes: " + result.notes());
    }

    @Test
    void perRefLua36LuasIsPathString() throws IOException {
        byte[] csta = record("CSTA",
            sub("NAME", refUnsized("alpha")),
            sub("HFOW", le32(0)),
            sub("OBJE", le32(0)),
            frmWide(11, 2),
            sub("NAME", refUnsized("path_chest")),
            sub("DATA", concat(lef(1f), lef(-2f), lef(3f), lef(0f), lef(0f), lef(0f))),
            sub("LUAS", "scripts/local/path_chest.lua".getBytes(StandardCharsets.UTF_8)),
            sub("LUAD", new byte[] {4}),
            sub("ENAB", le32(0)));
        byte[] save = concat(tes3(36), playRecord(), csta);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());
        var refScripts = result.luaInputWindow().refScripts();

        assertEquals(1, refScripts.size());
        var script = refScripts.get(0).scripts().get(0);
        assertEquals("scripts/local/path_chest.lua", script.scriptPath());
        assertNull(script.scriptId());
        assertArrayEquals(new byte[] {4}, script.data());
        assertEquals(
            List.of(new PlacedEnabledByCellSection.PlacedEnabledByCell(
                "I:alpha", "11:path_chest:1.0:-2.0:3.0")),
            result.snapshot().placedEnabledByCell());
    }

    @Test
    void malformedPerRefLuaDropsPieceCountsAndStaysSynced() throws IOException {
        // Ref A: short LUAS id at 37 (2 bytes) drops its script block
        // whole (LUAD + valid timer consumed) and counts once. Ref B:
        // short LUAT keeps a placeholder timer (type/time 0) and
        // counts once, like the LUAM reader. Both ENAB 0 tails still
        // land in the disabled sink.
        byte[] csta = record("CSTA",
            sub("NAME", refUnsized("alpha")),
            sub("HFOW", le32(0)),
            sub("OBJE", le32(0)),
            frmWide(11, 2),
            sub("NAME", refUnsized("bad_chest")),
            sub("DATA", concat(lef(1f), lef(-2f), lef(3f), lef(0f), lef(0f), lef(0f))),
            sub("LUAS", new byte[] {1, 2}),
            sub("LUAD", new byte[] {7}),
            timerSub(1, 2.5),
            sub("LUAC", "tick".getBytes(StandardCharsets.UTF_8)),
            sub("LUAD", new byte[] {8}),
            sub("ENAB", le32(0)),
            sub("OBJE", le32(0)),
            frmWide(12, 2),
            sub("NAME", refUnsized("short_timer")),
            sub("DATA", concat(lef(4f), lef(5f), lef(6f), lef(0f), lef(0f), lef(0f))),
            sub("LUAS", le32(3)),
            sub("LUAD", new byte[] {9}),
            sub("LUAT", new byte[] {1, 2}),
            sub("LUAC", "tock".getBytes(StandardCharsets.UTF_8)),
            sub("LUAD", new byte[] {10}),
            sub("ENAB", le32(0)));
        byte[] save = concat(tes3(37), playRecord(), csta);

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());

        assertEquals(List.of(
            new PlacedEnabledByCellSection.PlacedEnabledByCell(
                "I:alpha", "11:bad_chest:1.0:-2.0:3.0"),
            new PlacedEnabledByCellSection.PlacedEnabledByCell(
                "I:alpha", "12:short_timer:4.0:5.0:6.0")),
            result.snapshot().placedEnabledByCell());
        var refScripts = result.luaInputWindow().refScripts();
        assertEquals(1, refScripts.size());
        var entry = refScripts.get(0);
        assertEquals("12:short_timer:4.0:5.0:6.0", entry.takeKey());
        assertEquals("short_timer", entry.refId());
        var script = entry.scripts().get(0);
        assertEquals(3, script.scriptId());
        assertArrayEquals(new byte[] {9}, script.data());
        assertEquals(1, script.timers().size());
        var timer = script.timers().get(0);
        assertEquals(0, timer.type());
        assertEquals(0.0, timer.time());
        assertEquals("tock", timer.callbackName());
        assertArrayEquals(new byte[] {10}, timer.callbackArgument());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("luaManagerSkipped=2")),
            "notes: " + result.notes());
        assertFalse(result.notes().stream().anyMatch(n -> n.contains("luaManager paths")),
            "notes: " + result.notes());
    }

    @Test
    void playSelfAndInventoryLuaScriptsCaptured() throws IOException {
        // PLAY ObjectState tails visit the same cursor path as CSTA
        // (player.cpp:11-12 player self, inventorystate.cpp:37-40
        // inventory items): the self entry keys on the CSTA takeKey
        // form from its wide FRMR + DATA pose, the kept inventory
        // item on inv0:refId. POS_ after the self Lua block and the
        // stat tail after the item Lua block still parse.
        ByteArrayOutputStream play = new ByteArrayOutputStream();
        play.writeBytes(frmWide(1, -1));
        play.writeBytes(sub("NAME", refUnsized("player")));
        play.writeBytes(sub("DATA", new byte[24]));
        play.writeBytes(sub("LUAS", le32(5)));
        play.writeBytes(sub("LUAD", new byte[] {9}));
        play.writeBytes(timerSub(0, 3.5));
        play.writeBytes(sub("LUAC", "selfTick".getBytes(StandardCharsets.UTF_8)));
        play.writeBytes(sub("LUAD", new byte[] {11}));
        play.writeBytes(sub("POS_", new byte[24]));
        play.writeBytes(sub("ICNT", le32(1)));
        play.writeBytes(frmWide(20, 0));
        play.writeBytes(sub("NAME", refUnsized("scripted_ring")));
        play.writeBytes(sub("INTV", le32(2)));
        play.writeBytes(sub("LUAS", le32(6)));
        play.writeBytes(sub("LUAD", new byte[] {10}));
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
        byte[] save = concat(tes3(37), record("PLAY", play.toByteArray()));

        var result = OmwSaveConverter.convert(save, OmwSaveConverter.PlayerBase.empty());

        var refScripts = result.luaInputWindow().refScripts();
        assertEquals(2, refScripts.size());
        var self = refScripts.get(0);
        assertEquals("PLAY", self.cellKey());
        assertEquals("1:player:0.0:0.0:0.0", self.takeKey());
        assertEquals(1, self.refIndex());
        assertEquals(-1, self.refContentFile());
        assertEquals("player", self.refId());
        var selfScript = self.scripts().get(0);
        assertEquals(5, selfScript.scriptId());
        assertArrayEquals(new byte[] {9}, selfScript.data());
        assertEquals(1, selfScript.timers().size());
        assertEquals(0, selfScript.timers().get(0).type());
        assertEquals(3.5, selfScript.timers().get(0).time());
        assertEquals("selfTick", selfScript.timers().get(0).callbackName());
        assertArrayEquals(new byte[] {11}, selfScript.timers().get(0).callbackArgument());
        var item = refScripts.get(1);
        assertEquals("PLAY", item.cellKey());
        assertEquals("inv0:scripted_ring", item.takeKey());
        assertEquals(20, item.refIndex());
        assertEquals(0, item.refContentFile());
        assertEquals("scripted_ring", item.refId());
        assertEquals(6, item.scripts().get(0).scriptId());
        assertArrayEquals(new byte[] {10}, item.scripts().get(0).data());
        assertTrue(item.scripts().get(0).timers().isEmpty());
        assertEquals(1, result.snapshot().inventory().items().size());
        assertEquals("scripted_ring", result.snapshot().inventory().items().get(0).recordId());
        assertEquals(27, result.snapshot().skills().size());
        assertFalse(result.notes().stream().anyMatch(n -> n.contains("luaManagerSkipped")),
            "notes: " + result.notes());
    }
}

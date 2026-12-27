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
 * the holder empty and the notes untouched.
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
    void perRefLuaTimersKeepEnabledTailSynced() throws IOException {
        // ObjectState tail order (objectstate.cpp:53-80 @ f4bec41):
        // loadData, HLOC, LuaScripts, ENAB. A timer-bearing LUAS
        // block must be consumed whole so ENAB 0 still lands in
        // the disabled sink.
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
    }
}

package io.github.jvmmw.save;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Per-ref local {@code LUAD} blobs from
 * {@link LuaInputWindowSaveState.RefScripts} decoded through the
 * shared {@link LuaInputWindowDecoder} codec (Batch BA W2):
 * path and id37 script forms, per-script fail-open, timers on
 * the same codec path, absent holder as a no-op. RefNum markers
 * stay verbatim in save content order (no remap here).
 */
class RefLuaScriptsDecoderTest {

    // ---- upstream wire builders (serialization.cpp @ f4bec41) ----

    private static void le32(ByteArrayOutputStream out, int value) {
        out.write(value & 0xff);
        out.write((value >>> 8) & 0xff);
        out.write((value >>> 16) & 0xff);
        out.write((value >>> 24) & 0xff);
    }

    private static void leDouble(ByteArrayOutputStream out, double value) {
        long bits = Double.doubleToLongBits(value);
        le32(out, (int) bits);
        le32(out, (int) (bits >>> 32));
    }

    private static byte[] blob(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0);
        for (byte[] part : parts) {
            out.writeBytes(part);
        }
        return out.toByteArray();
    }

    private static byte[] num(double value) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0x00);
        leDouble(out, value);
        return out.toByteArray();
    }

    private static byte[] shortStr(String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0x20 | bytes.length);
        out.writeBytes(bytes);
        return out.toByteArray();
    }

    private static byte[] refNumCompact(int index, int contentFile) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0x80 | (8 << 3) | 0);
        out.write('o');
        le32(out, index);
        le32(out, contentFile);
        return out.toByteArray();
    }

    private static LuaInputWindowSaveState stateWith(List<String> scriptPaths,
                                                     List<LuaInputWindowSaveState.RefScripts> refScripts) {
        return new LuaInputWindowSaveState(false, 0.0, false, 0, 0,
            scriptPaths, List.of(), List.of(), List.of(), List.of(), refScripts);
    }

    @Test
    void pathAndIdFormsDecodeInHolderOrderWithTimers() {
        byte[] crateData = blob(new byte[] {0x03},
            shortStr("target"), refNumCompact(42, 2),
            shortStr("count"), num(3.0), new byte[] {0x04});
        var state = stateWith(
            List.of("scripts/local/ambient.lua", "scripts/local/crate.lua"),
            List.of(
                new LuaInputWindowSaveState.RefScripts("I:abode", "9:crate01:1.0, 2.0, 3.0",
                    9, 1, "crate01",
                    List.of(
                        new LuaInputWindowSaveState.LocalScript(null, 1, crateData,
                            List.of(new LuaInputWindowSaveState.Timer(0, 5.5, "onTick",
                                blob(num(8.0))))),
                        new LuaInputWindowSaveState.LocalScript("scripts/local/ambient.lua",
                            null, new byte[0], List.of()))),
                new LuaInputWindowSaveState.RefScripts("PLAY", "12:player:0.0, 0.0, 0.0",
                    12, 0, "player",
                    List.of(new LuaInputWindowSaveState.LocalScript("scripts/local/me.lua",
                        null, blob(num(1.0)), List.of()))),
                new LuaInputWindowSaveState.RefScripts("PLAY", "inv0:iron sword",
                    21, 0, "iron sword",
                    List.of(new LuaInputWindowSaveState.LocalScript(null, 0,
                        blob(shortStr("kept")), List.of())))));

        var result = RefLuaScriptsDecoder.decode(state);

        assertEquals(4, result.scriptsDecoded());
        assertEquals(0, result.scriptsSkipped());
        assertEquals(0, result.timersSkipped());
        assertEquals(3, result.refs().size());

        var crate = result.refs().get(0);
        assertEquals("I:abode", crate.cellKey());
        assertEquals("I:abode|9:crate01:1.0, 2.0, 3.0", crate.pipeKey());
        assertEquals("I:abode#9:crate01:1.0, 2.0, 3.0", crate.hashKey());
        assertFalse(crate.isPlayerSelf());
        assertEquals(2, crate.scripts().size());
        var crateScript = crate.scripts().get(0);
        assertEquals("scripts/local/crate.lua", crateScript.scriptPath());
        Map<String, Object> expectedCrate = new LinkedHashMap<>();
        expectedCrate.put("target", Map.of("$refNum", List.of(42L, 2L)));
        expectedCrate.put("count", 3L);
        assertEquals(expectedCrate, crateScript.state());
        assertEquals(1, crateScript.timers().size());
        assertTrue(crateScript.timers().get(0).decoded());
        assertEquals(8L, crateScript.timers().get(0).argument());
        assertEquals("onTick", crateScript.timers().get(0).callbackName());
        assertEquals(0, crateScript.timers().get(0).type());
        var ambient = crate.scripts().get(1);
        assertEquals("scripts/local/ambient.lua", ambient.scriptPath());
        assertNull(ambient.state());

        var player = result.refs().get(1);
        assertTrue(player.isPlayerSelf());
        assertEquals("player", player.objectKey());

        var inv = result.refs().get(2);
        assertFalse(inv.isPlayerSelf());
        assertEquals("PLAY|inv0:iron sword", inv.objectKey());

        Map<String, Object> locals = result.localStates();
        assertEquals(3, locals.size());
        @SuppressWarnings("unchecked")
        Map<String, Object> crateStates = (Map<String, Object>) locals.get(crate.pipeKey());
        assertEquals(expectedCrate, crateStates.get("scripts/local/crate.lua"));
        assertTrue(crateStates.containsKey("scripts/local/ambient.lua"));
        assertNull(crateStates.get("scripts/local/ambient.lua"));
        assertEquals(Map.of("scripts/local/me.lua", 1L), locals.get("player"));
        assertEquals(Map.of("scripts/local/ambient.lua", "kept"),
            locals.get("PLAY|inv0:iron sword"));
        assertEquals(Map.of("local", locals), result.luaState());
    }

    @Test
    void malformedBlobsFailOpenPerScript() {
        var state = stateWith(
            List.of("scripts/local/a.lua"),
            List.of(
                new LuaInputWindowSaveState.RefScripts("E:1,-2", "4:rat01:0.0, 0.0, 0.0",
                    4, 0, "rat01",
                    List.of(
                        new LuaInputWindowSaveState.LocalScript("scripts/local/good.lua",
                            null, blob(num(2.0)), List.of()),
                        new LuaInputWindowSaveState.LocalScript("scripts/local/bad.lua",
                            null, new byte[] {1, 0x00},
                            List.of(new LuaInputWindowSaveState.Timer(1, 2.0, "onGo",
                                blob(num(4.0))))),
                        new LuaInputWindowSaveState.LocalScript(null, 99,
                            blob(num(1.0)), List.of()),
                        new LuaInputWindowSaveState.LocalScript("scripts/local/timerbad.lua",
                            null, blob(num(5.0)),
                            List.of(new LuaInputWindowSaveState.Timer(1, 3.0, "onGo",
                                new byte[] {7}))))),
                new LuaInputWindowSaveState.RefScripts("E:1,-2", "5:rat02:0.0, 0.0, 0.0",
                    5, 0, "rat02",
                    List.of(new LuaInputWindowSaveState.LocalScript("scripts/local/bad.lua",
                        null, new byte[] {0x09}, List.of())))));

        var result = RefLuaScriptsDecoder.decode(state);

        assertEquals(2, result.scriptsDecoded());
        assertEquals(3, result.scriptsSkipped());
        assertEquals(1, result.timersSkipped());
        assertEquals(2, result.refs().size());

        var first = result.refs().get(0);
        assertEquals(3, first.scripts().size());
        assertEquals("scripts/local/good.lua", first.scripts().get(0).scriptPath());
        assertEquals(2L, first.scripts().get(0).state());
        assertTrue(first.scripts().get(0).decoded());
        var bad = first.scripts().get(1);
        assertEquals("scripts/local/bad.lua", bad.scriptPath());
        assertFalse(bad.decoded());
        assertNull(bad.state());
        assertEquals(1, bad.timers().size());
        assertTrue(bad.timers().get(0).decoded());
        assertEquals(4L, bad.timers().get(0).argument());
        var timerBad = first.scripts().get(2);
        assertEquals("scripts/local/timerbad.lua", timerBad.scriptPath());
        assertEquals(5L, timerBad.state());
        assertEquals(1, timerBad.timers().size());
        assertFalse(timerBad.timers().get(0).decoded());
        assertNull(timerBad.timers().get(0).argument());

        // The second ref's only script is malformed: it stays
        // listed with decoded=false, but earns no entry in the
        // local-states map.
        assertEquals(1, result.refs().get(1).scripts().size());
        assertFalse(result.refs().get(1).scripts().get(0).decoded());
        assertEquals(1, result.localStates().size());
        assertFalse(result.localStates().containsKey("E:1,-2|5:rat02:0.0, 0.0, 0.0"));
    }

    @Test
    void absentAndEmptyAreNoOps() {
        for (var result : List.of(RefLuaScriptsDecoder.decode(null),
                RefLuaScriptsDecoder.decode(LuaInputWindowSaveState.empty()),
                RefLuaScriptsDecoder.decode(stateWith(List.of(), List.of())))) {
            assertTrue(result.refs().isEmpty());
            assertTrue(result.localStates().isEmpty());
            assertEquals(0, result.scriptsDecoded() + result.scriptsSkipped()
                + result.timersSkipped());
        }
        assertTrue(RefLuaScriptsDecoder.empty().refs().isEmpty());
    }
}

package io.github.jvmmw.save;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Hand-built upstream {@code LuaUtil} blobs
 * ({@code serialization.cpp:20-39,359-382 @ f4bec41}) decoded into
 * native {@code luaState} values (Batch AZ W1). The premise that
 * {@code LUAD} matches the {@link LuaStateSection} wire is false:
 * {@code LUAD} is the upstream tagged tree, translated here into
 * the native domain ({@code LuaValues.fromLua} +
 * {@code UtilBindings} value forms). Malformed blobs fail open
 * per script/timer/event; absent input is a no-op.
 */
class LuaInputWindowDecoderTest {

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

    private static void leFloat(ByteArrayOutputStream out, float value) {
        le32(out, Float.floatToIntBits(value));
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

    private static byte[] bool(boolean value) {
        return new byte[] {0x02, (byte) (value ? 1 : 0)};
    }

    private static byte[] shortStr(String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        if (bytes.length >= 32) {
            throw new IllegalArgumentException("shortStr only");
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0x20 | bytes.length);
        out.writeBytes(bytes);
        return out.toByteArray();
    }

    private static byte[] longStr(String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0x01);
        le32(out, bytes.length);
        out.writeBytes(bytes);
        return out.toByteArray();
    }

    private static byte[] refNumCompact(int index, int contentFile) {
        // CUSTOM_COMPACT: 0x80 | (8 << 3) | ("o".length - 1); then "o" + 8 bytes.
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0x80 | (8 << 3) | 0);
        out.write('o');
        le32(out, index);
        le32(out, contentFile);
        return out.toByteArray();
    }

    private static byte[] refNumFull(int index, int contentFile) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0x40);
        le32(out, 8);
        out.write('o');
        le32(out, index);
        le32(out, contentFile);
        return out.toByteArray();
    }

    private static byte[] vec(double... components) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(switch (components.length) {
            case 2 -> 0x10;
            case 3 -> 0x11;
            case 4 -> 0x14;
            default -> throw new IllegalArgumentException("arity");
        });
        for (double component : components) {
            leDouble(out, component);
        }
        return out.toByteArray();
    }

    private static byte[] color(float r, float g, float b, float a) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0x15);
        leFloat(out, r);
        leFloat(out, g);
        leFloat(out, b);
        leFloat(out, a);
        return out.toByteArray();
    }

    private static byte[] quat(double x, double y, double z, double w) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0x13);
        leDouble(out, x);
        leDouble(out, y);
        leDouble(out, z);
        leDouble(out, w);
        return out.toByteArray();
    }

    private static byte[] sampleScriptBlob() {
        return blob(new byte[] {0x03},
            shortStr("count"), num(7.0),
            shortStr("rate"), num(2.5),
            shortStr("name"), shortStr("mudcrab"),
            shortStr("longname"), longStr("x".repeat(40)),
            shortStr("flags"), new byte[] {0x03},
                num(1.0), bool(true), num(2.0), bool(false), new byte[] {0x04},
            shortStr("nested"), new byte[] {0x03},
                shortStr("deep"), new byte[] {0x03},
                    num(1.0), num(1.0), num(2.0), num(2.0), new byte[] {0x04},
                new byte[] {0x04},
            shortStr("pos"), vec(1.5, -2.25, 3.0),
            shortStr("uv"), vec(0.5, 0.25),
            shortStr("tint"), color(1.0f, 0.5f, 0.25f, 1.0f),
            shortStr("target"), refNumCompact(42, 2),
            shortStr("targetFull"), refNumFull(7, -1),
            shortStr("spin"), quat(0.0, 0.0, 0.70710678, 0.70710678),
            shortStr("empty"), new byte[] {0x03, 0x04},
            new byte[] {0x04});
    }

    private static Map<String, Object> sampleExpected() {
        Map<String, Object> expected = new LinkedHashMap<>();
        expected.put("count", 7L);
        expected.put("rate", 2.5);
        expected.put("name", "mudcrab");
        expected.put("longname", "x".repeat(40));
        expected.put("flags", List.of(true, false));
        expected.put("nested", Map.of("deep", List.of(1L, 2L)));
        Map<String, Object> pos = new LinkedHashMap<>();
        pos.put("x", 1.5);
        pos.put("y", -2.25);
        pos.put("z", (double) (float) 3.0);
        expected.put("pos", pos);
        expected.put("uv", Map.of("x", 0.5, "y", 0.25));
        Map<String, Object> tint = new LinkedHashMap<>();
        tint.put("r", (double) 1.0f);
        tint.put("g", (double) 0.5f);
        tint.put("b", (double) 0.25f);
        tint.put("a", (double) 1.0f);
        expected.put("tint", tint);
        expected.put("target", Map.of("$refNum", List.of(42L, 2L)));
        expected.put("targetFull", Map.of("$refNum", List.of(7L, -1L)));
        expected.put("spin", Map.of("$transformQ", List.of(
            (double) (float) 0.0, (double) (float) 0.0,
            (double) (float) 0.70710678, (double) (float) 0.70710678)));
        expected.put("empty", List.of());
        return expected;
    }

    @Test
    void handBuiltUpstreamBlobDecodesToNativeShape() throws IOException {
        Object decoded = LuaInputWindowDecoder.decodeLuad(sampleScriptBlob());
        assertEquals(sampleExpected(), decoded);
    }

    @Test
    void decodedStateRoundTripsThroughNativeSection() throws IOException {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("global", Map.of("scripts/global/a.lua",
            LuaInputWindowDecoder.decodeLuad(sampleScriptBlob())));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        LuaStateSection.write(new DataOutputStream(bytes), state);
        Map<String, Object> loaded = LuaStateSection.read(
            new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
        assertEquals(state, loaded);
    }

    @Test
    void decodeResolvesIdsPathsTimersEventsAndCarriesScalars() {
        byte[] scriptData = blob(new byte[] {0x03},
            shortStr("x"), num(1.0), new byte[] {0x04});
        var state = new LuaInputWindowSaveState(true, 123.5, true, 42, -1,
            List.of("scripts/global/a.lua", "scripts/global/b.lua"),
            List.of(
                new LuaInputWindowSaveState.GlobalScript(null, 1, scriptData,
                    List.of(new LuaInputWindowSaveState.Timer(1, 7.25, "onTimer",
                        blob(num(9.0))))),
                new LuaInputWindowSaveState.GlobalScript("scripts/global/a.lua", null,
                    new byte[0], List.of()),
                new LuaInputWindowSaveState.GlobalScript(null, 99, scriptData, List.of())),
            List.of(
                new LuaInputWindowSaveState.LuaEvent("globalEvent", true, 0, -1,
                    blob(shortStr("hi"))),
                new LuaInputWindowSaveState.LuaEvent("badEvent", true, 3, 1,
                    new byte[] {9, 0x20, 'x'})),
            List.of(), List.of());

        var result = LuaInputWindowDecoder.decode(state);

        assertEquals(2, result.scriptsDecoded());
        assertEquals(1, result.scriptsSkipped());
        assertEquals(0, result.timersSkipped());
        assertEquals(1, result.eventsSkipped());
        Map<String, Object> globals = result.globalStates();
        assertEquals(Map.of("x", 1L), globals.get("scripts/global/b.lua"));
        assertTrue(globals.containsKey("scripts/global/a.lua"));
        assertNull(globals.get("scripts/global/a.lua"));
        assertEquals(1, result.timers().size());
        assertEquals("scripts/global/b.lua", result.timers().get(0).scriptPath());
        var timer = result.timers().get(0).timers().get(0);
        assertTrue(timer.decoded());
        assertEquals(9L, timer.argument());
        assertEquals("onTimer", timer.callbackName());
        assertEquals(2, result.events().size());
        assertEquals("hi", result.events().get(0).data());
        assertTrue(result.events().get(0).decoded());
        assertFalse(result.events().get(1).decoded());
        assertNull(result.events().get(1).data());
        assertTrue(result.hasSimulationTime());
        assertEquals(123.5, result.simulationTime());
        assertTrue(result.hasLastGeneratedRef());
        assertEquals(42, result.lastGeneratedRefIndex());
        assertEquals(-1, result.lastGeneratedRefContentFile());
    }

    @Test
    void malformedBlobsFailOpenPerScript() {
        byte[] deep = blob(deepNest(33));
        byte[] unknownCustom = blob(new byte[] {(byte) (0x80 | (1 << 3)), 'z', 0});
        var scripts = new ArrayList<LuaInputWindowSaveState.GlobalScript>();
        scripts.add(new LuaInputWindowSaveState.GlobalScript("good.lua", null,
            blob(num(1.0)), List.of()));
        String[] names = {"badver.lua", "trunc.lua", "badtag.lua", "trail.lua",
            "custom.lua", "deep.lua", "tabend.lua"};
        byte[][] bad = {
            new byte[] {1, 0x00},
            blob(new byte[] {0x00, 0, 0}),
            blob(new byte[] {0x07}),
            blob(num(1.0), new byte[] {0x20}),
            unknownCustom,
            deep,
            blob(new byte[] {0x04}),
        };
        for (int i = 0; i < names.length; i++) {
            scripts.add(new LuaInputWindowSaveState.GlobalScript(names[i], null,
                bad[i], List.of()));
        }
        var state = new LuaInputWindowSaveState(false, 0.0, false, 0, 0,
            List.of(), scripts, List.of(
                new LuaInputWindowSaveState.LuaEvent("okEvent", false, 0, 0,
                    blob(num(3.0)))),
            List.of(), List.of());

        var result = LuaInputWindowDecoder.decode(state);

        assertEquals(1, result.scriptsDecoded());
        assertEquals(7, result.scriptsSkipped());
        assertEquals(Map.of("good.lua", 1L), result.globalStates());
        assertEquals(0, result.eventsSkipped());
        assertEquals(3L, result.events().get(0).data());
    }

    private static byte[] deepNest(int levels) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (int i = 0; i < levels; i++) {
            out.write(0x03);
            out.writeBytes(shortStr("k"));
        }
        out.writeBytes(num(1.0));
        for (int i = 0; i < levels; i++) {
            out.write(0x04);
        }
        return out.toByteArray();
    }

    @Test
    void decodeLuadThrowsOnMalformedDirectly() {
        assertThrows(IOException.class, () -> LuaInputWindowDecoder.decodeLuad(new byte[] {2}));
        assertThrows(IOException.class,
            () -> LuaInputWindowDecoder.decodeLuad(blob(new byte[] {0x05})));
        assertThrows(IOException.class,
            () -> LuaInputWindowDecoder.decodeLuad(blob(num(1.0), new byte[] {0x20, 'x'})));
    }

    @Test
    void absentAndEmptyAreNoOps() throws IOException {
        assertNull(LuaInputWindowDecoder.decodeLuad(new byte[0]));
        assertNull(LuaInputWindowDecoder.decodeLuad(null));
        for (var result : List.of(LuaInputWindowDecoder.decode(null),
                LuaInputWindowDecoder.decode(LuaInputWindowSaveState.empty()))) {
            assertEquals(Map.of("global", Map.of()), result.luaState());
            assertTrue(result.globalStates().isEmpty());
            assertTrue(result.timers().isEmpty());
            assertTrue(result.events().isEmpty());
            assertEquals(0, result.scriptsDecoded() + result.scriptsSkipped()
                + result.timersSkipped() + result.eventsSkipped());
        }
    }

    @Test
    void numberAndKeyEdgesMirrorHostConversion() throws IOException {
        Object mixed = LuaInputWindowDecoder.decodeLuad(blob(new byte[] {0x03},
            num(1.5), shortStr("a"), bool(true), shortStr("b"), new byte[] {0x04}));
        assertEquals(Map.of("1.5", "a", "true", "b"), mixed);

        Object nan = LuaInputWindowDecoder.decodeLuad(blob(num(Double.NaN)));
        assertTrue(nan instanceof Double && ((Double) nan).isNaN());
        Object inf = LuaInputWindowDecoder.decodeLuad(blob(num(Double.POSITIVE_INFINITY)));
        assertEquals(Double.POSITIVE_INFINITY, inf);
        assertEquals(-4L, LuaInputWindowDecoder.decodeLuad(blob(num(-4.0))));
        assertEquals(2.5, LuaInputWindowDecoder.decodeLuad(blob(num(2.5))));

        ByteArrayOutputStream matrix = new ByteArrayOutputStream();
        matrix.write(0x12);
        List<Object> components = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            leDouble(matrix, i + 0.5);
            components.add((double) (float) (i + 0.5));
        }
        Object transform = LuaInputWindowDecoder.decodeLuad(blob(matrix.toByteArray()));
        assertEquals(Map.of("$transformM", components), transform);
    }
}

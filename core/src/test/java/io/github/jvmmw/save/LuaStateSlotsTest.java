package io.github.jvmmw.save;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Batch BB native slots for the upstream {@code LUAM} scalars
 * (simulation time + last-generated ref): sibling keys of
 * {@code global}/{@code local} in the {@code luaState} map,
 * round-tripping through the existing v13 {@link LuaStateSection}
 * wire with no format change. Pre-change saves (no keys) read as
 * empty slots; malformed slot values fail open per slot.
 */
class LuaStateSlotsTest {

    private static final LuaStateSection.Slots SAMPLE =
        new LuaStateSection.Slots(true, 123.5, true, 42, -1);

    private static SaveFormat.Header header() {
        return SaveFormat.Header.builder()
            .description("Slots")
            .playerName("Test Hero")
            .playerLevel(3)
            .build();
    }

    private static Map<String, Object> baseState() {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("global", Map.of("mod.lua", Map.of("count", 7L)));
        state.put("local", Map.of("player", Map.of("p.lua", "saved-text")));
        return state;
    }

    private static Map<String, Object> sectionRoundTrip(Map<String, Object> state)
            throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        LuaStateSection.write(new DataOutputStream(bytes), state);
        return LuaStateSection.read(
            new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
    }

    @Test
    void slotsRoundTripThroughSection() throws IOException {
        Map<String, Object> state = LuaStateSection.withSlots(baseState(), SAMPLE);
        Map<String, Object> loaded = sectionRoundTrip(state);
        assertEquals(state, loaded);
        assertEquals(SAMPLE, LuaStateSection.slotsOf(loaded));
        // Script state untouched by the slot keys.
        assertEquals(baseState().get("global"), loaded.get("global"));
        assertEquals(baseState().get("local"), loaded.get("local"));
    }

    @Test
    void slotsRoundTripThroughSaveFormat() throws IOException {
        Map<String, Object> state = LuaStateSection.withSlots(baseState(), SAMPLE);
        byte[] bytes = SaveFormat.serialize(
            SaveSnapshot.builder(header()).luaState(state).build());
        assertEquals(21, bytes[7]);
        SaveSnapshot loaded = SaveFormat.deserialize(bytes);
        assertEquals(state, loaded.luaState());
        assertEquals(SAMPLE, LuaStateSection.slotsOf(loaded.luaState()));
    }

    @Test
    void legacyWithoutSlotsReadsEmpty() throws IOException {
        assertEquals(LuaStateSection.Slots.empty(),
            LuaStateSection.slotsOf(baseState()));
        assertEquals(LuaStateSection.Slots.empty(),
            LuaStateSection.slotsOf(sectionRoundTrip(baseState())));
        assertEquals(LuaStateSection.Slots.empty(), LuaStateSection.slotsOf(null));
        assertEquals(LuaStateSection.Slots.empty(), LuaStateSection.slotsOf(Map.of()));
        SaveSnapshot loaded = SaveFormat.deserialize(
            SaveFormat.serialize(SaveSnapshot.builder(header()).build()));
        assertTrue(LuaStateSection.slotsOf(loaded.luaState()).isEmpty());
    }

    @Test
    void malformedSlotsFailOpenPerSlot() {
        Map<String, Object> validRef = Map.of("index", 42L, "contentFile", -1L);

        Map<String, Object> badTime = new LinkedHashMap<>(baseState());
        badTime.put(LuaStateSection.KEY_SIMULATION_TIME, "soon");
        badTime.put(LuaStateSection.KEY_LAST_GENERATED_REF, validRef);
        LuaStateSection.Slots slots = LuaStateSection.slotsOf(badTime);
        assertFalse(slots.hasSimulationTime());
        assertTrue(slots.hasLastGeneratedRef());
        assertEquals(42, slots.lastGeneratedRefIndex());

        Map<String, Object> nanTime = new LinkedHashMap<>(baseState());
        nanTime.put(LuaStateSection.KEY_SIMULATION_TIME, Double.NaN);
        assertFalse(LuaStateSection.slotsOf(nanTime).hasSimulationTime());

        Map<String, Object> badRef = new LinkedHashMap<>(baseState());
        badRef.put(LuaStateSection.KEY_SIMULATION_TIME, 9.25);
        badRef.put(LuaStateSection.KEY_LAST_GENERATED_REF, "ref42");
        slots = LuaStateSection.slotsOf(badRef);
        assertTrue(slots.hasSimulationTime());
        assertEquals(9.25, slots.simulationTime());
        assertFalse(slots.hasLastGeneratedRef());

        // Missing subkey, fractional index, and out-of-int-range index.
        for (Object bad : java.util.List.of(
                Map.of("index", 42L),
                Map.of("index", 1.5, "contentFile", -1L),
                Map.of("index", 3_000_000_000L, "contentFile", -1L),
                java.util.List.of(42L, -1L))) {
            Map<String, Object> state = new LinkedHashMap<>(baseState());
            state.put(LuaStateSection.KEY_LAST_GENERATED_REF, bad);
            assertFalse(LuaStateSection.slotsOf(state).hasLastGeneratedRef(),
                "must fail open: " + bad);
        }
    }

    @Test
    void embedAbsentRemovesStaleKeysAndNeverMutatesInput() {
        Map<String, Object> stale = LuaStateSection.withSlots(baseState(), SAMPLE);
        Map<String, Object> cleared =
            LuaStateSection.withSlots(stale, LuaStateSection.Slots.empty());
        assertEquals(baseState(), cleared);
        // Input map untouched by either embed.
        assertEquals(SAMPLE, LuaStateSection.slotsOf(stale));

        Map<String, Object> fromNull = LuaStateSection.withSlots(null, SAMPLE);
        assertEquals(SAMPLE, LuaStateSection.slotsOf(fromNull));
        assertFalse(fromNull.containsKey("global"));

        // Non-finite simulation time drops at embed (fail-open).
        Map<String, Object> dropped = LuaStateSection.withSlots(baseState(),
            new LuaStateSection.Slots(true, Double.POSITIVE_INFINITY, false, 0, 0));
        assertEquals(baseState(), dropped);
    }

    // Minimal upstream LUAD builder (version byte + one NUMBER).
    private static byte[] numBlob(double value) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0);
        out.write(0x00);
        long bits = Double.doubleToLongBits(value);
        for (int shift = 0; shift < 64; shift += 8) {
            out.write((int) (bits >>> shift) & 0xff);
        }
        return out.toByteArray();
    }

    @Test
    void decoderEmbedsSlotsWhenPresent() throws IOException {
        var state = new LuaInputWindowSaveState(true, 123.5, true, 42, -1,
            java.util.List.of(),
            java.util.List.of(new LuaInputWindowSaveState.GlobalScript(
                "a.lua", null, numBlob(1.0), java.util.List.of())),
            java.util.List.of(), java.util.List.of(), java.util.List.of());

        var result = LuaInputWindowDecoder.decode(state);

        // Result fields stay verbatim...
        assertTrue(result.hasSimulationTime());
        assertEquals(123.5, result.simulationTime());
        assertEquals(42, result.lastGeneratedRefIndex());
        assertEquals(-1, result.lastGeneratedRefContentFile());
        // ...and the luaState map now carries the native slots.
        assertEquals(SAMPLE, LuaStateSection.slotsOf(result.luaState()));
        assertEquals(Map.of("a.lua", 1L), result.globalStates());
        assertEquals(SAMPLE,
            LuaStateSection.slotsOf(sectionRoundTrip(result.luaState())));
    }

    @Test
    void decoderWithoutScalarsEmitsNoSlotKeys() {
        var state = new LuaInputWindowSaveState(false, 0.0, false, 0, 0,
            java.util.List.of(),
            java.util.List.of(new LuaInputWindowSaveState.GlobalScript(
                "a.lua", null, numBlob(1.0), java.util.List.of())),
            java.util.List.of(), java.util.List.of(), java.util.List.of());

        var result = LuaInputWindowDecoder.decode(state);

        // Byte-identical pre-slot shape: only the global key.
        assertEquals(Map.of("global", Map.of("a.lua", 1L)), result.luaState());
        assertTrue(LuaStateSection.slotsOf(result.luaState()).isEmpty());
        assertEquals(Map.of("global", Map.of()),
            LuaInputWindowDecoder.decode(null).luaState());
    }
}

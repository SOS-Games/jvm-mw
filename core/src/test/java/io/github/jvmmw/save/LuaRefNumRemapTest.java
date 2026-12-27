package io.github.jvmmw.save;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Batch BA W1 pure-rule pins for {@link LuaRefNumRemap}, mirroring
 * the upstream save-load remap {@code @ f4bec41}: the index map is
 * {@code buildContentFileIndexMap} ({@code statemanagerimp.cpp:80-99},
 * via {@link GscrRemapRules#buildIndexMap}), only content-file refs
 * remap ({@code hasContentFile}, {@code formid.hpp:18}), and a miss
 * keeps the saved ref verbatim
 * ({@code userdataserializer.cpp:61-69}) — unlike {@code GSCR},
 * whose miss clears the target. No current order gates the remap
 * off with the input unchanged.
 */
class LuaRefNumRemapTest {

    private static final List<String> SAVE =
        List.of("Morrowind.esm", "Tribunal.esm", "Bloodmoon.esm");
    // Save index -> current index: 0->1, 1->2, 2->0.
    private static final List<String> CURRENT =
        List.of("Bloodmoon.esm", "Morrowind.esm", "Tribunal.esm");

    private static Map<String, Object> ref(long index, long contentFile) {
        return Map.of(LuaInputWindowDecoder.REF_KEY, List.of(index, contentFile));
    }

    @Test
    void nestedMarkersRemap() {
        Map<String, Object> deep = new LinkedHashMap<>();
        deep.put("deep", ref(1L, 0L));
        Map<String, Object> script = new LinkedHashMap<>();
        script.put("target", ref(42L, 1L));
        script.put("list", new ArrayList<>(List.of(ref(7L, 2L), "x", 3L)));
        script.put("gen", ref(9L, -1L));
        script.put("nested", deep);
        Map<String, Object> state = Map.of("global", Map.of("script.lua", script));
        Object snapshot = Map.of("global", Map.of("script.lua", Map.of(
            "target", ref(42L, 1L),
            "list", List.of(ref(7L, 2L), "x", 3L),
            "gen", ref(9L, -1L),
            "nested", Map.of("deep", ref(1L, 0L)))));

        var result = LuaRefNumRemap.remap(state, SAVE, CURRENT);

        assertFalse(result.gatedOff());
        assertEquals(3, result.remapped());
        assertEquals(0, result.unmapped());
        assertEquals(Map.of("global", Map.of("script.lua", Map.of(
            "target", ref(42L, 2L),
            "list", List.of(ref(7L, 0L), "x", 3L),
            "gen", ref(9L, -1L),
            "nested", Map.of("deep", ref(1L, 1L))))), result.value());
        // Pure copy: the input tree is unmodified.
        assertEquals(snapshot, state);
    }

    @Test
    void rootMarkerRemaps() {
        var result = LuaRefNumRemap.remap(ref(4_000_000_000L, 2L), SAVE, CURRENT);
        assertEquals(1, result.remapped());
        assertEquals(ref(4_000_000_000L, 0L), result.value());
    }

    @Test
    void missKeepsMarkerVerbatim() {
        // Tribunal absent locally: upstream Serializer keeps the
        // saved content file (userdataserializer.cpp:65-68).
        var result = LuaRefNumRemap.remap(
            Map.of("target", ref(42L, 1L)), List.of("Morrowind.esm", "Tribunal.esm"),
            List.of("Morrowind.esm"));
        assertFalse(result.gatedOff());
        assertEquals(0, result.remapped());
        assertEquals(1, result.unmapped());
        assertEquals(Map.of("target", ref(42L, 1L)), result.value());
    }

    @Test
    void outOfRangeSaveIndexIsAKeptMiss() {
        var result = LuaRefNumRemap.remap(ref(42L, 7L), SAVE, CURRENT);
        assertEquals(0, result.remapped());
        assertEquals(1, result.unmapped());
        assertEquals(ref(42L, 7L), result.value());
    }

    @Test
    void generatedRefsUntouchedAndUncounted() {
        Map<String, Object> state = Map.of(
            "a", ref(7L, -1L), "b", ref(8L, -2L));
        var result = LuaRefNumRemap.remap(state, SAVE, CURRENT);
        assertEquals(0, result.remapped());
        assertEquals(0, result.unmapped());
        assertEquals(state, result.value());
    }

    @Test
    void identityOrderIsEqualAndCountsHits() {
        Map<String, Object> state = Map.of(
            "target", ref(42L, 1L), "list", List.of(ref(7L, 0L)));
        var result = LuaRefNumRemap.remap(state, SAVE, SAVE);
        assertEquals(2, result.remapped());
        assertEquals(0, result.unmapped());
        assertEquals(state, result.value());
    }

    @Test
    void gatedOffWhenNoCurrentOrder() {
        Map<String, Object> state = Map.of("target", ref(42L, 1L));

        var nullCurrent = LuaRefNumRemap.remap(state, SAVE, null);
        assertTrue(nullCurrent.gatedOff());
        assertEquals(0, nullCurrent.remapped());
        assertEquals(0, nullCurrent.unmapped());
        assertSame(state, nullCurrent.value());

        var emptyCurrent = LuaRefNumRemap.remap(state, SAVE, List.of());
        assertTrue(emptyCurrent.gatedOff());
        assertSame(state, emptyCurrent.value());
    }

    @Test
    void nullValueIsIdentityAndNullSaveIsAllMisses() {
        var nullValue = LuaRefNumRemap.remap(null, SAVE, CURRENT);
        assertFalse(nullValue.gatedOff());
        assertNull(nullValue.value());
        assertEquals(0, nullValue.remapped());
        assertEquals(0, nullValue.unmapped());

        var nullSave = LuaRefNumRemap.remap(ref(42L, 0L), null, CURRENT);
        assertEquals(0, nullSave.remapped());
        assertEquals(1, nullSave.unmapped());
        assertEquals(ref(42L, 0L), nullSave.value());
    }

    @Test
    void malformedMarkerShapesWalkAsOrdinaryTables() {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("longPair", Map.of(LuaInputWindowDecoder.REF_KEY, List.of(1L, 2L, 3L)));
        state.put("textPair", Map.of(LuaInputWindowDecoder.REF_KEY, List.of("a", "b")));
        Map<String, Object> extraKey = new LinkedHashMap<>();
        extraKey.put(LuaInputWindowDecoder.REF_KEY, List.of(5L, 1L));
        extraKey.put("other", 1L);
        state.put("extraKey", extraKey);

        var result = LuaRefNumRemap.remap(state, SAVE, CURRENT);
        assertEquals(0, result.remapped());
        assertEquals(0, result.unmapped());
        assertEquals(state, result.value());
    }

    @Test
    void remapDecodedCoversTimersEventsAndDest() {
        var decoded = new LuaInputWindowDecoder.Result(
            Map.of("global", Map.of("script.lua", Map.of("target", ref(42L, 1L)))),
            List.of(new LuaInputWindowDecoder.TimerGroup("script.lua",
                List.of(new LuaInputWindowDecoder.DecodedTimer(
                    1, 12.5, "onTimer", ref(7L, 2L), true)))),
            List.of(
                new LuaInputWindowDecoder.DecodedEvent(
                    "localHit", true, 10, 1, ref(3L, 0L), true),
                new LuaInputWindowDecoder.DecodedEvent(
                    "globalEvt", false, 0, -1, "payload", true)),
            true, 99.0,
            true, 5, -1,
            1, 0, 0, 0);

        var result = LuaRefNumRemap.remapDecoded(decoded, SAVE, CURRENT);

        assertFalse(result.gatedOff());
        // luaState marker + timer argument + event data + event dest.
        assertEquals(4, result.remapped());
        assertEquals(0, result.unmapped());
        var out = result.result();
        assertEquals(Map.of("global", Map.of("script.lua",
            Map.of("target", ref(42L, 2L)))), out.luaState());
        assertEquals(ref(7L, 0L), out.timers().get(0).timers().get(0).argument());
        var localHit = out.events().get(0);
        assertEquals(2, localHit.destRefContentFile());
        assertEquals(ref(3L, 1L), localHit.data());
        // Simulation time and last-generated ref carry over verbatim.
        assertEquals(99.0, out.simulationTime());
        assertEquals(-1, out.lastGeneratedRefContentFile());
        // Input untouched.
        assertEquals(ref(42L, 1L), decoded.globalStates().get("script.lua") instanceof Map<?, ?> m
            ? m.get("target") : null);
    }

    @Test
    void remapDecodedNullAndGatedOffAreIdentity() {
        var nullDecoded = LuaRefNumRemap.remapDecoded(null, SAVE, CURRENT);
        assertTrue(nullDecoded.gatedOff());
        assertNull(nullDecoded.result());

        var decoded = LuaInputWindowDecoder.empty();
        var gated = LuaRefNumRemap.remapDecoded(decoded, SAVE, null);
        assertTrue(gated.gatedOff());
        assertSame(decoded, gated.result());
        assertEquals(0, gated.remapped());
        assertEquals(0, gated.unmapped());
    }
}

package io.github.jvmmw.save;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Batch BA W1: pure save-to-local content-file remapping for
 * RefNum markers in decoded Lua state.
 *
 * <p><b>Premise correction.</b> The brief named
 * {@code LuaScriptsCfg::adjustRefNums} ({@code luascripts.cpp:96-131
 * @ f4bec41}) as the save-load remap. Verified against upstream:
 * that function serves the <i>content-file</i> load path
 * ({@code esmstore.cpp:440}, {@code cfg.adjustRefNums(esm)}), where
 * a refusal-encoded content file means {@code 0} = the file itself
 * and {@code >0} = a 1-based parent index
 * ({@code luascripts.cpp:98-104}), an out-of-range value throws, and
 * the rewrite runs through BasicSerializer's adjust callback
 * ({@code serialization.cpp:118-119}). It never sees save data.
 *
 * <p>Save loads remap through a different mechanism, and that is
 * the one mirrored here. {@code statemanagerimp.cpp:468-470
 * @ f4bec41} builds the save-to-current index map
 * ({@code buildContentFileIndexMap}, {@code statemanagerimp.cpp:80-99}:
 * 0-based, first case-insensitive name match per save index — the
 * map {@link GscrRemapRules#buildIndexMap} already twins) and hands
 * it to both the {@code ESMReader} and the Lua manager. The Lua
 * loaders built from it ({@code luamanagerimp.cpp:86-87}) adjust
 * every deserialized RefNum userdata in
 * {@code MWLua::Serializer::adjustRefNum}
 * ({@code userdataserializer.cpp:61-69 @ f4bec41}): only refs with
 * a content file ({@code hasContentFile}, {@code mContentFile >= 0},
 * {@code formid.hpp:18}) remap, a hit rewrites the content file,
 * and a miss <i>keeps the saved value verbatim</i> — unlike the
 * {@code GSCR} targeted-script miss, which clears the target
 * ({@code globalscript.cpp:25-29}). The tree walk itself is
 * {@code deserializeImpl} ({@code serialization.cpp:287-301}): the
 * custom-deserialize hook fires for userdata in any value position,
 * table keys included, but this port's decoder
 * ({@link LuaInputWindowDecoder}) has no userdata-key form (such
 * blobs fail decode), so decoded markers only occur as values —
 * roots, map values, and list elements — which is exactly the walk
 * below. The {@code objlist} userdata type is adjusted element-wise
 * upstream ({@code userdataserializer.cpp:85-103}) but the decoder
 * rejects it, so no decoded form exists to remap here.
 *
 * <p>Scope, mirroring the upstream save-load call sites: global and
 * local script saved data and timer callback arguments
 * ({@code scriptscontainer.cpp:500-501,513-517 @ f4bec41}), pending
 * event data ({@code luaevents.cpp:83}), and the pending local-event
 * destination ref ({@code luaevents.cpp:79,91-94}: same map, miss
 * kept). Simulation time carries no ref, and the last-generated ref
 * is never remapped — upstream requires it generated and throws
 * otherwise ({@code luamanagerimp.cpp:751-754}); the port keeps its
 * carried values verbatim.
 *
 * <p>Fail-open gate, matching {@link GscrRemapRules}: a null or
 * empty current content list means no local load order was
 * supplied, so the input passes through unchanged
 * ({@code gatedOff}) — the converter's byte-identical default. A
 * null save list builds an empty index map, so every content-file
 * marker is a kept miss, as upstream's empty map behaves.
 */
public final class LuaRefNumRemap {

    private LuaRefNumRemap() {
    }

    /** Outcome of {@link #remap}: remapped value plus hit/miss counts. */
    public record RemapResult(Object value, int remapped, int unmapped, boolean gatedOff) {
    }

    /** Outcome of {@link #remapDecoded}: rebuilt decode result plus counts. */
    public record DecodedRemapResult(LuaInputWindowDecoder.Result result,
                                     int remapped, int unmapped, boolean gatedOff) {
    }

    /**
     * Deep-walks {@code value} (maps and lists; every other native
     * value passes through) and rewrites each decoded RefNum marker
     * — a single-entry {@code {$refNum: [index, contentFile]}} map
     * as emitted by {@link LuaInputWindowDecoder} — through the
     * {@link GscrRemapRules#buildIndexMap} mapping of the save order
     * onto {@code currentContentFiles}. Generated refs (negative
     * content file) are untouched and uncounted, per upstream's
     * {@code hasContentFile} gate. A miss keeps the marker verbatim
     * and counts it in {@code unmapped}. The input is never mutated;
     * a null value, or a null/empty current list, is the identity
     * ({@code gatedOff} set only in the latter case).
     */
    public static RemapResult remap(Object value, List<String> saveContentFiles,
                                    List<String> currentContentFiles) {
        if (currentContentFiles == null || currentContentFiles.isEmpty()) {
            return new RemapResult(value, 0, 0, true);
        }
        Map<Integer, Integer> indexMap =
            GscrRemapRules.buildIndexMap(saveContentFiles, currentContentFiles);
        int[] counts = new int[2];
        Object out = walk(value, indexMap, counts);
        return new RemapResult(out, counts[0], counts[1], false);
    }

    /**
     * Applies {@link #remap} across a whole decoder
     * {@link LuaInputWindowDecoder.Result}: the {@code luaState}
     * tree, every timer callback argument, every event's data, and
     * every local-event destination content file. Simulation time,
     * the last-generated ref, and all decode counts carry over
     * verbatim. Null input, or a null/empty current list, returns
     * the input unchanged with {@code gatedOff} set.
     */
    public static DecodedRemapResult remapDecoded(
            LuaInputWindowDecoder.Result decoded,
            List<String> saveContentFiles, List<String> currentContentFiles) {
        if (decoded == null || currentContentFiles == null || currentContentFiles.isEmpty()) {
            return new DecodedRemapResult(decoded, 0, 0, true);
        }
        Map<Integer, Integer> indexMap =
            GscrRemapRules.buildIndexMap(saveContentFiles, currentContentFiles);
        int[] counts = new int[2];

        Object luaState = walk(decoded.luaState(), indexMap, counts);
        @SuppressWarnings("unchecked")
        Map<String, Object> newLuaState = (Map<String, Object>) luaState;

        List<LuaInputWindowDecoder.TimerGroup> timers = new ArrayList<>();
        for (LuaInputWindowDecoder.TimerGroup group : decoded.timers()) {
            List<LuaInputWindowDecoder.DecodedTimer> groupTimers = new ArrayList<>();
            for (LuaInputWindowDecoder.DecodedTimer timer : group.timers()) {
                groupTimers.add(new LuaInputWindowDecoder.DecodedTimer(
                    timer.type(), timer.time(), timer.callbackName(),
                    walk(timer.argument(), indexMap, counts), timer.decoded()));
            }
            timers.add(new LuaInputWindowDecoder.TimerGroup(group.scriptPath(), groupTimers));
        }

        List<LuaInputWindowDecoder.DecodedEvent> events = new ArrayList<>();
        for (LuaInputWindowDecoder.DecodedEvent event : decoded.events()) {
            int destContentFile = event.destRefContentFile();
            if (event.hasDestRef() && destContentFile >= 0) {
                Integer local = indexMap.get(destContentFile);
                if (local != null) {
                    destContentFile = local;
                    counts[0]++;
                } else {
                    counts[1]++;
                }
            }
            events.add(new LuaInputWindowDecoder.DecodedEvent(
                event.name(), event.hasDestRef(), event.destRefIndex(), destContentFile,
                walk(event.data(), indexMap, counts), event.decoded()));
        }

        LuaInputWindowDecoder.Result out = new LuaInputWindowDecoder.Result(
            newLuaState, timers, events,
            decoded.hasSimulationTime(), decoded.simulationTime(),
            decoded.hasLastGeneratedRef(), decoded.lastGeneratedRefIndex(),
            decoded.lastGeneratedRefContentFile(),
            decoded.scriptsDecoded(), decoded.scriptsSkipped(),
            decoded.timersSkipped(), decoded.eventsSkipped());
        return new DecodedRemapResult(out, counts[0], counts[1], false);
    }

    private static Object walk(Object value, Map<Integer, Integer> indexMap, int[] counts) {
        if (value instanceof Map<?, ?> map) {
            long[] marker = markerParts(map);
            if (marker != null) {
                return remapMarker(map, marker, indexMap, counts);
            }
            Map<Object, Object> out = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                out.put(entry.getKey(), walk(entry.getValue(), indexMap, counts));
            }
            return out;
        }
        if (value instanceof List<?> list) {
            List<Object> out = new ArrayList<>(list.size());
            for (Object element : list) {
                out.add(walk(element, indexMap, counts));
            }
            return out;
        }
        return value;
    }

    /**
     * The {@code [index, contentFile]} pair of a decoder RefNum
     * marker, or null when {@code map} is not exactly that shape
     * (single {@code $refNum} entry holding a 2-element list of
     * numbers). Non-conforming maps walk as ordinary tables.
     */
    private static long[] markerParts(Map<?, ?> map) {
        if (map.size() != 1 || !(map.get(LuaInputWindowDecoder.REF_KEY) instanceof List<?> pair)
                || pair.size() != 2
                || !(pair.get(0) instanceof Number index)
                || !(pair.get(1) instanceof Number contentFile)) {
            return null;
        }
        return new long[] {index.longValue(), contentFile.longValue()};
    }

    private static Object remapMarker(Object markerMap, long[] parts,
                                      Map<Integer, Integer> indexMap, int[] counts) {
        long index = parts[0];
        long contentFile = parts[1];
        if (contentFile < 0) {
            // Generated ref: upstream's hasContentFile gate leaves it
            // untouched (userdataserializer.cpp:63 @ f4bec41).
            return markerMap;
        }
        Integer local = contentFile <= Integer.MAX_VALUE
            ? indexMap.get((int) contentFile) : null;
        if (local == null) {
            // Miss keeps the saved ref verbatim (no clearing, no throw).
            counts[1]++;
            return markerMap;
        }
        counts[0]++;
        return Map.of(LuaInputWindowDecoder.REF_KEY, List.of(index, (long) local));
    }
}

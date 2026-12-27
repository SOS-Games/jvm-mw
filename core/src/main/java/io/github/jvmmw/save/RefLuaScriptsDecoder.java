package io.github.jvmmw.save;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Decodes the per-ref local-script {@code LUAD} blobs carried
 * verbatim in {@link LuaInputWindowSaveState#refScripts()} into
 * native local-state values, reusing
 * {@link LuaInputWindowDecoder#decodeLuad} (the codec is not
 * forked here). Upstream shape: one {@code LuaScripts} value per
 * object ({@code objectstate.cpp:63 @ f4bec41} writes it between
 * the {@code HLOC} locals and {@code ENAB}), each script an
 * optional {@code LUAD} blob plus {@code LUAT} timers
 * ({@code luascripts.cpp:164-191} load, {@code :193-210} save
 * {@code @ f4bec41}; the {@code LUAS} path-vs-id branch is the
 * same one the global scripts use).
 *
 * <p><b>Runtime keying (premise correction).</b> The two runtime
 * key forms differ by subsystem. MwScript locals cache
 * cell-qualified {@code cellKey#takeKey} keys
 * ({@code MwScriptHost.refKey}, {@code MwScriptHost.java:287-293};
 * see {@code HlocLocalsSink.java:60-68}). Lua locals instead key
 * by {@link io.github.jvmmw.luasvc.LuaHandleRegistry#refKeyOf}
 * ({@code LuaHandleRegistry.java:68-73}: {@code cellKey + "|" +
 * takeKey}), which is the object key {@code LuaGameHost} attaches
 * and restores under ({@code LuaGameHost.java:651,686-714}); the
 * player object's scripts save under the player key
 * {@code "player"} ({@code JvmMwApp.java:8388}). This decoder
 * therefore keys {@link Result#localStates()} by the {@code |}
 * form ({@code "player"} for the {@code PLAY} player-self entry)
 * and carries both forms on {@link DecodedRef} ({@link
 * DecodedRef#pipeKey()} / {@link DecodedRef#hashKey()}) so the
 * MwScript form stays available losslessly.
 *
 * <p><b>RefNums stay verbatim.</b> Decoded {@code $refNum}
 * markers keep the save's content-file order, exactly as the
 * global decode does; no remapping happens here. Upstream
 * remaps RefNums on load through the save-to-current content
 * index map ({@code adjustRefNums}, {@code luascripts.cpp:96-131
 * @ f4bec41} on the config side; the same map the {@code GSCR}
 * remap rules use).
 *
 * <p><b>Failure model.</b> Mirrors {@link LuaInputWindowDecoder}:
 * an unresolved path/id skips that script entirely
 * ({@code scriptsSkipped}); a malformed {@code LUAD} keeps the
 * script entry with {@code decoded=false} and null state (also
 * {@code scriptsSkipped}) while its timers still decode; an
 * empty blob is decoded nil and counts as decoded. Timers are
 * decoded through the same codec path as the globals ({@link
 * LuaInputWindowDecoder.DecodedTimer}); a malformed timer
 * argument keeps the timer with {@code decoded=false}
 * ({@code timersSkipped}). Absent input (null state, empty
 * holder) decodes to an empty result with zero counts. Holder
 * order is preserved (the converter already sorts by
 * cellKey+takeKey); duplicate paths within one ref are
 * last-wins in {@link Result#localStates()}, as in the globals
 * map.
 */
public final class RefLuaScriptsDecoder {

    private RefLuaScriptsDecoder() {
    }

    /**
     * One local script of a ref, decoded fail-open per script.
     * {@code decoded} is false only when the {@code LUAD} blob was
     * malformed ({@code state} is then null); the script's timers
     * are still decoded, mirroring the globals decode.
     */
    public record DecodedLocalScript(String scriptPath, Object state,
                                     List<LuaInputWindowDecoder.DecodedTimer> timers,
                                     boolean decoded) {
        public DecodedLocalScript {
            scriptPath = scriptPath == null ? "" : scriptPath;
            timers = timers == null ? List.of() : List.copyOf(timers);
        }
    }

    /**
     * One ref's decoded local scripts. {@code scripts} holds the
     * scripts whose path resolved (holder order, {@code decoded}
     * flagging malformed blobs); a ref whose scripts all skipped
     * still appears here with an empty list. Keying mirrors the
     * holder entry exactly.
     */
    public record DecodedRef(String cellKey, String takeKey, int refIndex,
                             int refContentFile, String refId,
                             List<DecodedLocalScript> scripts) {
        public DecodedRef {
            cellKey = cellKey == null ? "" : cellKey;
            takeKey = takeKey == null ? "" : takeKey;
            refId = refId == null ? "" : refId;
            scripts = scripts == null ? List.of() : List.copyOf(scripts);
        }

        /** Lua object key ({@code LuaHandleRegistry.refKeyOf} form). */
        public String pipeKey() {
            return cellKey + "|" + takeKey;
        }

        /** MwScript runtime key ({@code MwScriptHost.refKey} form). */
        public String hashKey() {
            return cellKey.isEmpty() ? takeKey : cellKey + "#" + takeKey;
        }

        /** The {@code PLAY} player-self entry (not a kept inventory item). */
        public boolean isPlayerSelf() {
            return "PLAY".equals(cellKey) && !takeKey.startsWith("inv");
        }

        /**
         * Key under which this ref's states appear in
         * {@link Result#localStates()}: {@code "player"} for the
         * player-self entry, {@link #pipeKey()} otherwise.
         */
        public String objectKey() {
            return isPlayerSelf() ? "player" : pipeKey();
        }
    }

    /**
     * Decode outcome. {@code localStates} is the native
     * {@code "local"} value ({@code {objectKey: {path: state}}},
     * {@code LuaGameHost.saveAll}) holding only refs with at least
     * one decoded script. Counts: {@code scriptsDecoded} (includes
     * empty-blob nil scripts), {@code scriptsSkipped} (unresolved
     * path/id or malformed {@code LUAD}), {@code timersSkipped}
     * (malformed timer arguments; the timer itself is kept).
     */
    public record Result(List<DecodedRef> refs, Map<String, Object> localStates,
                         int scriptsDecoded, int scriptsSkipped, int timersSkipped) {
        public Result {
            refs = refs == null ? List.of() : List.copyOf(refs);
            localStates = localStates == null ? new LinkedHashMap<>() : localStates;
        }

        /** The {@code {"local": {objectKey: {path: state}}}} luaState half. */
        public Map<String, Object> luaState() {
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("local", localStates);
            return out;
        }
    }

    /** Empty decode (absent input): no refs, zero counts. */
    public static Result empty() {
        return new Result(List.of(), new LinkedHashMap<>(), 0, 0, 0);
    }

    /**
     * Decodes every per-ref {@code LUAD} blob (and timer argument)
     * in {@code state}. Never throws on malformed input: each
     * script/timer fails open independently. Null input reads as
     * {@link #empty()}.
     */
    public static Result decode(LuaInputWindowSaveState state) {
        if (state == null || state.refScripts().isEmpty()) {
            return empty();
        }
        List<DecodedRef> refs = new ArrayList<>(state.refScripts().size());
        Map<String, Object> locals = new LinkedHashMap<>();
        int scriptsDecoded = 0;
        int scriptsSkipped = 0;
        int timersSkipped = 0;
        for (LuaInputWindowSaveState.RefScripts entry : state.refScripts()) {
            if (entry == null) {
                continue;
            }
            List<DecodedLocalScript> decodedScripts = new ArrayList<>();
            Map<String, Object> states = null;
            for (LuaInputWindowSaveState.LocalScript script : entry.scripts()) {
                String path = resolvePath(state, script);
                if (path == null || path.isEmpty()) {
                    scriptsSkipped++;
                    continue;
                }
                Object value;
                boolean decoded;
                try {
                    value = LuaInputWindowDecoder.decodeLuad(script.data());
                    decoded = true;
                    scriptsDecoded++;
                } catch (IOException | RuntimeException e) {
                    // Skip only this script's state; the script entry
                    // (decoded=false) and its timers still decode
                    // below, matching the globals isolation.
                    value = null;
                    decoded = false;
                    scriptsSkipped++;
                }
                List<LuaInputWindowDecoder.DecodedTimer> timers = new ArrayList<>();
                for (LuaInputWindowSaveState.Timer timer : script.timers()) {
                    try {
                        timers.add(new LuaInputWindowDecoder.DecodedTimer(timer.type(),
                            timer.time(), timer.callbackName(),
                            LuaInputWindowDecoder.decodeLuad(timer.callbackArgument()), true));
                    } catch (IOException | RuntimeException e) {
                        timersSkipped++;
                        timers.add(new LuaInputWindowDecoder.DecodedTimer(timer.type(),
                            timer.time(), timer.callbackName(), null, false));
                    }
                }
                decodedScripts.add(new DecodedLocalScript(path, value, timers, decoded));
                if (decoded) {
                    if (states == null) {
                        states = new LinkedHashMap<>();
                    }
                    states.put(path, value);
                }
            }
            DecodedRef ref = new DecodedRef(entry.cellKey(), entry.takeKey(),
                entry.refIndex(), entry.refContentFile(), entry.refId(), decodedScripts);
            refs.add(ref);
            if (states != null && !states.isEmpty()) {
                locals.put(ref.objectKey(), states);
            }
        }
        return new Result(refs, locals, scriptsDecoded, scriptsSkipped, timersSkipped);
    }

    private static String resolvePath(LuaInputWindowSaveState state,
                                      LuaInputWindowSaveState.LocalScript script) {
        if (script.scriptPath() != null) {
            return script.scriptPath();
        }
        Integer id = script.scriptId();
        if (id != null && id >= 0 && id < state.scriptPaths().size()) {
            return state.scriptPaths().get(id);
        }
        return null;
    }
}

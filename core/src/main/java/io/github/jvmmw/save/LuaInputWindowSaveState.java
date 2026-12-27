package io.github.jvmmw.save;

import java.util.Arrays;
import java.util.List;

/**
 * Verbatim import of the upstream Lua-manager, input and window
 * save records that have no native {@link SaveSnapshot} sink yet.
 * The integrator seam is {@code OmwSaveConverter.Result.luaInputWindow()}.
 *
 * <p>The {@code LUAM} record ({@code luamanagerimp.cpp:728-741} write,
 * {@code luamanagerimp.cpp:743-771} read @ f4bec41) is decoded
 * structurally: {@code LUAW} simulation-time double, wide {@code FRMR}
 * last-generated FormId ({@code esmwriter.cpp:343-349}), {@code LUAP}
 * script-path strings ({@code configuration.cpp:208-212}), the global
 * {@code LuaScripts} ({@code luascripts.cpp:193-210} save,
 * {@code luascripts.cpp:164-191} load), and pending {@code LUAE}
 * events ({@code luaevents.cpp:64-70,101-114}). One version branch
 * matters inside the converter's 31..37 gate: a {@code LUAS} payload
 * is a script-path string at format {@code <=36} and an int32 script
 * id at 37 ({@code luascripts.cpp:169-176};
 * {@code MaxLuaScriptPathFormatVersion=36},
 * {@code formatversion.hpp:33-34 @ f4bec41}); at 37 the id indexes
 * {@link #scriptPaths()} ({@code configuration.cpp:199-205,214-226}).
 * {@code LUAD} blobs are upstream {@code LuaUtil::serialize}
 * output verbatim ({@code serialization.cpp} tags 0x00..0x80; NOT
 * the native {@link LuaStateSection} wire); they are kept as raw
 * bytes here and decoded by {@link LuaInputWindowDecoder}.
 *
 * <p>Input and window records are captured verbatim (record type
 * plus raw subrecord payloads, no decoding): {@code INPU} carries
 * only the seven control-disable toggles
 * ({@code controlswitch.cpp:51-65 @ f4bec41}; key/controller
 * bindings live in user config, not in the save,
 * {@code inputmanagerimp.cpp:237-240,250-258}), and
 * {@code GMAP}/{@code KEYS}/{@code ASPL}/{@code MARK} carry map,
 * quick-key, selected-spell and custom-marker state
 * ({@code windowmanagerimp.cpp:2017-2036}); the open-window state
 * itself is not serialized upstream
 * ({@code windowmanagerimp.cpp:2070}).
 *
 * <p>Per-ref local Lua scripts ({@code ObjectState} {@code LUAS}
 * blocks, {@code objectstate.cpp:63 @ f4bec41}, written between the
 * {@code HLOC} locals and {@code ENAB}) are captured verbatim into
 * {@link #refScripts()}, one entry per ref keyed exactly like the
 * {@code HLOC} locals in {@link CellRefScriptLocals}: {@code CSTA}
 * refs by {@code cellKey} + {@code takeKey}, the {@code PLAY} player
 * self ref by {@code PLAY} + its CSTA-form takeKey, and kept
 * inventory items by {@code PLAY} + {@code inv<keptIndex>:refId}.
 * Each entry's scripts use the same {@code LUAS} payload branch as
 * the global scripts (path string at format {@code <=36}, int32 id
 * indexing {@link #scriptPaths()} at 37), with the {@code LUAD} blob
 * and timers kept raw for the same integrator seam. A malformed
 * script block (short {@code LUAS} id at 37) is dropped and counted
 * by the converter; an absent block leaves no entry and touches no
 * notes.
 */
public record LuaInputWindowSaveState(
        boolean hasSimulationTime, double simulationTime,
        boolean hasLastGeneratedRef, int lastGeneratedRefIndex, int lastGeneratedRefContentFile,
        List<String> scriptPaths,
        List<GlobalScript> globalScripts,
        List<LuaEvent> events,
        List<RawRecord> inputRecords,
        List<RawRecord> windowRecords,
        List<RefScripts> refScripts) {

    public LuaInputWindowSaveState {
        scriptPaths = scriptPaths == null ? List.of() : List.copyOf(scriptPaths);
        globalScripts = globalScripts == null ? List.of() : List.copyOf(globalScripts);
        events = events == null ? List.of() : List.copyOf(events);
        inputRecords = inputRecords == null ? List.of() : List.copyOf(inputRecords);
        windowRecords = windowRecords == null ? List.of() : List.copyOf(windowRecords);
        refScripts = refScripts == null ? List.of() : List.copyOf(refScripts);
    }

    /** Pre-per-ref-scripts form; {@link #refScripts()} is empty. */
    public LuaInputWindowSaveState(boolean hasSimulationTime, double simulationTime,
            boolean hasLastGeneratedRef, int lastGeneratedRefIndex, int lastGeneratedRefContentFile,
            List<String> scriptPaths,
            List<GlobalScript> globalScripts,
            List<LuaEvent> events,
            List<RawRecord> inputRecords,
            List<RawRecord> windowRecords) {
        this(hasSimulationTime, simulationTime, hasLastGeneratedRef,
            lastGeneratedRefIndex, lastGeneratedRefContentFile, scriptPaths,
            globalScripts, events, inputRecords, windowRecords, List.of());
    }

    public static LuaInputWindowSaveState empty() {
        return new LuaInputWindowSaveState(false, 0.0, false, 0, 0,
            List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
    }

    public boolean isEmpty() {
        return !hasSimulationTime && !hasLastGeneratedRef
            && scriptPaths.isEmpty() && globalScripts.isEmpty() && events.isEmpty()
            && inputRecords.isEmpty() && windowRecords.isEmpty() && refScripts.isEmpty();
    }

    /**
     * One global script's saved data ({@code luascripts.cpp:89-94,
     * 164-210 @ f4bec41}). Exactly one of {@code scriptPath} /
     * {@code scriptId} is non-null: the path at format {@code <=36},
     * the {@code LUAP}-indexing id at 37. {@code data} is the
     * optional {@code LUAD} blob verbatim (empty when absent).
     */
    public record GlobalScript(String scriptPath, Integer scriptId, byte[] data,
                               List<Timer> timers) {

        public GlobalScript {
            data = data == null ? new byte[0] : Arrays.copyOf(data, data.length);
            timers = timers == null ? List.of() : List.copyOf(timers);
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof GlobalScript that
                && java.util.Objects.equals(scriptPath, that.scriptPath)
                && java.util.Objects.equals(scriptId, that.scriptId)
                && Arrays.equals(data, that.data)
                && timers.equals(that.timers);
        }

        @Override
        public int hashCode() {
            int hash = java.util.Objects.hashCode(scriptPath);
            hash = 31 * hash + java.util.Objects.hashCode(scriptId);
            hash = 31 * hash + Arrays.hashCode(data);
            return 31 * hash + timers.hashCode();
        }

        @Override
        public String toString() {
            return "GlobalScript[scriptPath=" + scriptPath + ", scriptId=" + scriptId
                + ", data=" + Arrays.toString(data) + ", timers=" + timers + "]";
        }
    }

    /**
     * One ref's local Lua scripts ({@code ObjectState}
     * {@code LuaScripts}, {@code objectstate.cpp:63} +
     * {@code luascripts.cpp:164-210} save/load {@code @ f4bec41}).
     * Keying mirrors {@link CellRefScriptLocals.Entry} exactly:
     * {@code cellKey} is the {@code I:name} / {@code E:x,y} form for
     * {@code CSTA} refs or {@code PLAY} for {@code PLAY}-record refs,
     * and {@code takeKey} is the {@code frmr:refId:pos} form (player
     * self likewise) or {@code inv<keptIndex>:refId} for kept
     * inventory items. Entries exist for every well-formed ref that
     * carried at least one surviving {@code LUAS} block, including
     * refs classified deleted/spawned in
     * {@link CellStateRemainders} (same rule as the {@code HLOC}
     * holder); {@code scripts} is never empty here.
     */
    public record RefScripts(String cellKey, String takeKey, int refIndex,
                             int refContentFile, String refId,
                             List<LocalScript> scripts) {

        public RefScripts {
            scripts = scripts == null ? List.of() : List.copyOf(scripts);
        }
    }

    /**
     * One local script of a {@link RefScripts} entry: the per-ref
     * twin of {@link GlobalScript} (same {@code LUAS} path-vs-id
     * branch, optional {@code LUAD} blob verbatim, {@code LUAT}
     * timers; {@code luascripts.cpp:164-210 @ f4bec41}). Exactly one
     * of {@code scriptPath} / {@code scriptId} is non-null in a
     * surviving entry: the path at format {@code <=36}, the
     * {@code LUAP}-indexing id at 37.
     */
    public record LocalScript(String scriptPath, Integer scriptId, byte[] data,
                              List<Timer> timers) {

        public LocalScript {
            data = data == null ? new byte[0] : Arrays.copyOf(data, data.length);
            timers = timers == null ? List.of() : List.copyOf(timers);
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof LocalScript that
                && java.util.Objects.equals(scriptPath, that.scriptPath)
                && java.util.Objects.equals(scriptId, that.scriptId)
                && Arrays.equals(data, that.data)
                && timers.equals(that.timers);
        }

        @Override
        public int hashCode() {
            int hash = java.util.Objects.hashCode(scriptPath);
            hash = 31 * hash + java.util.Objects.hashCode(scriptId);
            hash = 31 * hash + Arrays.hashCode(data);
            return 31 * hash + timers.hashCode();
        }

        @Override
        public String toString() {
            return "LocalScript[scriptPath=" + scriptPath + ", scriptId=" + scriptId
                + ", data=" + Arrays.toString(data) + ", timers=" + timers + "]";
        }
    }

    /**
     * One script timer ({@code LUAT} type byte + time double,
     * {@code LUAC} callback name, optional {@code LUAD} argument;
     * {@code luascripts.cpp:179-188,199-208}, types at
     * {@code luascripts.hpp:77-81 @ f4bec41}). {@code type} is the
     * raw byte: 0 simulation time, 1 game time.
     */
    public record Timer(int type, double time, String callbackName, byte[] callbackArgument) {

        public Timer {
            callbackName = callbackName == null ? "" : callbackName;
            callbackArgument = callbackArgument == null ? new byte[0]
                : Arrays.copyOf(callbackArgument, callbackArgument.length);
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Timer that
                && type == that.type
                && Double.compare(time, that.time) == 0
                && callbackName.equals(that.callbackName)
                && Arrays.equals(callbackArgument, that.callbackArgument);
        }

        @Override
        public int hashCode() {
            int hash = type;
            hash = 31 * hash + Double.hashCode(time);
            hash = 31 * hash + callbackName.hashCode();
            return 31 * hash + Arrays.hashCode(callbackArgument);
        }

        @Override
        public String toString() {
            return "Timer[type=" + type + ", time=" + time + ", callbackName=" + callbackName
                + ", callbackArgument=" + Arrays.toString(callbackArgument) + "]";
        }
    }

    /**
     * One pending Lua event ({@code LUAE} name + wide {@code FRMR}
     * destination + optional {@code LUAD} data;
     * {@code luaevents.cpp:64-70,76-99 @ f4bec41}). Upstream writes
     * an unset {@code RefNum} destination for global events
     * ({@code luaevents.cpp:103-107}); {@code hasDestRef} is false
     * only when the {@code FRMR} sub was absent or short, and the
     * global/local distinction stays with the consumer.
     */
    public record LuaEvent(String name, boolean hasDestRef, int destRefIndex,
                           int destRefContentFile, byte[] data) {

        public LuaEvent {
            name = name == null ? "" : name;
            data = data == null ? new byte[0] : Arrays.copyOf(data, data.length);
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof LuaEvent that
                && name.equals(that.name)
                && hasDestRef == that.hasDestRef
                && destRefIndex == that.destRefIndex
                && destRefContentFile == that.destRefContentFile
                && Arrays.equals(data, that.data);
        }

        @Override
        public int hashCode() {
            int hash = name.hashCode();
            hash = 31 * hash + Boolean.hashCode(hasDestRef);
            hash = 31 * hash + destRefIndex;
            hash = 31 * hash + destRefContentFile;
            return 31 * hash + Arrays.hashCode(data);
        }

        @Override
        public String toString() {
            return "LuaEvent[name=" + name + ", hasDestRef=" + hasDestRef
                + ", destRefIndex=" + destRefIndex
                + ", destRefContentFile=" + destRefContentFile
                + ", data=" + Arrays.toString(data) + "]";
        }
    }

    /** One {@code INPU} or window record captured verbatim. */
    public record RawRecord(String type, List<RawSub> subs) {

        public RawRecord {
            type = type == null ? "" : type;
            subs = subs == null ? List.of() : List.copyOf(subs);
        }
    }

    /** One raw subrecord payload of a {@link RawRecord}. */
    public record RawSub(String name, byte[] data) {

        public RawSub {
            name = name == null ? "" : name;
            data = data == null ? new byte[0] : Arrays.copyOf(data, data.length);
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof RawSub that
                && name.equals(that.name)
                && Arrays.equals(data, that.data);
        }

        @Override
        public int hashCode() {
            return 31 * name.hashCode() + Arrays.hashCode(data);
        }

        @Override
        public String toString() {
            return "RawSub[name=" + name + ", data=" + Arrays.toString(data) + "]";
        }
    }
}

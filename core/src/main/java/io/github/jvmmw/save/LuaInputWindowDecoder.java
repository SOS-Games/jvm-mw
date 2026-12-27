package io.github.jvmmw.save;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Decodes {@code LUAD} blobs carried verbatim in a
 * {@link LuaInputWindowSaveState} (global-script data, timer
 * callback arguments, {@code LUAE} event data) into native
 * {@link SaveSnapshot#luaState()} values.
 *
 * <p><b>Premise correction (Batch AZ W1).</b> {@code LUAD} blobs in
 * an {@code .omwsave} are <i>not</i> in the {@link LuaStateSection}
 * wire format. {@code LuaStateSection} is a native-JVM format
 * (version byte 0/1, then tags 0 nil / 1 false / 2 true / 3 long /
 * 4 double / 5 string / 6 list / 7 map) that only ever held
 * host-converted values from its own {@code LuaGameHost.saveAll}
 * map. {@code LUAD} blobs are upstream {@code LuaUtil} serializer
 * output verbatim ({@code luascripts.cpp:27-46,193-210 @ f4bec41},
 * {@code saveLuaBinaryData} writes the {@code LuaUtil::serialize}
 * string untouched): one version byte {@code 0} exactly
 * ({@code serialization.cpp:18,359-376 @ f4bec41}; empty means nil),
 * then the tagged tree of {@code serialization.cpp:20-39} —
 * {@code NUMBER 0x00} (little-endian double), {@code LONG_STRING
 * 0x01} (u32 length + bytes), {@code BOOLEAN 0x02} (byte),
 * {@code TABLE_START 0x03} / {@code TABLE_END 0x04} (flat
 * key/value pairs), userdata {@code VEC2 0x10 / VEC3 0x11 /
 * TRANSFORM_M 0x12 / TRANSFORM_Q 0x13 / VEC4 0x14 / COLOR 0x15},
 * short strings {@code 0x20|len} for {@code len < 32}, and custom
 * userdata {@code 0x40} (full) / {@code 0x80} (compact) — the only
 * custom type a save can carry is the RefNum {@code "o"}
 * ({@code serialization.hpp:30}, {@code userdataserializer.cpp:25-29,
 * 73-77 @ f4bec41}: 8 bytes, u32 index + i32 content file,
 * {@code formid.hpp:13-16}). This decoder therefore <i>translates</i>
 * the upstream wire; it does not feed {@code LUAD} bytes to
 * {@link LuaStateSection}. The stale "tags 0..7, the format
 * LuaStateSection mirrors" note in {@link LuaInputWindowSaveState}
 * (lines 25-29) describes the native format, not {@code LUAD}.
 *
 * <p><b>Native mapping</b> (values land in the
 * {@code LuaStateSection} domain — null / Boolean / Long / Double /
 * String / List / Map&lt;String,Object&gt; — mirroring the host
 * Lua-to-Java conversion in {@code LuaValues.fromLua} and the
 * binding value forms in {@code UtilBindings}):
 * <ul>
 *   <li>{@code NUMBER}: finite integral doubles in long range
 *       become {@link Long}; everything else (fractional, NaN,
 *       infinities) stays {@link Double}.</li>
 *   <li>Strings: UTF-8 (malformed sequences replaced, as in
 *       {@code LuaStateSection.read}; Lua strings are byte strings,
 *       so invalid UTF-8 is lossy).</li>
 *   <li>Tables: sequences (distinct integral keys exactly
 *       {@code 1..n}) become {@link List}; all other tables become
 *       {@code Map<String,Object>} with {@code String.valueOf(key)}
 *       keys, mirroring {@code LuaStateSection.read}. Duplicate
 *       wire keys are last-wins, as upstream {@code lua_settable}.
 *       Nil, NaN, table, or userdata keys have no native form and
 *       fail the blob.</li>
 *   <li>{@code VEC2/VEC3/VEC4} become {@code {x,y[,z[,w]]}} maps
 *       with {@link Double} components, {@code COLOR} becomes
 *       {@code {r,g,b,a}} — the host binding forms
 *       ({@code UtilBindings.vecOf}, {@code UiBindings.Color}) —
 *       with upstream's float cast applied
 *       ({@code serialization.cpp:305-353}).</li>
 *   <li>{@code TRANSFORM_M}/{@code TRANSFORM_Q} have no host form
 *       ({@code util.transform} is skipped upstream-port-side), so
 *       they decode losslessly to single-key marker maps
 *       {@link #TRANSFORM_M_KEY} / {@link #TRANSFORM_Q_KEY} holding
 *       component lists. RefNum custom userdata decodes to
 *       {@link #REF_KEY} → {@code [index, contentFile]} (u32 index
 *       widened to long). Markers survive a native save round-trip
 *       as plain maps; a script table that literally equals a
 *       marker would be indistinguishable — accepted, documented.</li>
 * </ul>
 *
 * <p><b>Failure model.</b> Mirrors upstream
 * {@code LuaUtil::deserialize} ({@code serialization.cpp:369-382}):
 * version byte must be {@code 0}, no trailing bytes, unknown tags
 * and unknown custom types fail, nesting capped at 32 tables
 * ({@code serialization.cpp:209}). {@link #decodeLuad} throws
 * {@link IOException} on any malformed blob; {@link #decode}
 * catches per blob and fails open per script/timer/event
 * (skip + count) — the same isolation upstream gets from its
 * per-script try/catch ({@code scriptscontainer.cpp:570-584
 * @ f4bec41}). An empty blob is nil (decoded, value null), never
 * a skip. Absent input (null or {@link LuaInputWindowSaveState#empty()})
 * decodes to an empty {@code {"global": {}}} with zero counts.
 *
 * <p><b>Integrator seam (W2).</b> {@link #decode} returns a
 * {@code {"global": {path: state}}} map ready for
 * {@code SaveSnapshot} {@code luaState} (merge under {@code "global"},
 * preserving any existing {@code "local"}; script-id entries are
 * resolved through {@code scriptPaths()}): {@code builder.luaState(
 * LuaInputWindowDecoder.decode(pendingOmwLuaInputWindow).luaState())}
 * plus a notes line from the {@code Result} counts. Simulation
 * time and last-generated ref now have native slots (Batch BB):
 * when present they are embedded in {@code luaState} under
 * {@link LuaStateSection#KEY_SIMULATION_TIME} /
 * {@link LuaStateSection#KEY_LAST_GENERATED_REF} (siblings of
 * {@code "global"}; absent scalars emit no keys, so the map is
 * byte-identical to the pre-slot shape) and also carried verbatim
 * on the {@link Result} fields. The integrator fold must copy
 * those sibling keys alongside {@code global}/{@code local} —
 * {@code LuaGameHost.loadAll} ignores siblings fail-open until a
 * restore consumer exists (see {@link LuaStateSection}). Timers
 * and events are deliberately not slotted (no native timer
 * registry exists to re-arm into; event redelivery needs
 * integrator-side destination resolution) and ride on the
 * {@link Result} decoded, for the integrator to re-arm or
 * discard explicitly.
 */
public final class LuaInputWindowDecoder {

    /** Marker key for a decoded RefNum custom userdata: {@code [index, contentFile]} longs. */
    public static final String REF_KEY = "$refNum";
    /** Marker key for a decoded {@code TRANSFORM_M}: 16 component doubles, row-major. */
    public static final String TRANSFORM_M_KEY = "$transformM";
    /** Marker key for a decoded {@code TRANSFORM_Q}: 4 component doubles (x, y, z, w). */
    public static final String TRANSFORM_Q_KEY = "$transformQ";

    private static final int MAX_DEPTH = 32;
    private static final int MAX_VALUES = 1_000_000;

    private LuaInputWindowDecoder() {
    }

    /** One global script's decoded timers (callback arguments decoded, fail-open). */
    public record DecodedTimer(int type, double time, String callbackName,
                               Object argument, boolean decoded) {
        public DecodedTimer {
            callbackName = callbackName == null ? "" : callbackName;
        }
    }

    /** Decoded timers grouped by resolved script path. */
    public record TimerGroup(String scriptPath, List<DecodedTimer> timers) {
        public TimerGroup {
            timers = timers == null ? List.of() : List.copyOf(timers);
        }
    }

    /** One pending event with {@code LUAE} data decoded (fail-open). */
    public record DecodedEvent(String name, boolean hasDestRef, int destRefIndex,
                               int destRefContentFile, Object data, boolean decoded) {
        public DecodedEvent {
            name = name == null ? "" : name;
        }
    }

    /**
     * Decode outcome. {@code luaState} is {@code {"global": {path:
     * state}}} (always present, possibly empty) for direct use as
     * the {@code global} half of {@code SaveSnapshot.luaState()};
     * simulation time / last-generated ref are carried through
     * verbatim and, when present, also embedded as native slots
     * in {@code luaState} (see {@link LuaStateSection}).
     * Counts: {@code scriptsDecoded} (includes empty-blob nil
     * scripts), {@code scriptsSkipped} (unresolved path/id or
     * malformed {@code LUAD}), {@code timersSkipped},
     * {@code eventsSkipped} (malformed blobs only; the timer/event
     * itself is kept with {@code decoded=false} and null data).
     */
    public record Result(Map<String, Object> luaState,
                         List<TimerGroup> timers,
                         List<DecodedEvent> events,
                         boolean hasSimulationTime, double simulationTime,
                         boolean hasLastGeneratedRef, int lastGeneratedRefIndex,
                         int lastGeneratedRefContentFile,
                         int scriptsDecoded, int scriptsSkipped,
                         int timersSkipped, int eventsSkipped) {
        public Result {
            luaState = luaState == null ? Map.of("global", Map.of())
                : new LinkedHashMap<>(luaState);
            timers = timers == null ? List.of() : List.copyOf(timers);
            events = events == null ? List.of() : List.copyOf(events);
        }

        /** The decoded {@code {path: state}} global-scripts map. */
        @SuppressWarnings("unchecked")
        public Map<String, Object> globalStates() {
            Object global = luaState.get("global");
            return global instanceof Map ? (Map<String, Object>) global : Map.of();
        }
    }

    /** Empty decode (absent input): {@code {"global": {}}}, zero counts. */
    public static Result empty() {
        return new Result(Map.of("global", new LinkedHashMap<>()),
            List.of(), List.of(), false, 0.0, false, 0, 0, 0, 0, 0, 0);
    }

    /**
     * Decodes every {@code LUAD} blob in {@code state} (global
     * scripts, their timer arguments, pending events) into native
     * values. Never throws on malformed input: each blob fails
     * open independently (see class javadoc). Null input reads as
     * {@link #empty()}.
     */
    public static Result decode(LuaInputWindowSaveState state) {
        if (state == null) {
            return empty();
        }
        Map<String, Object> globals = new LinkedHashMap<>();
        List<TimerGroup> timerGroups = new ArrayList<>();
        Map<String, Integer> timerGroupIndex = new LinkedHashMap<>();
        int scriptsDecoded = 0;
        int scriptsSkipped = 0;
        int timersSkipped = 0;
        for (LuaInputWindowSaveState.GlobalScript script : state.globalScripts()) {
            String path = resolvePath(state, script);
            if (path == null || path.isEmpty()) {
                scriptsSkipped++;
                continue;
            }
            try {
                globals.put(path, decodeLuad(script.data()));
                scriptsDecoded++;
            } catch (IOException | RuntimeException e) {
                // Skip only this entry; an earlier decoded entry for
                // the same path (duplicate ids in a corrupt save)
                // stays, matching per-entry upstream isolation.
                scriptsSkipped++;
            }
            if (!script.timers().isEmpty()) {
                List<DecodedTimer> decodedTimers = new ArrayList<>(script.timers().size());
                for (LuaInputWindowSaveState.Timer timer : script.timers()) {
                    try {
                        decodedTimers.add(new DecodedTimer(timer.type(), timer.time(),
                            timer.callbackName(), decodeLuad(timer.callbackArgument()), true));
                    } catch (IOException | RuntimeException e) {
                        timersSkipped++;
                        decodedTimers.add(new DecodedTimer(timer.type(), timer.time(),
                            timer.callbackName(), null, false));
                    }
                }
                TimerGroup group = new TimerGroup(path, decodedTimers);
                Integer at = timerGroupIndex.get(path);
                if (at != null) {
                    timerGroups.set(at, group);
                } else {
                    timerGroupIndex.put(path, timerGroups.size());
                    timerGroups.add(group);
                }
            }
        }
        List<DecodedEvent> events = new ArrayList<>(state.events().size());
        int eventsSkipped = 0;
        for (LuaInputWindowSaveState.LuaEvent event : state.events()) {
            try {
                events.add(new DecodedEvent(event.name(), event.hasDestRef(),
                    event.destRefIndex(), event.destRefContentFile(),
                    decodeLuad(event.data()), true));
            } catch (IOException | RuntimeException e) {
                eventsSkipped++;
                events.add(new DecodedEvent(event.name(), event.hasDestRef(),
                    event.destRefIndex(), event.destRefContentFile(), null, false));
            }
        }
        Map<String, Object> luaState = new LinkedHashMap<>();
        luaState.put("global", globals);
        // Batch BB: embed the LUAM scalars as native slots when
        // present (absent emits no keys; non-finite sim time drops
        // fail-open at embed — Result fields above stay verbatim).
        luaState = LuaStateSection.withSlots(luaState, new LuaStateSection.Slots(
            state.hasSimulationTime(), state.simulationTime(),
            state.hasLastGeneratedRef(), state.lastGeneratedRefIndex(),
            state.lastGeneratedRefContentFile()));
        return new Result(luaState, timerGroups, events,
            state.hasSimulationTime(), state.simulationTime(),
            state.hasLastGeneratedRef(), state.lastGeneratedRefIndex(),
            state.lastGeneratedRefContentFile(),
            scriptsDecoded, scriptsSkipped, timersSkipped, eventsSkipped);
    }

    private static String resolvePath(LuaInputWindowSaveState state,
                                      LuaInputWindowSaveState.GlobalScript script) {
        if (script.scriptPath() != null) {
            return script.scriptPath();
        }
        Integer id = script.scriptId();
        if (id != null && id >= 0 && id < state.scriptPaths().size()) {
            return state.scriptPaths().get(id);
        }
        return null;
    }

    /**
     * Decodes one {@code LUAD} blob (upstream {@code LuaUtil}
     * wire) into a native value. Empty/null input is nil
     * ({@code null}), mirroring {@code LuaUtil::deserialize("")}.
     *
     * @throws IOException on any malformed blob (bad version,
     *         truncation, unknown tag/type, trailing bytes,
     *         unsupported key, excess depth/size)
     */
    public static Object decodeLuad(byte[] data) throws IOException {
        if (data == null || data.length == 0) {
            return null;
        }
        Cursor in = new Cursor(data);
        int version = in.readU8();
        if (version != 0) {
            throw new IOException("Incorrect version of Lua serialization format: " + version);
        }
        Object value = readValue(in, 0, new int[] {MAX_VALUES});
        if (in.remaining() != 0) {
            throw new IOException("Unexpected data after serialized object");
        }
        return value;
    }

    // Upstream tags (serialization.cpp:20-39 @ f4bec41).
    private static Object readValue(Cursor in, int depth, int[] budget) throws IOException {
        if (depth > MAX_DEPTH) {
            throw new IOException("Lua state too deeply nested");
        }
        if (--budget[0] < 0) {
            throw new IOException("Lua state too large");
        }
        int type = in.readU8();
        // Custom userdata first (serialization.cpp:245): 0x80 compact, 0x40 full.
        if ((type & 0xC0) != 0) {
            return readCustom(in, type);
        }
        if ((type & 0x20) != 0) {
            return new String(in.readBytes(type & 0x1F), StandardCharsets.UTF_8);
        }
        return switch (type) {
            case 0x00 -> toNativeNumber(in.readDoubleLE());
            case 0x01 -> {
                long length = in.readU32LE();
                if (length > in.remaining()) {
                    throw new IOException("Unexpected end of serialized data");
                }
                yield new String(in.readBytes((int) length), StandardCharsets.UTF_8);
            }
            case 0x02 -> in.readU8() != 0;
            case 0x03 -> readTable(in, depth, budget);
            case 0x04 -> throw new IOException("Unexpected end of table during deserialization");
            case 0x10 -> vecMap(new double[] {
                    in.readDoubleLE(), in.readDoubleLE() }, new String[] {"x", "y"});
            case 0x11 -> vecMap(new double[] {
                    in.readDoubleLE(), in.readDoubleLE(), in.readDoubleLE() },
                new String[] {"x", "y", "z"});
            case 0x12 -> {
                List<Object> components = new ArrayList<>(16);
                for (int i = 0; i < 16; i++) {
                    components.add((double) (float) in.readDoubleLE());
                }
                yield Map.of(TRANSFORM_M_KEY, components);
            }
            case 0x13 -> {
                List<Object> components = new ArrayList<>(4);
                for (int i = 0; i < 4; i++) {
                    components.add((double) (float) in.readDoubleLE());
                }
                yield Map.of(TRANSFORM_Q_KEY, components);
            }
            case 0x14 -> vecMap(new double[] {
                    in.readDoubleLE(), in.readDoubleLE(), in.readDoubleLE(),
                    in.readDoubleLE() },
                new String[] {"x", "y", "z", "w"});
            case 0x15 -> {
                Map<String, Object> color = new LinkedHashMap<>();
                color.put("r", (double) in.readFloatLE());
                color.put("g", (double) in.readFloatLE());
                color.put("b", (double) in.readFloatLE());
                color.put("a", (double) in.readFloatLE());
                yield color;
            }
            default -> throw new IOException("Unknown type in serialized data: " + type);
        };
    }

    private static Object readTable(Cursor in, int depth, int[] budget) throws IOException {
        Map<Object, Object> entries = new LinkedHashMap<>();
        while (true) {
            if (in.remaining() == 0) {
                throw new IOException("Unexpected end of serialized data");
            }
            if (in.peekU8() == 0x04) {
                in.readU8();
                break;
            }
            Object key = readValue(in, depth + 1, budget);
            Object value = readValue(in, depth + 1, budget);
            if (key == null) {
                throw new IOException("nil key in serialized table");
            }
            if (key instanceof Map || key instanceof List) {
                throw new IOException("table/userdata key in serialized table");
            }
            if (key instanceof Double number && number.isNaN()) {
                throw new IOException("NaN key in serialized table");
            }
            entries.put(key, value);
        }
        int size = entries.size();
        boolean sequence = true;
        for (Object key : entries.keySet()) {
            if (!(key instanceof Long index) || index < 1 || index > size) {
                sequence = false;
                break;
            }
        }
        if (sequence) {
            List<Object> list = new ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                list.add(null);
            }
            for (Map.Entry<Object, Object> entry : entries.entrySet()) {
                list.set((int) (long) (Long) entry.getKey() - 1, entry.getValue());
            }
            return list;
        }
        Map<String, Object> map = new LinkedHashMap<>();
        for (Map.Entry<Object, Object> entry : entries.entrySet()) {
            map.put(String.valueOf(entry.getKey()), entry.getValue());
        }
        return map;
    }

    private static Object readCustom(Cursor in, int type) throws IOException {
        int typeNameSize;
        long dataSize;
        if ((type & 0x80) != 0) {
            typeNameSize = (type & 7) + 1;
            dataSize = (type >> 3) & 15;
        } else {
            typeNameSize = (type & 63) + 1;
            dataSize = in.readU32LE();
        }
        if (typeNameSize > in.remaining()) {
            throw new IOException("Unexpected end of serialized data");
        }
        String typeName = new String(in.readBytes(typeNameSize), StandardCharsets.UTF_8);
        if (dataSize > in.remaining()) {
            throw new IOException("Unexpected end of serialized data");
        }
        byte[] data = in.readBytes((int) dataSize);
        if (!"o".equals(typeName)) {
            throw new IOException("Unknown type in serialized data: " + typeName);
        }
        if (data.length != 8) {
            throw new IOException("Incorrect serialization format. Size of RefNum doesn't match");
        }
        long index = u32LE(data, 0);
        long contentFile = i32LE(data, 4);
        return Map.of(REF_KEY, List.of(index, contentFile));
    }

    private static Map<String, Object> vecMap(double[] wire, String[] names) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < names.length; i++) {
            map.put(names[i], (double) (float) wire[i]);
        }
        return map;
    }

    private static Object toNativeNumber(double number) {
        if (Double.isFinite(number) && number == Math.rint(number)
                && number >= Long.MIN_VALUE && number <= Long.MAX_VALUE) {
            return (long) number;
        }
        return number;
    }

    private static long u32LE(byte[] data, int off) {
        return (data[off] & 0xffL) | ((data[off + 1] & 0xffL) << 8)
            | ((data[off + 2] & 0xffL) << 16) | ((data[off + 3] & 0xffL) << 24);
    }

    private static int i32LE(byte[] data, int off) {
        return (data[off] & 0xff) | ((data[off + 1] & 0xff) << 8)
            | ((data[off + 2] & 0xff) << 16) | (data[off + 3] << 24);
    }

    /** Little-endian cursor; every overread fails like upstream getValue. */
    private static final class Cursor {
        private final byte[] data;
        private int pos;

        Cursor(byte[] data) {
            this.data = data;
        }

        int remaining() {
            return data.length - pos;
        }

        int peekU8() throws IOException {
            if (remaining() < 1) {
                throw new IOException("Unexpected end of serialized data");
            }
            return data[pos] & 0xff;
        }

        int readU8() throws IOException {
            int value = peekU8();
            pos++;
            return value;
        }

        byte[] readBytes(int length) throws IOException {
            if (length < 0 || length > remaining()) {
                throw new IOException("Unexpected end of serialized data");
            }
            byte[] out = new byte[length];
            System.arraycopy(data, pos, out, 0, length);
            pos += length;
            return out;
        }

        long readU32LE() throws IOException {
            byte[] bytes = readBytes(4);
            return u32LE(bytes, 0);
        }

        double readDoubleLE() throws IOException {
            byte[] bytes = readBytes(8);
            long bits = 0;
            for (int i = 7; i >= 0; i--) {
                bits = (bits << 8) | (bytes[i] & 0xffL);
            }
            return Double.longBitsToDouble(bits);
        }

        float readFloatLE() throws IOException {
            byte[] bytes = readBytes(4);
            return Float.intBitsToFloat(i32LE(bytes, 0));
        }
    }
}

package io.github.jvmmw.save;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.EOFException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * v13 tail: serialized Lua script state (LuaGameHost.saveAll map).
 *
 * <p>Shape follows OpenMW's Lua serializer start
 * (components/lua/serialization.cpp:20-40 @ f4bec41: first byte is the
 * format version, stored versions 0 and 1): one version byte (0), then
 * one tagged value tree. Tags: 0 nil, 1 false, 2 true, 3 long, 4 double,
 * 5 string, 6 list, 7 map. Floats from Lua arrive as doubles (engine
 * conversion), so whole numbers read back as longs only when the saved
 * value was integral-typed. Depth is capped against corrupt saves.</p>
 *
 * <p><b>Batch BB native slots.</b> The wire above already round-trips
 * arbitrary top-level map keys, so the upstream {@code LUAM} scalars
 * ride as sibling keys of {@code "global"}/{@code "local"} with no
 * format change (pre-change saves simply lack the keys and read as
 * {@link Slots#empty()}): {@link #KEY_SIMULATION_TIME} (a finite
 * {@link Double}) and {@link #KEY_LAST_GENERATED_REF} (an
 * {@code {index, contentFile}} long map, mirroring
 * {@code ItemRefNum} field names). Upstream writes both in
 * {@code LUAM} ({@code luamanagerimp.cpp:732-733 @ f4bec41}) and
 * consumes them on load — simulation time into the time manager,
 * last-generated ref into the world model, refusing a generated ref
 * with a content file ({@code luamanagerimp.cpp:748-754 @ f4bec41}).
 * Natively these are data-only slots today: {@code CoreSeam} exposes
 * simulation time through a getter only (no setter seam), and the
 * last-generated slot is the seed an integrator passes to
 * {@code ItemRefNum.Generator(ItemRefNum)}. {@code LuaGameHost.loadAll}
 * reads only {@code global}/{@code local} and ignores siblings, so
 * carrying slots is fail-open until those folds land. Timers and
 * pending events are deliberately not slotted: upstream re-arms
 * timers into per-container queues ({@code scriptscontainer.cpp:
 * 581-612 @ f4bec41}) and re-queues events ({@code luaevents.cpp:
 * 89-98 @ f4bec41}), but this port has no timer registry
 * ({@code AsyncBindings} is an empty placeholder; Lua callbacks
 * cannot cross into Java) and event redelivery needs integrator-side
 * destination resolution — both stay on the decoder
 * {@code Result} for that fold.</p>
 */
final class LuaStateSection {
    static final byte FORMAT_VERSION = 0;

    /** Top-level {@code luaState} key holding the simulation-time slot (finite double). */
    static final String KEY_SIMULATION_TIME = "_simulationTime";
    /** Top-level {@code luaState} key holding the last-generated-ref slot ({@code {index, contentFile}} longs). */
    static final String KEY_LAST_GENERATED_REF = "_lastGeneratedRef";

    private static final int MAX_DEPTH = 64;
    private static final int MAX_ITEMS = 1_000_000;

    private LuaStateSection() {
    }

    /**
     * The two {@code LUAM} scalars as native slots. Absent fields
     * carry zero values; {@link #isEmpty()} means no slot is present.
     */
    record Slots(boolean hasSimulationTime, double simulationTime,
                 boolean hasLastGeneratedRef, int lastGeneratedRefIndex,
                 int lastGeneratedRefContentFile) {
        static Slots empty() {
            return new Slots(false, 0.0, false, 0, 0);
        }

        boolean isEmpty() {
            return !hasSimulationTime && !hasLastGeneratedRef;
        }
    }

    /**
     * Returns a copy of {@code luaState} (null reads empty) with the
     * slot keys set from {@code slots} or removed when absent — an
     * absent slot never leaves a stale value behind, so a state with
     * no slots writes byte-identically to the pre-slot shape. A
     * non-finite simulation time is dropped (fail-open). Never
     * mutates the input.
     */
    static Map<String, Object> withSlots(Map<String, Object> luaState, Slots slots) {
        Map<String, Object> copy = luaState == null
            ? new LinkedHashMap<>() : new LinkedHashMap<>(luaState);
        if (slots != null && slots.hasSimulationTime()
                && Double.isFinite(slots.simulationTime())) {
            copy.put(KEY_SIMULATION_TIME, slots.simulationTime());
        } else {
            copy.remove(KEY_SIMULATION_TIME);
        }
        if (slots != null && slots.hasLastGeneratedRef()) {
            Map<String, Object> ref = new LinkedHashMap<>();
            ref.put("index", (long) slots.lastGeneratedRefIndex());
            ref.put("contentFile", (long) slots.lastGeneratedRefContentFile());
            copy.put(KEY_LAST_GENERATED_REF, ref);
        } else {
            copy.remove(KEY_LAST_GENERATED_REF);
        }
        return copy;
    }

    /**
     * Extracts the slots from a {@code luaState} map, fail-open per
     * slot: a missing, mistyped, non-finite, or out-of-range value
     * reads as absent for that slot only, the sibling slot still
     * extracts, and this method never throws (null map reads empty).
     */
    static Slots slotsOf(Map<String, Object> luaState) {
        if (luaState == null) {
            return Slots.empty();
        }
        boolean hasTime = false;
        double time = 0.0;
        if (luaState.get(KEY_SIMULATION_TIME) instanceof Number number
                && Double.isFinite(number.doubleValue())) {
            hasTime = true;
            time = number.doubleValue();
        }
        boolean hasRef = false;
        int index = 0;
        int contentFile = 0;
        if (luaState.get(KEY_LAST_GENERATED_REF) instanceof Map<?, ?> ref) {
            Integer parsedIndex = asInt(ref.get("index"));
            Integer parsedContentFile = asInt(ref.get("contentFile"));
            if (parsedIndex != null && parsedContentFile != null) {
                hasRef = true;
                index = parsedIndex;
                contentFile = parsedContentFile;
            }
        }
        return new Slots(hasTime, time, hasRef, index, contentFile);
    }

    /** Integral {@code Number} within int range, else null (doubles/strings/null included). */
    private static Integer asInt(Object value) {
        if (!(value instanceof Byte || value instanceof Short
                || value instanceof Integer || value instanceof Long)) {
            return null;
        }
        long number = ((Number) value).longValue();
        return number < Integer.MIN_VALUE || number > Integer.MAX_VALUE
            ? null : (int) number;
    }

    static void write(DataOutput out, Map<String, Object> state) throws IOException {
        out.writeByte(FORMAT_VERSION);
        writeValue(out, state == null ? Map.of() : state, 0);
    }

    static Map<String, Object> read(DataInput in) throws IOException {
        int version = in.readUnsignedByte();
        if (version > 1) {
            throw new IOException("unsupported Lua state format version " + version);
        }
        Object value = readValue(in, 0, new int[]{MAX_ITEMS});
        if (!(value instanceof Map)) {
            return Map.of();
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> map = (Map<String, Object>) value;
        return map;
    }

    private static void writeValue(DataOutput out, Object value, int depth) throws IOException {
        if (depth > MAX_DEPTH) {
            throw new IOException("Lua state too deeply nested");
        }
        if (value == null) {
            out.writeByte(0);
        } else if (value instanceof Boolean bool) {
            out.writeByte(bool ? 2 : 1);
        } else if (value instanceof Byte || value instanceof Short || value instanceof Integer
                || value instanceof Long) {
            out.writeByte(3);
            out.writeLong(((Number) value).longValue());
        } else if (value instanceof Number number) {
            out.writeByte(4);
            out.writeDouble(number.doubleValue());
        } else if (value instanceof String text) {
            out.writeByte(5);
            byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
            out.writeInt(bytes.length);
            out.write(bytes);
        } else if (value instanceof List<?> list) {
            out.writeByte(6);
            out.writeInt(list.size());
            for (Object item : list) {
                writeValue(out, item, depth + 1);
            }
        } else if (value instanceof Map<?, ?> map) {
            out.writeByte(7);
            out.writeInt(map.size());
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                writeValue(out, String.valueOf(entry.getKey()), depth + 1);
                writeValue(out, entry.getValue(), depth + 1);
            }
        } else {
            // Unknown Java middleman types (engine markers etc.) degrade to text.
            writeValue(out, String.valueOf(value), depth);
        }
    }

    private static Object readValue(DataInput in, int depth, int[] budget) throws IOException {
        if (depth > MAX_DEPTH) {
            throw new IOException("Lua state too deeply nested");
        }
        if (--budget[0] < 0) {
            throw new IOException("Lua state too large");
        }
        int tag = in.readUnsignedByte();
        return switch (tag) {
            case 0 -> null;
            case 1 -> Boolean.FALSE;
            case 2 -> Boolean.TRUE;
            case 3 -> in.readLong();
            case 4 -> in.readDouble();
            case 5 -> {
                int length = in.readInt();
                if (length < 0 || length > 16_000_000) {
                    throw new IOException("bad Lua string length " + length);
                }
                byte[] bytes = new byte[length];
                in.readFully(bytes);
                yield new String(bytes, StandardCharsets.UTF_8);
            }
            case 6 -> {
                int size = in.readInt();
                if (size < 0 || size > MAX_ITEMS) {
                    throw new IOException("bad Lua list size " + size);
                }
                List<Object> list = new ArrayList<>(size);
                for (int i = 0; i < size; i++) {
                    list.add(readValue(in, depth + 1, budget));
                }
                yield list;
            }
            case 7 -> {
                int size = in.readInt();
                if (size < 0 || size > MAX_ITEMS) {
                    throw new IOException("bad Lua map size " + size);
                }
                Map<String, Object> map = new LinkedHashMap<>();
                for (int i = 0; i < size; i++) {
                    Object key = readValue(in, depth + 1, budget);
                    Object entry = readValue(in, depth + 1, budget);
                    map.put(String.valueOf(key), entry);
                }
                yield map;
            }
            default -> throw new IOException("bad Lua value tag " + tag);
        };
    }
}

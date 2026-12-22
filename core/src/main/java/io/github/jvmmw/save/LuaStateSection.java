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
 */
final class LuaStateSection {
    static final byte FORMAT_VERSION = 0;
    private static final int MAX_DEPTH = 64;
    private static final int MAX_ITEMS = 1_000_000;

    private LuaStateSection() {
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

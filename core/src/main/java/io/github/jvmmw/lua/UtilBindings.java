package io.github.jvmmw.lua;

import io.github.sosgames.engine.lua.LuaApiModule;
import io.github.sosgames.engine.lua.LuaBindings;
import io.github.sosgames.engine.lua.LuaHost;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@code openmw.util} package ported from OpenMW
 * {@code components/lua/utilpackage.cpp} + {@code components/lua/util.lua}
 * @ f4bec41 onto the engine {@link LuaBindings} allow-list.
 *
 * <p>DIFFERS (engine limit): upstream vectors/colors/box/transforms
 * are userdata with metamethods, methods and swizzle fields
 * (utilpackage.cpp:80-182, 190-382). Engine callbacks can only
 * return data, so vectors cross as {@code {x,y[,z[,w]]}} maps and
 * colors as {@code {r,g,b,a}} maps; swizzle fields are omitted
 * (the {@code "0"}/{@code "1"} constant keys make the engine's
 * LuaJ table iteration throw when such a map crosses back into
 * Java through {@code LuaArgs.value}). The named vector
 * methods ({@code dot}, {@code length}, {@code length2},
 * {@code normalize}, {@code emul}, {@code ediv}, {@code cross},
 * {@code rotate}) and {@code Color.asRgb/asRgba/asHex} are exposed
 * as util/color-table functions taking those maps. Operators,
 * swizzles, {@code box} and {@code transform}
 * are SKIPPED (userdata/metamethod surface), as is {@code loadCode}
 * (utilpackage.cpp:421-431; no Lua compiler handle reaches Java
 * callbacks through the engine API).</p>
 *
 * <p>Vector arguments accept either representation: a
 * {@code {x,y,z,w}} map or a 1-based Lua array list. Missing
 * components read as 0. All vector math is float, mirroring osg
 * Vec2f/Vec3f/Vec4f.</p>
 */
public final class UtilBindings implements LuaApiModule, LuaBindingPackage {
    public static final String MODULE_NAME = "openmw.util";

    /** Shared-contract alias (sibling slices name this MODULE). */
    public static final String MODULE = MODULE_NAME;

    public UtilBindings() {
    }

    /** Register into an existing bindings table. */
    public static void register(LuaBindings bindings) {
        new UtilBindings().install(bindings);
    }

    @Override
    public void register(LuaHost host) {
        host.addModule(MODULE, this::install);
    }

    @Override
    public String name() {
        return MODULE_NAME;
    }

    // OpenMW components/lua/utilpackage.cpp:185-434 @ f4bec41
    // (initUtilPackage), util functions only; see class javadoc.
    @Override
    public void install(LuaBindings api) {
        // utilpackage.cpp:191 (vector2), 197 (vector3), 204 (vector4).
        api.function("vector2", args -> vec2((float) args.number(1), (float) args.number(2)));
        api.function("vector3", args -> vec3((float) args.number(1), (float) args.number(2), (float) args.number(3)));
        api.function("vector4", args -> vec4((float) args.number(1), (float) args.number(2),
                (float) args.number(3), (float) args.number(4)));

        // utilpackage.cpp:149-170 (addVectorMethods) as util functions.
        api.function("dot", args -> dot(components(args.value(1), 4), components(args.value(2), 4)));
        api.function("length", args -> length(components(args.value(1), 4)));
        api.function("length2", args -> length2(components(args.value(1), 4)));
        api.function("normalize", args -> {
            float[] v = components(args.value(1), 4);
            int n = arity(args.value(1));
            // utilpackage.cpp:152-158: zero vector -> (zero, 0).
            float len = length(v);
            if (len == 0) {
                return List.of(vecOf(v, n, 0.0f), 0.0);
            }
            float scale = 1.0f / len;
            float[] scaled = new float[4];
            for (int i = 0; i < 4; i++) {
                scaled[i] = v[i] * scale;
            }
            return List.of(vecOf(scaled, n, scale), (double) len);
        });
        api.function("emul", args -> {
            float[] a = components(args.value(1), 4);
            float[] b = components(args.value(2), 4);
            float[] out = new float[4];
            for (int i = 0; i < 4; i++) {
                out[i] = a[i] * b[i];
            }
            return vecOf(out, arity(args.value(1)), 0.0f);
        });
        api.function("ediv", args -> {
            float[] a = components(args.value(1), 4);
            float[] b = components(args.value(2), 4);
            float[] out = new float[4];
            for (int i = 0; i < 4; i++) {
                out[i] = a[i] / b[i];
            }
            return vecOf(out, arity(args.value(1)), 0.0f);
        });
        // utilpackage.cpp:200-201 (Vec3 cross / involution operator).
        api.function("cross", args -> {
            float[] a = components(args.value(1), 3);
            float[] b = components(args.value(2), 3);
            return vec3(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]);
        });
        // utilpackage.cpp:194 (Vec2.rotate = Misc::rotateVec2f,
        // mathutil.hpp:23-28: counterclockwise, radians).
        api.function("rotate", args -> {
            float[] v = components(args.value(1), 2);
            float angle = (float) args.number(2);
            float s = (float) Math.sin(angle);
            float c = (float) Math.cos(angle);
            return vec2(v[0] * c + v[1] * -s, v[0] * s + v[1] * c);
        });

        installColor(api);
        installLuaUtilFunctions(api);
        installBitFunctions(api);

        // utilpackage.cpp:390-391: identity here (engine tables carry
        // no read-only metatable protection upstream relies on).
        api.function("makeReadOnly", args -> args.count() > 0 ? args.value(1) : null);
        api.function("makeStrictReadOnly", args -> args.count() > 0 ? args.value(1) : null);
    }

    // OpenMW utilpackage.cpp:245-271 @ f4bec41 (color table) and
    // 234-243 (Color fields/methods, flattened onto the table).
    private void installColor(LuaBindings api) {
        api.table("color", color -> {
            // utilpackage.cpp:246-248.
            color.function("rgba", args -> new UiBindings.Color(
                    (float) args.number(1), (float) args.number(2), (float) args.number(3),
                    (float) args.number(4)).asMap());
            color.function("rgb", args -> new UiBindings.Color(
                    (float) args.number(1), (float) args.number(2), (float) args.number(3), 1.0).asMap());
            color.function("hex", args -> UiBindings.Color.fromHex(args.string(1)).asMap());
            color.function("commaString", args -> commaString(args.string(1)).asMap());
            // utilpackage.cpp:240-242 (Color methods as functions).
            color.function("asRgba", args -> colorOf(args.value(1)).asMap());
            color.function("asRgb", args -> {
                UiBindings.Color c = colorOf(args.value(1));
                Map<String, Object> map = new LinkedHashMap<>();
                map.put("r", c.r());
                map.put("g", c.g());
                map.put("b", c.b());
                return map;
            });
            color.function("asHex", args -> colorOf(args.value(1)).toHex());
        });
    }

    // OpenMW utilpackage.cpp:249-270 @ f4bec41 (commaString).
    static UiBindings.Color commaString(String str) {
        int wrongChars = 0;
        for (int i = 0; i < str.length(); i++) {
            char c = str.charAt(i);
            if (!(c >= '0' && c <= '9') && c != ' ' && c != ',') {
                wrongChars++;
            }
        }
        if (wrongChars != 0) {
            throw new IllegalStateException("Invalid comma-separated color: " + str);
        }
        List<String> rgba = splitComma(str);
        if (rgba.size() != 3 && rgba.size() != 4) {
            throw new IllegalStateException("Invalid comma-separated color: " + str);
        }
        if (rgba.size() == 3) {
            rgba.add("255");
        }
        // MyGUI::utility::parseInt semantics on the validated digit
        // text: leading spaces are skipped, value/255.f per channel.
        return new UiBindings.Color(parseInt(rgba.get(0)) / 255.0f, parseInt(rgba.get(1)) / 255.0f,
                parseInt(rgba.get(2)) / 255.0f, parseInt(rgba.get(3)) / 255.0f);
    }

    private static List<String> splitComma(String str) {
        // StringUtils::split keeps trailing empty fields in the
        // upstream split used here; mirror with limit -1.
        List<String> parts = new ArrayList<>(List.of(str.split(",", -1)));
        return parts;
    }

    private static int parseInt(String text) {
        return Integer.parseInt(text.trim());
    }

    private static UiBindings.Color colorOf(Object value) {
        UiBindings.Color color = UiBindings.Color.fromValue(value);
        if (color == null) {
            throw new IllegalStateException("color expected, got "
                    + (value == null ? "nil" : value.getClass().getSimpleName()));
        }
        return color;
    }

    // OpenMW components/lua/util.lua:4-19 @ f4bec41 (merged into the
    // util table at utilpackage.cpp:384-387).
    private void installLuaUtilFunctions(LuaBindings api) {
        api.function("remap", args -> {
            double value = args.number(1);
            double min = args.number(2);
            double max = args.number(3);
            double newMin = args.number(4);
            double newMax = args.number(5);
            return newMin + (value - min) * (newMax - newMin) / (max - min);
        });
        api.function("round", args -> {
            double value = args.number(1);
            return value >= 0 ? Math.floor(value + 0.5) : Math.ceil(value - 0.5);
        });
        api.function("clamp", args -> {
            double value = args.number(1);
            double low = args.number(2);
            double high = args.number(3);
            return value < low ? low : (value > high ? high : value);
        });
        api.function("normalizeAngle", args -> {
            double angle = args.number(1);
            double fullTurns = angle / (2 * Math.PI) + 0.5;
            return (fullTurns - Math.floor(fullTurns) - 0.5) * (2 * Math.PI);
        });
    }

    // OpenMW utilpackage.cpp:393-419 @ f4bec41: bit32 (bor/band/bxor/
    // bnot) when present, else the unsigned fold fallbacks reproduced
    // here. All operations are 32-bit unsigned.
    private void installBitFunctions(LuaBindings api) {
        api.function("bitOr", args -> {
            long result = 0;
            for (int i = 1; i <= args.count(); i++) {
                result |= unsigned32(args.number(i));
            }
            return result;
        });
        api.function("bitAnd", args -> {
            long result = args.count() > 0 ? unsigned32(args.number(1)) : 0;
            for (int i = 2; i <= args.count(); i++) {
                result &= unsigned32(args.number(i));
            }
            return result;
        });
        api.function("bitXor", args -> {
            long result = 0;
            for (int i = 1; i <= args.count(); i++) {
                result ^= unsigned32(args.number(i));
            }
            return result;
        });
        api.function("bitNot", args -> (~unsigned32(args.number(1))) & 0xFFFF_FFFFL);
    }

    private static long unsigned32(double number) {
        return ((long) number) & 0xFFFF_FFFFL;
    }

    // -- vector maps ---------------------------------------------------

    static Map<String, Object> vec2(float x, float y) {
        return vecOf(new float[] {x, y, 0, 0}, 2, 0.0f);
    }

    static Map<String, Object> vec3(float x, float y, float z) {
        return vecOf(new float[] {x, y, z, 0}, 3, 0.0f);
    }

    static Map<String, Object> vec4(float x, float y, float z, float w) {
        return vecOf(new float[] {x, y, z, w}, 4, 0.0f);
    }

    /**
     * Builds the data map for an n-component vector (n = 2..4):
     * primary fields only. Upstream also exposes the {@code "0"}/
     * {@code "1"} constants and every swizzle permutation
     * (utilpackage.cpp:85-137); those keys break engine table
     * conversion on the way back into Java (see class javadoc).
     */
    static Map<String, Object> vecOf(float[] v, int n, float unused) {
        String[] names = {"x", "y", "z", "w"};
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) {
            map.put(names[i], (double) v[i]);
        }
        return map;
    }

    /** Arity of a vector value: map key count capped at fields, list size. */
    static int arity(Object value) {
        if (value instanceof List<?> list) {
            return Math.max(2, Math.min(4, list.size()));
        }
        if (value instanceof Map<?, ?> map) {
            if (map.containsKey("w")) {
                return 4;
            }
            if (map.containsKey("z")) {
                return 3;
            }
            return 2;
        }
        return 2;
    }

    /** First {@code n} components of a vector map/list value. */
    static float[] components(Object value, int n) {
        float[] out = new float[4];
        if (value instanceof Map<?, ?> map) {
            String[] names = {"x", "y", "z", "w"};
            for (int i = 0; i < Math.min(n, 4); i++) {
                Object component = map.get(names[i]);
                out[i] = component instanceof Number number ? (float) number.doubleValue() : 0.0f;
            }
            return out;
        }
        if (value instanceof List<?> list) {
            for (int i = 0; i < Math.min(n, list.size()); i++) {
                Object component = list.get(i);
                out[i] = component instanceof Number number ? (float) number.doubleValue() : 0.0f;
            }
            return out;
        }
        throw new IllegalStateException("vector expected, got "
                + (value == null ? "nil" : value.getClass().getSimpleName()));
    }

    // utilpackage.cpp:149 (dot = a * b), 150-151 (length/length2).
    static double dot(float[] a, float[] b) {
        return (double) (a[0] * b[0] + a[1] * b[1] + a[2] * b[2] + a[3] * b[3]);
    }

    static float length(float[] v) {
        return (float) Math.sqrt(length2(v));
    }

    static float length2(float[] v) {
        return v[0] * v[0] + v[1] * v[1] + v[2] * v[2] + v[3] * v[3];
    }
}

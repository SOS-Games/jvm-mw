package io.github.jvmmw.fallback;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import io.github.jvmmw.misc.strings.StringUtils;

/**
 * Fallback settings store, ported from
 * {@code components/fallback/fallback.cpp} @ f4bec41
 * (declarations {@code components/fallback/fallback.hpp:13-34}).
 *
 * <p>DIFFERS: upstream maps are {@code static} (fallback.hpp:15-17);
 * Java uses instance fields, following the
 * {@code settings/SettingsStore} instance precedent so tests isolate
 * state. The app holds one instance. Java exception mapping:
 * upstream {@code std::logic_error} becomes
 * {@link IllegalStateException} with the upstream message text
 * verbatim. Upstream {@code Log(Debug::Error)} becomes
 * {@code System.err.println} (precedent in {@code esm/EsmFile}).
 * {@link #getColour(String)} returns {@code float[4]} as the
 * {@code osg::Vec4f} analog; existing {@code float[3]} consumers
 * take the first 3 (parent integration step).
 */
public final class FallbackMap {
    // DIFFERS: upstream maps are process-wide statics
    // (fallback.cpp:14-16 @ f4bec41); the app holds one shared instance
    // behind this accessor so static render helpers can read it.
    private static final FallbackMap SHARED = new FallbackMap();

    /** The app-wide instance (seeded in JvmMwApp.buildUi). */
    public static FallbackMap shared() {
        return SHARED;
    }

    /**
     * Shared float lookup with a Java-side default when the key is absent.
     * DIFFERS from upstream {@code getFloat} (fallback.cpp:45-55 @ f4bec41),
     * which returns 0.0f for a valid-but-absent key; existing jvm-mw colors
     * already carry their baked defaults, so absent means "keep today".
     */
    public static float f(String key, float dflt) {
        Float value = SHARED.mFloatFallbackMap.get(key);
        return value != null ? value : dflt;
    }

    /**
     * Shared 0-255 color lookup returning {@code float[3]}; falls back to
     * {@code dflt} when absent or unparseable. DIFFERS from upstream
     * {@code getColour} (fallback.cpp:74-100 @ f4bec41), which returns
     * {@code float[4]} and middle gray on failure.
     */
    public static float[] color256(String key, float[] dflt) {
        String sum = SHARED.mNonNumericFallbackMap.get(key);
        if (sum == null) {
            return dflt;
        }
        List<String> ret = StringUtils.split(sum, ",");
        if (ret.size() == 3) {
            Float r = StringUtils.toNumericFloat(ret.get(0));
            Float g = StringUtils.toNumericFloat(ret.get(1));
            Float b = StringUtils.toNumericFloat(ret.get(2));
            if (r != null && g != null && b != null) {
                return new float[] {r / 255.0f, g / 255.0f, b / 255.0f};
            }
        }
        return dflt;
    }

    // OpenMW components/fallback/fallback.cpp:14-16 @ f4bec41
    // (DIFFERS: instance fields, see class javadoc.)
    private final TreeMap<String, Integer> mIntFallbackMap = new TreeMap<>();
    private final TreeMap<String, Float> mFloatFallbackMap = new TreeMap<>();
    private final TreeMap<String, String> mNonNumericFallbackMap = new TreeMap<>();

    // OpenMW components/fallback/fallback.cpp:18-31 @ f4bec41
    public void init(Map<String, String> fallback) {
        for (Map.Entry<String, String> entry : fallback.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue();
            if (FallbackValidate.isAllowedIntFallbackKey(key)) {
                mIntFallbackMap.putIfAbsent(key, StringUtils.toNumericInt(value, 0));
            } else if (FallbackValidate.isAllowedFloatFallbackKey(key)) {
                mFloatFallbackMap.putIfAbsent(key, StringUtils.toNumericFloat(value, 0.0f));
            } else if (FallbackValidate.isAllowedNonNumericFallbackKey(key)) {
                mNonNumericFallbackMap.putIfAbsent(key, value);
            } else if (!FallbackValidate.isAllowedUnusedFallbackKey(key)) {
                System.err.println("Ignoring unknown fallback: " + key);
            }
        }
    }

    // OpenMW components/fallback/fallback.hpp:22-27 @ f4bec41
    public Map<String, Integer> getIntFallbackMap() {
        return Collections.unmodifiableMap(mIntFallbackMap);
    }

    // OpenMW components/fallback/fallback.hpp:22-27 @ f4bec41
    public Map<String, Float> getFloatFallbackMap() {
        return Collections.unmodifiableMap(mFloatFallbackMap);
    }

    // OpenMW components/fallback/fallback.hpp:22-27 @ f4bec41
    public Map<String, String> getNonNumericFallbackMap() {
        return Collections.unmodifiableMap(mNonNumericFallbackMap);
    }

    // OpenMW components/fallback/fallback.cpp:33-43 @ f4bec41
    public String getString(String fall) {
        String value = mNonNumericFallbackMap.get(fall);
        if (value == null) {
            if (!FallbackValidate.isAllowedNonNumericFallbackKey(fall)) {
                throw new IllegalStateException("Requested invalid string fallback: " + fall);
            }
            return "";
        }
        return value;
    }

    // OpenMW components/fallback/fallback.cpp:45-55 @ f4bec41
    public float getFloat(String fall) {
        Float value = mFloatFallbackMap.get(fall);
        if (value == null) {
            if (!FallbackValidate.isAllowedFloatFallbackKey(fall)) {
                throw new IllegalStateException("Requested invalid float fallback: " + fall);
            }
            return 0.0f;
        }
        return value;
    }

    // OpenMW components/fallback/fallback.cpp:57-67 @ f4bec41
    public int getInt(String fall) {
        Integer value = mIntFallbackMap.get(fall);
        if (value == null) {
            if (!FallbackValidate.isAllowedIntFallbackKey(fall)) {
                throw new IllegalStateException("Requested invalid int fallback: " + fall);
            }
            return 0;
        }
        return value;
    }

    // OpenMW components/fallback/fallback.cpp:69-72 @ f4bec41
    public boolean getBool(String fall) {
        return getInt(fall) != 0;
    }

    // OpenMW components/fallback/fallback.cpp:74-100 @ f4bec41
    public float[] getColour(String fall) {
        String sum = getString(fall);
        if (!sum.isEmpty()) {
            List<String> ret = StringUtils.split(sum, ",");
            if (ret.size() == 3) {
                Float r = StringUtils.toNumericFloat(ret.get(0));
                Float g = StringUtils.toNumericFloat(ret.get(1));
                Float b = StringUtils.toNumericFloat(ret.get(2));
                if (r != null && g != null && b != null) {
                    return new float[] {r / 255.0f, g / 255.0f, b / 255.0f, 1.0f};
                }
            }
            System.err.println("Error: '" + fall + "' setting value (" + sum
                    + ") is not a valid color, using middle gray as a fallback");
        }
        return new float[] {0.5f, 0.5f, 0.5f, 1.0f};
    }
}

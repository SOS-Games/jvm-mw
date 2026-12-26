/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * ESM-backed global variables (apps/openmw/mwscript/interpretercontext.cpp:203-251
 * @ f4bec41, reached upstream through World::getGlobalInt/getGlobalFloat/
 * setGlobalInt/setGlobalFloat/getGlobalVariableType). Longs share the float
 * store: a global long is internally a float (interpretercontext.cpp:210).
 *
 * <p>DIFFERS: upstream keeps the GLOB subkind ('s' SHRT, 'l' LNGV, 'f' FLTV)
 * per variable in the ESM store; {@code EsmFile} now retains the subkind in
 * `globalTypes` beside the Float values, and the caller supplies type letters
 * separately; a stored value with no supplied type reads 'f'.
 * Writes stamp the type ('l' for setInt, 'f' for setFloat), so a variable the
 * scripts themselves create keeps a faithful type from its first write.
 *
 * <p>Absent-name reads throw {@link IllegalStateException}, never a silent 0:
 * the same failure shape as {@link InterpreterContextImpl} with a null Globals
 * callback. Keys are lowercase RefId strings, as in {@code EsmFile.globals}.
 */
public final class MwGlobalsStore implements InterpreterContextImpl.Globals {

    private final TreeMap<String, Float> mValues = new TreeMap<>();
    private final HashMap<String, Character> mTypes = new HashMap<>();
    /** App-owned overlay map mirrored on every write (parent wiring; null = no mirror). */
    private Map<String, Float> mMirror;

    /**
     * @param values initial values by lowercase name (null reads as empty)
     * @param types type letters by lowercase name (null/partial reads missing as 'f')
     */
    public MwGlobalsStore(Map<String, Float> values, Map<String, Character> types) {
        if (values != null) {
            for (Map.Entry<String, Float> entry : values.entrySet()) {
                mValues.put(entry.getKey().toLowerCase(Locale.ROOT), entry.getValue());
            }
        }
        if (types != null) {
            for (Map.Entry<String, Character> entry : types.entrySet()) {
                mTypes.put(entry.getKey().toLowerCase(Locale.ROOT), entry.getValue());
            }
        }
    }

    private static String keyOf(String name) {
        return name.toLowerCase(Locale.ROOT);
    }

    private float requireValue(String name) {
        Float value = mValues.get(keyOf(name));
        if (value == null) {
            throw new IllegalStateException("global variable not found: " + name);
        }
        return value;
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:208-212 @ f4bec41
    // (getGlobalLong; a global long is internally a float, cast truncates)
    @Override
    public int getInt(String name) {
        return (int) requireValue(name);
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:214-217 @ f4bec41
    @Override
    public float getFloat(String name) {
        return requireValue(name);
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:219-227 @ f4bec41
    // (setGlobalShort/setGlobalLong both reach World::setGlobalInt)
    @Override
    public void setInt(String name, int value) {
        String key = keyOf(name);
        mValues.put(key, (float) value);
        mTypes.put(key, 'l');
        if (mMirror != null) {
            mMirror.put(key, (float) value);
        }
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:229-232 @ f4bec41
    @Override
    public void setFloat(String name, float value) {
        String key = keyOf(name);
        mValues.put(key, value);
        mTypes.put(key, 'f');
        if (mMirror != null) {
            mMirror.put(key, value);
        }
    }

    /**
     * Merge values (and optional type letters) into the store without
     * stamping types on the values (parent wiring: ESM seeds and the app's
     * scriptGlobals overlay). Null maps/entries are ignored.
     */
    public void loadValues(Map<String, Float> values, Map<String, Character> types) {
        if (values != null) {
            for (Map.Entry<String, Float> entry : values.entrySet()) {
                if (entry.getValue() != null) {
                    mValues.put(entry.getKey().toLowerCase(Locale.ROOT), entry.getValue());
                }
            }
        }
        if (types != null) {
            for (Map.Entry<String, Character> entry : types.entrySet()) {
                if (entry.getValue() != null) {
                    mTypes.put(entry.getKey().toLowerCase(Locale.ROOT), entry.getValue());
                }
            }
        }
    }

    /**
     * Mirror every later write into the app-owned overlay map (the map the
     * save snapshot persists) and flush current values into it now.
     */
    public void mirrorTo(Map<String, Float> target) {
        mMirror = target;
        if (target != null) {
            target.putAll(mValues);
        }
    }

    /**
     * New-game reseed: replace (never merge) values and types from the
     * ESM defaults, then re-flush the mirror so script-created globals
     * from the previous run vanish from both maps. {@link #loadValues}
     * alone merges and would keep them.
     */
    public void resetTo(Map<String, Float> values, Map<String, Character> types) {
        mValues.clear();
        mTypes.clear();
        loadValues(values, types);
        if (mMirror != null) {
            mMirror.clear();
            mMirror.putAll(mValues);
        }
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:234-245 @ f4bec41
    // (store iteration order; TreeMap keeps the names sorted)
    @Override
    public List<String> getGlobals() {
        return new ArrayList<>(mValues.keySet());
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:247-251 @ f4bec41
    // 'l': long, 's': short, 'f': float, ' ': does not exist.
    @Override
    public char getGlobalType(String name) {
        String key = keyOf(name);
        Character type = mTypes.get(key);
        if (type != null) {
            return type;
        }
        return mValues.containsKey(key) ? 'f' : ' ';
    }

    /** Snapshot of current values for parent write-back/persistence (a copy). */
    public Map<String, Float> values() {
        return new TreeMap<>(mValues);
    }
}

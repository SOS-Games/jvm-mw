/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Per-script local variable storage (apps/openmw/mwscript/locals.hpp:20-79,
 * locals.cpp:17-251 @ f4bec41) plus the compiler declaration lists it is
 * configured from (components/compiler/locals.hpp:13-44, locals.cpp:12-107
 * @ f4bec41, nested as {@link Declarations}).
 *
 * <p>OpenMW resolves declarations and the shared global-script locals through
 * the Environment/ScriptManager singletons; Java takes a {@link Source}
 * instead (wiring: the script manager supplies declarations per script id
 * and the registered global desc's locals, or null when absent). Variable
 * names must already be lowercase, exactly as in OpenMW. The savegame
 * representation ({@link SavedLocals}) mirrors the ESM::Locals/ESM::Variant
 * subset the C++ read/write paths read (components/esm3/locals.hpp:18-24,
 * variant.hpp:14-23, variant.cpp:61-69 @ f4bec41); ESM record IO stays with
 * the save layer.
 */
public final class Locals {

    /**
     * Declaration lists (components/compiler/locals.hpp:13-44 @ f4bec41).
     * Names are stored lowercased; type chars are 's', 'l', 'f', and
     * {@link #getType} returns ' ' for a name that does not exist.
     */
    public static final class Declarations {
        public final List<String> mShorts = new ArrayList<>();
        public final List<String> mLongs = new ArrayList<>();
        public final List<String> mFloats = new ArrayList<>();

        // OpenMW components/compiler/locals.cpp:12-25 @ f4bec41
        public List<String> get(char type) {
            switch (type) {
                case 's':
                    return mShorts;
                case 'l':
                    return mLongs;
                case 'f':
                    return mFloats;
                default:
                    throw new IllegalArgumentException("Unknown variable type");
            }
        }

        // OpenMW components/compiler/locals.cpp:27-37 @ f4bec41
        public int searchIndex(char type, String name) {
            return get(type).indexOf(name);
        }

        // OpenMW components/compiler/locals.cpp:39-42 @ f4bec41
        public boolean search(char type, String name) {
            return searchIndex(type, name) != -1;
        }

        // OpenMW components/compiler/locals.cpp:59-71 @ f4bec41
        public char getType(String name) {
            if (search('s', name)) {
                return 's';
            }
            if (search('l', name)) {
                return 'l';
            }
            if (search('f', name)) {
                return 'f';
            }
            return ' ';
        }

        // OpenMW components/compiler/locals.cpp:73-86 @ f4bec41
        public int getIndex(String name) {
            int index = searchIndex('s', name);
            if (index != -1) {
                return index;
            }
            index = searchIndex('l', name);
            if (index != -1) {
                return index;
            }
            return searchIndex('f', name);
        }

        // OpenMW components/compiler/locals.cpp:88-95 @ f4bec41
        public void write(StringBuilder out) {
            out.append(mShorts.size()).append(' ')
                .append(mLongs.size()).append(' ')
                .append(mFloats.size()).append('\n');
            for (String name : mShorts) {
                out.append(name).append(' ');
            }
            for (String name : mLongs) {
                out.append(name).append(' ');
            }
            for (String name : mFloats) {
                out.append(name).append(' ');
            }
        }

        // OpenMW components/compiler/locals.cpp:97-100 @ f4bec41
        public void declare(char type, String name) {
            get(type).add(name.toLowerCase(Locale.ROOT));
        }

        // OpenMW components/compiler/locals.cpp:102-107 @ f4bec41
        public void clear() {
            get('s').clear();
            get('l').clear();
            get('f').clear();
        }
    }

    /** Savegame variable kinds this storage round-trips (components/esm3/variant.hpp:14-23 @ f4bec41). */
    public enum SavedType {
        VT_Short,
        VT_Int,
        VT_Float
    }

    /** One saved variable (components/esm3/variant.hpp:25-108 @ f4bec41, integer/float subset). */
    public static final class SavedVariable {
        public String mName;
        public SavedType mType;
        public int mIntValue;
        public float mFloatValue;

        public SavedVariable(String name, SavedType type) {
            mName = name;
            mType = type;
        }

        public static SavedVariable ofInt(String name, int value) {
            SavedVariable variable = new SavedVariable(name, SavedType.VT_Int);
            variable.mIntValue = value;
            return variable;
        }

        public static SavedVariable ofFloat(String name, float value) {
            SavedVariable variable = new SavedVariable(name, SavedType.VT_Float);
            variable.mFloatValue = value;
            return variable;
        }

        // OpenMW components/esm3/variant.cpp:61-64 @ f4bec41 (float casts to int)
        public int getInteger() {
            return mType == SavedType.VT_Float ? (int) mFloatValue : mIntValue;
        }

        // OpenMW components/esm3/variant.cpp:66-69 @ f4bec41 (int casts to float)
        public float getFloat() {
            return mType == SavedType.VT_Float ? mFloatValue : (float) mIntValue;
        }
    }

    /** Saved local variables in declaration order (components/esm3/locals.hpp:18-24 @ f4bec41). */
    public static final class SavedLocals {
        public final List<SavedVariable> mVariables = new ArrayList<>();
    }

    /**
     * Declaration and shared-global lookup (the Environment/ScriptManager
     * calls in locals.cpp). {@link #globalLocalsFor} returns null when the
     * script is not registered as a global script.
     */
    public interface Source {
        Declarations declarationsFor(String scriptId);

        Locals globalLocalsFor(String scriptId);
    }

    /** Type_Short values (components/interpreter/types.hpp:11 @ f4bec41). */
    public short[] mShorts = new short[0];
    /** Type_Integer values (components/interpreter/types.hpp:13 @ f4bec41). */
    public int[] mLongs = new int[0];
    /** Type_Float values (components/interpreter/types.hpp:15 @ f4bec41). */
    public float[] mFloats = new float[0];

    private boolean mInitialised;
    private String mScriptId = "";
    private final Source mSource;

    /** Legacy-format read failure text (the C++ Log line in read); null when the last read was clean. */
    public String lastLegacyError;

    // OpenMW apps/openmw/mwscript/locals.cpp:27-30 @ f4bec41
    public Locals() {
        this(null);
    }

    public Locals(Source source) {
        mSource = source;
        mInitialised = false;
    }

    // OpenMW apps/openmw/mwscript/locals.hpp:34 @ f4bec41
    public String getScriptId() {
        return mScriptId;
    }

    public boolean isInitialised() {
        return mInitialised;
    }

    // OpenMW apps/openmw/mwscript/locals.cpp:17-25 @ f4bec41
    private void ensure(String scriptName) {
        if (!mInitialised) {
            if (mSource == null) {
                throw new IllegalStateException("local variables source not available");
            }
            Declarations declarations = mSource.declarationsFor(scriptName);
            if (declarations == null) {
                throw new IllegalStateException("script " + scriptName + " does not exist");
            }
            configure(scriptName, declarations);
        }
    }

    /**
     * Configures from declarations (apps/openmw/mwscript/locals.cpp:32-60
     * @ f4bec41): copies the registered global script's arrays when one is
     * present, otherwise zero-sizes from the declaration counts.
     *
     * @return true when this changed from uninitialised to initialised
     */
    public boolean configure(String scriptId, Declarations declarations) {
        if (mInitialised) {
            return false;
        }

        Locals global = mSource == null ? null : mSource.globalLocalsFor(scriptId);
        if (global != null) {
            mShorts = global.mShorts.clone();
            mLongs = global.mLongs.clone();
            mFloats = global.mFloats.clone();
        } else {
            mShorts = new short[declarations.get('s').size()];
            mLongs = new int[declarations.get('l').size()];
            mFloats = new float[declarations.get('f').size()];
        }

        mScriptId = scriptId;
        mInitialised = true;
        return true;
    }

    // OpenMW apps/openmw/mwscript/locals.cpp:62-65 @ f4bec41
    public boolean isEmpty() {
        return mShorts.length == 0 && mLongs.length == 0 && mFloats.length == 0;
    }

    // OpenMW apps/openmw/mwscript/locals.hpp:47 @ f4bec41
    public boolean setVarByInt(String script, String var, int val) {
        return setVar(script, var, val);
    }

    // OpenMW apps/openmw/mwscript/locals.cpp:99-122 @ f4bec41
    public boolean setVar(String script, String var, double val) {
        ensure(script);

        Declarations declarations = mSource.declarationsFor(script);
        int index = declarations.getIndex(var);
        if (index == -1) {
            return false;
        }
        switch (declarations.getType(var)) {
            case 's':
                mShorts[index] = (short) val;
                break;
            case 'l':
                mLongs[index] = (int) val;
                break;
            case 'f':
                mFloats[index] = (float) val;
                break;
            default:
                break;
        }
        return true;
    }

    // OpenMW apps/openmw/mwscript/locals.cpp:67-74 @ f4bec41
    public boolean hasVar(String script, String var) {
        ensure(script);

        Declarations declarations = mSource.declarationsFor(script);
        return declarations.getIndex(var) != -1;
    }

    // OpenMW apps/openmw/mwscript/locals.cpp:76-97 @ f4bec41
    public double getVarAsDouble(String script, String var) {
        ensure(script);

        Declarations declarations = mSource.declarationsFor(script);
        int index = declarations.getIndex(var);
        if (index == -1) {
            return 0;
        }
        switch (declarations.getType(var)) {
            case 's':
                return mShorts[index];
            case 'l':
                return mLongs[index];
            case 'f':
                return mFloats[index];
            default:
                return 0;
        }
    }

    // OpenMW apps/openmw/mwscript/locals.hpp:61-64 @ f4bec41
    public int getIntVar(String script, String var) {
        return (int) getVarAsDouble(script, var);
    }

    // OpenMW apps/openmw/mwscript/locals.hpp:65-68 @ f4bec41
    public float getFloatVar(String script, String var) {
        return (float) getVarAsDouble(script, var);
    }

    // OpenMW apps/openmw/mwscript/locals.cpp:124-128 @ f4bec41
    public int getSize(String script) {
        ensure(script);
        return mShorts.length + mLongs.length + mFloats.length;
    }

    // OpenMW apps/openmw/mwscript/locals.cpp:130-181 @ f4bec41
    public boolean write(SavedLocals locals, String script) {
        if (!mInitialised) {
            return false;
        }

        Declarations declarations = mSource.declarationsFor(script);

        for (int i = 0; i < 3; ++i) {
            char type = 0;
            switch (i) {
                case 0:
                    type = 's';
                    break;
                case 1:
                    type = 'l';
                    break;
                case 2:
                    type = 'f';
                    break;
                default:
                    break;
            }

            List<String> names = declarations.get(type);

            for (int i2 = 0; i2 < names.size(); ++i2) {
                SavedVariable value;
                switch (i) {
                    case 0:
                        value = SavedVariable.ofInt(names.get(i2), mShorts[i2]);
                        break;
                    case 1:
                        value = SavedVariable.ofInt(names.get(i2), mLongs[i2]);
                        break;
                    default:
                        value = SavedVariable.ofFloat(names.get(i2), mFloats[i2]);
                        break;
                }

                locals.mVariables.add(value);
            }
        }

        return true;
    }

    // OpenMW apps/openmw/mwscript/locals.cpp:183-251 @ f4bec41
    public void read(SavedLocals locals, String script) {
        ensure(script);

        Declarations declarations = mSource.declarationsFor(script);

        int index = 0;
        int numshorts = 0;
        int numlongs = 0;
        for (SavedVariable saved : locals.mVariables) {
            if (saved.mType == SavedType.VT_Short) {
                ++numshorts;
            } else if (saved.mType == SavedType.VT_Int) {
                ++numlongs;
            }
        }

        for (SavedVariable saved : locals.mVariables) {
            String name = saved.mName;
            if (name == null || name.isEmpty()) {
                // no variable names available (legacy, ESS-imported savegames only)
                try {
                    if (index >= numshorts + numlongs) {
                        mFloats[index - (numshorts + numlongs)] = saved.getFloat();
                    } else if (index >= numshorts) {
                        mLongs[index - numshorts] = saved.getInteger();
                    } else {
                        mShorts[index] = (short) saved.getInteger();
                    }
                } catch (RuntimeException e) {
                    lastLegacyError = "Failed to read local variable state for script '" + script
                        + "' (legacy format): " + e.getMessage()
                        + "\nNum shorts: " + numshorts + " / " + mShorts.length
                        + " Num longs: " + numlongs + " / " + mLongs.length;
                }
            } else {
                char type = declarations.getType(name);
                int index2 = declarations.getIndex(name);

                // silently ignore locals that don't exist anymore
                if (type == ' ' || index2 == -1) {
                    continue;
                }

                try {
                    switch (type) {
                        case 's':
                            mShorts[index2] = (short) saved.getInteger();
                            break;
                        case 'l':
                            mLongs[index2] = saved.getInteger();
                            break;
                        case 'f':
                            mFloats[index2] = saved.getFloat();
                            break;
                        default:
                            break;
                    }
                } catch (RuntimeException e) {
                    // ignore type changes
                }
            }
            // OpenMW never increments index here (locals.cpp:199-250 @ f4bec41):
            // unnamed entries all land on slot 0 of the first non-empty segment.
        }
    }
}

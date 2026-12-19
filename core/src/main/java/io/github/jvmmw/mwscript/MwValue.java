/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

/**
 * One value on the interpreter stack (components/interpreter/types.hpp:17-21
 * union Data @ f4bec41). C++ union {@code mInteger}/{@code mFloat} share
 * storage; Java keeps separate fields. No base opcode reinterprets the bits
 * without an explicit conversion opcode, so the split is unobservable there.
 */
public final class MwValue {
    /** Type_Integer (int32) view. */
    public int intValue;
    /** Type_Float (float32) view. */
    public float floatValue;

    public MwValue() {
    }

    public MwValue(int value) {
        intValue = value;
    }

    public MwValue(float value) {
        floatValue = value;
    }

    public MwValue(MwValue other) {
        intValue = other.intValue;
        floatValue = other.floatValue;
    }

    // OpenMW components/interpreter/types.hpp:29-33 @ f4bec41
    public static int getInt(MwValue data) {
        return data.intValue;
    }

    // OpenMW components/interpreter/types.hpp:35-39 @ f4bec41
    public static float getFloat(MwValue data) {
        return data.floatValue;
    }
}

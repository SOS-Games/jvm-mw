/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

import java.util.ArrayList;
import java.util.List;

/**
 * Literal values (components/compiler/literals.hpp:13-37,
 * literals.cpp:8-40 @ f4bec41). Every add appends; duplicates are
 * kept, which fixes the literal indices the bytecode refers to.
 */
final class MwLiterals {
    private final List<Integer> integers = new ArrayList<>();
    private final List<Float> floats = new ArrayList<>();
    private final List<String> strings = new ArrayList<>();

    List<Integer> getIntegers() {
        return integers;
    }

    List<Float> getFloats() {
        return floats;
    }

    List<String> getStrings() {
        return strings;
    }

    // OpenMW components/compiler/literals.cpp:8-15 @ f4bec41
    int addInteger(int value) {
        int index = integers.size();
        integers.add(value);
        return index;
    }

    // OpenMW components/compiler/literals.cpp:17-24 @ f4bec41
    int addFloat(float value) {
        int index = floats.size();
        floats.add(value);
        return index;
    }

    // OpenMW components/compiler/literals.cpp:26-33 @ f4bec41
    int addString(String value) {
        int index = strings.size();
        strings.add(value);
        return index;
    }

    // OpenMW components/compiler/literals.cpp:35-40 @ f4bec41
    void clear() {
        integers.clear();
        floats.clear();
        strings.clear();
    }

    int[] integersArray() {
        int[] out = new int[integers.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = integers.get(i);
        }
        return out;
    }

    float[] floatsArray() {
        float[] out = new float[floats.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = floats.get(i);
        }
        return out;
    }

    String[] stringsArray() {
        return strings.toArray(new String[0]);
    }
}

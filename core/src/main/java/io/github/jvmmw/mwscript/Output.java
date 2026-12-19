/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

import java.util.ArrayList;
import java.util.List;

/**
 * Compiler output accumulator (components/compiler/output.hpp:15-39,
 * output.cpp:11-61 @ f4bec41).
 */
final class Output {
    private final MwLiterals literals = new MwLiterals();
    private final List<Integer> code = new ArrayList<>();
    private final Locals.Declarations locals;

    // OpenMW components/compiler/output.cpp:11-14 @ f4bec41
    Output(Locals.Declarations locals) {
        this.locals = locals;
    }

    // OpenMW components/compiler/output.cpp:16-24 @ f4bec41
    MwProgram getProgram(String id) {
        return new MwProgram(id, codeArray(), literals.integersArray(),
            literals.floatsArray(), literals.stringsArray(), locals);
    }

    MwLiterals getLiterals() {
        return literals;
    }

    List<Integer> getCode() {
        return code;
    }

    Locals.Declarations getLocals() {
        return locals;
    }

    private int[] codeArray() {
        int[] out = new int[code.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = code.get(i);
        }
        return out;
    }

    // OpenMW components/compiler/output.cpp:56-61 @ f4bec41
    void clear() {
        literals.clear();
        code.clear();
        locals.clear();
    }
}

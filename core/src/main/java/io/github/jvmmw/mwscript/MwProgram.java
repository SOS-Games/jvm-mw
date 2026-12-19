/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

/**
 * A compiled MWScript program: the literal counterpart of
 * Interpreter::Program (components/interpreter/program.hpp @ f4bec41)
 * as assembled by Compiler::Output::getProgram
 * (components/compiler/output.cpp:16-24 @ f4bec41).
 *
 * <p>Instruction words are Interpreter::Type_Code values (uint32 in
 * C++, held in Java ints with identical bit patterns; see the
 * Generator segment helpers). Declarations ride along for the
 * compiler's callers; OpenMW pairs them separately in
 * CompiledScript (scriptmanagerimp.hpp:46-57 @ f4bec41) and the
 * interpreter slice reads only the four tables.
 */
public final class MwProgram {
    public String id = "";
    public int[] instructions = new int[0];
    public int[] integers = new int[0];
    public float[] floats = new float[0];
    public String[] strings = new String[0];
    public Locals.Declarations locals = new Locals.Declarations();

    public MwProgram() {
    }

    public MwProgram(String id, int[] instructions, int[] integers,
                     float[] floats, String[] strings,
                     Locals.Declarations locals) {
        this.id = id == null ? "" : id;
        this.instructions = instructions == null ? new int[0] : instructions.clone();
        this.integers = integers == null ? new int[0] : integers.clone();
        this.floats = floats == null ? new float[0] : floats.clone();
        this.strings = strings == null ? new String[0] : strings.clone();
        this.locals = locals == null ? new Locals.Declarations() : locals;
    }
}

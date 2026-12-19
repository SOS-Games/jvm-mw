/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

/**
 * Opcode interfaces (components/interpreter/opcodes.hpp:9-24 @ f4bec41):
 * Opcode0 takes no instruction argument, Opcode1 takes the unsigned arg0
 * decoded from the instruction word by the interpreter run loop.
 */
public interface MwOpcode {

    // OpenMW components/interpreter/opcodes.hpp:9-15 @ f4bec41
    interface Opcode0 {
        void execute(MwRuntime runtime);
    }

    // OpenMW components/interpreter/opcodes.hpp:18-24 @ f4bec41
    interface Opcode1 {
        void execute(MwRuntime runtime, int arg0);
    }
}

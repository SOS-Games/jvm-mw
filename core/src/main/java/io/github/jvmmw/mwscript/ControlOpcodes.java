/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

/** Control-flow opcodes (components/interpreter/controlopcodes.hpp @ f4bec41). */
public final class ControlOpcodes {

    private ControlOpcodes() {
    }

    // OpenMW components/interpreter/controlopcodes.hpp:11-15 @ f4bec41
    public static final class OpReturn implements MwOpcode.Opcode0 {
        @Override
        public void execute(MwRuntime runtime) {
            runtime.setPC(-1);
        }
    }

    // OpenMW components/interpreter/controlopcodes.hpp:17-28 @ f4bec41
    public static final class OpSkipZero implements MwOpcode.Opcode0 {
        @Override
        public void execute(MwRuntime runtime) {
            int data = runtime.get(0).intValue;
            runtime.pop();
            if (data == 0) {
                runtime.setPC(runtime.getPC() + 1);
            }
        }
    }

    // OpenMW components/interpreter/controlopcodes.hpp:30-41 @ f4bec41
    public static final class OpSkipNonZero implements MwOpcode.Opcode0 {
        @Override
        public void execute(MwRuntime runtime) {
            int data = runtime.get(0).intValue;
            runtime.pop();
            if (data != 0) {
                runtime.setPC(runtime.getPC() + 1);
            }
        }
    }

    // OpenMW components/interpreter/controlopcodes.hpp:43-53 @ f4bec41
    public static final class OpJumpForward implements MwOpcode.Opcode1 {
        @Override
        public void execute(MwRuntime runtime, int arg0) {
            if (arg0 == 0) {
                throw new RuntimeException("infinite loop");
            }
            runtime.setPC(runtime.getPC() + arg0 - 1);
        }
    }

    // OpenMW components/interpreter/controlopcodes.hpp:55-65 @ f4bec41
    public static final class OpJumpBackward implements MwOpcode.Opcode1 {
        @Override
        public void execute(MwRuntime runtime, int arg0) {
            if (arg0 == 0) {
                throw new RuntimeException("infinite loop");
            }
            runtime.setPC(runtime.getPC() - arg0 - 1);
        }
    }
}

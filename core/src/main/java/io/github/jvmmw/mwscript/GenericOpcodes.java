/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

/** Generic stack/conversion opcodes (components/interpreter/genericopcodes.hpp @ f4bec41). */
public final class GenericOpcodes {

    private GenericOpcodes() {
    }

    // OpenMW components/interpreter/genericopcodes.hpp:9-13 @ f4bec41
    public static final class OpPushInt implements MwOpcode.Opcode1 {
        @Override
        public void execute(MwRuntime runtime, int arg0) {
            runtime.push(arg0);
        }
    }

    // OpenMW components/interpreter/genericopcodes.hpp:15-24 @ f4bec41
    public static final class OpIntToFloat implements MwOpcode.Opcode0 {
        @Override
        public void execute(MwRuntime runtime) {
            int data = runtime.get(0).intValue;
            float floatValue = data;
            runtime.get(0).floatValue = floatValue;
        }
    }

    // OpenMW components/interpreter/genericopcodes.hpp:26-35 @ f4bec41
    public static final class OpFloatToInt implements MwOpcode.Opcode0 {
        @Override
        public void execute(MwRuntime runtime) {
            float data = runtime.get(0).floatValue;
            int integerValue = (int) data;
            runtime.get(0).intValue = integerValue;
        }
    }

    // OpenMW components/interpreter/genericopcodes.hpp:37-46 @ f4bec41
    public static final class OpNegateInt implements MwOpcode.Opcode0 {
        @Override
        public void execute(MwRuntime runtime) {
            int data = runtime.get(0).intValue;
            data = -data;
            runtime.get(0).intValue = data;
        }
    }

    // OpenMW components/interpreter/genericopcodes.hpp:48-57 @ f4bec41
    public static final class OpNegateFloat implements MwOpcode.Opcode0 {
        @Override
        public void execute(MwRuntime runtime) {
            float data = runtime.get(0).floatValue;
            data = -data;
            runtime.get(0).floatValue = data;
        }
    }

    // OpenMW components/interpreter/genericopcodes.hpp:59-68 @ f4bec41
    public static final class OpIntToFloat1 implements MwOpcode.Opcode0 {
        @Override
        public void execute(MwRuntime runtime) {
            int data = runtime.get(1).intValue;
            float floatValue = data;
            runtime.get(1).floatValue = floatValue;
        }
    }

    // OpenMW components/interpreter/genericopcodes.hpp:70-79 @ f4bec41
    public static final class OpFloatToInt1 implements MwOpcode.Opcode0 {
        @Override
        public void execute(MwRuntime runtime) {
            float data = runtime.get(1).floatValue;
            int integerValue = (int) data;
            runtime.get(1).intValue = integerValue;
        }
    }
}

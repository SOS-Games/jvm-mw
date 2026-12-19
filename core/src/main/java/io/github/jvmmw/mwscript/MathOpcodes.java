/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

/**
 * Arithmetic and comparison opcodes (components/interpreter/mathopcodes.hpp
 * @ f4bec41). The C++ templates OpAddInt&lt;Type_Integer&gt;/&lt;Type_Float&gt; become
 * separate Int/Float classes; OpCompare's functor becomes a predicate field
 * applied as C(stack[1], stack[0]) in the same operand order.
 */
public final class MathOpcodes {

    private MathOpcodes() {
    }

    public interface IntCompare {
        boolean test(int left, int right);
    }

    public interface FloatCompare {
        boolean test(float left, float right);
    }

    // OpenMW components/interpreter/mathopcodes.hpp:12-24 @ f4bec41
    public static final class OpAddInt implements MwOpcode.Opcode0 {
        @Override
        public void execute(MwRuntime runtime) {
            int result = MwValue.getInt(runtime.get(1)) + MwValue.getInt(runtime.get(0));
            runtime.pop();
            runtime.get(0).intValue = result;
        }
    }

    // OpenMW components/interpreter/mathopcodes.hpp:12-24 @ f4bec41
    public static final class OpAddFloat implements MwOpcode.Opcode0 {
        @Override
        public void execute(MwRuntime runtime) {
            float result = MwValue.getFloat(runtime.get(1)) + MwValue.getFloat(runtime.get(0));
            runtime.pop();
            runtime.get(0).floatValue = result;
        }
    }

    // OpenMW components/interpreter/mathopcodes.hpp:26-38 @ f4bec41
    public static final class OpSubInt implements MwOpcode.Opcode0 {
        @Override
        public void execute(MwRuntime runtime) {
            int result = MwValue.getInt(runtime.get(1)) - MwValue.getInt(runtime.get(0));
            runtime.pop();
            runtime.get(0).intValue = result;
        }
    }

    // OpenMW components/interpreter/mathopcodes.hpp:26-38 @ f4bec41
    public static final class OpSubFloat implements MwOpcode.Opcode0 {
        @Override
        public void execute(MwRuntime runtime) {
            float result = MwValue.getFloat(runtime.get(1)) - MwValue.getFloat(runtime.get(0));
            runtime.pop();
            runtime.get(0).floatValue = result;
        }
    }

    // OpenMW components/interpreter/mathopcodes.hpp:40-52 @ f4bec41
    public static final class OpMulInt implements MwOpcode.Opcode0 {
        @Override
        public void execute(MwRuntime runtime) {
            int result = MwValue.getInt(runtime.get(1)) * MwValue.getInt(runtime.get(0));
            runtime.pop();
            runtime.get(0).intValue = result;
        }
    }

    // OpenMW components/interpreter/mathopcodes.hpp:40-52 @ f4bec41
    public static final class OpMulFloat implements MwOpcode.Opcode0 {
        @Override
        public void execute(MwRuntime runtime) {
            float result = MwValue.getFloat(runtime.get(1)) * MwValue.getFloat(runtime.get(0));
            runtime.pop();
            runtime.get(0).floatValue = result;
        }
    }

    // OpenMW components/interpreter/mathopcodes.hpp:54-71 @ f4bec41
    public static final class OpDivInt implements MwOpcode.Opcode0 {
        @Override
        public void execute(MwRuntime runtime) {
            int left = MwValue.getInt(runtime.get(0));
            if (left == 0) {
                throw new RuntimeException("division by zero");
            }
            int result = MwValue.getInt(runtime.get(1)) / left;
            runtime.pop();
            runtime.get(0).intValue = result;
        }
    }

    // OpenMW components/interpreter/mathopcodes.hpp:54-71 @ f4bec41
    public static final class OpDivFloat implements MwOpcode.Opcode0 {
        @Override
        public void execute(MwRuntime runtime) {
            float left = MwValue.getFloat(runtime.get(0));
            if (left == 0) {
                throw new RuntimeException("division by zero");
            }
            float result = MwValue.getFloat(runtime.get(1)) / left;
            runtime.pop();
            runtime.get(0).floatValue = result;
        }
    }

    // OpenMW components/interpreter/mathopcodes.hpp:73-85 @ f4bec41
    public static final class OpCompareInt implements MwOpcode.Opcode0 {
        private final IntCompare compare;

        public OpCompareInt(IntCompare compare) {
            this.compare = compare;
        }

        @Override
        public void execute(MwRuntime runtime) {
            int result = compare.test(MwValue.getInt(runtime.get(1)), MwValue.getInt(runtime.get(0))) ? 1 : 0;
            runtime.pop();
            runtime.get(0).intValue = result;
        }
    }

    // OpenMW components/interpreter/mathopcodes.hpp:73-85 @ f4bec41
    public static final class OpCompareFloat implements MwOpcode.Opcode0 {
        private final FloatCompare compare;

        public OpCompareFloat(FloatCompare compare) {
            this.compare = compare;
        }

        @Override
        public void execute(MwRuntime runtime) {
            int result = compare.test(MwValue.getFloat(runtime.get(1)), MwValue.getFloat(runtime.get(0))) ? 1 : 0;
            runtime.pop();
            runtime.get(0).intValue = result;
        }
    }
}

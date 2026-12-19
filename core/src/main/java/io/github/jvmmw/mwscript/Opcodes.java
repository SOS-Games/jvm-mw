/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

/** Base opcode installs (components/interpreter/installopcodes.cpp:14-86 @ f4bec41). */
public final class Opcodes {

    private Opcodes() {
    }

    // OpenMW components/interpreter/installopcodes.cpp:14-86 @ f4bec41
    public static void installOpcodes(Interpreter interpreter) {
        // generic
        interpreter.installSegment0(0, new GenericOpcodes.OpPushInt());
        interpreter.installSegment5(3, new GenericOpcodes.OpIntToFloat());
        interpreter.installSegment5(6, new GenericOpcodes.OpFloatToInt());
        interpreter.installSegment5(7, new GenericOpcodes.OpNegateInt());
        interpreter.installSegment5(8, new GenericOpcodes.OpNegateFloat());
        interpreter.installSegment5(17, new GenericOpcodes.OpIntToFloat1());
        interpreter.installSegment5(18, new GenericOpcodes.OpFloatToInt1());

        // local variables, global variables & literals
        interpreter.installSegment5(0, new LocalOpcodes.OpStoreLocalShort());
        interpreter.installSegment5(1, new LocalOpcodes.OpStoreLocalLong());
        interpreter.installSegment5(2, new LocalOpcodes.OpStoreLocalFloat());
        interpreter.installSegment5(4, new LocalOpcodes.OpFetchIntLiteral());
        interpreter.installSegment5(5, new LocalOpcodes.OpFetchFloatLiteral());
        interpreter.installSegment5(21, new LocalOpcodes.OpFetchLocalShort());
        interpreter.installSegment5(22, new LocalOpcodes.OpFetchLocalLong());
        interpreter.installSegment5(23, new LocalOpcodes.OpFetchLocalFloat());
        interpreter.installSegment5(39, new LocalOpcodes.OpStoreGlobalShort());
        interpreter.installSegment5(40, new LocalOpcodes.OpStoreGlobalLong());
        interpreter.installSegment5(41, new LocalOpcodes.OpStoreGlobalFloat());
        interpreter.installSegment5(42, new LocalOpcodes.OpFetchGlobalShort());
        interpreter.installSegment5(43, new LocalOpcodes.OpFetchGlobalLong());
        interpreter.installSegment5(44, new LocalOpcodes.OpFetchGlobalFloat());
        interpreter.installSegment5(59, new LocalOpcodes.OpStoreMemberShort(false));
        interpreter.installSegment5(60, new LocalOpcodes.OpStoreMemberLong(false));
        interpreter.installSegment5(61, new LocalOpcodes.OpStoreMemberFloat(false));
        interpreter.installSegment5(62, new LocalOpcodes.OpFetchMemberShort(false));
        interpreter.installSegment5(63, new LocalOpcodes.OpFetchMemberLong(false));
        interpreter.installSegment5(64, new LocalOpcodes.OpFetchMemberFloat(false));
        interpreter.installSegment5(65, new LocalOpcodes.OpStoreMemberShort(true));
        interpreter.installSegment5(66, new LocalOpcodes.OpStoreMemberLong(true));
        interpreter.installSegment5(67, new LocalOpcodes.OpStoreMemberFloat(true));
        interpreter.installSegment5(68, new LocalOpcodes.OpFetchMemberShort(true));
        interpreter.installSegment5(69, new LocalOpcodes.OpFetchMemberLong(true));
        interpreter.installSegment5(70, new LocalOpcodes.OpFetchMemberFloat(true));

        // math
        interpreter.installSegment5(9, new MathOpcodes.OpAddInt());
        interpreter.installSegment5(10, new MathOpcodes.OpAddFloat());
        interpreter.installSegment5(11, new MathOpcodes.OpSubInt());
        interpreter.installSegment5(12, new MathOpcodes.OpSubFloat());
        interpreter.installSegment5(13, new MathOpcodes.OpMulInt());
        interpreter.installSegment5(14, new MathOpcodes.OpMulFloat());
        interpreter.installSegment5(15, new MathOpcodes.OpDivInt());
        interpreter.installSegment5(16, new MathOpcodes.OpDivFloat());
        interpreter.installSegment5(26, new MathOpcodes.OpCompareInt((a, b) -> a == b));
        interpreter.installSegment5(27, new MathOpcodes.OpCompareInt((a, b) -> a != b));
        interpreter.installSegment5(28, new MathOpcodes.OpCompareInt((a, b) -> a < b));
        interpreter.installSegment5(29, new MathOpcodes.OpCompareInt((a, b) -> a <= b));
        interpreter.installSegment5(30, new MathOpcodes.OpCompareInt((a, b) -> a > b));
        interpreter.installSegment5(31, new MathOpcodes.OpCompareInt((a, b) -> a >= b));
        interpreter.installSegment5(32, new MathOpcodes.OpCompareFloat((a, b) -> a == b));
        interpreter.installSegment5(33, new MathOpcodes.OpCompareFloat((a, b) -> a != b));
        interpreter.installSegment5(34, new MathOpcodes.OpCompareFloat((a, b) -> a < b));
        interpreter.installSegment5(35, new MathOpcodes.OpCompareFloat((a, b) -> a <= b));
        interpreter.installSegment5(36, new MathOpcodes.OpCompareFloat((a, b) -> a > b));
        interpreter.installSegment5(37, new MathOpcodes.OpCompareFloat((a, b) -> a >= b));

        // control structures
        interpreter.installSegment5(20, new ControlOpcodes.OpReturn());
        interpreter.installSegment5(24, new ControlOpcodes.OpSkipZero());
        interpreter.installSegment5(25, new ControlOpcodes.OpSkipNonZero());
        interpreter.installSegment0(1, new ControlOpcodes.OpJumpForward());
        interpreter.installSegment0(2, new ControlOpcodes.OpJumpBackward());

        // misc
        interpreter.installSegment3(0, new MiscOpcodes.OpMessageBox());
        interpreter.installSegment5(58, new MiscOpcodes.OpReport());
    }
}

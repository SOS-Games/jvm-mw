/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

import java.util.List;

/**
 * Bytecode emission (components/compiler/generator.hpp:18-100,
 * generator.cpp:12-741 @ f4bec41). Code containers are
 * List&lt;Integer&gt; here and Interpreter::Type_Code (uint32) there;
 * the int bit patterns are identical, segment helpers included.
 * The segment-5 numbers below are the compiler-emitted subset of
 * components/interpreter/installopcodes.cpp; the interpreter slice
 * owns the rest in {@link Opcodes}.
 */
final class Generator {

    private Generator() {
    }

    // OpenMW components/compiler/generator.hpp:18-52 @ f4bec41
    static int segment0(int c, int arg0) {
        if (c >= 64) {
            throw new IllegalArgumentException("segment0 opcode out of range");
        }
        return (c << 24) | (arg0 & 0xffffff);
    }

    // OpenMW components/compiler/generator.hpp:18-52 @ f4bec41
    static int segment1(int c, int arg0, int arg1) {
        if (c >= 64) {
            throw new IllegalArgumentException("segment1 opcode out of range");
        }
        return 0x40000000 | (c << 24) | ((arg0 & 0xfff) << 12) | (arg1 & 0xfff);
    }

    // OpenMW components/compiler/generator.hpp:18-52 @ f4bec41
    static int segment2(int c, int arg0) {
        if (c >= 1024) {
            throw new IllegalArgumentException("segment2 opcode out of range");
        }
        return 0x80000000 | (c << 20) | (arg0 & 0xfffff);
    }

    // OpenMW components/compiler/generator.hpp:18-52 @ f4bec41
    static int segment3(int c, int arg0) {
        if (c >= 262144) {
            throw new IllegalArgumentException("segment3 opcode out of range");
        }
        return 0xc0000000 | (c << 8) | (arg0 & 0xff);
    }

    // OpenMW components/compiler/generator.hpp:18-52 @ f4bec41
    static int segment4(int c, int arg0, int arg1) {
        if (c >= 1024) {
            throw new IllegalArgumentException("segment4 opcode out of range");
        }
        return 0xc4000000 | (c << 16) | ((arg0 & 0xff) << 8) | (arg1 & 0xff);
    }

    // OpenMW components/compiler/generator.hpp:18-52 @ f4bec41
    static int segment5(int c) {
        if (c >= 67108864) {
            throw new IllegalArgumentException("segment5 opcode out of range");
        }
        return 0xc8000000 | c;
    }

    // OpenMW components/compiler/generator.cpp:12-278 @ f4bec41
    private static void opPushInt(List<Integer> code, int value) {
        code.add(segment0(0, value));
    }

    private static void opFetchIntLiteral(List<Integer> code) {
        code.add(segment5(4));
    }

    private static void opFetchFloatLiteral(List<Integer> code) {
        code.add(segment5(5));
    }

    private static void opIntToFloat(List<Integer> code) {
        code.add(segment5(3));
    }

    private static void opFloatToInt(List<Integer> code) {
        code.add(segment5(6));
    }

    private static void opStoreLocalShort(List<Integer> code) {
        code.add(segment5(0));
    }

    private static void opStoreLocalLong(List<Integer> code) {
        code.add(segment5(1));
    }

    private static void opStoreLocalFloat(List<Integer> code) {
        code.add(segment5(2));
    }

    private static void opNegateInt(List<Integer> code) {
        code.add(segment5(7));
    }

    private static void opNegateFloat(List<Integer> code) {
        code.add(segment5(8));
    }

    private static void opAddInt(List<Integer> code) {
        code.add(segment5(9));
    }

    private static void opAddFloat(List<Integer> code) {
        code.add(segment5(10));
    }

    private static void opSubInt(List<Integer> code) {
        code.add(segment5(11));
    }

    private static void opSubFloat(List<Integer> code) {
        code.add(segment5(12));
    }

    private static void opMulInt(List<Integer> code) {
        code.add(segment5(13));
    }

    private static void opMulFloat(List<Integer> code) {
        code.add(segment5(14));
    }

    private static void opDivInt(List<Integer> code) {
        code.add(segment5(15));
    }

    private static void opDivFloat(List<Integer> code) {
        code.add(segment5(16));
    }

    private static void opIntToFloat1(List<Integer> code) {
        code.add(segment5(17));
    }

    private static void opReturn(List<Integer> code) {
        code.add(segment5(20));
    }

    private static void opMessageBox(List<Integer> code, int buttons) {
        code.add(segment3(0, buttons));
    }

    private static void opReport(List<Integer> code) {
        code.add(segment5(58));
    }

    private static void opFetchLocalShort(List<Integer> code) {
        code.add(segment5(21));
    }

    private static void opFetchLocalLong(List<Integer> code) {
        code.add(segment5(22));
    }

    private static void opFetchLocalFloat(List<Integer> code) {
        code.add(segment5(23));
    }

    private static void opJumpForward(List<Integer> code, int offset) {
        code.add(segment0(1, offset));
    }

    private static void opJumpBackward(List<Integer> code, int offset) {
        code.add(segment0(2, offset));
    }

    private static void opSkipOnNonZero(List<Integer> code) {
        code.add(segment5(25));
    }

    private static void opEqualInt(List<Integer> code) {
        code.add(segment5(26));
    }

    private static void opNonEqualInt(List<Integer> code) {
        code.add(segment5(27));
    }

    private static void opLessThanInt(List<Integer> code) {
        code.add(segment5(28));
    }

    private static void opLessOrEqualInt(List<Integer> code) {
        code.add(segment5(29));
    }

    private static void opGreaterThanInt(List<Integer> code) {
        code.add(segment5(30));
    }

    private static void opGreaterOrEqualInt(List<Integer> code) {
        code.add(segment5(31));
    }

    private static void opEqualFloat(List<Integer> code) {
        code.add(segment5(32));
    }

    private static void opNonEqualFloat(List<Integer> code) {
        code.add(segment5(33));
    }

    private static void opLessThanFloat(List<Integer> code) {
        code.add(segment5(34));
    }

    private static void opLessOrEqualFloat(List<Integer> code) {
        code.add(segment5(35));
    }

    private static void opGreaterThanFloat(List<Integer> code) {
        code.add(segment5(36));
    }

    private static void opGreaterOrEqualFloat(List<Integer> code) {
        code.add(segment5(37));
    }

    private static void opStoreGlobalShort(List<Integer> code) {
        code.add(segment5(39));
    }

    private static void opStoreGlobalLong(List<Integer> code) {
        code.add(segment5(40));
    }

    private static void opStoreGlobalFloat(List<Integer> code) {
        code.add(segment5(41));
    }

    private static void opFetchGlobalShort(List<Integer> code) {
        code.add(segment5(42));
    }

    private static void opFetchGlobalLong(List<Integer> code) {
        code.add(segment5(43));
    }

    private static void opFetchGlobalFloat(List<Integer> code) {
        code.add(segment5(44));
    }

    private static void opStoreMemberShort(List<Integer> code, boolean global) {
        code.add(segment5(global ? 65 : 59));
    }

    private static void opStoreMemberLong(List<Integer> code, boolean global) {
        code.add(segment5(global ? 66 : 60));
    }

    private static void opStoreMemberFloat(List<Integer> code, boolean global) {
        code.add(segment5(global ? 67 : 61));
    }

    private static void opFetchMemberShort(List<Integer> code, boolean global) {
        code.add(segment5(global ? 68 : 62));
    }

    private static void opFetchMemberLong(List<Integer> code, boolean global) {
        code.add(segment5(global ? 69 : 63));
    }

    private static void opFetchMemberFloat(List<Integer> code, boolean global) {
        code.add(segment5(global ? 70 : 64));
    }

    // OpenMW components/compiler/generator.cpp:283-301 @ f4bec41
    static void pushInt(List<Integer> code, MwLiterals literals, int value) {
        int index = literals.addInteger(value);
        opPushInt(code, index);
        opFetchIntLiteral(code);
    }

    static void pushFloat(List<Integer> code, MwLiterals literals, float value) {
        int index = literals.addFloat(value);
        opPushInt(code, index);
        opFetchFloatLiteral(code);
    }

    static void pushString(List<Integer> code, MwLiterals literals, String value) {
        int index = literals.addString(value);
        opPushInt(code, index);
    }

    // OpenMW components/compiler/generator.cpp:303-342 @ f4bec41
    static void assignToLocal(List<Integer> code, char localType, int localIndex,
                              List<Integer> value, char valueType) {
        opPushInt(code, localIndex);
        code.addAll(value);
        if (localType != valueType) {
            if (localType == 'f' && valueType == 'l') {
                opIntToFloat(code);
            } else if ((localType == 'l' || localType == 's') && valueType == 'f') {
                opFloatToInt(code);
            }
        }
        switch (localType) {
            case 'f':
                opStoreLocalFloat(code);
                break;
            case 's':
                opStoreLocalShort(code);
                break;
            case 'l':
                opStoreLocalLong(code);
                break;
            default:
                throw new IllegalStateException("assignToLocal: bad local type");
        }
    }

    // OpenMW components/compiler/generator.cpp:344-362 @ f4bec41
    static void negate(List<Integer> code, char valueType) {
        switch (valueType) {
            case 'l':
                opNegateInt(code);
                break;
            case 'f':
                opNegateFloat(code);
                break;
            default:
                throw new IllegalStateException("negate: bad value type");
        }
    }

    // OpenMW components/compiler/generator.cpp:364-380 @ f4bec41
    static void add(List<Integer> code, char valueType1, char valueType2) {
        if (valueType1 == 'l' && valueType2 == 'l') {
            opAddInt(code);
        } else {
            if (valueType1 == 'l') {
                opIntToFloat1(code);
            }
            if (valueType2 == 'l') {
                opIntToFloat(code);
            }
            opAddFloat(code);
        }
    }

    // OpenMW components/compiler/generator.cpp:382-398 @ f4bec41
    static void sub(List<Integer> code, char valueType1, char valueType2) {
        if (valueType1 == 'l' && valueType2 == 'l') {
            opSubInt(code);
        } else {
            if (valueType1 == 'l') {
                opIntToFloat1(code);
            }
            if (valueType2 == 'l') {
                opIntToFloat(code);
            }
            opSubFloat(code);
        }
    }

    // OpenMW components/compiler/generator.cpp:400-416 @ f4bec41
    static void mul(List<Integer> code, char valueType1, char valueType2) {
        if (valueType1 == 'l' && valueType2 == 'l') {
            opMulInt(code);
        } else {
            if (valueType1 == 'l') {
                opIntToFloat1(code);
            }
            if (valueType2 == 'l') {
                opIntToFloat(code);
            }
            opMulFloat(code);
        }
    }

    // OpenMW components/compiler/generator.cpp:418-434 @ f4bec41
    static void div(List<Integer> code, char valueType1, char valueType2) {
        if (valueType1 == 'l' && valueType2 == 'l') {
            opDivInt(code);
        } else {
            if (valueType1 == 'l') {
                opIntToFloat1(code);
            }
            if (valueType2 == 'l') {
                opIntToFloat(code);
            }
            opDivFloat(code);
        }
    }

    // OpenMW components/compiler/generator.cpp:436-447 @ f4bec41
    static void convert(List<Integer> code, char fromType, char toType) {
        if (fromType != toType) {
            if (fromType == 'f' && toType == 'l') {
                opFloatToInt(code);
            } else if (fromType == 'l' && toType == 'f') {
                opIntToFloat(code);
            } else {
                throw new IllegalStateException("illegal type conversion");
            }
        }
    }

    // OpenMW components/compiler/generator.cpp:449-452 @ f4bec41
    static void exit(List<Integer> code) {
        opReturn(code);
    }

    // OpenMW components/compiler/generator.cpp:454-465 @ f4bec41
    static void message(List<Integer> code, MwLiterals literals,
                        String message, int buttons) {
        if (buttons < 0) {
            throw new IllegalArgumentException("message buttons");
        }
        if (buttons >= 256) {
            throw new RuntimeException(
                "A message box can't have more than 255 buttons");
        }
        int index = literals.addString(message);
        opPushInt(code, index);
        opMessageBox(code, buttons);
    }

    // OpenMW components/compiler/generator.cpp:467-473 @ f4bec41
    static void report(List<Integer> code, MwLiterals literals, String message) {
        int index = literals.addString(message);
        opPushInt(code, index);
        opReport(code);
    }

    // OpenMW components/compiler/generator.cpp:475-500 @ f4bec41
    static void fetchLocal(List<Integer> code, char localType, int localIndex) {
        opPushInt(code, localIndex);
        switch (localType) {
            case 'f':
                opFetchLocalFloat(code);
                break;
            case 's':
                opFetchLocalShort(code);
                break;
            case 'l':
                opFetchLocalLong(code);
                break;
            default:
                throw new IllegalStateException("fetchLocal: bad local type");
        }
    }

    // OpenMW components/compiler/generator.cpp:502-510 @ f4bec41
    static void jump(List<Integer> code, int offset) {
        if (offset > 0) {
            opJumpForward(code, offset);
        } else if (offset < 0) {
            opJumpBackward(code, -offset);
        } else {
            throw new IllegalStateException("infinite loop");
        }
    }

    // OpenMW components/compiler/generator.cpp:512-520 @ f4bec41
    static void jumpOnZero(List<Integer> code, int offset) {
        opSkipOnNonZero(code);
        if (offset < 0) {
            --offset;
        }
        jump(code, offset);
    }

    // OpenMW components/compiler/generator.cpp:522-586 @ f4bec41
    static void compare(List<Integer> code, char op, char valueType1, char valueType2) {
        if (valueType1 == 'l' && valueType2 == 'l') {
            switch (op) {
                case 'e':
                    opEqualInt(code);
                    break;
                case 'n':
                    opNonEqualInt(code);
                    break;
                case 'l':
                    opLessThanInt(code);
                    break;
                case 'L':
                    opLessOrEqualInt(code);
                    break;
                case 'g':
                    opGreaterThanInt(code);
                    break;
                case 'G':
                    opGreaterOrEqualInt(code);
                    break;
                default:
                    throw new IllegalStateException("compare: bad op");
            }
        } else {
            if (valueType1 == 'l') {
                opIntToFloat1(code);
            }
            if (valueType2 == 'l') {
                opIntToFloat(code);
            }
            switch (op) {
                case 'e':
                    opEqualFloat(code);
                    break;
                case 'n':
                    opNonEqualFloat(code);
                    break;
                case 'l':
                    opLessThanFloat(code);
                    break;
                case 'L':
                    opLessOrEqualFloat(code);
                    break;
                case 'g':
                    opGreaterThanFloat(code);
                    break;
                case 'G':
                    opGreaterOrEqualFloat(code);
                    break;
                default:
                    throw new IllegalStateException("compare: bad op");
            }
        }
    }

    // OpenMW components/compiler/generator.cpp:588-630 @ f4bec41
    static void assignToGlobal(List<Integer> code, MwLiterals literals,
                               char localType, String name,
                               List<Integer> value, char valueType) {
        int index = literals.addString(name);
        opPushInt(code, index);
        code.addAll(value);
        if (localType != valueType) {
            if (localType == 'f' && (valueType == 'l' || valueType == 's')) {
                opIntToFloat(code);
            } else if ((localType == 'l' || localType == 's') && valueType == 'f') {
                opFloatToInt(code);
            }
        }
        switch (localType) {
            case 'f':
                opStoreGlobalFloat(code);
                break;
            case 's':
                opStoreGlobalShort(code);
                break;
            case 'l':
                opStoreGlobalLong(code);
                break;
            default:
                throw new IllegalStateException("assignToGlobal: bad local type");
        }
    }

    // OpenMW components/compiler/generator.cpp:632-659 @ f4bec41
    static void fetchGlobal(List<Integer> code, MwLiterals literals,
                            char localType, String name) {
        int index = literals.addString(name);
        opPushInt(code, index);
        switch (localType) {
            case 'f':
                opFetchGlobalFloat(code);
                break;
            case 's':
                opFetchGlobalShort(code);
                break;
            case 'l':
                opFetchGlobalLong(code);
                break;
            default:
                throw new IllegalStateException("fetchGlobal: bad local type");
        }
    }

    // OpenMW components/compiler/generator.cpp:661-707 @ f4bec41
    static void assignToMember(List<Integer> code, MwLiterals literals,
                               char localType, String name, String id,
                               List<Integer> value, char valueType, boolean global) {
        int index = literals.addString(name);
        opPushInt(code, index);
        index = literals.addString(id);
        opPushInt(code, index);
        code.addAll(value);
        if (localType != valueType) {
            if (localType == 'f' && (valueType == 'l' || valueType == 's')) {
                opIntToFloat(code);
            } else if ((localType == 'l' || localType == 's') && valueType == 'f') {
                opFloatToInt(code);
            }
        }
        switch (localType) {
            case 'f':
                opStoreMemberFloat(code, global);
                break;
            case 's':
                opStoreMemberShort(code, global);
                break;
            case 'l':
                opStoreMemberLong(code, global);
                break;
            default:
                throw new IllegalStateException("assignToMember: bad local type");
        }
    }

    // OpenMW components/compiler/generator.cpp:709-741 @ f4bec41
    static void fetchMember(List<Integer> code, MwLiterals literals,
                            char localType, String name, String id, boolean global) {
        int index = literals.addString(name);
        opPushInt(code, index);
        index = literals.addString(id);
        opPushInt(code, index);
        switch (localType) {
            case 'f':
                opFetchMemberFloat(code, global);
                break;
            case 's':
                opFetchMemberShort(code, global);
                break;
            case 'l':
                opFetchMemberLong(code, global);
                break;
            default:
                throw new IllegalStateException("fetchMember: bad local type");
        }
    }
}

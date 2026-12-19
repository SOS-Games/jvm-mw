package io.github.jvmmw.mwscript;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Byte-exact compiler tests. Every expected array is derived by hand
 * from the OpenMW segment helpers (components/compiler/
 * generator.hpp:18-52 @ f4bec41):
 *   segment0(c, a)    = (c << 24) | (a & 0xffffff)     push/jump words
 *   segment3(c, a)    = 0xc0000000 | (c << 8) | (a & 0xff)
 *   segment5(c)       = 0xc8000000 | c                 builtin words
 * so push-index i is just i, fetch-int-literal is 0xC8000004,
 * store-local-short is 0xC8000000, and so on. The arithmetic for
 * each case is spelled out next to its expectation.
 */
class MwCompilerTest {

    private static CompilerContext fakeContext(KeywordRegistry registry) {
        return new CompilerContext() {
            @Override
            public boolean canDeclareLocals() {
                return true;
            }

            @Override
            public KeywordRegistry getExtensions() {
                return registry;
            }

            @Override
            public char getGlobalType(String name) {
                return name.equalsIgnoreCase("gt") ? 'l' : ' ';
            }

            @Override
            public MemberType getMemberType(String name, String id) {
                if (name.equalsIgnoreCase("mv")
                    && id.equalsIgnoreCase("someid")) {
                    return new MemberType('l', true);
                }
                return MemberType.NONE;
            }

            @Override
            public boolean isId(String id) {
                return id.equalsIgnoreCase("someid");
            }
        };
    }

    @Test
    void assignmentToShortLocal() {
        // set x to 5, x = short #0:
        //   value: pushInt(lit 0) = segment0(0,0) = 0, fetchIntLit = 0xC8000004
        //   assignToLocal prepends pushInt(local 0) = 0, types match,
        //   then storeLocalShort = segment5(0) = 0xC8000000.
        MwProgram program = MwCompiler.compile("t",
            "Begin t\nshort x\nset x to 5\nEnd\n", fakeContext(null));
        assertArrayEquals(new int[]{0, 0, 0xC8000004, 0xC8000000},
            program.instructions);
        assertArrayEquals(new int[]{5}, program.integers);
        assertEquals("[x]", program.locals.mShorts.toString());
    }

    @Test
    void assignmentConvertsIntToFloatLocal() {
        // set f to 5, f = float #0: value type 'l' differs from 'f',
        // so assignToLocal inserts intToFloat = segment5(3) = 0xC8000003
        // before storeLocalFloat = segment5(2) = 0xC8000002.
        MwProgram program = MwCompiler.compile("t",
            "Begin t\nfloat f\nset f to 5\nEnd\n", fakeContext(null));
        assertArrayEquals(
            new int[]{0, 0, 0xC8000004, 0xC8000003, 0xC8000002},
            program.instructions);
        assertArrayEquals(new int[]{5}, program.integers);
    }

    @Test
    void ifElseEndifJumps() {
        // Condition x == 1 (x = short #0):
        //   fetchLocalShort: pushInt(0)=0, segment5(21)=0xC8000015
        //   pushInt(1): 0, 0xC8000004;  compareInt EQ: segment5(26)=0xC800001A
        // Then-branch set x to 2: [0, pushInt(1)=1, 0xC8000004, 0xC8000000]
        // Else-branch set x to 3: [0, pushInt(2)=2, 0xC8000004, 0xC8000000]
        // Cascade (controlparser.cpp:34-53), reverse order:
        //   else block first: codes = else-branch (4 words)
        //   if block: jump(then, codes.size()+1 = 5) appends
        //     jumpForward(5) = segment0(1,5) = 0x01000005 to then-branch (now 5)
        //     jumpOnZero(cond, then.size()+1 = 6) appends
        //     skipOnNonZero segment5(25)=0xC8000019, jumpForward(6)=0x01000006
        //   final = cond(5) + [0xC8000019, 0x01000006] + then(5) + else(4)
        MwProgram program = MwCompiler.compile("t",
            "Begin t\nshort x\nif x == 1\nset x to 2\nelse\nset x to 3\nendif\nEnd\n",
            fakeContext(null));
        assertArrayEquals(new int[]{
                0, 0xC8000015, 0, 0xC8000004, 0xC800001A,
                0xC8000019, 0x01000006,
                0, 1, 0xC8000004, 0xC8000000, 0x01000005,
                0, 2, 0xC8000004, 0xC8000000},
            program.instructions);
        assertArrayEquals(new int[]{1, 2, 3}, program.integers);
    }

    @Test
    void whileLoopJumps() {
        // Condition x < 3: [0, 0xC8000015, 0, 0xC8000004, segment5(28)=0xC800001C] (5)
        // Body set x to x + 1: value = fetchLocalShort(0, 0xC8000015)
        //   + pushInt(1) + addInt segment5(9)=0xC8000009 (5 words),
        //   assign prepends pushInt(0) and appends storeLocalShort (7 words)
        // Loop (controlparser.cpp:100-124):
        //   jumpOnZero(skip, body+loop+1 = 7+1+1 = 9):
        //     [0xC8000019, jumpForward(9)=segment0(1,9)=0x01000009]
        //   trailing jump(-(body+expr+skip) = -(7+5+2) = -14):
        //     jumpBackward(14) = segment0(2,14) = 0x0200000E
        //   final = expr(5) + skip(2) + body(7) + jump(1)
        MwProgram program = MwCompiler.compile("t",
            "Begin t\nshort x\nwhile x < 3\nset x to x + 1\nendwhile\nEnd\n",
            fakeContext(null));
        assertArrayEquals(new int[]{
                0, 0xC8000015, 0, 0xC8000004, 0xC800001C,
                0xC8000019, 0x01000009,
                0, 0, 0xC8000015, 1, 0xC8000004, 0xC8000009, 0xC8000000,
                0x0200000E},
            program.instructions);
        assertArrayEquals(new int[]{3, 1}, program.integers);
    }

    @Test
    void extensionFunctionCall() {
        // TestFunc 5 returns 'l', takes "l", segment-5 code 0x2000064
        // (segment-5 codes register in [0x2000000, 0x3ffffff],
        // extensions.cpp:58-63). Emitted word: segment5(0x2000064)
        // = 0xc8000000 | 0x02000064 = 0xCA000064.
        // set x to <call>: value = pushInt(0)=0, fetchIntLit, 0xCA000064;
        // assignToLocal prepends pushInt(0), appends storeLocalShort.
        KeywordRegistry registry = new KeywordRegistry();
        registry.registerFunction("testfunc", 'l', "l", 0x2000064);
        MwProgram program = MwCompiler.compile("t",
            "Begin t\nshort x\nset x to TestFunc 5\nEnd\n",
            fakeContext(registry));
        assertArrayEquals(
            new int[]{0, 0, 0xC8000004, 0xCA000064, 0xC8000000},
            program.instructions);
        assertArrayEquals(new int[]{5}, program.integers);
    }

    @Test
    void extensionInstructionCall() {
        // TestInstr 5 as a statement: argument code [pushInt(0), fetchIntLit]
        // then segment5(0x2000064) = 0xCA000064 (see above).
        KeywordRegistry registry = new KeywordRegistry();
        registry.registerInstruction("testinstr", "l", 0x2000064);
        MwProgram program = MwCompiler.compile("t",
            "Begin t\nTestInstr 5\nEnd\n", fakeContext(registry));
        assertArrayEquals(new int[]{0, 0xC8000004, 0xCA000064},
            program.instructions);
        assertArrayEquals(new int[]{5}, program.integers);
    }

    @Test
    void assignmentToGlobal() {
        // set gt to 1, gt = long global:
        //   assignToGlobal pushes the string index first: pushInt(0)=0
        //   (strings[0] = "gt"), then the value [pushInt(0)=0 (ints[0]=1),
        //   0xC8000004], then storeGlobalLong = segment5(40) = 0xC8000028.
        MwProgram program = MwCompiler.compile("t",
            "Begin t\nset gt to 1\nEnd\n", fakeContext(null));
        assertArrayEquals(new int[]{0, 0, 0xC8000004, 0xC8000028},
            program.instructions);
        assertArrayEquals(new int[]{1}, program.integers);
        assertArrayEquals(new String[]{"gt"}, program.strings);
    }

    @Test
    void memberFetchInExpression() {
        // set x to someid.mv (dot member access in expressions):
        //   fetchMember ref long: pushInt(strings 0 "mv")=0,
        //   pushInt(strings 1 "someid")=1, segment5(63)=0xC800003F
        //   assignToLocal prepends pushInt(0), appends storeLocalShort.
        MwProgram program = MwCompiler.compile("t",
            "Begin t\nshort x\nset x to someid.mv\nEnd\n", fakeContext(null));
        assertArrayEquals(new int[]{0, 0, 1, 0xC800003F, 0xC8000000},
            program.instructions);
        assertArrayEquals(new String[]{"mv", "someid"}, program.strings);
    }

    @Test
    void messageBoxWithFormatArgumentAndButton() {
        // messagebox "hi %d" 5 "OK":
        //   %d -> argument type 'l' (lineparser.cpp:509-511). The 5 scans
        //   as a name (expectNames), misses every variable, and takes the
        //   legacy float fallback: pushInt(0)=0 + fetchFloatLit segment5(5)
        //   = 0xC8000005, floats[0]=5.0. Type 'f' != 'l', so convert appends
        //   floatToInt segment5(6) = 0xC8000006 (exprparser.cpp:736-737).
        //   Buttons push first: pushString "OK" = strings[0] -> word 0.
        //   Then message: pushInt(strings[1] "hi %d")=1, messageBox op
        //   segment3(0, buttons=1) = 0xc0000000 | (0 << 8) | 1 = 0xC0000001.
        MwProgram program = MwCompiler.compile("t",
            "Begin t\nmessagebox \"hi %d\" 5 \"OK\"\nEnd\n", fakeContext(null));
        assertArrayEquals(
            new int[]{0, 0xC8000005, 0xC8000006, 0, 1, 0xC0000001},
            program.instructions);
        assertArrayEquals(new float[]{5.0f}, program.floats);
        assertArrayEquals(new String[]{"OK", "hi %d"}, program.strings);
    }

    @Test
    void returnEmitsExitWord() {
        // Generator::exit = opReturn = segment5(20) = 0xC8000014.
        MwProgram program = MwCompiler.compile("t",
            "Begin t\nreturn\nEnd\n", fakeContext(null));
        assertArrayEquals(new int[]{0xC8000014}, program.instructions);
    }

    @Test
    void unknownMemberAssignmentFails() {
        // LineParser SetMemberVarState with no such member reports
        // "Unknown variable" (lineparser.cpp:139), a compile error.
        assertThrows(MwCompileException.class, () -> MwCompiler.compile("t",
            "Begin t\nset someid.nope to 5\nEnd\n", fakeContext(null)));
    }

    @Test
    void bodyOnlyTextWithoutBeginFraming() {
        // No Begin line: ScriptParser body mode (end=false) compiles
        // the same stream as assignmentToShortLocal.
        MwProgram program = MwCompiler.compile("t",
            "short x\nset x to 5\n", fakeContext(null));
        assertArrayEquals(new int[]{0, 0, 0xC8000004, 0xC8000000},
            program.instructions);
    }

    @Test
    void elseifCascadeJumps() {
        // Three entries [(x==1, set 2), (x==3, set 4), (else, set 5)],
        // literals 1,2,3,4,5 in scan order. Reverse assembly
        // (controlparser.cpp:34-53): codes grows as block ++ codes.
        //   else: codes = set5 block (4)
        //   elseif entry: jump(set4, 4+1=5) -> 0x01000005 appended (5);
        //     jumpOnZero(cond, 5+1=6) -> [0xC8000019, 0x01000006];
        //     codes = cond(5)+skip(2)+set4(5)+set5(4) = 16
        //   if entry: jump(set2, 16+1=17) -> 0x01000011 appended (5);
        //     jumpOnZero(cond, 5+1=6); codes = 12 + 16 = 28 words.
        MwProgram program = MwCompiler.compile("t",
            "Begin t\nshort x\nif x == 1\nset x to 2\nelseif x == 3\n"
                + "set x to 4\nelse\nset x to 5\nendif\nEnd\n",
            fakeContext(null));
        assertArrayEquals(new int[]{
                0, 0xC8000015, 0, 0xC8000004, 0xC800001A,
                0xC8000019, 0x01000006,
                0, 1, 0xC8000004, 0xC8000000, 0x01000011,
                0, 0xC8000015, 2, 0xC8000004, 0xC800001A,
                0xC8000019, 0x01000006,
                0, 3, 0xC8000004, 0xC8000000, 0x01000005,
                0, 4, 0xC8000004, 0xC8000000},
            program.instructions);
        assertArrayEquals(new int[]{1, 2, 3, 4, 5}, program.integers);
    }

    @Test
    void parenthesesAndUnaryMinusPrecedence() {
        // set x to -(1 + 2) * 3: close() pops '+' (addInt segment5(9));
        // pushBinaryOperator('*') then pops pending 'm' (priority 4 >= 3)
        // before pushing '*', so negateInt segment5(7) precedes the 3 and
        // mulInt segment5(13)=0xC800000D comes last. Literals 1,2,3.
        MwProgram program = MwCompiler.compile("t",
            "Begin t\nshort x\nset x to -( 1 + 2 ) * 3\nEnd\n",
            fakeContext(null));
        assertArrayEquals(new int[]{
                0, 0, 0xC8000004, 1, 0xC8000004, 0xC8000009,
                0xC8000007, 2, 0xC8000004, 0xC800000D, 0xC8000000},
            program.instructions);
        assertArrayEquals(new int[]{1, 2, 3}, program.integers);
    }

    @Test
    void extractLocalsUsesQuickDeclarationScan() {
        Locals.Declarations declarations = MwCompiler.extractLocals(
            "Begin t\nshort a\nlong b\nfloat c\nset a to 1\nEnd\n",
            fakeContext(null));
        assertEquals("[a]", declarations.mShorts.toString());
        assertEquals("[b]", declarations.mLongs.toString());
        assertEquals("[c]", declarations.mFloats.toString());
    }
}

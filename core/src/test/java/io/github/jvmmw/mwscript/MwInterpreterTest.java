package io.github.jvmmw.mwscript;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Hand-assembled MWScript programs for the interpreter core
 * (components/interpreter/interpreter.cpp, runtime.cpp @ f4bec41).
 * Instruction words follow components/interpreter/docs/vmformat.txt:
 * segment 0 = (opcode &lt;&lt; 24) | arg0 (24-bit arg), segment 2 exercises the
 * 10-bit opcode / 20-bit arg split, segment 3 = (0x30 &lt;&lt; 26) | (opcode &lt;&lt; 8) | arg0,
 * segment 5 = (0x32 &lt;&lt; 26) | opcode. Segment 5 ids: 0 storeLocalShort,
 * 1 storeLocalLong, 2 storeLocalFloat, 3 intToFloat, 4 fetchIntLiteral,
 * 5 fetchFloatLiteral, 6 floatToInt, 9 addInt, 11 subInt, 15 divInt,
 * 20 return, 22 fetchLocalLong, 23 fetchLocalFloat, 24 skipZero,
 * 25 skipNonZero, 28 compareIntLess, 40 storeGlobalLong, 43 fetchGlobalLong,
 * 58 report, 60 storeMemberLong.
 */
class MwInterpreterTest {

    private static int seg0(int opcode, int arg0) {
        return (opcode << 24) | arg0;
    }

    private static int seg2(int opcode, int arg0) {
        return (2 << 30) | (opcode << 20) | arg0;
    }

    private static int seg3(int opcode, int arg0) {
        return (0x30 << 26) | (opcode << 8) | arg0;
    }

    private static int seg5(int opcode) {
        return (0x32 << 26) | opcode;
    }

    private static int push(int value) {
        return seg0(0, value);
    }

    private static MwProgram program(int[] instructions) {
        return new MwProgram("", instructions, new int[0], new float[0], new String[0], null);
    }

    private static final class FakeContext implements MwContext {
        final int[] localShorts = new int[16];
        final int[] localLongs = new int[16];
        final float[] localFloats = new float[16];
        final Map<String, Integer> globalShorts = new HashMap<>();
        final Map<String, Integer> globalLongs = new HashMap<>();
        final Map<String, Float> globalFloats = new HashMap<>();
        final Map<String, Integer> members = new HashMap<>();
        final List<String> reports = new ArrayList<>();
        String lastMessage;
        List<String> lastButtons = new ArrayList<>();

        private static String memberKey(String id, String name, boolean global) {
            return id + "|" + name + "|" + global;
        }

        @Override public String getTarget() { return ""; }
        @Override public int getLocalShort(int index) { return localShorts[index]; }
        @Override public int getLocalLong(int index) { return localLongs[index]; }
        @Override public float getLocalFloat(int index) { return localFloats[index]; }
        @Override public void setLocalShort(int index, int value) { localShorts[index] = value; }
        @Override public void setLocalLong(int index, int value) { localLongs[index] = value; }
        @Override public void setLocalFloat(int index, float value) { localFloats[index] = value; }
        @Override public void messageBox(String message, List<String> buttons) {
            lastMessage = message;
            lastButtons = new ArrayList<>(buttons);
        }
        @Override public void report(String message) { reports.add(message); }
        @Override public int getGlobalShort(String name) { return globalShorts.getOrDefault(name, 0); }
        @Override public int getGlobalLong(String name) { return globalLongs.getOrDefault(name, 0); }
        @Override public float getGlobalFloat(String name) { return globalFloats.getOrDefault(name, 0f); }
        @Override public void setGlobalShort(String name, int value) { globalShorts.put(name, value); }
        @Override public void setGlobalLong(String name, int value) { globalLongs.put(name, value); }
        @Override public void setGlobalFloat(String name, float value) { globalFloats.put(name, value); }
        @Override public List<String> getGlobals() {
            List<String> all = new ArrayList<>(globalLongs.keySet());
            all.addAll(globalShorts.keySet());
            all.addAll(globalFloats.keySet());
            return all;
        }
        @Override public char getGlobalType(String name) {
            if (globalFloats.containsKey(name)) {
                return 'f';
            }
            if (globalShorts.containsKey(name)) {
                return 's';
            }
            return 'l';
        }
        @Override public String getActionBinding(String action) { return action; }
        @Override public String getActorName() { return "Actor"; }
        @Override public String getNPCRace() { return "Nord"; }
        @Override public String getNPCClass() { return "Warrior"; }
        @Override public String getNPCFaction() { return "None"; }
        @Override public String getNPCRank() { return ""; }
        @Override public String getPCName() { return "Tester"; }
        @Override public String getPCRace() { return "Breton"; }
        @Override public String getPCClass() { return "Mage"; }
        @Override public String getPCRank() { return ""; }
        @Override public String getPCNextRank() { return ""; }
        @Override public int getPCBounty() { return 0; }
        @Override public String getCurrentCellName() { return "Cell"; }
        @Override public int getMemberShort(String id, String name, boolean global) {
            return members.getOrDefault(memberKey(id, name, global), 0);
        }
        @Override public int getMemberLong(String id, String name, boolean global) {
            return members.getOrDefault(memberKey(id, name, global), 0);
        }
        @Override public float getMemberFloat(String id, String name, boolean global) {
            return members.getOrDefault(memberKey(id, name, global), 0).floatValue();
        }
        @Override public void setMemberShort(String id, String name, int value, boolean global) {
            members.put(memberKey(id, name, global), value);
        }
        @Override public void setMemberLong(String id, String name, int value, boolean global) {
            members.put(memberKey(id, name, global), value);
        }
        @Override public void setMemberFloat(String id, String name, float value, boolean global) {
            members.put(memberKey(id, name, global), (int) value);
        }
    }

    private static Interpreter newInterpreter() {
        Interpreter interpreter = new Interpreter();
        Opcodes.installOpcodes(interpreter);
        return interpreter;
    }

    @Test
    void pushAddStoreFetchLocal() {
        // stack[0]=value, stack[1]=index for stores. 40 + 2 = 42.
        MwProgram prog = program(new int[] {
            push(0), push(40), push(2), seg5(9), seg5(1),
            push(1), push(0), seg5(22), seg5(1), seg5(20),
        });
        FakeContext ctx = new FakeContext();
        newInterpreter().run(prog, ctx);
        assertEquals(42, ctx.localLongs[0]);
        assertEquals(42, ctx.localLongs[1]);
    }

    @Test
    void literalsAndConversions() {
        // ints[0]=77, floats[0]=2.5f. (int)2.5f = 2 (truncation); (float)7 = 7.0f.
        MwProgram prog = new MwProgram("", new int[] {
            push(0), push(0), seg5(4), seg5(1),
            push(1), push(0), seg5(5), seg5(6), seg5(1),
            push(2), push(7), seg5(3), seg5(2), seg5(20),
        }, new int[] {77}, new float[] {2.5f}, new String[0], null);
        FakeContext ctx = new FakeContext();
        newInterpreter().run(prog, ctx);
        assertEquals(77, ctx.localLongs[0]);
        assertEquals(2, ctx.localLongs[1]);
        assertEquals(7.0f, ctx.localFloats[2], 0.0f);
    }

    @Test
    void jumpForwardAndSkipZero() {
        // JUMP_FWD 2 at index 2: the run loop pre-increments PC to 3 before execute,
        // OpJumpForward does PC + arg0 - 1 = 3+2-1 = 4, skipping index 3 (PUSH 99).
        // The store at index 4 therefore stores 7, not 99.
        MwProgram jump = program(new int[] {
            push(0), push(7), seg0(1, 2), push(99), seg5(1), seg5(20),
        });
        FakeContext ctx = new FakeContext();
        newInterpreter().run(jump, ctx);
        assertEquals(7, ctx.localLongs[0]);

        // SKIP_ZERO pops the condition and skips the JUMPFWD when it is 0, so the
        // store block runs (localLongs[0] = 7); with 9 the jump runs (PC 3+4-1 = 6)
        // and the store is skipped (preset 555 survives).
        int[] template = new int[] {
            push(0), seg5(24), seg0(1, 4), push(0), push(7), seg5(1), seg5(20),
        };
        FakeContext zero = new FakeContext();
        zero.localLongs[0] = 555;
        newInterpreter().run(program(template.clone()), zero);
        assertEquals(7, zero.localLongs[0]);

        int[] nine = template.clone();
        nine[0] = push(9);
        FakeContext nonzero = new FakeContext();
        nonzero.localLongs[0] = 555;
        newInterpreter().run(program(nine), nonzero);
        assertEquals(555, nonzero.localLongs[0]);
    }

    @Test
    void jumpBackwardLoopWithFakeExtensionOpcode() {
        // x counts 3 -> 2 -> 1 -> 0. TICK (fake segment-5 opcode 9999) runs once per
        // fetch, i.e. 4 times (x = 3, 2, 1, 0). JUMP_BACKWARD at index 14: PC is 15
        // after pre-increment, 15 - 11 - 1 = 3 (the loop PUSH).
        MwProgram prog = program(new int[] {
            push(0), push(3), seg5(1),
            push(0), seg5(22), seg5(9999), seg5(25), seg5(20),
            push(0), push(0), seg5(22), push(1), seg5(11), seg5(1),
            seg0(2, 11),
        });
        Interpreter interpreter = newInterpreter();
        int[] ticks = {0};
        interpreter.installSegment5(9999, runtime -> ticks[0]++);
        FakeContext ctx = new FakeContext();
        interpreter.run(prog, ctx);
        assertEquals(0, ctx.localLongs[0]);
        assertEquals(4, ticks[0]);
    }

    @Test
    void compareIntLess() {
        // OpCompare<Type_Integer, less>: result = (stack[1] < stack[0]) ? 1 : 0.
        // 3 < 4 -> 1; 4 < 3 -> 0.
        MwProgram prog = program(new int[] {
            push(0), push(3), push(4), seg5(28), seg5(1),
            push(1), push(4), push(3), seg5(28), seg5(1), seg5(20),
        });
        FakeContext ctx = new FakeContext();
        newInterpreter().run(prog, ctx);
        assertEquals(1, ctx.localLongs[0]);
        assertEquals(0, ctx.localLongs[1]);
    }

    @Test
    void divisionByZeroUnknownOpcodeAndUnderflow() {
        // 1 / 0: OpDivInt throws before touching the stack.
        RuntimeException div = assertThrows(RuntimeException.class,
            () -> newInterpreter().run(program(new int[] {push(1), push(0), seg5(15)}), new FakeContext()));
        assertEquals("division by zero", div.getMessage());

        // Segment-5 opcode 777 is not installed by installOpcodes.
        RuntimeException unknown = assertThrows(RuntimeException.class,
            () -> newInterpreter().run(program(new int[] {seg5(777)}), new FakeContext()));
        assertEquals("unknown opcode 777 in segment 5", unknown.getMessage());

        // ADD on an empty stack reads stack[1] first: out of range.
        RuntimeException underflow = assertThrows(RuntimeException.class,
            () -> newInterpreter().run(program(new int[] {seg5(9)}), new FakeContext()));
        assertEquals("stack index out of range", underflow.getMessage());

        // JUMP_FWD with arg0 == 0 is the compiler-proof infinite-loop guard.
        RuntimeException loop = assertThrows(RuntimeException.class,
            () -> newInterpreter().run(program(new int[] {seg0(1, 0)}), new FakeContext()));
        assertEquals("infinite loop", loop.getMessage());

        IllegalArgumentException dup = assertThrows(IllegalArgumentException.class, () -> {
            Interpreter interpreter = newInterpreter();
            interpreter.installSegment5(9, runtime -> { });
        });
        assertTrue(dup.getMessage().startsWith("Duplicated interpreter instruction code in segment 5: 0x9"));
    }

    @Test
    void segment2ExtensionDispatchById() {
        // Segment 2: (2 << 30) | (512 << 20) | 77. Opcode 512 (extension range per
        // vmformat.txt) receives arg0 = 77 = code & 0xFFFFF.
        Interpreter interpreter = newInterpreter();
        int[] seenArg = {-1};
        interpreter.installSegment2(512, (runtime, arg0) -> seenArg[0] = arg0);
        interpreter.run(program(new int[] {seg2(512, 77), seg5(20)}), new FakeContext());
        assertEquals(77, seenArg[0]);
    }

    @Test
    void nestedRunPreservesOuterStack() {
        // Outer stack holds 77 while the fake opcode (segment 5, 5555) runs an inner
        // program reentrantly. Interpreter.begin/end (interpreter.cpp:91-116) push a
        // copy of the runtime, so 77 is still on top afterwards: localLongs[1] = 77.
        // Inner stores 5 into locals[0] first; arithmetic 0 + 5 is not involved here.
        MwProgram inner = program(new int[] {push(0), push(5), seg5(1), seg5(20)});
        Interpreter interpreter = newInterpreter();
        FakeContext ctx = new FakeContext();
        interpreter.installSegment5(5555, runtime -> {
            interpreter.run(inner, ctx);
            int value = runtime.get(0).intValue;
            runtime.pop();
            runtime.getContext().setLocalLong(1, value);
        });
        MwProgram outer = program(new int[] {push(77), seg5(5555), seg5(20)});
        interpreter.run(outer, ctx);
        assertEquals(5, ctx.localLongs[0]);
        assertEquals(77, ctx.localLongs[1]);
    }

    @Test
    void globalsAndMembers() {
        // strings: 0="gLong", 1="obj1", 2="varX". Store global: stack[0]=value,
        // stack[1]=string index. Store member: stack[0]=value, stack[1]=id index,
        // stack[2]=variable index. Then fetch global back into localLongs[0]: 123.
        MwProgram prog = new MwProgram("", new int[] {
            push(0), push(123), seg5(40),
            push(2), push(1), push(55), seg5(60),
            push(0), push(0), seg5(43), seg5(1), seg5(20),
        }, new int[0], new float[0], new String[] {"gLong", "obj1", "varX"}, null);
        FakeContext ctx = new FakeContext();
        newInterpreter().run(prog, ctx);
        assertEquals(123, ctx.globalLongs.get("gLong").intValue());
        assertEquals(55, ctx.members.get("obj1|varX|false").intValue());
        assertEquals(123, ctx.localLongs[0]);
    }

    @Test
    void messageBoxAndReport() {
        // strings: 0="Count %d", 1="Yes", 2="No", 3="^pcname has %d".
        // Report: stack[0]=message index, params below. %d consumes 42 -> "Count 42".
        // MessageBox arg0=2: buttons pushed No(2) then Yes(1), popped Yes then No,
        // list reversed to [No, Yes] (miscopcodes.hpp:146-153);
        // the %d param (42) sits below the buttons and formats after they are popped.
        // fixDefinesMsgBox expands ^pcname via getPCName() = "Tester" (^ survives the
        // %-formatter, which would eat a % before an unknown conversion letter).
        MwProgram prog = new MwProgram("", new int[] {
            push(42), push(0), seg5(58),
            push(42), push(2), push(1), push(0), seg3(0, 2),
            push(3), push(3), seg5(58), seg5(20),
        }, new int[0], new float[0], new String[] {"Count %d", "Yes", "No", "^pcname has %d"}, null);
        FakeContext ctx = new FakeContext();
        newInterpreter().run(prog, ctx);
        assertEquals(List.of("Count 42", "Tester has 3"), ctx.reports);
        assertEquals("Count 42", ctx.lastMessage);
        assertEquals(List.of("No", "Yes"), ctx.lastButtons);
    }
}

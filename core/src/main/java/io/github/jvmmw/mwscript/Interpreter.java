/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/**
 * Bytecode interpreter (components/interpreter/interpreter.hpp:17-74,
 * interpreter.cpp:39-140 @ f4bec41). Instruction words decode by segment:
 * top 2 bits 0 -&gt; segment 0 (8-bit opcode, 24-bit arg), 2 -&gt; segment 2
 * (10-bit opcode, 20-bit arg), else top 6 bits 0x30 -&gt; segment 3 (18-bit
 * opcode, 8-bit arg) and 0x32 -&gt; segment 5 (26-bit opcode, no arg). Anything
 * else aborts as an unknown segment.
 */
public final class Interpreter {
    private final Deque<MwRuntime> callstack = new ArrayDeque<>();
    private boolean running;
    private MwRuntime runtime = new MwRuntime();
    private final Map<Integer, MwOpcode.Opcode1> segment0 = new HashMap<>();
    private final Map<Integer, MwOpcode.Opcode1> segment2 = new HashMap<>();
    private final Map<Integer, MwOpcode.Opcode1> segment3 = new HashMap<>();
    private final Map<Integer, MwOpcode.Opcode0> segment5 = new HashMap<>();

    // OpenMW components/interpreter/interpreter.cpp:15-19 @ f4bec41
    private static void abortUnknownCode(int segment, int opcode) {
        throw new RuntimeException("unknown opcode " + opcode + " in segment " + segment);
    }

    // OpenMW components/interpreter/interpreter.cpp:21-25 @ f4bec41
    private static void abortUnknownSegment(int code) {
        throw new RuntimeException("opcode outside of the allocated segment range: "
            + Integer.toUnsignedString(code));
    }

    // OpenMW components/interpreter/interpreter.cpp:27-36 @ f4bec41
    private static MwOpcode.Opcode1 getDispatcher(Map<Integer, MwOpcode.Opcode1> segment, int seg, int opcode) {
        MwOpcode.Opcode1 dispatcher = segment.get(opcode);
        if (dispatcher == null) {
            abortUnknownCode(seg, opcode);
        }
        return dispatcher;
    }

    // OpenMW components/interpreter/interpreter.cpp:27-36 @ f4bec41
    private static MwOpcode.Opcode0 getDispatcher0(Map<Integer, MwOpcode.Opcode0> segment, int seg, int opcode) {
        MwOpcode.Opcode0 dispatcher = segment.get(opcode);
        if (dispatcher == null) {
            abortUnknownCode(seg, opcode);
        }
        return dispatcher;
    }

    // OpenMW components/interpreter/interpreter.cpp:39-43 @ f4bec41
    private static void abortDuplicateInstruction(String name, int code) {
        throw new IllegalArgumentException(
            "Duplicated interpreter instruction code in segment " + name + ": 0x" + Integer.toHexString(code));
    }

    // OpenMW components/interpreter/interpreter.hpp:35-41 @ f4bec41
    private static void installSegment(Map<Integer, MwOpcode.Opcode1> segment, String name, int code,
                                       MwOpcode.Opcode1 opcode) {
        if (segment.containsKey(code)) {
            abortDuplicateInstruction(name, code);
        }
        segment.put(code, opcode);
    }

    // OpenMW components/interpreter/interpreter.hpp:35-41 @ f4bec41
    private static void installSegment0Map(Map<Integer, MwOpcode.Opcode0> segment, String name, int code,
                                           MwOpcode.Opcode0 opcode) {
        if (segment.containsKey(code)) {
            abortDuplicateInstruction(name, code);
        }
        segment.put(code, opcode);
    }

    // OpenMW components/interpreter/interpreter.hpp:49-53 @ f4bec41
    public void installSegment0(int code, MwOpcode.Opcode1 opcode) {
        installSegment(segment0, "0", code, opcode);
    }

    // OpenMW components/interpreter/interpreter.hpp:55-59 @ f4bec41
    public void installSegment2(int code, MwOpcode.Opcode1 opcode) {
        installSegment(segment2, "2", code, opcode);
    }

    // OpenMW components/interpreter/interpreter.hpp:61-65 @ f4bec41
    public void installSegment3(int code, MwOpcode.Opcode1 opcode) {
        installSegment(segment3, "3", code, opcode);
    }

    // OpenMW components/interpreter/interpreter.hpp:67-71 @ f4bec41
    public void installSegment5(int code, MwOpcode.Opcode0 opcode) {
        installSegment0Map(segment5, "5", code, opcode);
    }

    // OpenMW components/interpreter/interpreter.cpp:45-89 @ f4bec41
    private void execute(int code) {
        int segSpec = code >>> 30;
        switch (segSpec) {
            case 0: {
                int opcode = code >>> 24;
                int arg0 = code & 0xffffff;
                getDispatcher(segment0, 0, opcode).execute(runtime, arg0);
                return;
            }
            case 2: {
                int opcode = (code >>> 20) & 0x3ff;
                int arg0 = code & 0xfffff;
                getDispatcher(segment2, 2, opcode).execute(runtime, arg0);
                return;
            }
            default:
                break;
        }
        segSpec = code >>> 26;
        switch (segSpec) {
            case 0x30: {
                int opcode = (code >>> 8) & 0x3ffff;
                int arg0 = code & 0xff;
                getDispatcher(segment3, 3, opcode).execute(runtime, arg0);
                return;
            }
            case 0x32: {
                int opcode = code & 0x3ffffff;
                getDispatcher0(segment5, 5, opcode).execute(runtime);
                return;
            }
            default:
                break;
        }
        abortUnknownSegment(code);
    }

    // OpenMW components/interpreter/interpreter.cpp:91-102 @ f4bec41
    private void begin() {
        if (running) {
            callstack.push(new MwRuntime(runtime));
            runtime.clear();
        } else {
            running = true;
        }
    }

    // OpenMW components/interpreter/interpreter.cpp:104-116 @ f4bec41
    private void end() {
        if (callstack.isEmpty()) {
            runtime.clear();
            running = false;
        } else {
            runtime.restoreFrom(callstack.pop());
        }
    }

    // OpenMW components/interpreter/interpreter.cpp:118-140 @ f4bec41
    public void run(MwProgram program, MwContext context) {
        begin();
        try {
            runtime.configure(program, context);
            while (runtime.getPC() >= 0 && runtime.getPC() < program.instructions.length) {
                int instruction = program.instructions[runtime.getPC()];
                runtime.setPC(runtime.getPC() + 1);
                execute(instruction);
            }
        } catch (RuntimeException | Error e) {
            end();
            throw e;
        }
        end();
    }
}

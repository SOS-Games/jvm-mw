/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

import java.util.ArrayList;
import java.util.List;

/**
 * Runtime data and engine interface (components/interpreter/runtime.hpp:16-58,
 * runtime.cpp:10-89 @ f4bec41). Stack index 0 is the top of the stack.
 */
public final class MwRuntime {
    private MwContext context;
    private MwProgram program;
    private int pc;
    private final List<MwValue> stack;

    public MwRuntime() {
        stack = new ArrayList<>();
    }

    /** Copy for the interpreter call stack (C++ std::stack&lt;Runtime&gt; copies). */
    public MwRuntime(MwRuntime other) {
        context = other.context;
        program = other.program;
        pc = other.pc;
        stack = new ArrayList<>(other.stack.size());
        for (MwValue value : other.stack) {
            stack.add(new MwValue(value));
        }
    }

    /**
     * Overwrites this runtime with a copy of {@code other}. The interpreter
     * restores the call stack into the same object (C++ assigns to the
     * mRuntime member), so opcode references stay valid across nested runs.
     */
    public void restoreFrom(MwRuntime other) {
        context = other.context;
        program = other.program;
        pc = other.pc;
        stack.clear();
        for (MwValue value : other.stack) {
            stack.add(new MwValue(value));
        }
    }

    // OpenMW components/interpreter/runtime.hpp:24-25 @ f4bec41
    public int getPC() {
        return pc;
    }

    // OpenMW components/interpreter/runtime.cpp:10-16 @ f4bec41
    public int getIntegerLiteral(int index) {
        if (index < 0 || program.integers.length <= index) {
            throw new IndexOutOfBoundsException("Invalid integer index");
        }
        return program.integers[index];
    }

    // OpenMW components/interpreter/runtime.cpp:18-24 @ f4bec41
    public float getFloatLiteral(int index) {
        if (index < 0 || program.floats.length <= index) {
            throw new IndexOutOfBoundsException("Invalid float index");
        }
        return program.floats[index];
    }

    // OpenMW components/interpreter/runtime.cpp:26-32 @ f4bec41
    public String getStringLiteral(int index) {
        if (index < 0 || program.strings.length <= index) {
            throw new IndexOutOfBoundsException("Invalid string literal index");
        }
        return program.strings[index];
    }

    // OpenMW components/interpreter/runtime.cpp:34-41 @ f4bec41
    public void configure(MwProgram program, MwContext context) {
        clear();
        this.context = context;
        this.program = program;
        pc = 0;
    }

    // OpenMW components/interpreter/runtime.cpp:43-48 @ f4bec41
    public void clear() {
        context = null;
        program = null;
        stack.clear();
    }

    // OpenMW components/interpreter/runtime.hpp:39-40 @ f4bec41
    public void setPC(int value) {
        pc = value;
    }

    // OpenMW components/interpreter/runtime.cpp:50-53 @ f4bec41
    public void push(MwValue data) {
        stack.add(data);
    }

    // OpenMW components/interpreter/runtime.cpp:55-60 @ f4bec41
    public void push(int value) {
        MwValue data = new MwValue();
        data.intValue = value;
        push(data);
    }

    // OpenMW components/interpreter/runtime.cpp:62-67 @ f4bec41
    public void push(float value) {
        MwValue data = new MwValue();
        data.floatValue = value;
        push(data);
    }

    // OpenMW components/interpreter/runtime.cpp:69-75 @ f4bec41
    public void pop() {
        if (stack.isEmpty()) {
            throw new RuntimeException("stack underflow");
        }
        stack.remove(stack.size() - 1);
    }

    // OpenMW components/interpreter/runtime.cpp:77-83 @ f4bec41
    public MwValue get(int index) {
        if (index < 0 || index >= stack.size()) {
            throw new RuntimeException("stack index out of range");
        }
        return stack.get(stack.size() - index - 1);
    }

    // OpenMW components/interpreter/runtime.cpp:85-89 @ f4bec41
    public MwContext getContext() {
        return context;
    }

    /** Stack depth; test/inspection helper (no direct OpenMW counterpart). */
    public int getStackSize() {
        return stack.size();
    }
}

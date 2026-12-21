/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.save;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Save v10 tail: per-ref script locals (keyed by CellRef takeKey) and
 * the started-global-script registry. Upstream persists the same state
 * inside RefData locals and GSCR records (refdata.hpp:106,
 * globalscript.hpp:15-25 @ f4bec41); Java keys locals by takeKey
 * because its cell refs rebuild per load. Variable rows mirror
 * ESM::Locals saved variables by name (locals.cpp:130-181 @ f4bec41):
 * type tag 0 = short, 1 = int, 2 = float.
 */
public final class ScriptStateSection {

    private static final int MAX_STRING_BYTES = 16 * 1024 * 1024;
    private static final int MAX_COUNT = 1_000_000;

    private ScriptStateSection() {
    }

    /** One saved local variable: name, kind tag (0 short, 1 int, 2 float), values. */
    public record SavedVar(String name, byte type, int intValue, float floatValue) {
        public SavedVar {
            name = name == null ? "" : name;
        }
    }

    /** One placed ref's configured locals, keyed by takeKey. */
    public record ScriptLocals(String takeKey, String scriptId, List<SavedVar> variables) {
        public ScriptLocals {
            takeKey = takeKey == null ? "" : takeKey;
            scriptId = scriptId == null ? "" : scriptId;
            variables = variables == null ? List.of() : List.copyOf(variables);
        }
    }

    /** One registered global script (GSCR-shaped state without the record framing). */
    public record SavedGlobal(String id, boolean running, String targetId,
                              int targetRefIndex, int targetRefContentFile,
                              List<SavedVar> variables) {
        public SavedGlobal {
            id = id == null ? "" : id;
            targetId = targetId == null ? "" : targetId;
            variables = variables == null ? List.of() : List.copyOf(variables);
        }
    }

    /** Writes locals count+records, then globals count+records. */
    public static void write(DataOutput out, List<ScriptLocals> locals,
                             List<SavedGlobal> globals) throws IOException {
        Objects.requireNonNull(out, "out");
        Objects.requireNonNull(locals, "locals");
        Objects.requireNonNull(globals, "globals");
        out.writeInt(locals.size());
        for (ScriptLocals entry : locals) {
            writeString(out, entry.takeKey());
            writeString(out, entry.scriptId());
            writeVars(out, entry.variables());
        }
        out.writeInt(globals.size());
        for (SavedGlobal global : globals) {
            writeString(out, global.id());
            out.writeBoolean(global.running());
            writeString(out, global.targetId());
            out.writeInt(global.targetRefIndex());
            out.writeInt(global.targetRefContentFile());
            writeVars(out, global.variables());
        }
    }

    /** A read v10 tail: per-ref locals + global-script records. */
    public record Tail(List<ScriptLocals> locals, List<SavedGlobal> globals) {
        public Tail {
            locals = locals == null ? List.of() : List.copyOf(locals);
            globals = globals == null ? List.of() : List.copyOf(globals);
        }

        /** Defaults for saves older than v10 (or a missing tail). */
        public static Tail defaults() {
            return new Tail(List.of(), List.of());
        }
    }

    public static Tail read(DataInput in) throws IOException {
        Objects.requireNonNull(in, "in");
        int localCount = readCount(in, "script locals");
        List<ScriptLocals> locals = new ArrayList<>(localCount);
        for (int i = 0; i < localCount; i++) {
            String takeKey = readString(in);
            String scriptId = readString(in);
            locals.add(new ScriptLocals(takeKey, scriptId, readVars(in)));
        }
        int globalCount = readCount(in, "global scripts");
        List<SavedGlobal> globals = new ArrayList<>(globalCount);
        for (int i = 0; i < globalCount; i++) {
            String id = readString(in);
            boolean running = in.readBoolean();
            String targetId = readString(in);
            int targetRefIndex = in.readInt();
            int targetRefContentFile = in.readInt();
            globals.add(new SavedGlobal(id, running, targetId, targetRefIndex,
                targetRefContentFile, readVars(in)));
        }
        return new Tail(locals, globals);
    }

    private static void writeVars(DataOutput out, List<SavedVar> variables) throws IOException {
        out.writeInt(variables.size());
        for (SavedVar variable : variables) {
            writeString(out, variable.name());
            out.writeByte(variable.type());
            out.writeInt(variable.intValue());
            out.writeFloat(variable.floatValue());
        }
    }

    private static List<SavedVar> readVars(DataInput in) throws IOException {
        int count = readCount(in, "saved variables");
        List<SavedVar> variables = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            String name = readString(in);
            byte type = in.readByte();
            int intValue = in.readInt();
            float floatValue = in.readFloat();
            variables.add(new SavedVar(name, type, intValue, floatValue));
        }
        return variables;
    }

    private static int readCount(DataInput in, String what) throws IOException {
        int count = in.readInt();
        if (count < 0 || count > MAX_COUNT) {
            throw new SaveFormat.CorruptSaveException("Implausible " + what + " count " + count);
        }
        return count;
    }

    // Byte-identical to SaveFormat.writeString (int32 UTF-8 byte
    // length + bytes), as in WitnessSection.
    private static void writeString(DataOutput out, String value) throws IOException {
        byte[] bytes = (value == null ? "" : value).getBytes(StandardCharsets.UTF_8);
        out.writeInt(bytes.length);
        out.write(bytes);
    }

    // Byte-identical to SaveFormat.readString (length cap 16 MiB).
    private static String readString(DataInput in) throws IOException {
        int length = in.readInt();
        if (length < 0 || length > MAX_STRING_BYTES) {
            throw new SaveFormat.CorruptSaveException("Implausible string length " + length);
        }
        byte[] bytes = new byte[length];
        in.readFully(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }
}

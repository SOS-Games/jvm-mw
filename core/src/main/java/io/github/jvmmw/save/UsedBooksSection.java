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
 * Save v12 tail: book record ids already read for their skill
 * (NpcStats used-books set, actionread.cpp:51-56 @ f4bec41), so a
 * skill book teaches once per save, not once per load.
 */
public final class UsedBooksSection {

    private static final int MAX_STRING_BYTES = 16 * 1024 * 1024;
    private static final int MAX_COUNT = 1_000_000;

    private UsedBooksSection() {
    }

    /** Writes count + lowercase book ids. */
    public static void write(DataOutput out, List<String> bookIds) throws IOException {
        Objects.requireNonNull(out, "out");
        Objects.requireNonNull(bookIds, "bookIds");
        out.writeInt(bookIds.size());
        for (String id : bookIds) {
            writeString(out, id);
        }
    }

    public static List<String> read(DataInput in) throws IOException {
        Objects.requireNonNull(in, "in");
        int count = in.readInt();
        if (count < 0 || count > MAX_COUNT) {
            throw new SaveFormat.CorruptSaveException("Implausible used books count " + count);
        }
        List<String> ids = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            ids.add(readString(in));
        }
        return ids;
    }

    // Byte-identical to SaveFormat.writeString (int32 UTF-8 byte
    // length + bytes), as in WeatherSection.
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

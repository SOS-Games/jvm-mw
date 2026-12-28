/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.save;

import io.github.jvmmw.actor.PlayerMarkedPosition;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

/**
 * Save v20 tail: the player's Mark-spell recalled position
 * (mwworld/player.cpp:297-304 write @ f4bec41; the ESM form is the
 * MARK named composite plus the marked cell id,
 * components/esm3/player.cpp:18-20 load and :91-95 save @ f4bec41).
 * No mark writes {@code hasMark = false} and nothing else, as
 * upstream writes no MARK composite then. On load a mark whose
 * cell no longer exists is dropped silently
 * (mwworld/player.cpp:393-407 @ f4bec41); {@link Tail#validated}
 * is that drop. The grid rides along so an exterior mark validates
 * and reloads by cell grid, as {@code CellDescriptor} does for the
 * player cell; pre-v20 saves read the no-mark defaults.
 */
public final class MarkedPositionSection {

    /** Saved mark: position/rotation, owning cell, and exterior grid. */
    public record Tail(boolean hasMark, float x, float y, float z, float rotZ,
                       String cellId, String worldSpaceId, boolean interior,
                       int gridX, int gridY) {
        public Tail {
            cellId = cellId == null ? "" : cellId;
            worldSpaceId = worldSpaceId == null ? "" : worldSpaceId;
        }

        /** No mark set (upstream {@code mHasMark = false}). */
        public static Tail defaults() {
            return new Tail(false, 0f, 0f, 0f, 0f, "", "", false, 0, 0);
        }

        /** Tail from a live mark and its exterior grid (integrator-supplied). */
        public static Tail of(PlayerMarkedPosition.MarkedPosition marked, int gridX, int gridY) {
            if (marked == null) {
                return defaults();
            }
            return new Tail(true, marked.x(), marked.y(), marked.z(), marked.rotZ(),
                marked.cellId(), marked.worldSpaceId(), marked.interior(), gridX, gridY);
        }

        /** Tail from a live mark, deriving the exterior grid from x/y. */
        public static Tail of(PlayerMarkedPosition.MarkedPosition marked) {
            if (marked == null) {
                return defaults();
            }
            return of(marked,
                PlayerMarkedPosition.exteriorGridX(marked.x()),
                PlayerMarkedPosition.exteriorGridY(marked.y()));
        }

        /** The live mark, or null when no mark is saved. */
        public PlayerMarkedPosition.MarkedPosition toMarkedPosition() {
            if (!hasMark) {
                return null;
            }
            return new PlayerMarkedPosition.MarkedPosition(
                x, y, z, rotZ, cellId, worldSpaceId, interior);
        }

        /**
         * Load validation (mwworld/player.cpp:393-407 @ f4bec41): an
         * interior mark survives when its cell name exists in
         * content, an exterior mark when its stored grid exists;
         * otherwise the mark drops silently to the no-mark default.
         * A null lookup fail-closed drops the mark. Lookup
         * comparison is the caller's (content RefIds compare
         * case-insensitively upstream).
         */
        public Tail validated(Predicate<String> interiorCellExists,
                              BiPredicate<Integer, Integer> exteriorGridExists) {
            if (!hasMark) {
                return this;
            }
            boolean valid = interior
                ? interiorCellExists != null && interiorCellExists.test(cellId)
                : exteriorGridExists != null && exteriorGridExists.test(gridX, gridY);
            return valid ? this : defaults();
        }
    }

    private static final int MAX_STRING_BYTES = 16 * 1024 * 1024;

    private MarkedPositionSection() {
    }

    static void write(DataOutput out, Tail tail) throws IOException {
        Objects.requireNonNull(out, "out");
        Tail value = tail == null ? Tail.defaults() : tail;
        out.writeBoolean(value.hasMark());
        if (!value.hasMark()) {
            return;
        }
        out.writeFloat(value.x());
        out.writeFloat(value.y());
        out.writeFloat(value.z());
        out.writeFloat(value.rotZ());
        writeString(out, value.cellId());
        writeString(out, value.worldSpaceId());
        out.writeBoolean(value.interior());
        out.writeInt(value.gridX());
        out.writeInt(value.gridY());
    }

    static Tail read(DataInput in) throws IOException {
        Objects.requireNonNull(in, "in");
        if (!in.readBoolean()) {
            return Tail.defaults();
        }
        float x = in.readFloat();
        float y = in.readFloat();
        float z = in.readFloat();
        float rotZ = in.readFloat();
        String cellId = readString(in);
        String worldSpaceId = readString(in);
        boolean interior = in.readBoolean();
        int gridX = in.readInt();
        int gridY = in.readInt();
        return new Tail(true, x, y, z, rotZ, cellId, worldSpaceId, interior, gridX, gridY);
    }

    // Byte-identical to SaveFormat.writeString (int32 UTF-8 byte
    // length + bytes), as in UsedBooksSection.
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

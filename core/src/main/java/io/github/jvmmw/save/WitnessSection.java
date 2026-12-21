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
 * Save v9 tail: the player's bounty, the current and paid crime
 * ids, and per-actor witness memory (crimeId + crime disposition
 * modifier), keyed by lowercase actor record id. Upstream saves
 * the equivalent per-NPC fields on the character record
 * (npcstats.cpp CrimeId/CrimeMod @ f4bec41); Java keys by record
 * id because its per-actor stores key the same way. Witnesses
 * whose crimeId is still the default (-1) are not written.
 */
public final class WitnessSection {

    private static final int MAX_STRING_BYTES = 16 * 1024 * 1024;
    private static final int MAX_COUNT = 1_000_000;

    private WitnessSection() {
    }

    /** One witness memory record: actor record id, crime id, crime disposition modifier. */
    public record Witness(String actorId, int crimeId, int crimeDispMod) {
        public Witness {
            actorId = actorId == null ? "" : actorId;
        }
    }

    /** Writes bounty, currentCrimeId, paidCrimeId, then the witness count + records. */
    public static void write(DataOutput out, int bounty, int currentCrimeId,
                             int paidCrimeId, List<Witness> witnesses) throws IOException {
        Objects.requireNonNull(out, "out");
        Objects.requireNonNull(witnesses, "witnesses");
        out.writeInt(bounty);
        out.writeInt(currentCrimeId);
        out.writeInt(paidCrimeId);
        out.writeInt(witnesses.size());
        for (Witness witness : witnesses) {
            writeString(out, witness.actorId());
            out.writeInt(witness.crimeId());
            out.writeInt(witness.crimeDispMod());
        }
    }

    /** A read v9 tail: bounty, current crime id, paid crime id, witnesses. */
    public record Tail(int bounty, int currentCrimeId, int paidCrimeId,
                       List<Witness> witnesses) {
        public Tail {
            witnesses = witnesses == null ? List.of() : List.copyOf(witnesses);
        }

        /** Defaults for saves older than v9 (or a missing tail). */
        public static Tail defaults() {
            return new Tail(0, 0, -1, List.of());
        }
    }

    public static Tail read(DataInput in) throws IOException {
        Objects.requireNonNull(in, "in");
        int bounty = in.readInt();
        int currentCrimeId = in.readInt();
        int paidCrimeId = in.readInt();
        int count = in.readInt();
        if (count < 0 || count > MAX_COUNT) {
            throw new SaveFormat.CorruptSaveException(
                    "Implausible witness count " + count);
        }
        List<Witness> witnesses = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            String actorId = readString(in);
            int crimeId = in.readInt();
            int crimeDispMod = in.readInt();
            witnesses.add(new Witness(actorId, crimeId, crimeDispMod));
        }
        return new Tail(bounty, currentCrimeId, paidCrimeId, witnesses);
    }

    // Byte-identical to SaveFormat.writeString (int32 UTF-8 byte
    // length + bytes), as in PlacedLockByCellSection.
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

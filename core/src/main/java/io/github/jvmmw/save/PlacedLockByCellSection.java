/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.save;

import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.CellRefLock;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Save v8 section: placed lock/key/trap state across all cells
 * visited (batch-next13 slice 2). Upstream persists the lock
 * slice per placed ref (components/esm3/cellref.cpp:231-245 save,
 * :80-132 + :156-164 load @ f4bec41); Java keys records by
 * cellKey+takeKey because {@link CellRef#takeKey()} carries no
 * cell name (the {@link PlacedEnabledByCellSection} analogue).
 * cellKey is "I:" + cell name for interiors and "E:" + gridX +
 * "," + gridY per ref (from ref position) for exteriors. The v2
 * {@link PlacedLockSection} (current cell only) stays written
 * and read for back-compat; on a v8 read this section is the
 * superset for visited cells.
 *
 * <p>Known cloned limitations: unplaced refs are neither
 * collected nor refreshed (their retained records stale-survive);
 * the app harvests the outgoing cell at swap time so within-session
 * revisits keep lock state (batch-next15).
 */
public final class PlacedLockByCellSection {

    // Mirror SaveFormat caps (same wire limits as PlacedLockSection).
    private static final int MAX_STRING_BYTES = 16 * 1024 * 1024;
    private static final int MAX_COUNT = 1_000_000;

    private PlacedLockByCellSection() {
    }

    /** One changed placed ref in one cell: cellKey, takeKey, five lock fields. */
    public record PlacedLockByCell(String cellKey, String takeKey, int lockLevelForSave,
                                   boolean locked, String key, String trap,
                                   int referenceBlocked) {
        public PlacedLockByCell {
            cellKey = cellKey == null ? "" : cellKey;
            takeKey = takeKey == null ? "" : takeKey;
            key = key == null ? "" : key;
            trap = trap == null ? "" : trap;
        }
    }

    /** Changed refs only (see PlacedLockSection.isChanged), tagged with cellKey, sorted. */
    public static List<PlacedLockByCell> collect(String cellKey, Iterable<CellRef> refs) {
        if (refs == null) {
            return List.of();
        }
        String cell = cellKey == null ? "" : cellKey;
        List<PlacedLockByCell> locks = new ArrayList<>();
        for (CellRef ref : refs) {
            if (ref == null || !PlacedLockSection.isChanged(ref)) {
                continue;
            }
            locks.add(new PlacedLockByCell(cell, ref.takeKey(),
                    CellRefLock.lockLevelForSave(ref.locked, ref.lockLevel),
                    ref.locked, ref.key, ref.trap, ref.referenceBlocked));
        }
        locks.sort(Comparator.comparing(PlacedLockByCell::cellKey)
            .thenComparing(PlacedLockByCell::takeKey));
        return locks;
    }

    // OpenMW components/esm3/cellref.cpp:231-245 @ f4bec41 (save
    // field order FLTV, KNAM, TNAM, UNAM; here: count, then per
    // record cellKey, takeKey, lockLevelForSave, locked, key,
    // trap, referenceBlocked).
    public static void write(DataOutput out, List<PlacedLockByCell> locks) throws IOException {
        Objects.requireNonNull(out, "out");
        Objects.requireNonNull(locks, "locks");
        out.writeInt(locks.size());
        for (PlacedLockByCell lock : locks) {
            writeString(out, lock.cellKey());
            writeString(out, lock.takeKey());
            out.writeInt(lock.lockLevelForSave());
            out.writeBoolean(lock.locked());
            writeString(out, lock.key());
            writeString(out, lock.trap());
            out.writeInt(lock.referenceBlocked());
        }
    }

    // OpenMW components/esm3/cellref.cpp:80-132 @ f4bec41 (load) and
    // :156-164 @ f4bec41 (post-loop; ZeroLock decode is apply's step).
    public static List<PlacedLockByCell> read(DataInput in) throws IOException {
        Objects.requireNonNull(in, "in");
        int count = in.readInt();
        if (count < 0 || count > MAX_COUNT) {
            throw new SaveFormat.CorruptSaveException(
                    "Implausible placed locks by-cell count " + count);
        }
        List<PlacedLockByCell> locks = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            String cellKey = readString(in);
            String takeKey = readString(in);
            int lockLevelForSave = in.readInt();
            boolean locked = in.readBoolean();
            String key = readString(in);
            String trap = readString(in);
            int referenceBlocked = in.readInt();
            locks.add(new PlacedLockByCell(cellKey, takeKey, lockLevelForSave, locked, key,
                    trap, referenceBlocked));
        }
        return locks;
    }

    /**
     * Writes the five lock fields onto every ref listed for this
     * cellKey, matched by takeKey (lockLevel decoded via
     * {@link CellRefLock#lockLevelAfterLoad}). Records for other
     * cells never touch this cell's refs. Unlisted refs keep
     * their fields; null elements are skipped.
     */
    public static void apply(String cellKey, Iterable<CellRef> refs,
            List<PlacedLockByCell> locks) {
        if (refs == null || locks == null || locks.isEmpty()) {
            return;
        }
        String cell = cellKey == null ? "" : cellKey;
        Map<String, PlacedLockByCell> byKey = new HashMap<>();
        for (PlacedLockByCell lock : locks) {
            if (lock != null && lock.cellKey().equals(cell)) {
                byKey.put(lock.takeKey(), lock);
            }
        }
        if (byKey.isEmpty()) {
            return;
        }
        for (CellRef ref : refs) {
            if (ref == null) {
                continue;
            }
            PlacedLockByCell lock = byKey.get(ref.takeKey());
            if (lock != null) {
                ref.lockLevel = CellRefLock.lockLevelAfterLoad(lock.lockLevelForSave());
                ref.locked = lock.locked();
                ref.key = lock.key();
                ref.trap = lock.trap();
                ref.referenceBlocked = lock.referenceBlocked();
            }
        }
    }

    /**
     * Returns a refreshed copy of the retained lock set: for each
     * live cell group, each live ref's takeKey is removed first,
     * then the group's collected records are put (per-takeKey
     * refresh, NOT blanket replace — records for refs that were
     * not placed stale-survive, as in the app's snapshot merge).
     * Pure: inputs are never mutated. Null-tolerant like
     * {@link #collect}/{@link #apply}: a null retained map starts
     * empty, a null live map returns the copy unchanged, null
     * group refs are skipped.
     */
    public static Map<String, Map<String, PlacedLockByCell>> refreshRetainedLocks(
            Map<String, Map<String, PlacedLockByCell>> retained,
            Map<String, ? extends Iterable<CellRef>> liveByCellKey) {
        Map<String, Map<String, PlacedLockByCell>> copy = new HashMap<>();
        if (retained != null) {
            for (Map.Entry<String, Map<String, PlacedLockByCell>> entry : retained.entrySet()) {
                copy.put(entry.getKey(),
                    entry.getValue() == null ? new HashMap<>() : new HashMap<>(entry.getValue()));
            }
        }
        if (liveByCellKey == null) {
            return copy;
        }
        for (Map.Entry<String, ? extends Iterable<CellRef>> group : liveByCellKey.entrySet()) {
            if (group.getValue() == null) {
                continue;
            }
            String cell = group.getKey() == null ? "" : group.getKey();
            Map<String, PlacedLockByCell> inner =
                copy.computeIfAbsent(cell, k -> new HashMap<>());
            for (CellRef ref : group.getValue()) {
                if (ref != null) {
                    inner.remove(ref.takeKey());
                }
            }
            for (PlacedLockByCell record : collect(cell, group.getValue())) {
                inner.put(record.takeKey(), record);
            }
            if (inner.isEmpty()) {
                copy.remove(cell);
            } else {
                copy.put(cell, inner);
            }
        }
        return copy;
    }

    // Byte-identical to SaveFormat.writeString (int32 UTF-8 byte
    // length + bytes), as in PlacedLockSection.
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

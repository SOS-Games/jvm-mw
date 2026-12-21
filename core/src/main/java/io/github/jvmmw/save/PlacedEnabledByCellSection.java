/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.save;

import io.github.jvmmw.esm.CellRef;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Save v7 section: refs disabled by scripts, across all cells
 * visited (batch-next12 slice 3). Upstream persists the RefData
 * enabled flag per placed ref across all cells
 * (components/esm3/refdata.cpp:118 load, :149 save @ f4bec41),
 * keyed by CellStore+RefNum; the Java analogue is
 * cellKey+takeKey, because {@link CellRef#takeKey()} carries no
 * cell name. Presence alone encodes disabled (no boolean stored).
 * The v6c {@link PlacedEnabledSection} (current cell only) stays
 * written and read for back-compat; on a v7 read this section is
 * the superset. cellKey is "I:" + cell name for interiors and
 * "E:" + gridX + "," + gridY per ref (from ref position) for
 * exteriors.
 *
 * <p>Disabled-on-load scene removal (mwworld/cellstore.cpp:286-290
 * @ f4bec41) landed in batch-next14: CellSceneBuilder.place()
 * and placeFarStat() skip disabled refs at load time. Live
 * in-session scene toggling stays deferred (documented DIFFERS).
 */
public final class PlacedEnabledByCellSection {

    // Mirror SaveFormat caps (same wire limits as PlacedEnabledSection).
    private static final int MAX_STRING_BYTES = 16 * 1024 * 1024;
    private static final int MAX_COUNT = 1_000_000;

    private PlacedEnabledByCellSection() {
    }

    /** One disabled placed ref, by cellKey and takeKey. Presence means disabled. */
    public record PlacedEnabledByCell(String cellKey, String takeKey) {
        public PlacedEnabledByCell {
            cellKey = cellKey == null ? "" : cellKey;
            takeKey = takeKey == null ? "" : takeKey;
        }
    }

    /** Disabled refs only, tagged with cellKey, sorted by cellKey then takeKey. */
    public static List<PlacedEnabledByCell> collect(String cellKey, Iterable<CellRef> refs) {
        if (refs == null) {
            return List.of();
        }
        String key = cellKey == null ? "" : cellKey;
        List<PlacedEnabledByCell> enabled = new ArrayList<>();
        for (CellRef ref : refs) {
            if (ref == null || ref.enabled) {
                continue;
            }
            enabled.add(new PlacedEnabledByCell(key, ref.takeKey()));
        }
        enabled.sort(Comparator.comparing(PlacedEnabledByCell::cellKey)
            .thenComparing(PlacedEnabledByCell::takeKey));
        return enabled;
    }

    // OpenMW components/esm3/refdata.cpp:149 @ f4bec41 (mEnabled per
    // ref; here: count, then per record the cellKey and takeKey strings).
    public static void write(DataOutput out, List<PlacedEnabledByCell> enabled) throws IOException {
        Objects.requireNonNull(out, "out");
        Objects.requireNonNull(enabled, "enabled");
        out.writeInt(enabled.size());
        for (PlacedEnabledByCell entry : enabled) {
            writeString(out, entry.cellKey());
            writeString(out, entry.takeKey());
        }
    }

    // OpenMW components/esm3/refdata.cpp:118 @ f4bec41 (load).
    public static List<PlacedEnabledByCell> read(DataInput in) throws IOException {
        Objects.requireNonNull(in, "in");
        int count = in.readInt();
        if (count < 0 || count > MAX_COUNT) {
            throw new SaveFormat.CorruptSaveException(
                    "Implausible placed enabled-by-cell count " + count);
        }
        List<PlacedEnabledByCell> enabled = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            enabled.add(new PlacedEnabledByCell(readString(in), readString(in)));
        }
        return enabled;
    }

    /**
     * Sets {@code enabled = false} on every ref listed for this
     * cellKey, matched by takeKey. Records for other cells never
     * flip this cell's refs, even on an identical takeKey.
     * Unlisted refs keep their flag; null elements are skipped.
     */
    public static void apply(String cellKey, Iterable<CellRef> refs,
            List<PlacedEnabledByCell> enabled) {
        if (refs == null || enabled == null || enabled.isEmpty()) {
            return;
        }
        String key = cellKey == null ? "" : cellKey;
        Set<String> keys = new HashSet<>();
        for (PlacedEnabledByCell entry : enabled) {
            if (entry != null && entry.cellKey().equals(key)) {
                keys.add(entry.takeKey());
            }
        }
        if (keys.isEmpty()) {
            return;
        }
        for (CellRef ref : refs) {
            if (ref != null && keys.contains(ref.takeKey())) {
                ref.enabled = false;
            }
        }
    }

    /**
     * Returns a refreshed copy of the retained disabled set for one
     * cell: the cell's entry is replaced by the currently-disabled
     * live refs (exactly what the app's snapshot merge computed),
     * other cells pass through untouched. Pure: inputs are never
     * mutated. {@code retained == null} starts empty;
     * {@code liveRefs == null} leaves the copy unchanged;
     * {@code cellKey == null} groups under {@code ""}.
     */
    public static java.util.Map<String, java.util.Set<String>> refreshRetainedDisabled(
            java.util.Map<String, java.util.Set<String>> retained, String cellKey,
            Iterable<CellRef> liveRefs) {
        java.util.Map<String, java.util.Set<String>> copy = new java.util.HashMap<>();
        if (retained != null) {
            for (java.util.Map.Entry<String, java.util.Set<String>> entry : retained.entrySet()) {
                copy.put(entry.getKey(),
                    entry.getValue() == null ? new HashSet<>() : new HashSet<>(entry.getValue()));
            }
        }
        if (liveRefs == null) {
            return copy;
        }
        String key = cellKey == null ? "" : cellKey;
        copy.remove(key);
        java.util.Set<String> disabled = new HashSet<>();
        for (PlacedEnabledByCell entry : collect(key, liveRefs)) {
            disabled.add(entry.takeKey());
        }
        if (!disabled.isEmpty()) {
            copy.put(key, disabled);
        }
        return copy;
    }

    // Byte-identical to SaveFormat.writeString (int32 UTF-8 byte
    // length + bytes), as in PlacedEnabledSection.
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

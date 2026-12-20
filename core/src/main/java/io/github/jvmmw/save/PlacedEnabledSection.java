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
 * Save v6c section: refs disabled by scripts in the current cell
 * (batch-next11 slice 3). Upstream persists the RefData enabled
 * flag per placed ref (components/esm3/refdata.cpp:118 load,
 * :149 save @ f4bec41); Java refs default to enabled on fresh
 * cell load, so only disabled refs deviate and presence alone
 * encodes the state (no boolean is stored). Scope is the current
 * cell only: {@code takeKey} carries no cell name
 * ({@link CellRef#takeKey()}). Multi-cell scope is the v7
 * {@link PlacedEnabledByCellSection} tail; this section stays
 * written and read for back-compat.
 *
 * <p>Disabled-on-load scene removal (mwworld/cellstore.cpp:286-290
 * @ f4bec41) is explicitly NOT ported: restoring only flips the
 * flag, and disabled refs still render and collide (documented
 * DIFFERS, same as the live flag since batch-next9).
 */
public final class PlacedEnabledSection {

    // Mirror SaveFormat caps (same wire limits as PlacedLockSection).
    private static final int MAX_STRING_BYTES = 16 * 1024 * 1024;
    private static final int MAX_COUNT = 1_000_000;

    private PlacedEnabledSection() {
    }

    /** One disabled placed ref, by takeKey. Presence means disabled. */
    public record PlacedEnabled(String takeKey) {
        public PlacedEnabled {
            takeKey = takeKey == null ? "" : takeKey;
        }
    }

    /** Disabled refs only, sorted by takeKey for deterministic bytes. */
    public static List<PlacedEnabled> collect(Iterable<CellRef> refs) {
        if (refs == null) {
            return List.of();
        }
        List<PlacedEnabled> enabled = new ArrayList<>();
        for (CellRef ref : refs) {
            if (ref == null || ref.enabled) {
                continue;
            }
            enabled.add(new PlacedEnabled(ref.takeKey()));
        }
        enabled.sort(Comparator.comparing(PlacedEnabled::takeKey));
        return enabled;
    }

    // OpenMW components/esm3/refdata.cpp:149 @ f4bec41 (mEnabled per
    // ref; here: count, then per record the takeKey string).
    public static void write(DataOutput out, List<PlacedEnabled> enabled) throws IOException {
        Objects.requireNonNull(out, "out");
        Objects.requireNonNull(enabled, "enabled");
        out.writeInt(enabled.size());
        for (PlacedEnabled entry : enabled) {
            writeString(out, entry.takeKey());
        }
    }

    // OpenMW components/esm3/refdata.cpp:118 @ f4bec41 (load).
    public static List<PlacedEnabled> read(DataInput in) throws IOException {
        Objects.requireNonNull(in, "in");
        int count = in.readInt();
        if (count < 0 || count > MAX_COUNT) {
            throw new SaveFormat.CorruptSaveException(
                    "Implausible placed enabled count " + count);
        }
        List<PlacedEnabled> enabled = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            enabled.add(new PlacedEnabled(readString(in)));
        }
        return enabled;
    }

    /**
     * Sets {@code enabled = false} on every listed ref, matched by
     * takeKey. Unlisted refs keep their flag; records for missing
     * refs match nothing. Null elements are skipped.
     */
    public static void apply(Iterable<CellRef> refs, List<PlacedEnabled> enabled) {
        if (refs == null || enabled == null || enabled.isEmpty()) {
            return;
        }
        Set<String> keys = new HashSet<>();
        for (PlacedEnabled entry : enabled) {
            if (entry != null) {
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

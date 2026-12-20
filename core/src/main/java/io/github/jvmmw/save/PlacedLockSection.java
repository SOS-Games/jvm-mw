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
import java.util.List;
import java.util.Objects;

/**
 * Save v2 section: the placed lock/key/trap state OpenMW writes per
 * placed ref (FLTV/KNAM/TNAM/UNAM), appended to the app-private
 * {@code JVMS} body tail after the worn-links block. Upstream writes
 * FLTV only when locked and not in inventory, KNAM with it, TNAM
 * whenever not in inventory, and UNAM only when
 * {@code referenceBlocked != -1} (components/esm3/cellref.cpp:231-245
 * @ f4bec41); this section always writes all five fields per changed
 * ref, in that field order, because the Java format is its own.
 *
 * <p>Scope is the current cell only: {@code takeKey} is
 * {@code frmr:refId:pos[]} with no cell name
 * ({@link CellRef#takeKey()}), so the integrator matches records
 * against freshly placed refs of the loaded cell. A ref counts as
 * changed when its lock slice differs from the blank defaults
 * (lock level 0, unlocked, empty key/trap, referenceBlocked -1;
 * components/esm3/cellref.cpp:266-270 @ f4bec41), mirroring the
 * fields upstream would emit. Records sort by takeKey for
 * deterministic bytes (SaveFormat.java:343 pattern).
 *
 * <p>{@code lockLevelForSave} stores the save encoding directly:
 * a locked level of 0 encodes as ZeroLock (Integer.MAX_VALUE,
 * components/esm3/cellref.cpp:13 @ f4bec41); the caller decodes on
 * load via {@link CellRefLock#lockLevelAfterLoad(int)}.
 */
public final class PlacedLockSection {

    // Mirror SaveFormat.java:52-53 (same caps, same wire limits).
    private static final int MAX_STRING_BYTES = 16 * 1024 * 1024;
    private static final int MAX_COUNT = 1_000_000;

    private PlacedLockSection() {
    }

    /** One changed placed ref: takeKey plus the five lock-slice fields. */
    public record PlacedLock(String takeKey, int lockLevelForSave, boolean locked,
                             String key, String trap, int referenceBlocked) {
        public PlacedLock {
            takeKey = takeKey == null ? "" : takeKey;
            key = key == null ? "" : key;
            trap = trap == null ? "" : trap;
        }
    }

    // OpenMW components/esm3/cellref.cpp:266-270 @ f4bec41 (blank
    // defaults: mLockLevel 0, mIsLocked false, mKey/mTrap empty,
    // mReferenceBlocked -1; differs from blank on any lock field).
    public static boolean isChanged(CellRef ref) {
        Objects.requireNonNull(ref, "ref");
        return ref.locked || ref.lockLevel != 0 || !isEmpty(ref.key)
                || !isEmpty(ref.trap) || ref.referenceBlocked != -1;
    }

    // OpenMW components/esm3/cellref.cpp:231-245 @ f4bec41 (save:
    // FLTV/KNAM locked arm, TNAM, UNAM when referenceBlocked != -1).
    public static List<PlacedLock> collect(Iterable<CellRef> refs) {
        if (refs == null) {
            return List.of();
        }
        List<PlacedLock> locks = new ArrayList<>();
        for (CellRef ref : refs) {
            if (ref == null || !isChanged(ref)) {
                continue;
            }
            locks.add(new PlacedLock(ref.takeKey(),
                    CellRefLock.lockLevelForSave(ref.locked, ref.lockLevel),
                    ref.locked, ref.key, ref.trap, ref.referenceBlocked));
        }
        locks.sort(Comparator.comparing(PlacedLock::takeKey));
        return locks;
    }

    // OpenMW components/esm3/cellref.cpp:231-245 @ f4bec41 (save
    // field order FLTV, KNAM, TNAM, UNAM; here: count, then per
    // record takeKey, lockLevelForSave, locked, key, trap,
    // referenceBlocked).
    public static void write(DataOutput out, List<PlacedLock> locks) throws IOException {
        Objects.requireNonNull(out, "out");
        Objects.requireNonNull(locks, "locks");
        out.writeInt(locks.size());
        for (PlacedLock lock : locks) {
            writeString(out, lock.takeKey());
            out.writeInt(lock.lockLevelForSave());
            out.writeBoolean(lock.locked());
            writeString(out, lock.key());
            writeString(out, lock.trap());
            out.writeInt(lock.referenceBlocked());
        }
    }

    // OpenMW components/esm3/cellref.cpp:80-132 @ f4bec41 (load:
    // UNAM/FLTV/KNAM/TNAM arms) and :156-164 @ f4bec41 (post-loop
    // derive; lockLevel ZeroLock decode is the caller's step via
    // CellRefLock.lockLevelAfterLoad).
    public static List<PlacedLock> read(DataInput in) throws IOException {
        Objects.requireNonNull(in, "in");
        int count = in.readInt();
        if (count < 0 || count > MAX_COUNT) {
            throw new SaveFormat.CorruptSaveException(
                    "Implausible placed locks count " + count);
        }
        List<PlacedLock> locks = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            String takeKey = readString(in);
            int lockLevelForSave = in.readInt();
            boolean locked = in.readBoolean();
            String key = readString(in);
            String trap = readString(in);
            int referenceBlocked = in.readInt();
            locks.add(new PlacedLock(takeKey, lockLevelForSave, locked, key, trap,
                    referenceBlocked));
        }
        return locks;
    }

    private static boolean isEmpty(String value) {
        return value == null || value.isEmpty();
    }

    // Byte-identical to SaveFormat.writeString (SaveFormat.java:664-668
    // @ f4bec41 pin): int32 UTF-8 byte length + bytes, null reads
    // empty. Duplicated here because SaveFormat's helpers are private
    // until the parent widens them (contract P6a); bytes do not change.
    private static void writeString(DataOutput out, String value) throws IOException {
        byte[] bytes = (value == null ? "" : value).getBytes(StandardCharsets.UTF_8);
        out.writeInt(bytes.length);
        out.write(bytes);
    }

    // Byte-identical to SaveFormat.readString (SaveFormat.java:670-678):
    // length cap 16 MiB, implausible lengths are corrupt saves.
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

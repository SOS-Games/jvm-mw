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
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Save v18 tail: the {@code CSTA} remainders parsed by Batch AV
 * ({@link CellStateRemainders}) carried on the native snapshot, plus
 * the pure apply rules the integrator consults at snapshot-apply
 * time. Upstream writes deleted refs as ordinary {@code OBJE}
 * records carrying {@code DELE}/{@code NAM9} 0
 * ({@code cellref.cpp:144-148}, {@code cellref.cpp:109-111}
 * @ f4bec41) and marks them deleted on load
 * ({@code mwworld/cellstore.cpp:415-416} @ f4bec41:
 * {@code setDeletedByContentFile(true)}); spawned refs are the
 * content-file -1 {@code OBJE} records with no ESM placement to
 * suppress; moved refs are the {@code MVRF}+target-cell tag pairs
 * written per source cell ({@code cellstore.cpp:1034-1043} write,
 * {@code cellstore.cpp:1089-1093} read @ f4bec41) and excluded from
 * the source cell's listing ({@code cellstore.cpp:768-774}
 * @ f4bec41). Java keys deleted/spawned by cellKey+takeKey (the
 * {@link PlacedEnabledByCellSection} analogue; {@link
 * CellRef#takeKey()} carries no cell name) and moved refs by
 * sourceCellKey+refIndex+refContentFile. {@link CellRef} carries no
 * content file, so {@link #movedTargetForRef} matches on
 * source+index only.
 *
 * <p>Apply semantics are fail-open: a null or empty remainder set
 * suppresses nothing, spawns nothing, and retargets nothing, so a
 * pre-v18 or native-only snapshot behaves byte-identically to
 * before. {@link #applySuppression} and {@link
 * #applyMovedSuppression} set {@link CellRef#deleted}, which scene
 * placement already skips; the integrator applies them with the
 * disabled/lock seeding (before placement) and again in
 * {@code applySnapshot}, mirroring {@link
 * PlacedEnabledByCellSection#apply}. Cross-cell spawn of moved and
 * spawned refs needs ref bodies the tags do not carry (the source
 * {@code OBJE} record); {@link #spawnedFor} and {@link #movedInto}
 * enumerate them for that later sink.
 */
public final class CellStateRemainderSection {

    // Mirror SaveFormat caps (same wire limits as the other sections).
    private static final int MAX_STRING_BYTES = 16 * 1024 * 1024;
    private static final int MAX_COUNT = 1_000_000;

    private CellStateRemainderSection() {
    }

    // ---- wire (v18 tail) ----

    /**
     * Writes deleted count+records, spawned count+records, moved
     * count+records, then cell-scalar count+records (fog textures
     * inline per cell). Lists sort by their AV keys for
     * deterministic bytes; fog textures keep stored order.
     */
    public static void write(DataOutput out, CellStateRemainders remainders) throws IOException {
        Objects.requireNonNull(out, "out");
        Objects.requireNonNull(remainders, "remainders");
        List<CellStateRemainders.DeletedRef> deleted = new ArrayList<>(remainders.deletedRefs());
        deleted.sort(Comparator.comparing(CellStateRemainders.DeletedRef::cellKey,
                Comparator.nullsFirst(Comparator.naturalOrder()))
            .thenComparing(CellStateRemainders.DeletedRef::takeKey,
                Comparator.nullsFirst(Comparator.naturalOrder())));
        out.writeInt(deleted.size());
        for (CellStateRemainders.DeletedRef ref : deleted) {
            writeString(out, ref.cellKey());
            writeString(out, ref.takeKey());
            out.writeInt(ref.refIndex());
            out.writeInt(ref.refContentFile());
            writeString(out, ref.refId());
            out.writeFloat(ref.posX());
            out.writeFloat(ref.posY());
            out.writeFloat(ref.posZ());
            out.writeBoolean(ref.deletedFlag());
            out.writeInt(ref.count());
        }
        List<CellStateRemainders.SpawnedRef> spawned = new ArrayList<>(remainders.spawnedRefs());
        spawned.sort(Comparator.comparing(CellStateRemainders.SpawnedRef::cellKey,
                Comparator.nullsFirst(Comparator.naturalOrder()))
            .thenComparing(CellStateRemainders.SpawnedRef::takeKey,
                Comparator.nullsFirst(Comparator.naturalOrder())));
        out.writeInt(spawned.size());
        for (CellStateRemainders.SpawnedRef ref : spawned) {
            writeString(out, ref.cellKey());
            writeString(out, ref.takeKey());
            out.writeInt(ref.refIndex());
            out.writeInt(ref.refContentFile());
            writeString(out, ref.refId());
            out.writeFloat(ref.posX());
            out.writeFloat(ref.posY());
            out.writeFloat(ref.posZ());
            out.writeInt(ref.count());
        }
        List<CellStateRemainders.MovedRef> moved = new ArrayList<>(remainders.movedRefs());
        moved.sort(Comparator.comparing(CellStateRemainders.MovedRef::sourceCellKey,
                Comparator.nullsFirst(Comparator.naturalOrder()))
            .thenComparing(CellStateRemainders.MovedRef::targetCellKey,
                Comparator.nullsFirst(Comparator.naturalOrder()))
            .thenComparingInt(CellStateRemainders.MovedRef::refIndex)
            .thenComparingInt(CellStateRemainders.MovedRef::refContentFile));
        out.writeInt(moved.size());
        for (CellStateRemainders.MovedRef ref : moved) {
            writeString(out, ref.sourceCellKey());
            writeString(out, ref.targetCellKey());
            out.writeInt(ref.refIndex());
            out.writeInt(ref.refContentFile());
        }
        List<CellStateRemainders.CellScalars> cells = new ArrayList<>(remainders.cells());
        cells.sort(Comparator.comparing(CellStateRemainders.CellScalars::cellKey,
            Comparator.nullsFirst(Comparator.naturalOrder())));
        out.writeInt(cells.size());
        for (CellStateRemainders.CellScalars cell : cells) {
            writeString(out, cell.cellKey());
            out.writeBoolean(cell.hasWaterLevel());
            out.writeFloat(cell.waterLevel());
            out.writeBoolean(cell.hasFogOfWarFlag());
            out.writeInt(cell.fogOfWarFlag());
            out.writeBoolean(cell.hasRespawn());
            out.writeFloat(cell.respawnHour());
            out.writeInt(cell.respawnDay());
            out.writeBoolean(cell.hasBounds());
            out.writeFloat(cell.boundsMinX());
            out.writeFloat(cell.boundsMinY());
            out.writeFloat(cell.boundsMaxX());
            out.writeFloat(cell.boundsMaxY());
            out.writeBoolean(cell.hasNorthMarkerAngle());
            out.writeFloat(cell.northMarkerAngle());
            out.writeBoolean(cell.hasCenter());
            out.writeFloat(cell.centerX());
            out.writeFloat(cell.centerY());
            List<CellStateRemainders.FogTexture> textures = cell.fogTextures();
            out.writeInt(textures.size());
            for (CellStateRemainders.FogTexture texture : textures) {
                out.writeInt(texture.x());
                out.writeInt(texture.y());
                byte[] image = texture.imageData() == null ? new byte[0] : texture.imageData();
                out.writeInt(image.length);
                out.write(image);
            }
        }
    }

    /** Reads the v18 CSTA-remainder tail written by {@link #write}. */
    public static CellStateRemainders read(DataInput in) throws IOException {
        Objects.requireNonNull(in, "in");
        int deletedCount = readCount(in, "CSTA deleted refs");
        List<CellStateRemainders.DeletedRef> deleted = new ArrayList<>(deletedCount);
        for (int i = 0; i < deletedCount; i++) {
            deleted.add(new CellStateRemainders.DeletedRef(readString(in), readString(in),
                    in.readInt(), in.readInt(), readString(in),
                    in.readFloat(), in.readFloat(), in.readFloat(),
                    in.readBoolean(), in.readInt()));
        }
        int spawnedCount = readCount(in, "CSTA spawned refs");
        List<CellStateRemainders.SpawnedRef> spawned = new ArrayList<>(spawnedCount);
        for (int i = 0; i < spawnedCount; i++) {
            spawned.add(new CellStateRemainders.SpawnedRef(readString(in), readString(in),
                    in.readInt(), in.readInt(), readString(in),
                    in.readFloat(), in.readFloat(), in.readFloat(), in.readInt()));
        }
        int movedCount = readCount(in, "CSTA moved refs");
        List<CellStateRemainders.MovedRef> moved = new ArrayList<>(movedCount);
        for (int i = 0; i < movedCount; i++) {
            moved.add(new CellStateRemainders.MovedRef(readString(in), readString(in),
                    in.readInt(), in.readInt()));
        }
        int cellCount = readCount(in, "CSTA cell scalars");
        List<CellStateRemainders.CellScalars> cells = new ArrayList<>(cellCount);
        for (int i = 0; i < cellCount; i++) {
            String cellKey = readString(in);
            boolean hasWaterLevel = in.readBoolean();
            float waterLevel = in.readFloat();
            boolean hasFogOfWarFlag = in.readBoolean();
            int fogOfWarFlag = in.readInt();
            boolean hasRespawn = in.readBoolean();
            float respawnHour = in.readFloat();
            int respawnDay = in.readInt();
            boolean hasBounds = in.readBoolean();
            float boundsMinX = in.readFloat();
            float boundsMinY = in.readFloat();
            float boundsMaxX = in.readFloat();
            float boundsMaxY = in.readFloat();
            boolean hasNorthMarkerAngle = in.readBoolean();
            float northMarkerAngle = in.readFloat();
            boolean hasCenter = in.readBoolean();
            float centerX = in.readFloat();
            float centerY = in.readFloat();
            int textureCount = readCount(in, "CSTA fog textures");
            List<CellStateRemainders.FogTexture> textures = new ArrayList<>(textureCount);
            for (int t = 0; t < textureCount; t++) {
                int x = in.readInt();
                int y = in.readInt();
                int length = in.readInt();
                if (length < 0 || length > MAX_STRING_BYTES) {
                    throw new SaveFormat.CorruptSaveException(
                            "Implausible fog texture length " + length);
                }
                byte[] image = new byte[length];
                in.readFully(image);
                textures.add(new CellStateRemainders.FogTexture(x, y, image));
            }
            cells.add(new CellStateRemainders.CellScalars(cellKey, hasWaterLevel, waterLevel,
                    hasFogOfWarFlag, fogOfWarFlag, hasRespawn, respawnHour, respawnDay,
                    hasBounds, boundsMinX, boundsMinY, boundsMaxX, boundsMaxY,
                    hasNorthMarkerAngle, northMarkerAngle, hasCenter, centerX, centerY,
                    textures));
        }
        return new CellStateRemainders(deleted, spawned, moved, cells);
    }

    // ---- apply rules (pure, fail-open on nulls) ----

    /** True when this exact cell+takeKey was deleted upstream. Nulls read false. */
    public static boolean shouldSuppress(CellStateRemainders remainders, String cellKey,
                                         String takeKey) {
        if (remainders == null || takeKey == null) {
            return false;
        }
        String cell = cellKey == null ? "" : cellKey;
        for (CellStateRemainders.DeletedRef ref : remainders.deletedRefs()) {
            if (ref != null && cell.equals(ref.cellKey()) && takeKey.equals(ref.takeKey())) {
                return true;
            }
        }
        return false;
    }

    /** {@link #shouldSuppress} over a live ref's {@link CellRef#takeKey()}. */
    public static boolean shouldSuppress(CellStateRemainders remainders, String cellKey,
                                         CellRef ref) {
        return ref != null && shouldSuppress(remainders, cellKey, ref.takeKey());
    }

    /** True when this exact cell+takeKey was spawned upstream (content file -1). */
    public static boolean isSpawned(CellStateRemainders remainders, String cellKey,
                                    String takeKey) {
        if (remainders == null || takeKey == null) {
            return false;
        }
        String cell = cellKey == null ? "" : cellKey;
        for (CellStateRemainders.SpawnedRef ref : remainders.spawnedRefs()) {
            if (ref != null && cell.equals(ref.cellKey()) && takeKey.equals(ref.takeKey())) {
                return true;
            }
        }
        return false;
    }

    /** Spawned refs recorded for one cell, in stored order; empty when none/null. */
    public static List<CellStateRemainders.SpawnedRef> spawnedFor(
            CellStateRemainders remainders, String cellKey) {
        if (remainders == null) {
            return List.of();
        }
        String cell = cellKey == null ? "" : cellKey;
        List<CellStateRemainders.SpawnedRef> result = new ArrayList<>();
        for (CellStateRemainders.SpawnedRef ref : remainders.spawnedRefs()) {
            if (ref != null && cell.equals(ref.cellKey())) {
                result.add(ref);
            }
        }
        return List.copyOf(result);
    }

    /** Target cellKey for one moved tag, matched exactly; empty when none/null. */
    public static Optional<String> movedTarget(CellStateRemainders remainders,
                                               String sourceCellKey, int refIndex,
                                               int refContentFile) {
        if (remainders == null) {
            return Optional.empty();
        }
        String source = sourceCellKey == null ? "" : sourceCellKey;
        for (CellStateRemainders.MovedRef ref : remainders.movedRefs()) {
            if (ref != null && source.equals(ref.sourceCellKey())
                    && ref.refIndex() == refIndex && ref.refContentFile() == refContentFile) {
                return Optional.ofNullable(ref.targetCellKey());
            }
        }
        return Optional.empty();
    }

    /**
     * Target cellKey for a live ref moved out of {@code sourceCellKey},
     * matched on source+{@code frmr} (the content file is not carried
     * on {@link CellRef}; first stored match wins).
     */
    public static Optional<String> movedTargetForRef(CellStateRemainders remainders,
                                                     String sourceCellKey, CellRef ref) {
        if (remainders == null || ref == null) {
            return Optional.empty();
        }
        String source = sourceCellKey == null ? "" : sourceCellKey;
        for (CellStateRemainders.MovedRef tag : remainders.movedRefs()) {
            if (tag != null && source.equals(tag.sourceCellKey())
                    && tag.refIndex() == ref.frmr) {
                return Optional.ofNullable(tag.targetCellKey());
            }
        }
        return Optional.empty();
    }

    /** Moved tags pointing into one target cell, in stored order; empty when none/null. */
    public static List<CellStateRemainders.MovedRef> movedInto(
            CellStateRemainders remainders, String targetCellKey) {
        if (remainders == null) {
            return List.of();
        }
        String target = targetCellKey == null ? "" : targetCellKey;
        List<CellStateRemainders.MovedRef> result = new ArrayList<>();
        for (CellStateRemainders.MovedRef ref : remainders.movedRefs()) {
            if (ref != null && target.equals(ref.targetCellKey())) {
                result.add(ref);
            }
        }
        return List.copyOf(result);
    }

    /** Per-cell scalars recorded for one cell; empty when absent/null. */
    public static Optional<CellStateRemainders.CellScalars> scalarsFor(
            CellStateRemainders remainders, String cellKey) {
        if (remainders == null) {
            return Optional.empty();
        }
        String cell = cellKey == null ? "" : cellKey;
        for (CellStateRemainders.CellScalars scalars : remainders.cells()) {
            if (scalars != null && cell.equals(scalars.cellKey())) {
                return Optional.of(scalars);
            }
        }
        return Optional.empty();
    }

    /**
     * Marks {@code deleted = true} on every ref this cell deleted
     * upstream, matched by takeKey. Returns how many refs flipped
     * false-to-true. Null/empty inputs are a no-op returning 0;
     * refs for other cells never match, even on an identical takeKey.
     */
    public static int applySuppression(CellStateRemainders remainders, String cellKey,
                                       Iterable<CellRef> refs) {
        if (remainders == null || refs == null || remainders.deletedRefs().isEmpty()) {
            return 0;
        }
        int flipped = 0;
        for (CellRef ref : refs) {
            if (ref != null && !ref.deleted && shouldSuppress(remainders, cellKey, ref)) {
                ref.deleted = true;
                flipped++;
            }
        }
        return flipped;
    }

    /**
     * Marks {@code deleted = true} on every ref recorded as moved out
     * of this cell (upstream excludes moved refs from the source
     * listing, cellstore.cpp:768-774 @ f4bec41). Returns how many
     * refs flipped false-to-true. Null/empty inputs are a no-op.
     */
    public static int applyMovedSuppression(CellStateRemainders remainders, String cellKey,
                                            Iterable<CellRef> refs) {
        if (remainders == null || refs == null || remainders.movedRefs().isEmpty()) {
            return 0;
        }
        int flipped = 0;
        for (CellRef ref : refs) {
            if (ref != null && !ref.deleted
                    && movedTargetForRef(remainders, cellKey, ref).isPresent()) {
                ref.deleted = true;
                flipped++;
            }
        }
        return flipped;
    }

    private static int readCount(DataInput in, String what) throws IOException {
        int count = in.readInt();
        if (count < 0 || count > MAX_COUNT) {
            throw new SaveFormat.CorruptSaveException("Implausible " + what + " count " + count);
        }
        return count;
    }

    // Byte-identical to SaveFormat.writeString (int32 UTF-8 byte
    // length + bytes), as in the other sections.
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

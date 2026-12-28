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
import java.util.OptionalDouble;

/**
 * Save v18 tail (v19 appends spawned pose extras + retained moved
 * bodies after it, {@link #writeV19}; the dead-stamp tail
 * {@link #writeV20} appends after the v19 tail): the {@code CSTA} remainders parsed by Batch AV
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
 *
 * <p>Batch AY adds the matching pure rules for the per-cell
 * scalars ({@link #effectiveWaterLevel}, {@link #respawnAgeHours}/
 * {@link #respawnDue}, {@link #fogPresent}), still fail-open: a
 * null, absent, or gated-off scalar leaves the live value
 * untouched. Wiring those rules into cell load / snapshot apply
 * is the integrator's seam (see each rule); no live consumer
 * consults them yet.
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

    // ---- wire (v19 tail: spawned pose extras + moved bodies) ----

    /** One spawned row's v19 pose extra, matched to a v18 row on read. */
    private record SpawnedPoseExtra(String cellKey, String takeKey, int refIndex,
                                    int refContentFile, String refId,
                                    float posX, float posY, float posZ,
                                    float rotX, float rotY, float rotZ, float scale,
                                    int count) {
    }

    private static final Comparator<CellStateRemainders.SpawnedRef> SPAWNED_ORDER =
        Comparator.comparing(CellStateRemainders.SpawnedRef::cellKey,
                Comparator.nullsFirst(Comparator.naturalOrder()))
            .thenComparing(CellStateRemainders.SpawnedRef::takeKey,
                Comparator.nullsFirst(Comparator.naturalOrder()));

    /**
     * Writes the v19 tail after the v18 body ({@link #write}):
     * spawned pose extras, then retained moved bodies. Only
     * spawned refs whose rot/scale differ from the v18
     * {@code blank()} defaults (rot 0 / scale 1) get an extra row,
     * so a remainder set shaped like a pre-v19 one writes two zero
     * counts and the v18 prefix stays byte-identical. Lists sort
     * by their keys for deterministic bytes.
     */
    public static void writeV19(DataOutput out, CellStateRemainders remainders) throws IOException {
        Objects.requireNonNull(out, "out");
        Objects.requireNonNull(remainders, "remainders");
        List<CellStateRemainders.SpawnedRef> extras = new ArrayList<>();
        for (CellStateRemainders.SpawnedRef ref : remainders.spawnedRefs()) {
            if (ref != null && (ref.rotX() != 0f || ref.rotY() != 0f || ref.rotZ() != 0f
                    || ref.scale() != 1f)) {
                extras.add(ref);
            }
        }
        extras.sort(SPAWNED_ORDER);
        out.writeInt(extras.size());
        for (CellStateRemainders.SpawnedRef ref : extras) {
            writeString(out, ref.cellKey());
            writeString(out, ref.takeKey());
            out.writeInt(ref.refIndex());
            out.writeInt(ref.refContentFile());
            writeString(out, ref.refId());
            out.writeFloat(ref.posX());
            out.writeFloat(ref.posY());
            out.writeFloat(ref.posZ());
            out.writeFloat(ref.rotX());
            out.writeFloat(ref.rotY());
            out.writeFloat(ref.rotZ());
            out.writeFloat(ref.scale());
            out.writeInt(ref.count());
        }
        List<CellStateRemainders.MovedBody> bodies = new ArrayList<>(remainders.movedBodies());
        bodies.sort(Comparator.comparing(CellStateRemainders.MovedBody::sourceCellKey,
                Comparator.nullsFirst(Comparator.naturalOrder()))
            .thenComparingInt(CellStateRemainders.MovedBody::refIndex)
            .thenComparingInt(CellStateRemainders.MovedBody::refContentFile)
            .thenComparing(CellStateRemainders.MovedBody::refId,
                Comparator.nullsFirst(Comparator.naturalOrder())));
        out.writeInt(bodies.size());
        for (CellStateRemainders.MovedBody body : bodies) {
            writeString(out, body.sourceCellKey());
            writeString(out, body.targetCellKey());
            out.writeInt(body.refIndex());
            out.writeInt(body.refContentFile());
            writeString(out, body.refId());
            writeString(out, body.takeKey());
            out.writeFloat(body.posX());
            out.writeFloat(body.posY());
            out.writeFloat(body.posZ());
            out.writeFloat(body.rotX());
            out.writeFloat(body.rotY());
            out.writeFloat(body.rotZ());
            out.writeFloat(body.scale());
            out.writeInt(body.count());
        }
    }

    /**
     * Reads the v19 tail written by {@link #writeV19} over a v18
     * {@code base}: each extra widens the first still-unmatched
     * spawned row carrying its full v18 identity (cellKey, takeKey,
     * refIndex, refContentFile, refId, pose, count); unmatched
     * extras drop, unmatched rows keep the blank() defaults.
     * Moved bodies ride through as their own list.
     */
    public static CellStateRemainders readV19(DataInput in, CellStateRemainders base)
            throws IOException {
        Objects.requireNonNull(in, "in");
        Objects.requireNonNull(base, "base");
        int extraCount = readCount(in, "CSTA spawned pose extras");
        List<SpawnedPoseExtra> extras = new ArrayList<>(extraCount);
        for (int i = 0; i < extraCount; i++) {
            extras.add(new SpawnedPoseExtra(readString(in), readString(in),
                    in.readInt(), in.readInt(), readString(in),
                    in.readFloat(), in.readFloat(), in.readFloat(),
                    in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat(),
                    in.readInt()));
        }
        List<CellStateRemainders.SpawnedRef> spawned = new ArrayList<>(base.spawnedRefs());
        boolean[] used = new boolean[extras.size()];
        for (int i = 0; i < spawned.size(); i++) {
            CellStateRemainders.SpawnedRef ref = spawned.get(i);
            if (ref == null) {
                continue;
            }
            for (int e = 0; e < extras.size(); e++) {
                if (!used[e] && matchesExtra(ref, extras.get(e))) {
                    SpawnedPoseExtra extra = extras.get(e);
                    spawned.set(i, ref.withRotScale(extra.rotX(), extra.rotY(), extra.rotZ(),
                            extra.scale()));
                    used[e] = true;
                    break;
                }
            }
        }
        int bodyCount = readCount(in, "CSTA moved bodies");
        List<CellStateRemainders.MovedBody> bodies = new ArrayList<>(bodyCount);
        for (int i = 0; i < bodyCount; i++) {
            bodies.add(new CellStateRemainders.MovedBody(readString(in), readString(in),
                    in.readInt(), in.readInt(), readString(in), readString(in),
                    in.readFloat(), in.readFloat(), in.readFloat(),
                    in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat(),
                    in.readInt()));
        }
        return new CellStateRemainders(base.deletedRefs(), spawned, base.movedRefs(),
                base.cells(), bodies, base.deadStamps(), base.levListStates());
    }

    // ---- wire (v20 tail: per-ref dead stamps) ----

    /**
     * Writes the dead-stamp tail after the v19 tail
     * ({@link #writeV19}): per-ref dead stamps ({@code AFLG} Dead bit + {@code DTIM}
     * {@code mTimeOfDeath}, {@code creaturestats.cpp:60-61,101-104}
     * load / {@code :227-228,251-252} save @ f4bec41). Rows sort
     * by cellKey+takeKey for deterministic bytes; an empty list
     * writes one zero count, so pre-v20-shaped remainders keep
     * the v18+v19 prefix byte-identical.
     */
    public static void writeV20(DataOutput out, CellStateRemainders remainders) throws IOException {
        Objects.requireNonNull(out, "out");
        Objects.requireNonNull(remainders, "remainders");
        List<CellStateRemainders.DeadStamp> stamps = new ArrayList<>(remainders.deadStamps());
        stamps.sort(Comparator.comparing(CellStateRemainders.DeadStamp::cellKey,
                Comparator.nullsFirst(Comparator.naturalOrder()))
            .thenComparing(CellStateRemainders.DeadStamp::takeKey,
                Comparator.nullsFirst(Comparator.naturalOrder())));
        out.writeInt(stamps.size());
        for (CellStateRemainders.DeadStamp stamp : stamps) {
            writeString(out, stamp.cellKey());
            writeString(out, stamp.takeKey());
            out.writeInt(stamp.refIndex());
            out.writeInt(stamp.refContentFile());
            writeString(out, stamp.refId());
            out.writeBoolean(stamp.dead());
            out.writeBoolean(stamp.hasTimeOfDeath());
            out.writeFloat(stamp.timeOfDeathHour());
            out.writeInt(stamp.timeOfDeathDay());
        }
    }

    /**
     * Reads the dead-stamp tail written by {@link #writeV20} over a
     * v19-shaped {@code base}: dead stamps ride through as their
     * own list; every other list is the base's, untouched.
     */
    public static CellStateRemainders readV20(DataInput in, CellStateRemainders base)
            throws IOException {
        Objects.requireNonNull(in, "in");
        Objects.requireNonNull(base, "base");
        int stampCount = readCount(in, "CSTA dead stamps");
        List<CellStateRemainders.DeadStamp> stamps = new ArrayList<>(stampCount);
        for (int i = 0; i < stampCount; i++) {
            stamps.add(new CellStateRemainders.DeadStamp(readString(in), readString(in),
                    in.readInt(), in.readInt(), readString(in),
                    in.readBoolean(), in.readBoolean(), in.readFloat(), in.readInt()));
        }
        return new CellStateRemainders(base.deletedRefs(), base.spawnedRefs(),
                base.movedRefs(), base.cells(), base.movedBodies(), stamps,
                base.levListStates());
    }

    /**
     * Writes the levlist tail after the v20 tail
     * ({@link #writeV20}): per-marker creature-levlist state
     * ({@code SPAW}/{@code RESP}, {@code creaturelevliststate.cpp:18-33}
     * @ f4bec41). Rows sort by cellKey+takeKey for deterministic
     * bytes; an empty list writes one zero count, so a v20-shaped
     * snapshot keeps every earlier prefix byte-identical.
     */
    public static void writeV21(DataOutput out, CellStateRemainders remainders) throws IOException {
        Objects.requireNonNull(out, "out");
        Objects.requireNonNull(remainders, "remainders");
        List<CellStateRemainders.LevListState> states = new ArrayList<>(remainders.levListStates());
        states.sort(Comparator.comparing(CellStateRemainders.LevListState::cellKey,
                Comparator.nullsFirst(Comparator.naturalOrder()))
            .thenComparing(CellStateRemainders.LevListState::takeKey,
                Comparator.nullsFirst(Comparator.naturalOrder())));
        out.writeInt(states.size());
        for (CellStateRemainders.LevListState state : states) {
            writeString(out, state.cellKey());
            writeString(out, state.takeKey());
            out.writeInt(state.refIndex());
            out.writeInt(state.refContentFile());
            writeString(out, state.refId());
            out.writeBoolean(state.hasSpawnedActor());
            out.writeInt(state.spawnedActorIndex());
            out.writeInt(state.spawnedActorContentFile());
            out.writeBoolean(state.spawnPending());
        }
    }

    /**
     * Reads the levlist tail written by {@link #writeV21} over a
     * v20-shaped {@code base}: levlist states ride through as
     * their own list; every other list is the base's, untouched.
     */
    public static CellStateRemainders readV21(DataInput in, CellStateRemainders base)
            throws IOException {
        Objects.requireNonNull(in, "in");
        Objects.requireNonNull(base, "base");
        int stateCount = readCount(in, "CSTA levlist states");
        List<CellStateRemainders.LevListState> states = new ArrayList<>(stateCount);
        for (int i = 0; i < stateCount; i++) {
            states.add(new CellStateRemainders.LevListState(readString(in), readString(in),
                    in.readInt(), in.readInt(), readString(in),
                    in.readBoolean(), in.readInt(), in.readInt(), in.readBoolean()));
        }
        return new CellStateRemainders(base.deletedRefs(), base.spawnedRefs(),
                base.movedRefs(), base.cells(), base.movedBodies(), base.deadStamps(),
                states);
    }

    /**
     * Dead stamp for one exact cell+takeKey; empty when none/null.
     * First stored match wins, as in {@link #movedTargetForRef}.
     */
    public static Optional<CellStateRemainders.DeadStamp> deadStampFor(
            CellStateRemainders remainders, String cellKey, String takeKey) {
        if (remainders == null || takeKey == null) {
            return Optional.empty();
        }
        String cell = cellKey == null ? "" : cellKey;
        for (CellStateRemainders.DeadStamp stamp : remainders.deadStamps()) {
            if (stamp != null && cell.equals(stamp.cellKey())
                    && takeKey.equals(stamp.takeKey())) {
                return Optional.of(stamp);
            }
        }
        return Optional.empty();
    }

    /** Dead stamps recorded for one cell, in stored order; empty when none/null. */
    public static List<CellStateRemainders.DeadStamp> deadStampsFor(
            CellStateRemainders remainders, String cellKey) {
        if (remainders == null) {
            return List.of();
        }
        String cell = cellKey == null ? "" : cellKey;
        List<CellStateRemainders.DeadStamp> result = new ArrayList<>();
        for (CellStateRemainders.DeadStamp stamp : remainders.deadStamps()) {
            if (stamp != null && cell.equals(stamp.cellKey())) {
                result.add(stamp);
            }
        }
        return List.copyOf(result);
    }

    /**
     * Creature-levlist state for one exact cell+takeKey; empty
     * when none/null. First stored match wins, as in
     * {@link #deadStampFor}.
     */
    public static Optional<CellStateRemainders.LevListState> levListStateFor(
            CellStateRemainders remainders, String cellKey, String takeKey) {
        if (remainders == null || takeKey == null) {
            return Optional.empty();
        }
        String cell = cellKey == null ? "" : cellKey;
        for (CellStateRemainders.LevListState state : remainders.levListStates()) {
            if (state != null && cell.equals(state.cellKey())
                    && takeKey.equals(state.takeKey())) {
                return Optional.of(state);
            }
        }
        return Optional.empty();
    }

    /** Levlist states recorded for one cell, in stored order; empty when none/null. */
    public static List<CellStateRemainders.LevListState> levListStatesFor(
            CellStateRemainders remainders, String cellKey) {
        if (remainders == null) {
            return List.of();
        }
        String cell = cellKey == null ? "" : cellKey;
        List<CellStateRemainders.LevListState> result = new ArrayList<>();
        for (CellStateRemainders.LevListState state : remainders.levListStates()) {
            if (state != null && cell.equals(state.cellKey())) {
                result.add(state);
            }
        }
        return List.copyOf(result);
    }

    /**
     * The {@code mSpawn} flag ({@code creaturelevliststate.cpp:21-22}
     * load @ f4bec41) stored for one exact cell+takeKey, ready to
     * feed as {@code spawnPending} to
     * {@link ActorRespawnRules#decideLevList}: an absent row reads
     * false, byte-identical to the pass feeding {@code false} for
     * every marker as it does today.
     */
    public static boolean spawnPendingFor(
            CellStateRemainders remainders, String cellKey, String takeKey) {
        return levListStateFor(remainders, cellKey, takeKey)
            .map(CellStateRemainders.LevListState::spawnPending)
            .orElse(false);
    }

    private static boolean matchesExtra(CellStateRemainders.SpawnedRef ref,
                                        SpawnedPoseExtra extra) {
        return Objects.equals(ref.cellKey(), extra.cellKey())
            && Objects.equals(ref.takeKey(), extra.takeKey())
            && ref.refIndex() == extra.refIndex()
            && ref.refContentFile() == extra.refContentFile()
            && Objects.equals(ref.refId(), extra.refId())
            && Float.compare(ref.posX(), extra.posX()) == 0
            && Float.compare(ref.posY(), extra.posY()) == 0
            && Float.compare(ref.posZ(), extra.posZ()) == 0
            && ref.count() == extra.count();
    }

    /**
     * Retained moved body for one tag identity
     * (source+index+content file, the {@code cellstore.cpp:1102}
     * {@code getPtr(refnum)} key @ f4bec41); empty when none/null.
     * Absent exactly for unchanged moves and pre-v19 remainders.
     */
    public static Optional<CellStateRemainders.MovedBody> movedBodyFor(
            CellStateRemainders remainders, String sourceCellKey, int refIndex,
            int refContentFile) {
        if (remainders == null) {
            return Optional.empty();
        }
        String source = sourceCellKey == null ? "" : sourceCellKey;
        for (CellStateRemainders.MovedBody body : remainders.movedBodies()) {
            if (body != null && source.equals(body.sourceCellKey())
                    && body.refIndex() == refIndex && body.refContentFile() == refContentFile) {
                return Optional.of(body);
            }
        }
        return Optional.empty();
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

    // ---- live cell-scalar rules (Batch AY, pure, fail-open) ----
    // Upstream factor in the respawn test, cellstore.cpp:1225 @ f4bec41:
    // now - mLastRespawn > 24 * 30 * iMonthsToRespawn.
    private static final double RESPAWN_HOURS_PER_MONTH = 24.0 * 30.0;

    /**
     * Effective live water level for one loaded cell: the saved
     * {@code WLVL} wins only where upstream applies it --
     * {@code CellStore::loadState} assigns it solely to a
     * non-exterior water carrier ({@code cellstore.cpp:998-999}
     * @ f4bec41), exteriors always read the cell record height
     * instead ({@code cellstore.cpp:701-706}; exterior records
     * carry -1 / has-water, {@code cell.cpp:98-102}), and
     * {@code WLVL} is written for interiors only
     * ({@code cellstate.cpp:25-26}). A null scalar, an absent
     * {@code WLVL} ({@code hasWaterLevel} false, distinct from a
     * stored 0), an exterior cell, or an interior without water
     * returns {@code loadedLevel} unchanged, so no water is ever
     * invented for the live -1 sentinel.
     *
     * <p>Integrator seam: at cell load, right after the cell is
     * installed and before any water consumer (Lua
     * {@code waterLevel}, swim checks, scene water) reads it --
     * i.e. next to the AW suppression seeding, which keys the
     * cell as {@code "I:"+name} / {@code "E:"+gridX+","+gridY} --
     * assign {@code cell.waterLevel = effectiveWaterLevel(
     * cell.waterLevel, cell.interior, cell.hasWater, remainders,
     * cellKey)}. The same call is a no-op on the exterior path
     * by the interior gate.
     */
    public static float effectiveWaterLevel(float loadedLevel, boolean interior,
                                            boolean hasWater,
                                            CellStateRemainders.CellScalars scalars) {
        if (scalars == null || !scalars.hasWaterLevel() || !interior || !hasWater) {
            return loadedLevel;
        }
        return scalars.waterLevel();
    }

    /** {@link #effectiveWaterLevel(float, boolean, boolean, CellScalars)} via {@link #scalarsFor}. */
    public static float effectiveWaterLevel(float loadedLevel, boolean interior,
                                            boolean hasWater,
                                            CellStateRemainders remainders, String cellKey) {
        return effectiveWaterLevel(loadedLevel, interior, hasWater,
                scalarsFor(remainders, cellKey).orElse(null));
    }

    /**
     * Age in in-game hours of the saved last respawn
     * ({@code RESP} float hour + int day, {@code cellstate.cpp:17-20}
     * @ f4bec41) at {@code (nowHour, nowDay)}: the
     * {@code MWWorld::TimeStamp} subtraction
     * ({@code timestamp.cpp:90-110} @ f4bec41), hour borrow
     * included. Empty when there is no stored respawn to age --
     * null scalars or an absent {@code RESP} -- which is the
     * fail-open reading: unlike upstream, where an absent
     * {@code RESP} defaults to 0/0 ({@code cellstate.cpp:17-18})
     * and is always assigned ({@code cellstore.cpp:1001}), an
     * absent timestamp here never becomes due and never disturbs
     * a cell that simply carries no scalar record.
     */
    public static OptionalDouble respawnAgeHours(CellStateRemainders.CellScalars scalars,
                                                 float nowHour, int nowDay) {
        if (scalars == null || !scalars.hasRespawn()) {
            return OptionalDouble.empty();
        }
        double days = (double) nowDay - (double) scalars.respawnDay();
        return OptionalDouble.of(days * 24.0 + ((double) nowHour - (double) scalars.respawnHour()));
    }

    /** {@link #respawnAgeHours(CellScalars, float, int)} via {@link #scalarsFor}. */
    public static OptionalDouble respawnAgeHours(CellStateRemainders remainders, String cellKey,
                                                 float nowHour, int nowDay) {
        return respawnAgeHours(scalarsFor(remainders, cellKey).orElse(null), nowHour, nowDay);
    }

    /**
     * True when the saved last respawn is due under the upstream
     * test {@code now - mLastRespawn > 24 * 30 * iMonthsToRespawn}
     * ({@code cellstore.cpp:1225} @ f4bec41; strict {@code >}, so
     * an age exactly at the threshold is not due). Absent/no
     * respawn reads false at every {@code monthsToRespawn} --
     * see the fail-open note on {@link #respawnAgeHours}. The
     * caller supplies the GMST {@code iMonthsToRespawn} value
     * and the live clock ({@code GameHour}/{@code DaysPassed});
     * on a true result upstream stamps
     * {@code mLastRespawn = now} before respawning containers
     * ({@code cellstore.cpp:1227}).
     *
     * <p>Integrator seam: there is no live per-cell last-respawn
     * state yet, so the integrator seeds one from
     * {@link CellStateRemainders.CellScalars#hasRespawn()} at
     * cell load / snapshot apply and consults this rule (with
     * the loaded cell's {@code cellKey}) before its
     * container/actor respawn pass; absent scalars leave that
     * pass exactly as today.
     */
    public static boolean respawnDue(CellStateRemainders.CellScalars scalars,
                                     float nowHour, int nowDay, int monthsToRespawn) {
        OptionalDouble age = respawnAgeHours(scalars, nowHour, nowDay);
        return age.isPresent() && age.getAsDouble() > RESPAWN_HOURS_PER_MONTH * monthsToRespawn;
    }

    /** {@link #respawnDue(CellScalars, float, int, int)} via {@link #scalarsFor}. */
    public static boolean respawnDue(CellStateRemainders remainders, String cellKey,
                                     float nowHour, int nowDay, int monthsToRespawn) {
        return respawnDue(scalarsFor(remainders, cellKey).orElse(null),
                nowHour, nowDay, monthsToRespawn);
    }

    /**
     * True when this cell carries upstream fog-of-war state to
     * read: the {@code HFOW} flag was stored and is non-zero
     * (the converter counts a cell as fogged on exactly this
     * test). Mirrors the CSTA read order
     * ({@code worldmodel.cpp:514-515} @ f4bec41: {@code readFog}
     * runs only under {@code mHasFogOfWar}), so orphan
     * {@code BOUN}/{@code ANGL}/{@code CNTR}/{@code FTEX} pieces
     * without the flag are not fog, and textures alone never
     * imply presence -- upstream reads an empty-texture fog
     * state and falls back to a fresh fog grid
     * ({@code localmap.cpp:274-277} @ f4bec41).
     *
     * <p>Integrator seam: only when this reads true may the
     * integrator feed the scalar bounds/angle/center/textures
     * ({@code fogstate.cpp:59-87} @ f4bec41; absent {@code CNTR}
     * defaults to the bounds midpoint, lines 64-68) into the
     * live map fog at cell load / snapshot apply. {@code FTEX}
     * payloads are TGA/PNG image bytes upstream
     * ({@code fogstate.cpp:70-83}), not the live 32x32 alpha
     * grid, so decoding them is integrator work, not done here;
     * when false the live fog is untouched.
     */
    public static boolean fogPresent(CellStateRemainders.CellScalars scalars) {
        return scalars != null && scalars.hasFogOfWarFlag() && scalars.fogOfWarFlag() != 0;
    }

    /** {@link #fogPresent(CellScalars)} via {@link #scalarsFor}. */
    public static boolean fogPresent(CellStateRemainders remainders, String cellKey) {
        return fogPresent(scalarsFor(remainders, cellKey).orElse(null));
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

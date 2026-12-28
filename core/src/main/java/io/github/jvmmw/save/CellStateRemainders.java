package io.github.jvmmw.save;

import java.util.Arrays;
import java.util.List;

/**
 * Parsed remainder of an OpenMW {@code CSTA} cell record
 * ({@code worldmodel.cpp:170-186 @ f4bec41}) that has no native
 * {@link SaveSnapshot} sink yet: deleted and spawned refs, moved-ref
 * tags plus their retained changed bodies (Batch BC; absent for
 * unchanged moves, which upstream rebuilds from ESM), the
 * per-cell scalars (water level, fog-of-war flag and
 * textures, last respawn), per-ref dead stamps (the
 * {@code AFLG} Dead bit plus {@code DTIM} time of death from the
 * per-ref CreatureStats tail), and per-marker creature-levlist
 * state ({@code SPAW} spawned-actor FormId plus {@code RESP}
 * {@code mSpawn} from the CreatureLevListState tail). Values are
 * kept verbatim from the save; malformed pieces are dropped by
 * the converter and never appear here. The integrator seam is
 * {@code OmwSaveConverter.Result.cellRemainders()}.
 *
 * <p>Persistence note: the dead-stamp list rides the native v20
 * tail ({@link CellStateRemainderSection#writeV20}) and the
 * levlist list the native v21 tail
 * ({@link CellStateRemainderSection#writeV21}), so both survive a
 * native re-save. In memory they survive
 * {@link CellStateRemainderSection#readV19}/{@link
 * CellStateRemainderSection#readV20} untouched.
 */
public record CellStateRemainders(
        List<DeletedRef> deletedRefs,
        List<SpawnedRef> spawnedRefs,
        List<MovedRef> movedRefs,
        List<CellScalars> cells,
        List<MovedBody> movedBodies,
        List<DeadStamp> deadStamps,
        List<LevListState> levListStates) {

    public CellStateRemainders {
        deletedRefs = deletedRefs == null ? List.of() : List.copyOf(deletedRefs);
        spawnedRefs = spawnedRefs == null ? List.of() : List.copyOf(spawnedRefs);
        movedRefs = movedRefs == null ? List.of() : List.copyOf(movedRefs);
        cells = cells == null ? List.of() : List.copyOf(cells);
        movedBodies = movedBodies == null ? List.of() : List.copyOf(movedBodies);
        deadStamps = deadStamps == null ? List.of() : List.copyOf(deadStamps);
        levListStates = levListStates == null ? List.of() : List.copyOf(levListStates);
    }

    /** Legacy six-list form (pre-levlist capture): no levlist states. */
    public CellStateRemainders(List<DeletedRef> deletedRefs,
                               List<SpawnedRef> spawnedRefs,
                               List<MovedRef> movedRefs,
                               List<CellScalars> cells,
                               List<MovedBody> movedBodies,
                               List<DeadStamp> deadStamps) {
        this(deletedRefs, spawnedRefs, movedRefs, cells, movedBodies, deadStamps, List.of());
    }

    /** Legacy five-list form (pre-v20): no captured dead stamps. */
    public CellStateRemainders(List<DeletedRef> deletedRefs,
                               List<SpawnedRef> spawnedRefs,
                               List<MovedRef> movedRefs,
                               List<CellScalars> cells,
                               List<MovedBody> movedBodies) {
        this(deletedRefs, spawnedRefs, movedRefs, cells, movedBodies, List.of(), List.of());
    }

    /** Legacy four-list form (pre-v19): no retained moved bodies. */
    public CellStateRemainders(List<DeletedRef> deletedRefs,
                               List<SpawnedRef> spawnedRefs,
                               List<MovedRef> movedRefs,
                               List<CellScalars> cells) {
        this(deletedRefs, spawnedRefs, movedRefs, cells, List.of(), List.of(), List.of());
    }

    /**
     * Upstream {@code XSCL} clamp ({@code cellref.cpp:86} load,
     * {@code cellref.cpp:198} save @ f4bec41): 0.5..2.0. A
     * non-finite stored value reads the {@code blank()} default 1
     * ({@code cellref.cpp:255}) instead of propagating.
     */
    static float clampScale(float scale) {
        if (!Float.isFinite(scale)) {
            return 1f;
        }
        return Math.max(0.5f, Math.min(2.0f, scale));
    }

    public static CellStateRemainders empty() {
        return new CellStateRemainders(List.of(), List.of(), List.of(), List.of());
    }

    /**
     * A deleted {@code OBJE} ref: {@code DELE} sub present
     * ({@code cellref.cpp:144-148 @ f4bec41}) or {@code NAM9} count 0
     * ({@code cellref.cpp:109-111}), matching the converter's
     * deleted classification. {@code takeKey} is the
     * {@code frmr:refId:pos} form the disabled/lock sinks use.
     */
    public record DeletedRef(String cellKey, String takeKey, int refIndex,
                             int refContentFile, String refId,
                             float posX, float posY, float posZ,
                             boolean deletedFlag, int count) {
    }

    /**
     * A spawned {@code OBJE} ref: wide {@code FRMR} content file -1
     * (no content file, {@code formid.hpp:18 @ f4bec41}) and not
     * deleted. {@code takeKey} as on {@link DeletedRef} (the
     * {@code DATA}-pose identity). Pose fields are the effective
     * pose: the {@code POS_} override when the record carried one
     * ({@code objectstate.cpp:40-41 @ f4bec41}), else {@code DATA}
     * ({@code cellref.cpp:247-248}); rotation is the trailing
     * {@code DATA}/{@code POS_} euler triple verbatim, as the ESM
     * loader keeps it on {@code CellRef.rot}. {@code scale} is the
     * clamped {@code XSCL} ({@code cellref.cpp:86,198}). Tags built
     * or read before v19 carry the {@code blank()} defaults
     * rot 0 / scale 1 ({@code cellref.cpp:255,277-278}).
     */
    public record SpawnedRef(String cellKey, String takeKey, int refIndex,
                             int refContentFile, String refId,
                             float posX, float posY, float posZ,
                             float rotX, float rotY, float rotZ, float scale, int count) {

        public SpawnedRef {
            scale = clampScale(scale);
        }

        /** Legacy form (Batch AV tags, pre-v19 reads): blank() rot/scale defaults. */
        public SpawnedRef(String cellKey, String takeKey, int refIndex,
                          int refContentFile, String refId,
                          float posX, float posY, float posZ, int count) {
            this(cellKey, takeKey, refIndex, refContentFile, refId,
                 posX, posY, posZ, 0f, 0f, 0f, 1f, count);
        }

        /** Copy carrying stored rot/scale (the v19-tail merge). */
        public SpawnedRef withRotScale(float rotX, float rotY, float rotZ, float scale) {
            return new SpawnedRef(cellKey, takeKey, refIndex, refContentFile, refId,
                                  posX, posY, posZ, rotX, rotY, rotZ, scale, count);
        }
    }

    /**
     * Retained body of a changed content-file ref that moved
     * cells: the source-{@code CSTA} {@code OBJE} record upstream
     * writes for a changed moved ref ({@code cellstore.cpp:146-175}
     * write, {@code cellstore.cpp:1034-1043} tag @ f4bec41), keyed
     * to its {@code MVRF} tag by
     * {@code sourceCellKey+refIndex+refContentFile}. Pose/scale as
     * on {@link SpawnedRef} (effective {@code POS_}-overridden
     * pose, clamped {@code XSCL}); {@code takeKey} stays the
     * {@code DATA}-pose identity. An unchanged moved ref writes
     * no body upstream ({@code cellstore.cpp:156-160}) and retains
     * none here -- it stays unresolved and is rebuilt from ESM.
     */
    public record MovedBody(String sourceCellKey, String targetCellKey,
                            int refIndex, int refContentFile, String refId, String takeKey,
                            float posX, float posY, float posZ,
                            float rotX, float rotY, float rotZ, float scale, int count) {

        public MovedBody {
            scale = clampScale(scale);
        }
    }

    /**
     * A moved-ref tag: wide {@code MVRF} FormId in the source
     * {@code CSTA} cell plus the {@code NAME} cellId it moved to
     * ({@code cellstore.cpp:1034-1043} write,
     * {@code cellstore.cpp:1089-1093} read @ f4bec41). Cell keys use
     * the {@code I:name} / {@code E:x,y} form of the other sinks.
     */
    public record MovedRef(String sourceCellKey, String targetCellKey,
                           int refIndex, int refContentFile) {
    }

    /**
     * Per-ref dead state captured from the {@code CSTA} ref's
     * CreatureStats tail: the {@code AFLG} flags word's Dead bit
     * ({@code Dead = 0x0001}, {@code creaturestats.hpp:55 @ f4bec41};
     * load {@code creaturestats.cpp:60-61}, save only when flags
     * are nonzero, {@code creaturestats.cpp:227-228}) and the
     * optional {@code DTIM} {@code mTimeOfDeath}
     * ({@code TimeStamp}: float hour + int32 day,
     * {@code timestamp.hpp:14-15}, {@code timestamp.cpp:9 @ f4bec41};
     * load defaults 0/0 then {@code peekNextSub("DTIM")}
     * {@code creaturestats.cpp:101-104}, save only when hour/day
     * are nonzero, {@code creaturestats.cpp:251-252}). A row is
     * captured only when the Dead bit or a well-formed {@code DTIM}
     * was present, so {@code hasTimeOfDeath} false on a dead row
     * means the upstream 0/0 default, exactly as load leaves it.
     * Keys match the other sinks: {@code cellKey} plus the
     * {@code DATA}-pose {@code takeKey}.
     */
    public record DeadStamp(String cellKey, String takeKey, int refIndex,
                            int refContentFile, String refId,
                            boolean dead, boolean hasTimeOfDeath,
                            float timeOfDeathHour, int timeOfDeathDay) {
    }

    /**
     * Per-marker creature-levlist state captured from a
     * {@code CSTA} ref's CreatureLevListState tail
     * ({@code creaturelevliststate.cpp:9-23} load, {@code :25-34}
     * save @ f4bec41): the optional {@code SPAW} spawned-actor
     * {@link FormId}-shaped pair ({@code mSpawnedActor}, wide
     * index+contentFile at format &gt;34
     * ({@code MaxActorIdSaveGameFormatVersion = 34},
     * {@code formatversion.hpp:31 @ f4bec41}; plain int32 index
     * with contentFile -1 at &lt;=34, {@code creaturelevliststate.cpp:13-16}
     * + {@code formid.hpp:16 @ f4bec41}; written only when set,
     * {@code :29-30}) and the {@code RESP} {@code mSpawn} flag
     * (load defaults false then optional read, {@code :21-22};
     * written only when true, {@code :32-33}; one-byte bool).
     * A row is captured only when a well-formed {@code SPAW} or a
     * well-formed {@code RESP} was present, so
     * {@code hasSpawnedActor} false means the upstream unset
     * default, and {@code spawnPending} false covers both an
     * absent {@code RESP} and a stored false -- upstream reads
     * them identically. {@code spawnPending} is the value the
     * respawn pass feeds as {@code spawnPending} to
     * {@link ActorRespawnRules#decideLevList}
     * ({@code creaturelevlist.cpp:77-78 @ f4bec41}: an
     * already-pending marker decides {@code NONE}). Keys match
     * the other sinks: {@code cellKey} plus the {@code DATA}-pose
     * {@code takeKey}.
     */
    public record LevListState(String cellKey, String takeKey, int refIndex,
                               int refContentFile, String refId,
                               boolean hasSpawnedActor, int spawnedActorIndex,
                               int spawnedActorContentFile, boolean spawnPending) {
    }

    /**
     * Per-cell scalars of one {@code CSTA} record, present only when
     * at least one of the subs below was well-formed. Absent subs
     * keep their {@code has*} flag false and the zero value, so an
     * absent {@code WLVL} (upstream default 0,
     * {@code cellstate.cpp:11-12 @ f4bec41}) stays distinguishable
     * from a stored 0. {@code RESP} is the {@link TimeStamp}
     * ({@code float} hour + {@code int32} day,
     * {@code timestamp.cpp:9 @ f4bec41}; defaults 0/0,
     * {@code cellstate.cpp:17-20}). The fog pieces follow
     * {@code fogstate.cpp:59-87 @ f4bec41}: an absent {@code CNTR}
     * defaults to the bounds midpoint upstream (lines 64-68) and is
     * left absent here for the consumer to apply.
     */
    public record CellScalars(String cellKey,
                              boolean hasWaterLevel, float waterLevel,
                              boolean hasFogOfWarFlag, int fogOfWarFlag,
                              boolean hasRespawn, float respawnHour, int respawnDay,
                              boolean hasBounds, float boundsMinX, float boundsMinY,
                              float boundsMaxX, float boundsMaxY,
                              boolean hasNorthMarkerAngle, float northMarkerAngle,
                              boolean hasCenter, float centerX, float centerY,
                              List<FogTexture> fogTextures) {

        public CellScalars {
            fogTextures = fogTextures == null ? List.of() : List.copyOf(fogTextures);
        }
    }

    /**
     * One {@code FTEX} fog texture: int32 tile X/Y plus the image
     * bytes verbatim (the rest of the subrecord,
     * {@code fogstate.cpp:70-80 @ f4bec41}).
     */
    public record FogTexture(int x, int y, byte[] imageData) {

        public FogTexture {
            imageData = imageData == null ? new byte[0] : Arrays.copyOf(imageData, imageData.length);
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof FogTexture that
                && x == that.x && y == that.y
                && Arrays.equals(imageData, that.imageData);
        }

        @Override
        public int hashCode() {
            return 31 * (31 * x + y) + Arrays.hashCode(imageData);
        }

        @Override
        public String toString() {
            return "FogTexture[x=" + x + ", y=" + y
                + ", imageData=" + Arrays.toString(imageData) + "]";
        }
    }
}

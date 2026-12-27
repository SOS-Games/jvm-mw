package io.github.jvmmw.save;

import io.github.jvmmw.esm.CellRef;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Batch BB W2: moved-ref target-cell appearance rules over the
 * Batch AW moved rules in {@link CellStateRemainderSection}
 * (consumed read-only; {@link #forRefInCell} enumerates exactly
 * {@link CellStateRemainderSection#movedInto}). AW suppressed a
 * moved ref in its source cell; this file synthesizes the
 * matching appearance descriptors for the target cell.
 *
 * <p>Upstream shape (@ f4bec41). The {@code MVRF} tag is written
 * per <em>source</em> store, after that store's ordinary
 * {@code OBJE} bodies: {@code writeFormId(refNum, true, "MVRF")}
 * plus the target cellId
 * ({@code cellstore.cpp:1034-1043}, collections at :1031-1032).
 * The ref's {@code ObjectState} body does <em>not</em> save in
 * the target cell state: {@code writeReferenceCollection}
 * (:146-175) iterates the owning store's physical ref list, a
 * moved {@code LiveCellRef} stays in its source list
 * ({@code moveTo} :498-536 records only the
 * {@code mMovedToAnotherCell}/{@code mMovedHere} trackers; the
 * target's merged list gains it by pointer,
 * {@code updateMergedRefs} :576-583), and an unchanged
 * content-file ref writes no body at all (:156-160) -- only
 * the tag. A changed moved ref therefore saves its body as an
 * ordinary {@code OBJE} in the <em>source</em> {@code CSTA},
 * tag following in the same record; an unchanged one has no
 * body anywhere and is rebuilt from the ESM placement. On
 * read, the source {@code CSTA}'s {@code MVRF} loop
 * (:1089-1131) resolves the live object globally by
 * {@code RefNum} ({@code getPtr(refnum)}, :1102) and
 * {@code moveTo}s it to the target store (:1130), dropping the
 * tag -- ref stays at its source appearance -- when the
 * content file is gone (:1094-1098), the object no longer
 * exists (:1102-1108), or the target cell no longer exists
 * (:1110-1121); a self-move tag is ignored (:1123-1128;
 * {@code moveTo} itself throws on same-cell, :500-501).
 * ESM-native leased moves are a separate mechanism
 * ({@code mLeasedRefs} loaded straight into the target,
 * :871-878) with no save tag; the ESM loader here already
 * places those ({@code EsmFile.leasedByTarget} /
 * {@code appendLeasedRefs}), so these descriptors cover
 * save-time moves only and must not double-place leased refs.
 *
 * <p>Java shape (verified, Batch BC widening):
 * {@link CellStateRemainders.MovedRef} carries only
 * {@code sourceCellKey} (the {@code CSTA} cell holding the
 * tag), {@code targetCellKey}, {@code refIndex} (the
 * {@code MVRF} frmr) and {@code refContentFile}. Since v19 the
 * converter also retains a changed content-file moved body
 * ({@link CellStateRemainders.MovedBody}: refId, DATA-pose
 * takeKey, effective {@code POS_}-overridden pose, clamped
 * {@code XSCL} scale, count) keyed to the tag identity, so a
 * descriptor is body-resolved exactly when a deleted, spawned
 * or moved-body record matches the tag in the <em>source</em>
 * cell (never the target), and otherwise stays keyed to the
 * source identity ({@code refIndex}+{@code refContentFile}),
 * missing the refId, takeKey and pose the ESM source record
 * holds ({@code CellRef.takeKey()}, {@code CellRef.java:85-89}:
 * {@code frmr:refId:startPos} -- the start pose is the save
 * identity a moved ref keeps, {@code CellRef.java:23-28}).
 * An unresolved descriptor is not empty evidence: upstream
 * rebuilds unchanged moved refs from ESM exactly this way.
 *
 * <p>Integrator seam (no placement here): at target-cell
 * load / snapshot apply, next to
 * {@code CellStateRemainderSection.applyMovedSuppression} in
 * {@code JvmMwApp} applySnapshot's {@code cstaKey} block
 * ({@code JvmMwApp.java:5974-5981}) and at cell load where
 * the AW suppression rules are seeded, consult
 * {@link #forRefInCell(String, CellStateRemainders)} with the
 * loaded cell's {@code I:name} / {@code E:x,y} key. For each
 * descriptor: skip {@code selfMove} (upstream drops the
 * tag); skip {@code bodyDeleted}; place a resolved spawned
 * body from its refId/pose/count (or feed
 * {@link Appearance#spawnedBody()} to
 * {@code SpawnedRefBodies.synthesize} with a
 * {@code SpawnedRefBodies.presenceIn} resolver, Batch BB W1)
 * or place a resolved moved body via {@link Appearance#toRef}
 * (its refId/pose/count, Batch BC); for an unresolved one,
 * resolve the ESM source record by
 * {@code sourceCellKey + refIndex + refContentFile} (the
 * {@code getPtr(refnum)} lookup, {@code cellstore.cpp:1102})
 * and place it at the ESM pose. If the target cell is not loaded/known, drop the
 * descriptor (upstream drops the tag likewise,
 * {@code cellstore.cpp:1110-1121}; note AW's source
 * suppression then diverges from upstream's
 * reappear-in-source fallback -- pre-existing AW behavior,
 * and self-moves are suppressed the same way today).
 * All rules are pure and fail-open: null/empty remainders
 * yield no appearances, byte-identical to today.
 */
public final class MovedRefBodies {

    private MovedRefBodies() {
    }

    /**
     * One moved ref's appearance in its target cell, keyed to
     * the source identity. {@code refId}/{@code takeKey} are
     * null and pose/count zero exactly when {@code bodyResolved}
     * is false (ESM resolution owed by the integrator);
     * {@code bodyDeleted} marks a resolved body upstream
     * deleted, which never appears. {@code selfMove} mirrors
     * the AW enumeration (upstream ignores such tags --
     * {@code cellstore.cpp:1123-1128} -- so the integrator
     * skips them). {@code spawnedBody}/{@code deletedBody}/
     * {@code movedBody} carry the matched retained record
     * (exactly one non-null iff {@code bodyResolved}) so a
     * resolved spawned body can go straight to
     * {@code SpawnedRefBodies.synthesize}; rot/scale mirror the
     * matched body (blank() defaults 0/1 when unresolved or
     * legacy).
     */
    public record Appearance(
            CellStateRemainders.MovedRef movedRef,
            boolean selfMove,
            boolean bodyResolved,
            boolean bodyDeleted,
            String refId,
            String takeKey,
            float posX, float posY, float posZ,
            float rotX, float rotY, float rotZ, float scale,
            int count,
            CellStateRemainders.SpawnedRef spawnedBody,
            CellStateRemainders.DeletedRef deletedBody,
            CellStateRemainders.MovedBody movedBody) {

        public String sourceCellKey() {
            return movedRef == null ? null : movedRef.sourceCellKey();
        }

        public String targetCellKey() {
            return movedRef == null ? null : movedRef.targetCellKey();
        }

        public int refIndex() {
            return movedRef == null ? 0 : movedRef.refIndex();
        }

        public int refContentFile() {
            return movedRef == null ? 0 : movedRef.refContentFile();
        }

        /**
         * True when this descriptor is expected to place a live
         * ref in the target: not a self-move and not a deleted
         * body. Unresolved descriptors read true -- upstream
         * rebuilds unchanged moved refs from the ESM placement
         * -- so the integrator still owes ESM resolution for
         * their refId/pose (see {@link #needsEsmResolution()}).
         */
        public boolean appearsLive() {
            return !selfMove && !bodyDeleted;
        }

        /** True when no retained body exists and the ESM source record must supply refId/pose. */
        public boolean needsEsmResolution() {
            return !bodyResolved;
        }

        /**
         * Builds the live {@link CellRef} for a resolved,
         * appearing body (spawned or retained moved body) when
         * {@code resolvable} accepts the lowercased refId -- the
         * {@code SpawnedRefBodies.synthesize} shape (start pose ==
         * live pose, rot/scale/count verbatim). Empty for
         * self-moves, deleted bodies, unresolved descriptors,
         * and unresolvable refIds (upstream drops those,
         * {@code cellstore.cpp:233-236} @ f4bec41).
         */
        public Optional<CellRef> toRef(Predicate<String> resolvable) {
            if (!appearsLive() || !bodyResolved || refId == null || refId.isEmpty()
                    || resolvable == null
                    || !resolvable.test(refId.toLowerCase(Locale.ROOT))) {
                return Optional.empty();
            }
            CellRef ref = new CellRef();
            ref.frmr = refIndex();
            ref.refId = refId;
            ref.pos[0] = posX;
            ref.pos[1] = posY;
            ref.pos[2] = posZ;
            ref.startPos[0] = posX;
            ref.startPos[1] = posY;
            ref.startPos[2] = posZ;
            ref.rot[0] = rotX;
            ref.rot[1] = rotY;
            ref.rot[2] = rotZ;
            ref.startRot[0] = rotX;
            ref.startRot[1] = rotY;
            ref.startRot[2] = rotZ;
            ref.scale = scale;
            ref.count = count;
            return Optional.of(ref);
        }
    }

    /**
     * Appearance descriptors for moved refs whose target is
     * {@code cellKey} ({@code I:name} / {@code E:x,y} form), in
     * stored order -- exactly the tags
     * {@link CellStateRemainderSection#movedInto} enumerates,
     * each enriched with its retained source body when one
     * exists. Null/empty inputs yield an empty list.
     */
    public static List<Appearance> forRefInCell(String cellKey,
                                                CellStateRemainders remainders) {
        List<CellStateRemainders.MovedRef> tags =
                CellStateRemainderSection.movedInto(remainders, cellKey);
        List<Appearance> result = new ArrayList<>(tags.size());
        for (CellStateRemainders.MovedRef tag : tags) {
            Appearance appearance = appearanceFor(tag, remainders);
            if (appearance != null) {
                result.add(appearance);
            }
        }
        return List.copyOf(result);
    }

    /** {@link #forRefInCell(String, CellStateRemainders)} in AW argument order. */
    public static List<Appearance> forRefInCell(CellStateRemainders remainders,
                                                String cellKey) {
        return forRefInCell(cellKey, remainders);
    }

    /**
     * The appearance descriptor for one moved tag: body-resolved
     * from a matching deleted/spawned/moved-body record in the
     * tag's source cell (deleted wins when several somehow match
     * -- the more suppressive reading, and the converter never
     * emits more than one per ref), otherwise keyed to the source
     * identity with refId/pose missing. Null tag reads null; null
     * remainders resolve no body.
     */
    public static Appearance appearanceFor(CellStateRemainders.MovedRef tag,
                                           CellStateRemainders remainders) {
        if (tag == null) {
            return null;
        }
        CellStateRemainders.DeletedRef deleted = deletedBodyFor(tag, remainders);
        if (deleted != null) {
            return new Appearance(tag, isSelfMove(tag), true, true,
                    deleted.refId(), deleted.takeKey(),
                    deleted.posX(), deleted.posY(), deleted.posZ(),
                    0f, 0f, 0f, 1f,
                    deleted.count(), null, deleted, null);
        }
        CellStateRemainders.SpawnedRef spawned = spawnedBodyFor(tag, remainders);
        if (spawned != null) {
            return new Appearance(tag, isSelfMove(tag), true, false,
                    spawned.refId(), spawned.takeKey(),
                    spawned.posX(), spawned.posY(), spawned.posZ(),
                    spawned.rotX(), spawned.rotY(), spawned.rotZ(), spawned.scale(),
                    spawned.count(), spawned, null, null);
        }
        CellStateRemainders.MovedBody moved = CellStateRemainderSection.movedBodyFor(
                remainders, tag.sourceCellKey(), tag.refIndex(), tag.refContentFile())
            .orElse(null);
        if (moved != null) {
            return new Appearance(tag, isSelfMove(tag), true, false,
                    moved.refId(), moved.takeKey(),
                    moved.posX(), moved.posY(), moved.posZ(),
                    moved.rotX(), moved.rotY(), moved.rotZ(), moved.scale(),
                    moved.count(), null, null, moved);
        }
        return new Appearance(tag, isSelfMove(tag), false, false,
                null, null, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 0, null, null, null);
    }

    /**
     * True when the tag moves a ref onto its own cell (upstream
     * ignores such tags, {@code cellstore.cpp:1123-1128}).
     * Null reads false; a null key normalizes to {@code ""},
     * the AW convention.
     */
    public static boolean isSelfMove(CellStateRemainders.MovedRef tag) {
        if (tag == null) {
            return false;
        }
        String source = tag.sourceCellKey() == null ? "" : tag.sourceCellKey();
        String target = tag.targetCellKey() == null ? "" : tag.targetCellKey();
        return source.equals(target);
    }

    // Retained source-cell bodies only: upstream writes a
    // changed moved body in the source CSTA (see class doc),
    // so a record keyed by the target cell never resolves a tag.
    private static CellStateRemainders.DeletedRef deletedBodyFor(
            CellStateRemainders.MovedRef tag, CellStateRemainders remainders) {
        if (remainders == null) {
            return null;
        }
        String source = tag.sourceCellKey() == null ? "" : tag.sourceCellKey();
        for (CellStateRemainders.DeletedRef ref : remainders.deletedRefs()) {
            if (ref != null && source.equals(ref.cellKey())
                    && ref.refIndex() == tag.refIndex()
                    && ref.refContentFile() == tag.refContentFile()) {
                return ref;
            }
        }
        return null;
    }

    private static CellStateRemainders.SpawnedRef spawnedBodyFor(
            CellStateRemainders.MovedRef tag, CellStateRemainders remainders) {
        if (remainders == null) {
            return null;
        }
        String source = tag.sourceCellKey() == null ? "" : tag.sourceCellKey();
        for (CellStateRemainders.SpawnedRef ref : remainders.spawnedRefs()) {
            if (ref != null && source.equals(ref.cellKey())
                    && ref.refIndex() == tag.refIndex()
                    && ref.refContentFile() == tag.refContentFile()) {
                return ref;
            }
        }
        return null;
    }
}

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
 * supply an {@link EsmResolver} at enumeration
 * ({@link #forRefInCell(String, CellStateRemainders, EsmResolver)})
 * or per descriptor ({@link Appearance#withEsmResolution}) --
 * it resolves the ESM source record by
 * {@code sourceCellKey + refIndex + refContentFile} (the
 * {@code getPtr(refnum)} lookup, {@code cellstore.cpp:1102
 * @ f4bec41}) and the descriptor then places at the ESM pose
 * via {@code toRef} like any resolved body. If the target cell is not loaded/known, drop the
 * descriptor (upstream drops the tag likewise,
 * {@code cellstore.cpp:1110-1121}; note AW's source
 * suppression then diverges from upstream's
 * reappear-in-source fallback -- pre-existing AW behavior,
 * and self-moves are suppressed the same way today).
 * All rules are pure and fail-open: null/empty remainders
 * yield no appearances, byte-identical to today.
 *
 * <p>Batch BF W2 (ESM resolution): no save-side source holds
 * the ESM placement -- {@code SaveSnapshot} /
 * {@code CellStateRemainders} carry tags and retained bodies
 * only, and the ESM cell/record maps are app-side
 * ({@code EsmFile}) -- so enrichment takes an {@link EsmResolver}
 * (the {@code HlocLocalsSink.ScriptIdResolver} pattern): the
 * integrator resolves {@code (sourceCellKey, refIndex,
 * refContentFile)} against the ESM source cell and supplies an
 * {@link EsmPlacement}. Only live unresolved descriptors
 * consult it; deleted/spawned/moved-body precedence is
 * unchanged, and a null/missing/throwing resolver leaves the
 * descriptor ESM-owed, byte-identical to the un-enriched form.
 * Exterior caveat unchanged: appended refs sit past tile-owned
 * ranges, so {@code refActiveMask} consumers
 * ({@code JvmMwApp.findTeleportDoor},
 * {@code AppWorld.resolveExplicit}) read them inactive until
 * the integrator handles tile parenting/activation there.
 *
 * <p>Batch BU (moved dead stamps): a changed moved ref saves
 * its {@code OBJE} body in the <em>source</em> {@code CSTA}
 * ({@code cellstore.cpp:146-175 @ f4bec41}), CreatureStats
 * tail included, and the converter captures its dead stamp
 * under that source cell + DATA-pose takeKey exactly like a
 * placed ref ({@code OmwSaveConverter} dead-stamp capture).
 * On read the source {@code OBJE} loads into the source
 * store ({@code cellstore.cpp:1050-1087}), then the
 * {@code MVRF} loop {@code moveTo}s the same live object to
 * the target store (:1089-1131, :498-535 @ f4bec41), so the
 * {@code AFLG} Dead bit + {@code DTIM} stamp
 * ({@code components/esm3/creaturestats.cpp:60-61,101-104}
 * load / :227-228,251-252 save @ f4bec41) travel with the
 * ref into the target's merged list (:576-583). The placed-ref
 * restore (Batch BS) keys stamps by the cell being loaded,
 * so it never matches a moved-in actor: its stamp lives
 * under the <em>source</em> cell. {@link Appearance#deadStamp}
 * closes that gap with the same {@code cellKey+takeKey}
 * lookup ({@link CellStateRemainderSection#deadStampFor})
 * keyed by {@code sourceCellKey + takeKey} instead --
 * {@code takeKey} here is the DATA-pose identity every
 * resolved appearance already carries (retained moved/spawned
 * bodies keep it verbatim; an ESM-resolved descriptor builds
 * it from the ESM start pose), which is also why a
 * {@code POS_}-overridden moved body still matches even
 * though its synthesized {@link CellRef#takeKey()} keys on
 * the effective pose. {@link #restoreDeadStamp} then mirrors
 * the BS branch logic exactly as a pure
 * {@link RestoredDeadState} for the consumer to write onto
 * its actor.
 *
 * <p>Integrator seam (actor write stays consumer-side --
 * {@code save} never sees render actors): next to the BS
 * {@code applySavedDeadStamps} call at cell load, for each
 * appended moved appearance consult
 * {@link Appearance#restoredDeadState}; when present, set
 * {@code actor.dead = true} iff {@code state.dead()} and
 * {@code actor.timeOfDeath = state.timeOfDeath()} when
 * non-null -- byte-identical to the BS apply body. Match the
 * actor by its placed ref's frmr/refId against the
 * appearance ({@code refIndex()} / {@code refId()}), never by
 * target-cell stamp lookup. No stamp row (unchanged move, no
 * {@code OBJE} ever written) restores nothing, exactly as
 * upstream rebuilds such a ref alive from the ESM placement.
 */
public final class MovedRefBodies {

    private MovedRefBodies() {
    }

    /**
     * The ESM source placement one unresolved descriptor needs:
     * the source record's refId and pose at its ESM (start) pose
     * -- {@code pos} fresh-load equals {@code startPos}
     * ({@code CellRef.java:24-28}), which is the identity a moved
     * ref keeps ({@code CellRef.takeKey()}, {@code CellRef.java:
     * 85-89}). {@code scale} clamps like the retained bodies
     * ({@code cellref.cpp:86 @ f4bec41}); {@code count} passes
     * through verbatim. The integrator builds this from the ESM
     * source cell's {@link CellRef} ({@code frmr == refIndex}).
     */
    public record EsmPlacement(String refId,
                               float posX, float posY, float posZ,
                               float rotX, float rotY, float rotZ, float scale,
                               int count) {

        public EsmPlacement {
            scale = CellStateRemainders.clampScale(scale);
        }
    }

    /**
     * Resolves one unresolved moved tag against the ESM source
     * records -- the {@code getPtr(refnum)} global lookup
     * ({@code cellstore.cpp:1102 @ f4bec41}) -- keyed by
     * {@code (sourceCellKey, refIndex, refContentFile)}. Save
     * side there is no ESM source (tags/bodies only), so the
     * integrator supplies this over its {@code EsmFile} cells:
     * load the source cell ({@code I:name} / {@code E:x,y}) and
     * return the placement of the ref with {@code frmr ==
     * refIndex} ({@link CellRef} carries no content file, so
     * app-side matching is source+frmr, the
     * {@code movedTargetForRef} convention; the content file
     * rides along for completeness). Empty (or a thrown
     * {@code RuntimeException}) when the ref no longer exists --
     * upstream drops the tag then ({@code cellstore.cpp:
     * 1102-1108 @ f4bec41}) -- and enrichment stays fail-open
     * per entry, leaving the descriptor ESM-owed.
     */
    @FunctionalInterface
    public interface EsmResolver {
        Optional<EsmPlacement> resolve(String sourceCellKey, int refIndex,
                                       int refContentFile);
    }

    /**
     * The dead state one matched {@link CellStateRemainders.DeadStamp}
     * restores onto its actor (Batch BU), mirroring the Batch BS
     * apply branches exactly: {@code dead} true only writes
     * {@code actor.dead = true} (it never clears an already-dead
     * actor); {@code timeOfDeath} non-null stamps
     * {@code actor.timeOfDeath}, null leaves the actor's stamp
     * untouched. A stamp with {@code DTIM} stamps its hour/day
     * even when not dead; a dead stamp without {@code DTIM}
     * stamps 0/0, the upstream load default
     * ({@code components/esm3/creaturestats.cpp:101-102
     * @ f4bec41}; upstream writes {@code DTIM} only for a
     * nonzero stamp, :251-252).
     */
    public record RestoredDeadState(boolean dead,
                                    CellRespawnState.Stamp timeOfDeath) {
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
     * (exactly one non-null for a retained-body resolution) so a
     * resolved spawned body can go straight to
     * {@code SpawnedRefBodies.synthesize}; rot/scale mirror the
     * matched body (blank() defaults 0/1 when unresolved or
     * legacy). An ESM-resolved descriptor ({@code esmResolved},
     * Batch BF W2) has {@code bodyResolved} true with all three
     * bodies null and its pose fields copied from the
     * {@link EsmPlacement}.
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
            CellStateRemainders.MovedBody movedBody,
            boolean esmResolved) {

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

        /** True when no retained body and no ESM resolution exists yet and the ESM source record must supply refId/pose. */
        public boolean needsEsmResolution() {
            return !bodyResolved;
        }

        /**
         * This descriptor enriched from the ESM source record
         * via {@code resolver} (Batch BF W2): a live unresolved
         * descriptor whose resolver hits becomes body-resolved
         * ({@code esmResolved}, pose/count verbatim, takeKey the
         * {@code CellRef.takeKey()} start-pose identity) and is
         * then {@code toRef}-ready like any resolved body.
         * Fail-open per entry: a null resolver, an already
         * resolved or non-appearing (self-move/deleted)
         * descriptor, a resolver miss/throw/null result, or a
         * placement with a null/blank refId returns this
         * descriptor unchanged -- byte-identical to the
         * un-enriched form, still ESM-owed. Already-resolved
         * descriptors never consult the resolver, so
         * deleted/spawned/moved-body precedence is unchanged.
         */
        public Appearance withEsmResolution(EsmResolver resolver) {
            if (resolver == null || movedRef == null || bodyResolved || !appearsLive()) {
                return this;
            }
            Optional<EsmPlacement> found;
            try {
                found = resolver.resolve(sourceCellKey(), refIndex(), refContentFile());
            } catch (RuntimeException unresolvable) {
                return this;
            }
            if (found == null || found.isEmpty()) {
                return this;
            }
            EsmPlacement placement = found.get();
            if (placement == null || placement.refId() == null || placement.refId().isBlank()) {
                return this;
            }
            String key = refIndex() + ":" + placement.refId() + ":"
                + placement.posX() + ":" + placement.posY() + ":" + placement.posZ();
            return new Appearance(movedRef, selfMove, true, false,
                    placement.refId(), key,
                    placement.posX(), placement.posY(), placement.posZ(),
                    placement.rotX(), placement.rotY(), placement.rotZ(),
                    placement.scale(), placement.count(),
                    null, null, null, true);
        }

        /**
         * Builds the live {@link CellRef} for a resolved,
         * appearing body (spawned, retained moved, or
         * ESM-resolved) when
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

        /**
         * The captured dead stamp for this moved ref (Batch BU):
         * the {@link CellStateRemainderSection#deadStampFor}
         * {@code cellKey+takeKey} lookup keyed by the
         * <em>source</em> cell -- where the changed ref's
         * {@code OBJE} body and its CreatureStats tail saved
         * ({@code cellstore.cpp:146-175 @ f4bec41}) -- instead of
         * the target cell the placed-ref restore (Batch BS)
         * keys by. {@code takeKey} is this descriptor's
         * DATA-pose identity (retained bodies verbatim;
         * ESM-resolved from the ESM start pose), so a
         * {@code POS_}-overridden body still matches its stamp
         * although the synthesized ref's effective-pose key
         * differs. Fail-open: empty for a self-move or deleted
         * body ({@code !appearsLive()}), an unresolved
         * descriptor (no takeKey yet -- consult after
         * {@link #withEsmResolution}), null remainders, a null
         * tag, or no matching row (an unchanged move wrote no
         * body and captured no stamp, and restores nothing).
         * A row recorded under the target cell never matches.
         */
        public Optional<CellStateRemainders.DeadStamp> deadStamp(
                CellStateRemainders remainders) {
            if (movedRef == null || !appearsLive() || takeKey == null) {
                return Optional.empty();
            }
            return CellStateRemainderSection.deadStampFor(
                    remainders, sourceCellKey(), takeKey);
        }

        /**
         * The dead state this moved ref restores onto its actor
         * (Batch BU): {@link #deadStamp} mapped through
         * {@link MovedRefBodies#restoreDeadStamp} -- present
         * exactly when a stamp row matched, dead or not, as in
         * the BS apply. Empty reads fail-open: the actor stays
         * byte-identical to today.
         */
        public Optional<RestoredDeadState> restoredDeadState(
                CellStateRemainders remainders) {
            return deadStamp(remainders).flatMap(MovedRefBodies::restoreDeadStamp);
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
     * {@link #forRefInCell(String, CellStateRemainders)} with
     * each still-unresolved live descriptor enriched via
     * {@code resolver} ({@link Appearance#withEsmResolution},
     * Batch BF W2), in stored order. A null resolver reads
     * exactly as the two-arg form (byte-identical); a resolver
     * missing/throwing on one entry leaves only that entry
     * ESM-owed. Null/empty inputs yield an empty list and the
     * resolver is never consulted.
     */
    public static List<Appearance> forRefInCell(String cellKey,
                                                CellStateRemainders remainders,
                                                EsmResolver resolver) {
        List<Appearance> base = forRefInCell(cellKey, remainders);
        if (resolver == null || base.isEmpty()) {
            return base;
        }
        List<Appearance> result = new ArrayList<>(base.size());
        for (Appearance appearance : base) {
            result.add(appearance.withEsmResolution(resolver));
        }
        return List.copyOf(result);
    }

    /** {@link #forRefInCell(String, CellStateRemainders, EsmResolver)} in AW argument order. */
    public static List<Appearance> forRefInCell(CellStateRemainders remainders,
                                                String cellKey,
                                                EsmResolver resolver) {
        return forRefInCell(cellKey, remainders, resolver);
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
                    deleted.count(), null, deleted, null, false);
        }
        CellStateRemainders.SpawnedRef spawned = spawnedBodyFor(tag, remainders);
        if (spawned != null) {
            return new Appearance(tag, isSelfMove(tag), true, false,
                    spawned.refId(), spawned.takeKey(),
                    spawned.posX(), spawned.posY(), spawned.posZ(),
                    spawned.rotX(), spawned.rotY(), spawned.rotZ(), spawned.scale(),
                    spawned.count(), spawned, null, null, false);
        }
        CellStateRemainders.MovedBody moved = CellStateRemainderSection.movedBodyFor(
                remainders, tag.sourceCellKey(), tag.refIndex(), tag.refContentFile())
            .orElse(null);
        if (moved != null) {
            return new Appearance(tag, isSelfMove(tag), true, false,
                    moved.refId(), moved.takeKey(),
                    moved.posX(), moved.posY(), moved.posZ(),
                    moved.rotX(), moved.rotY(), moved.rotZ(), moved.scale(),
                    moved.count(), null, null, moved, false);
        }
        return new Appearance(tag, isSelfMove(tag), false, false,
                null, null, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 0, null, null, null, false);
    }

    /**
     * {@link #appearanceFor(CellStateRemainders.MovedRef,
     * CellStateRemainders)} enriched via {@code resolver} when
     * the retained-body form is still live-unresolved (Batch
     * BF W2). Null tag reads null; a null resolver reads
     * exactly as the two-arg form.
     */
    public static Appearance appearanceFor(CellStateRemainders.MovedRef tag,
                                           CellStateRemainders remainders,
                                           EsmResolver resolver) {
        Appearance base = appearanceFor(tag, remainders);
        return base == null ? null : base.withEsmResolution(resolver);
    }

    /**
     * {@link Appearance#deadStamp} as a static (Batch BU): the
     * source-cell dead stamp for one appearance, empty on a
     * null appearance/remainders or any fail-open case there.
     */
    public static Optional<CellStateRemainders.DeadStamp> deadStampFor(
            Appearance appearance, CellStateRemainders remainders) {
        return appearance == null ? Optional.empty()
                : appearance.deadStamp(remainders);
    }

    /**
     * {@link Appearance#restoredDeadState} as a static
     * (Batch BU): empty on a null appearance/remainders or any
     * fail-open case there.
     */
    public static Optional<RestoredDeadState> restoredDeadStateFor(
            Appearance appearance, CellStateRemainders remainders) {
        return appearance == null ? Optional.empty()
                : appearance.restoredDeadState(remainders);
    }

    /**
     * One dead stamp as the state it restores (Batch BU),
     * mirroring the Batch BS apply branches exactly: dead
     * stamps set the dead flag; a {@code DTIM}-carrying stamp
     * supplies its hour/day even when alive; a dead stamp
     * without {@code DTIM} supplies 0/0 (upstream writes
     * {@code DTIM} only when nonzero,
     * {@code components/esm3/creaturestats.cpp:251-252
     * @ f4bec41}, and load defaults 0/0, :101-102); an alive
     * stamp without {@code DTIM} supplies no time. Empty only
     * for a null stamp.
     */
    public static Optional<RestoredDeadState> restoreDeadStamp(
            CellStateRemainders.DeadStamp stamp) {
        if (stamp == null) {
            return Optional.empty();
        }
        CellRespawnState.Stamp timeOfDeath;
        if (stamp.hasTimeOfDeath()) {
            timeOfDeath = new CellRespawnState.Stamp(
                    stamp.timeOfDeathHour(), stamp.timeOfDeathDay());
        } else if (stamp.dead()) {
            timeOfDeath = new CellRespawnState.Stamp(0f, 0);
        } else {
            timeOfDeath = null;
        }
        return Optional.of(new RestoredDeadState(stamp.dead(), timeOfDeath));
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

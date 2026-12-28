package io.github.jvmmw.save;

import io.github.jvmmw.esm.CellRef;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Batch BB W1: pure synthesis rules turning a persisted spawned-ref
 * tag ({@link CellStateRemainders.SpawnedRef}, Batch AV) into a live
 * {@link CellRef} scene body. No live wiring in this slice; the
 * integrator seam is named below, so absent/gated-off synthesis is
 * byte-identical to today.
 *
 * <p>What upstream actually stores (@ f4bec41): a spawned ref is a
 * full {@code ObjectState} {@code OBJE} record, not a bare tag.
 * {@code CellRef::save} writes {@code NAME}, {@code XSCL} only when
 * scale differs from 1 (clamped 0.5-2.0, {@code cellref.cpp:196-199})
 * and the full {@code DATA} {@code Position} (pos+rot) when not in
 * inventory ({@code cellref.cpp:247-248}); {@code ObjectState::load}
 * then lets an optional {@code POS_} composite override that pose
 * ({@code objectstate.cpp:40-41}, written only when it differs,
 * {@code objectstate.cpp:68-71}). On load, a ref whose {@code FormId}
 * has no content file ({@code mContentFile == -1},
 * {@code formid.hpp:16-18}) skips the overwrite-existing branch
 * ({@code cellstore.cpp:269-306}) and becomes a <em>new</em>
 * reference ({@code cellstore.cpp:309-315}), provided its record
 * resolves in the typed store -- otherwise it is dropped
 * ({@code cellstore.cpp:233-236}; same drop in
 * {@code CellRefList::load}, {@code cellstore.cpp:409-427}).
 *
 * <p>What the Java tag kept (Batch BC widening): the converter now
 * captures all six {@code DATA} floats, the {@code XSCL} scale
 * (clamped 0.5-2.0 at capture, {@code cellref.cpp:86}) and the
 * {@code POS_} override pose when present
 * ({@code objectstate.cpp:40-41}); the v19 tail persists rot/scale
 * beside the v18 row. Synthesis copies the effective pose and
 * scale verbatim. Tags read from pre-v19 saves (or built with the
 * legacy constructor) carry the upstream {@code blank()} defaults
 * -- rotation 0 ({@code cellref.cpp:277-278}) and scale 1
 * ({@code cellref.cpp:255}) -- never invented values. The tag
 * {@code takeKey} stays the {@code DATA}-pose identity, so with a
 * {@code POS_} override the synthesized start-pose key differs
 * from it (live pose wins, as upstream {@code mPosition} does).
 *
 * <p>Placement needs (read-only evidence): {@code CellSceneBuilder}
 * iterates {@code LoadedCell.refs} ({@code CellSceneBuilder.java:
 * 757-782}) and {@code place()} gates on {@code deleted},
 * non-empty {@code refId}, {@code enabled}
 * ({@code CellSceneBuilder.java:4331-4348}, cf. {@code shouldPlace}
 * at {@code :3139-3142}), then poses from {@code pos}/{@code rot}/
 * {@code scale} ({@code :4411}). {@link CellRef} lives in
 * {@code io.github.jvmmw.esm} with plain fields and no render deps
 * ({@code CellRef.java:12-51}), so it is constructible save-side;
 * {@code CellRef} carries no content file (cf.
 * {@code CellStateRemainderSection} class doc), hence the preserved
 * index rides on {@link Synthesized}. Both live and start poses are
 * set: {@code takeKey()} keys on {@code startPos}
 * ({@code CellRef.java:85-89}) and fresh-load refs have
 * {@code start == pos} ({@code CellRef.java:24-28}), matching the
 * converter's {@code frmr:refId:pos} tag key
 * ({@code OmwSaveConverter.java:1158-1159}).
 *
 * <p>Fail-open: a null tag, null/empty {@code refId}, a content file
 * other than -1 (not a spawned ref by construction), a null
 * resolver, or an unresolvable {@code refId} skips that one ref and
 * counts it; null/absent input synthesizes nothing. Inputs are
 * never mutated.
 *
 * <p>Integrator seam: next to the AW suppression seeding in
 * {@code JvmMwApp} snapshot apply -- the {@code cstaKey} block
 * calling {@code CellStateRemainderSection.applySuppression} /
 * {@code applyMovedSuppression} on {@code loadedCell.refs}
 * ({@code JvmMwApp.java:5974-5981}; the cell-load analogue is
 * {@code applyPlacedDisabledByCell}, {@code JvmMwApp.java:5617-5637})
 * -- append each {@code Synthesized.ref()} to {@code loadedCell.refs}
 * before placement, resolving presence with {@link #presenceIn}
 * over the cell's {@code objects}/{@code npcs}/{@code creatures}/
 * {@code levc} maps (shared file maps, {@code EsmFile.java:480-503};
 * lookups lowercase the id, {@code CellSceneBuilder.java:4339,4350,
 * 4369,4397}). No {@code actorIds} bookkeeping is needed: that set is
 * file-global over NPC/CREA records ({@code EsmFile.java:503,
 * 1637-1640,2418-2421}), so a spawned actor id is already present
 * when its record resolves. Exterior caveat for the integrator:
 * appended refs sit past the tile-owned index ranges
 * ({@code EsmFile.java:3755-3770} {@code refActiveMask};
 * {@code CellSceneBuilder.java:709,757-765} tile parenting), so
 * exterior tile parenting/activation must be checked there.
 * {@code levc} ids resolve through the four-map {@link #presenceIn}
 * overload: upstream resolves a spawned {@code CreatureLevList} in
 * its typed store ({@code cellstore.cpp:233-236} @ f4bec41) and the
 * scene builder places {@code LEVC} refs ({@code placeLevc}), so a
 * spawned leveled-creature ref is placeable. {@code levi} ids still
 * do not resolve: {@code place()} has no item-levlist branch, so a
 * spawned {@code LEVI} ref would only ever skip as unknown.
 */
public final class SpawnedRefBodies {

    private SpawnedRefBodies() {
    }

    /** One synthesized body plus its preserved tag content-file index. */
    public record Synthesized(CellRef ref, int refContentFile) {
    }

    /**
     * Synthesis outcome for a batch: the bodies in tag order and how
     * many candidate tags were skipped (unresolvable or malformed).
     * Absent input reads as empty refs with zero skipped.
     */
    public record Synthesis(List<Synthesized> refs, int skipped) {

        public Synthesis {
            refs = refs == null ? List.of() : List.copyOf(refs);
        }
    }

    /**
     * Presence resolver over the ESM record maps the scene builder
     * consults for placement. The predicate receives the
     * {@code Locale.ROOT}-lowercased refId, matching the map keys
     * and the {@code place()} lookups. Null maps read as absent.
     * {@code levc} ids do not resolve here; see the four-map
     * overload.
     */
    public static Predicate<String> presenceIn(Map<String, ?> objects,
                                               Map<String, ?> npcs,
                                               Map<String, ?> creatures) {
        return presenceIn(objects, npcs, creatures, null);
    }

    /**
     * {@link #presenceIn(Map, Map, Map)} plus the {@code levc} map:
     * upstream resolves a spawned {@code CreatureLevList} in its
     * typed store ({@code cellstore.cpp:233-236} @ f4bec41) and
     * {@code place()} routes {@code LEVC} refs to {@code placeLevc},
     * so a spawned leveled-creature ref whose id only lives in
     * {@code levc} synthesizes instead of skipping. A null
     * {@code levc} map reads exactly as the three-map form.
     */
    public static Predicate<String> presenceIn(Map<String, ?> objects,
                                               Map<String, ?> npcs,
                                               Map<String, ?> creatures,
                                               Map<String, ?> levc) {
        return key -> key != null
            && ((objects != null && objects.containsKey(key))
                || (npcs != null && npcs.containsKey(key))
                || (creatures != null && creatures.containsKey(key))
                || (levc != null && levc.containsKey(key)));
    }

    /**
     * Synthesizes one spawned tag when its record resolves; empty
     * when the tag is null/malformed, is not a spawned ref
     * (content file other than -1, {@code formid.hpp:16-18
     * @ f4bec41}), has no resolver, or the resolver rejects the
     * lowercased refId (upstream drops unresolved refs,
     * {@code cellstore.cpp:233-236 @ f4bec41}).
     */
    public static Optional<Synthesized> synthesize(CellStateRemainders.SpawnedRef spawned,
                                                   Predicate<String> resolvable) {
        if (spawned == null || resolvable == null
                || spawned.refContentFile() != -1
                || spawned.refId() == null || spawned.refId().isEmpty()) {
            return Optional.empty();
        }
        if (!resolvable.test(spawned.refId().toLowerCase(Locale.ROOT))) {
            return Optional.empty();
        }
        CellRef ref = new CellRef();
        ref.frmr = spawned.refIndex();
        ref.refId = spawned.refId();
        ref.pos[0] = spawned.posX();
        ref.pos[1] = spawned.posY();
        ref.pos[2] = spawned.posZ();
        ref.startPos[0] = spawned.posX();
        ref.startPos[1] = spawned.posY();
        ref.startPos[2] = spawned.posZ();
        ref.rot[0] = spawned.rotX();
        ref.rot[1] = spawned.rotY();
        ref.rot[2] = spawned.rotZ();
        ref.startRot[0] = spawned.rotX();
        ref.startRot[1] = spawned.rotY();
        ref.startRot[2] = spawned.rotZ();
        // Real stored scale (clamped on the tag); legacy tags read
        // the blank() default 1 (cellref.cpp:255 @ f4bec41).
        // deleted=false and enabled=true are the CellRef fresh-load
        // defaults (CellRef.java:16-18); count passes through verbatim.
        ref.scale = spawned.scale();
        ref.count = spawned.count();
        return Optional.of(new Synthesized(ref, spawned.refContentFile()));
    }

    /**
     * Synthesizes a batch in tag order, counting every candidate
     * that did not synthesize. A null list is empty with zero
     * skipped; null entries count as skipped.
     */
    public static Synthesis synthesizeAll(List<CellStateRemainders.SpawnedRef> spawnedRefs,
                                          Predicate<String> resolvable) {
        if (spawnedRefs == null || spawnedRefs.isEmpty()) {
            return new Synthesis(List.of(), 0);
        }
        List<Synthesized> refs = new ArrayList<>();
        int skipped = 0;
        for (CellStateRemainders.SpawnedRef spawned : spawnedRefs) {
            Optional<Synthesized> body = synthesize(spawned, resolvable);
            if (body.isPresent()) {
                refs.add(body.get());
            } else {
                skipped++;
            }
        }
        return new Synthesis(refs, skipped);
    }

    /**
     * {@link #synthesizeAll} over one cell's tags via
     * {@link CellStateRemainderSection#spawnedFor}; null remainders
     * synthesize nothing.
     */
    public static Synthesis synthesizeForCell(CellStateRemainders remainders, String cellKey,
                                              Predicate<String> resolvable) {
        return synthesizeAll(CellStateRemainderSection.spawnedFor(remainders, cellKey), resolvable);
    }
}

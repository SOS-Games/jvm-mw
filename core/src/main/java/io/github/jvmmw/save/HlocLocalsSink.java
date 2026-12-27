package io.github.jvmmw.save;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Batch AX W1: pure sink mapping parsed OpenMW {@code CSTA}
 * {@code HLOC} locals ({@link CellRefScriptLocals}, Batch AW) into
 * {@link ScriptStateSection.ScriptLocals} rows for
 * {@link SaveSnapshot.Builder#scriptLocals(List)}.
 *
 * <p>Upstream never stores a script id in the save: at load it
 * resolves the script from the ref's own class
 * ({@code livecellref.cpp:71-83 @ f4bec41}: {@code mClass->getScript}
 * then the ESM script record; an empty id skips the locals) and
 * matches saved names against that script's declarations. The save
 * package has no ESM ref-to-script map today, and the app resolver
 * ({@code AppWorld.scriptOf(CellRef)}, ref-attached {@code SCRI}
 * else the loaded cell's record script) needs a live
 * {@code CellRef} plus its {@code LoadedCell}, so the integrator
 * supplies a {@link ScriptIdResolver} keyed on the holder
 * {@link CellRefScriptLocals.Entry} (refId / refIndex /
 * refContentFile / cellKey / takeKey).
 *
 * <p>Mapping is fail-open and order-preserving: holder order is
 * kept verbatim (the converter already sorts by cellKey+takeKey),
 * variable rows pass through unchanged, entries whose takeKey is
 * in the deleted set are dropped, and entries the resolver cannot
 * resolve (null/blank id, or a resolver {@code RuntimeException})
 * are skipped. A null holder, a null resolver, or an empty holder
 * all yield an empty list, so an unwired integrator seam leaves
 * the snapshot byte-identical to today (the converter never sets
 * {@code scriptLocals} itself).
 *
 * <p>Integrator seam (exact, {@code JvmMwApp} at the pin this was
 * written against): in {@code create()} right after
 * {@code pendingOmwRefScriptLocals = converted.refScriptLocals()}
 * ({@code JvmMwApp.java:1487}), beside the
 * {@code pendingOmwSnapshot.withCellRemainders(...)} fold-in at
 * {@code JvmMwApp.java:1488-1491}, map and merge into the pending
 * snapshot, e.g.
 * <pre>{@code
 * var mapped = HlocLocalsSink.map(pendingOmwRefScriptLocals,
 *     entry -> resolveScriptId(entry), // ESM record/placed SCRI
 *     HlocLocalsSink.deletedTakeKeys(pendingOmwCstaRemainders));
 * }</pre>
 * merging {@code mapped} after any rows already on
 * {@code pendingOmwSnapshot.scriptLocals()} (empty from the
 * converter today; there is no {@code withScriptLocals} on
 * {@code SaveSnapshot} yet, the {@code withCellRemainders}
 * precedent at {@code SaveSnapshot.java:211-224} is the shape to
 * mirror). On apply, {@code applyScriptState}
 * ({@code JvmMwApp.java:17042-17054}) restores these rows via
 * {@code restoreRefLocals} and {@code collectScriptLocals()}
 * ({@code JvmMwApp.java:17008-17018}, wired at
 * {@code JvmMwApp.java:5422}) re-emits live state, so HLOC rows
 * ride the native v10 tail from then on. Key-form caution: the
 * mapper emits the entry takeKey verbatim (bare
 * {@code frmr:refId:pos}), while the per-frame runtime caches
 * cell-qualified {@code cellKey#takeKey} keys
 * ({@code MwScriptHost.java:287-293} via
 * {@code runAttachedScript(ref, mwCellKey())}); the integrator
 * must qualify keys ({@code entry.cellKey() + "#" + takeKey}) if
 * it feeds rows straight to {@code restoreRefLocals}, or the
 * restored bare-key entries will miss on the qualified lookup.
 * The deleted set comes from the same conversion's
 * {@link CellStateRemainders#deletedRefs()} via
 * {@link #deletedTakeKeys(CellStateRemainders)}.
 */
public final class HlocLocalsSink {

    private HlocLocalsSink() {
    }

    /**
     * Resolves the ESM script id for one HLOC entry, mirroring
     * upstream {@code Class::getScript} at load
     * ({@code livecellref.cpp:71-83 @ f4bec41}). Return null or
     * blank when the ref has no script (or it no longer resolves);
     * the entry is then skipped fail-open.
     */
    @FunctionalInterface
    public interface ScriptIdResolver {
        String scriptIdFor(CellRefScriptLocals.Entry entry);
    }

    /** Maps with no deleted-ref drop. */
    public static List<ScriptStateSection.ScriptLocals> map(
            CellRefScriptLocals holder, ScriptIdResolver resolver) {
        return map(holder, resolver, (Set<String>) null);
    }

    /** Maps dropping entries whose takeKey is in {@code deletedTakeKeys} (null: no drop). */
    public static List<ScriptStateSection.ScriptLocals> map(
            CellRefScriptLocals holder, ScriptIdResolver resolver,
            Set<String> deletedTakeKeys) {
        if (holder == null || resolver == null || holder.entries().isEmpty()) {
            return List.of();
        }
        Set<String> deleted = deletedTakeKeys == null ? Set.of() : deletedTakeKeys;
        List<ScriptStateSection.ScriptLocals> out =
            new ArrayList<>(holder.entries().size());
        for (CellRefScriptLocals.Entry entry : holder.entries()) {
            if (entry == null) {
                continue;
            }
            String takeKey = entry.takeKey() == null ? "" : entry.takeKey();
            if (deleted.contains(takeKey)) {
                continue;
            }
            String scriptId;
            try {
                scriptId = resolver.scriptIdFor(entry);
            } catch (RuntimeException unresolvable) {
                continue;
            }
            if (scriptId == null || scriptId.isBlank()) {
                continue;
            }
            out.add(new ScriptStateSection.ScriptLocals(
                takeKey, scriptId, entry.variables()));
        }
        return List.copyOf(out);
    }

    /** Maps dropping refs classified deleted in {@code remainders} (null: no drop). */
    public static List<ScriptStateSection.ScriptLocals> map(
            CellRefScriptLocals holder, ScriptIdResolver resolver,
            CellStateRemainders remainders) {
        return map(holder, resolver, deletedTakeKeys(remainders));
    }

    /** TakeKeys of {@code remainders.deletedRefs()} (null/empty remainders: empty set). */
    public static Set<String> deletedTakeKeys(CellStateRemainders remainders) {
        if (remainders == null || remainders.deletedRefs().isEmpty()) {
            return Set.of();
        }
        Set<String> out = new HashSet<>();
        for (CellStateRemainders.DeletedRef deleted : remainders.deletedRefs()) {
            if (deleted != null && deleted.takeKey() != null) {
                out.add(deleted.takeKey());
            }
        }
        return Collections.unmodifiableSet(out);
    }
}

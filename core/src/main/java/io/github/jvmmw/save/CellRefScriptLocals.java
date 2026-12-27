package io.github.jvmmw.save;

import java.util.List;

/**
 * Parsed per-ref script locals of OpenMW {@code CSTA} {@code OBJE}
 * refs: the {@code HLOC} flag plus its {@code LOCA} rows
 * ({@code objectstate.cpp:22-26,57-61} +
 * {@code locals.cpp:9-30 @ f4bec41}). Values are kept verbatim
 * ({@code LOCA} plain-string name + one Format_Local value sub,
 * {@code INTV} int32 / {@code FLTV} float / {@code STTV} int16;
 * {@code variant.cpp:132-151 @ f4bec41}) as
 * {@link ScriptStateSection.SavedVar} rows (type 0 short, 1 int,
 * 2 float), the same shape the {@code GSCR} conversion lands in
 * {@link SaveSnapshot#globalScripts()}; malformed rows are dropped
 * by the converter and never appear here.
 *
 * <p>There is deliberately no script id: upstream never writes one
 * into the save. At load it resolves the script from the ref's own
 * class ({@code livecellref.cpp:71-83 @ f4bec41}) and matches the
 * saved names against that script's declarations
 * ({@code mwscript/locals.cpp:183-249}). This converter has no ESM
 * ref-to-script map, so {@code scriptId} is for the integrator to
 * resolve from the ESM ref named by {@link Entry#refId()}.
 *
 * <p>Integrator seam (exact): read
 * {@code OmwSaveConverter.Result.refScriptLocals()}, map each
 * {@link Entry} to
 * {@code new ScriptStateSection.ScriptLocals(entry.takeKey(),
 * resolvedScriptId, entry.variables())} and hand the list to
 * {@code SaveSnapshot.Builder.scriptLocals(...)} (the W1-owned
 * sink), mirroring how the app already stashes
 * {@code Result.cellRemainders()} in its pending field. Entries
 * exist for every well-formed {@code CSTA} ref that carried an
 * {@code HLOC} block, including refs classified deleted/spawned in
 * {@link CellStateRemainders}; drop those via the remainder
 * takeKeys if unwanted. {@code PLAY}-self and inventory-item
 * {@code HLOC} blocks are not captured here (their refs have no
 * cellKey); they keep the pre-existing skip.
 */
public record CellRefScriptLocals(List<Entry> entries) {

    public CellRefScriptLocals {
        entries = entries == null ? List.of() : List.copyOf(entries);
    }

    public static CellRefScriptLocals empty() {
        return new CellRefScriptLocals(List.of());
    }

    /**
     * One ref's {@code HLOC} block. {@code cellKey} is the
     * {@code I:name} / {@code E:x,y} form of the other sinks and
     * {@code takeKey} is the {@code frmr:refId:pos} form
     * {@link ScriptStateSection.ScriptLocals} keys by, both taken
     * at the same points as {@link CellStateRemainders}. An entry
     * with empty {@code variables} means the block was present but
     * held no (surviving) {@code LOCA} rows.
     */
    public record Entry(String cellKey, String takeKey, int refIndex,
                        int refContentFile, String refId,
                        List<ScriptStateSection.SavedVar> variables) {

        public Entry {
            variables = variables == null ? List.of() : List.copyOf(variables);
        }
    }
}

package io.github.jvmmw.lua;

import io.github.jvmmw.esm.ItemRefNum;
import io.github.jvmmw.save.CellRefScriptLocals;
import io.github.jvmmw.save.CellStateRemainders;
import io.github.jvmmw.save.RefLuaScriptsDecoder;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@link LuaGameHost.DestResolver} over the decoded per-ref Lua
 * holder: maps a saved local event's destination RefNum
 * ({@code index}, {@code contentFile}) to the pipe object key
 * ({@code cellKey + "|" + takeKey}, {@code "player"} for the
 * player-self entry) that {@code LuaGameHost} queues local events
 * under. This is the Batch BI W2 resolver the integrator passes at
 * the {@code restoreDecoded} call site; before it, addressed events
 * were skipped fail-open by a null-returning resolver.
 *
 * <p><b>Registry (premise correction).</b> The brief asked for a map
 * over loaded-cell refs or an app-world resolution. Neither exists
 * honestly: {@code CellRef} carries only the FRMR index
 * ({@code CellRef.java:13}), {@code LoadedCell} carries no
 * content-file index, and {@code LuaHandleRegistry} binds only the
 * current cell keyed by stable {@code cellKey|takeKey} strings
 * ({@code LuaHandleRegistry.java:68-73}) with no RefNum index at
 * all. The one real RefNum-to-object-key registry at load time is
 * the decoded holder: every {@code RefLuaScriptsDecoder.DecodedRef}
 * carries the wide-FRMR {@code (refIndex, refContentFile)} verbatim
 * from the save ({@code OmwSaveConverter.java:1148-1149} CSTA,
 * {@code :1765-1771} player-self, {@code :1818-1822} inventory)
 * beside its pipe {@code objectKey()}
 * ({@code RefLuaScriptsDecoder.java:90-122}). Upstream resolves
 * the destination {@code RefNum} to a live pointer at delivery
 * ({@code luaevents.cpp:45 @ f4bec41}, {@code getPtr(e.mDest)});
 * this port queues by object key at restore
 * ({@code LuaGameHost.java:968-975}), so the holder map is the
 * equivalent lookup.
 *
 * <p><b>Refs without saved Lua state (Batch W3).</b> {@code load}
 * queues every set destination unconditionally
 * ({@code luaevents.cpp:89-94 @ f4bec41}); the drop happens at
 * delivery, where {@code getPtr(e.mDest)} is null or the live
 * object's {@code getLuaScripts()} is null
 * ({@code luaevents.cpp:45-51 @ f4bec41},
 * {@code worldmodel.hpp:70 @ f4bec41} registry by RefNum).
 * {@code getLuaScripts()} becomes non-null independently of any
 * saved {@code LUAS} block: autostart configuration creates the
 * container when the object enters the scene
 * ({@code luamanagerimp.cpp:633-642 @ f4bec41}), a custom script
 * creates it on demand ({@code :681-687}), and non-empty saved
 * data creates it on load ({@code :781-795}; empty saved data
 * explicitly clears it, {@code :783-787}). So upstream delivers a
 * stateless ref's event whenever runtime scripts are attached by
 * delivery, and drops it (logged) only when none are. The decoded
 * holder alone cannot express that (Batch BI left it skipped);
 * the W3 fallback factories below add fallback rows built from
 * identity the converter already retains for refs with no saved
 * Lua scripts: spawned refs and moved bodies
 * ({@code CellStateRemainders}, save-verbatim wide FRMR plus
 * cell/take keys) and {@code HLOC} entries
 * ({@code CellRefScriptLocals}). Deleted refs are deliberately
 * excluded: delivery requires a live registry pointer, and a
 * deleted ref has none. With a fallback row the host queues the
 * event and its drain drops it if no scripts are attached by
 * then ({@code LuaGameHost.java:1522-1529}), the same
 * delivery-time rule upstream applies. Unchanged ESM refs appear
 * in none of these holders, so Slice W1 adds the live index
 * fallback below. Fail-open is preserved either way.</p>
 *
 * <p><b>Live RefNum index (Slice W1).</b>
 * {@link #fromDecodedRefsWithLiveIndex} merges a live
 * {@code RefNum -> objectKey} index (built by
 * {@code LuaHandleRegistry.indexLoadedCell} /
 * {@code indexRefNum} / {@code refNumIndex()}, the analogue of
 * upstream's {@code PtrRegistry} behind {@code getPtr}) under the
 * decoded and fallback rows: decoded wins, then save-verbatim
 * fallback rows, then live rows, first-wins within each tier.
 * Live rows are keyed in current load order already, so the
 * save-to-current map factory translates decoded and fallback
 * rows only and carries live keys verbatim; with no map, every
 * tier is verbatim and the caller owes matching orders exactly as
 * the class doc above states.</p>
 *
 * <p><b>Content-file order.</b> Both sides must be in the same
 * order. As currently wired, {@code pendingOmwLuaDecoded} is never
 * passed through {@code LuaRefNumRemap.remapDecoded} (only the
 * merged global/local state is remapped), so event destinations
 * stay in save order — exactly like the holder refs — and the
 * no-map factory applies. The map factory is for the upstream
 * order instead: the integrator first remaps the decoded result
 * ({@code LuaRefNumRemap.remapDecoded}, the twin of the load-time
 * remap at {@code luaevents.cpp:79,91-93 @ f4bec41}) and builds
 * the resolver with the same save-to-current index map
 * ({@code GscrRemapRules.buildIndexMap}), which translates the
 * registry side to current order at build time. Mixing orders
 * (remapped events against an unmapped resolver, or the reverse)
 * resolves nothing — pinned by test. Translation mirrors upstream
 * exactly: only refs with a content file ({@code mContentFile >= 0},
 * {@code formid.hpp:18 @ f4bec41}) are looked up, a hit rewrites,
 * a miss keeps the saved value verbatim
 * ({@code luaevents.cpp:91-93 @ f4bec41}); generated refs
 * (negative content file) are never translated.</p>
 *
 * <p>Unknown refs, the unset global marker {@code (0, -1)}
 * ({@code formid.hpp:19 @ f4bec41}; the host routes those to the
 * global queue before the resolver is consulted), and absent
 * input all resolve to null, which the host counts as skipped —
 * byte-identical fail-open behaviour to passing no resolver.
 * Duplicate holder entries for one RefNum keep the first
 * (holder order). Immutable after construction.</p>
 */
public final class LuaDestResolver implements LuaGameHost.DestResolver {

    private final Map<ItemRefNum, String> objectKeyByDest;

    private LuaDestResolver(Map<ItemRefNum, String> objectKeyByDest) {
        this.objectKeyByDest = objectKeyByDest;
    }

    /**
     * Resolver over {@code refs} keyed verbatim: incoming
     * destinations must be in the same content-file order as the
     * holder (save order, as currently wired). Null or empty input
     * builds a resolver that resolves nothing.
     */
    public static LuaDestResolver fromDecodedRefs(
            Collection<RefLuaScriptsDecoder.DecodedRef> refs) {
        return fromDecodedRefs(refs, null);
    }

    /**
     * Same, with registry content files translated through
     * {@code saveToCurrentContentFile} (save index to current
     * index) at build time: incoming destinations must already be
     * in current order (see class doc). A null map is the identity;
     * a miss keeps the saved content file verbatim and negative
     * (generated) content files pass through untouched.
     */
    public static LuaDestResolver fromDecodedRefs(
            Collection<RefLuaScriptsDecoder.DecodedRef> refs,
            Map<Integer, Integer> saveToCurrentContentFile) {
        Map<ItemRefNum, String> byDest = new LinkedHashMap<>();
        if (refs != null) {
            for (RefLuaScriptsDecoder.DecodedRef ref : refs) {
                if (ref == null) {
                    continue;
                }
                String objectKey = ref.objectKey();
                if (objectKey == null || objectKey.isBlank()) {
                    continue;
                }
                ItemRefNum dest = new ItemRefNum(ref.refIndex(),
                        remapContentFile(ref.refContentFile(), saveToCurrentContentFile));
                byDest.putIfAbsent(dest, objectKey);
            }
        }
        return new LuaDestResolver(Map.copyOf(byDest));
    }

    /**
     * One fallback identity row for a ref with no saved Lua
     * scripts: its wide-FRMR {@code (refIndex, refContentFile)} in
     * the same content-file order as the decoded holder (save
     * order, as the converter retains remainders/locals verbatim)
     * beside the pipe object key the host queues local events
     * under. Build rows with {@link #fallbackFromSpawnedRefs},
     * {@link #fallbackFromMovedBodies} and
     * {@link #fallbackFromScriptLocals}, or directly when the
     * integrator holds richer live identity data.
     */
    public record FallbackRef(int refIndex, int refContentFile, String objectKey) {
    }

    /**
     * Same as {@link #fromDecodedRefs(Collection)} with fallback
     * rows for stateless refs merged in: decoded entries win on a
     * RefNum collision (the decoded path stays byte-identical),
     * fallback rows are first-wins among themselves, and null
     * rows or blank object keys are skipped. Null fallback input
     * is the decoded-only resolver. The distinct factory name
     * keeps the existing {@code (refs, null)} map call
     * unambiguous.
     */
    public static LuaDestResolver fromDecodedRefsWithFallback(
            Collection<RefLuaScriptsDecoder.DecodedRef> refs,
            Collection<FallbackRef> fallbackRefs) {
        return fromDecodedRefsWithFallback(refs, null, fallbackRefs);
    }

    /**
     * Same, with registry content files (decoded and fallback
     * alike) translated through {@code saveToCurrentContentFile}
     * at build time: incoming destinations must already be in
     * current order (see class doc). Fallback rows must therefore
     * be in save order too, exactly as the converter retains
     * them.
     */
    public static LuaDestResolver fromDecodedRefsWithFallback(
            Collection<RefLuaScriptsDecoder.DecodedRef> refs,
            Map<Integer, Integer> saveToCurrentContentFile,
            Collection<FallbackRef> fallbackRefs) {
        Map<ItemRefNum, String> byDest = new LinkedHashMap<>();
        if (refs != null) {
            for (RefLuaScriptsDecoder.DecodedRef ref : refs) {
                if (ref == null) {
                    continue;
                }
                String objectKey = ref.objectKey();
                if (objectKey == null || objectKey.isBlank()) {
                    continue;
                }
                ItemRefNum dest = new ItemRefNum(ref.refIndex(),
                        remapContentFile(ref.refContentFile(), saveToCurrentContentFile));
                byDest.putIfAbsent(dest, objectKey);
            }
        }
        if (fallbackRefs != null) {
            for (FallbackRef ref : fallbackRefs) {
                if (ref == null || ref.objectKey() == null || ref.objectKey().isBlank()) {
                    continue;
                }
                ItemRefNum dest = new ItemRefNum(ref.refIndex(),
                        remapContentFile(ref.refContentFile(), saveToCurrentContentFile));
                byDest.putIfAbsent(dest, ref.objectKey());
            }
        }
        return new LuaDestResolver(Map.copyOf(byDest));
    }

    /**
     * Fallback rows from spawned refs (dynamic refs with no ESM
     * home-script holder entry once their saved Lua state is
     * absent): {@code cellKey + "|" + takeKey}, the key the host
     * attaches local scripts under. Null entries and rows with a
     * blank cell or take key are skipped.
     */
    public static List<FallbackRef> fallbackFromSpawnedRefs(
            Collection<CellStateRemainders.SpawnedRef> refs) {
        List<FallbackRef> rows = new ArrayList<>();
        if (refs != null) {
            for (CellStateRemainders.SpawnedRef ref : refs) {
                if (ref == null || isBlank(ref.cellKey()) || isBlank(ref.takeKey())) {
                    continue;
                }
                rows.add(new FallbackRef(ref.refIndex(), ref.refContentFile(),
                        ref.cellKey() + "|" + ref.takeKey()));
            }
        }
        return rows;
    }

    /**
     * Fallback rows from retained moved-ref bodies, keyed to the
     * target cell the ref now lives in
     * ({@code targetCellKey + "|" + takeKey}); the wide FRMR is
     * the source-{@code CSTA} identity the destination refers to.
     * Null entries and rows with a blank target cell or take key
     * are skipped.
     */
    public static List<FallbackRef> fallbackFromMovedBodies(
            Collection<CellStateRemainders.MovedBody> bodies) {
        List<FallbackRef> rows = new ArrayList<>();
        if (bodies != null) {
            for (CellStateRemainders.MovedBody body : bodies) {
                if (body == null || isBlank(body.targetCellKey()) || isBlank(body.takeKey())) {
                    continue;
                }
                rows.add(new FallbackRef(body.refIndex(), body.refContentFile(),
                        body.targetCellKey() + "|" + body.takeKey()));
            }
        }
        return rows;
    }

    /**
     * Fallback rows from {@code HLOC} locals entries: refs whose
     * MwScript locals survived carry honest wide-FRMR identity
     * even when no Lua scripts were saved for them. The player
     * self entry ({@code PLAY} cell, non-inventory takeKey) keys
     * to {@code "player"}, mirroring
     * {@link RefLuaScriptsDecoder.DecodedRef#objectKey()}; kept
     * inventory items keep their {@code PLAY|inv...} pipe key.
     * Null entries and rows with a blank cell or take key are
     * skipped.
     */
    public static List<FallbackRef> fallbackFromScriptLocals(
            Collection<CellRefScriptLocals.Entry> entries) {
        List<FallbackRef> rows = new ArrayList<>();
        if (entries != null) {
            for (CellRefScriptLocals.Entry entry : entries) {
                if (entry == null || isBlank(entry.cellKey()) || isBlank(entry.takeKey())) {
                    continue;
                }
                boolean playerSelf = "PLAY".equals(entry.cellKey())
                        && !entry.takeKey().startsWith("inv");
                String objectKey = playerSelf ? "player"
                        : entry.cellKey() + "|" + entry.takeKey();
                rows.add(new FallbackRef(entry.refIndex(), entry.refContentFile(), objectKey));
            }
        }
        return rows;
    }

    /**
     * Same as {@link #fromDecodedRefsWithFallback(Collection,
     * Collection)} with a live RefNum index merged under decoded
     * and fallback rows: decoded entries win, then fallback rows,
     * then live rows; first row wins within each tier (live rows in
     * map iteration order). Live rows with a null/unset RefNum or a
     * null/blank object key are skipped. Null live input is the
     * decoded-plus-fallback resolver. Feed this tier the
     * integrator-built snapshot
     * {@code LuaHandleRegistry.refNumIndex()} so untouched ESM refs
     * resolve like upstream {@code getPtr} delivery
     * ({@code luaevents.cpp:45 @ f4bec41}).
     */
    public static LuaDestResolver fromDecodedRefsWithLiveIndex(
            Collection<RefLuaScriptsDecoder.DecodedRef> refs,
            Collection<FallbackRef> fallbackRefs,
            Map<ItemRefNum, String> liveRefNumIndex) {
        return fromDecodedRefsWithLiveIndex(refs, null, fallbackRefs, liveRefNumIndex);
    }

    /**
     * Same, with registry content files (decoded and fallback
     * alike) translated through {@code saveToCurrentContentFile}
     * at build time: incoming destinations must already be in
     * current order (see class doc). Live index keys are built
     * from the current load and are carried verbatim, never
     * translated.
     */
    public static LuaDestResolver fromDecodedRefsWithLiveIndex(
            Collection<RefLuaScriptsDecoder.DecodedRef> refs,
            Map<Integer, Integer> saveToCurrentContentFile,
            Collection<FallbackRef> fallbackRefs,
            Map<ItemRefNum, String> liveRefNumIndex) {
        Map<ItemRefNum, String> byDest = new LinkedHashMap<>();
        if (refs != null) {
            for (RefLuaScriptsDecoder.DecodedRef ref : refs) {
                if (ref == null) {
                    continue;
                }
                String objectKey = ref.objectKey();
                if (objectKey == null || objectKey.isBlank()) {
                    continue;
                }
                ItemRefNum dest = new ItemRefNum(ref.refIndex(),
                        remapContentFile(ref.refContentFile(), saveToCurrentContentFile));
                byDest.putIfAbsent(dest, objectKey);
            }
        }
        if (fallbackRefs != null) {
            for (FallbackRef ref : fallbackRefs) {
                if (ref == null || ref.objectKey() == null || ref.objectKey().isBlank()) {
                    continue;
                }
                ItemRefNum dest = new ItemRefNum(ref.refIndex(),
                        remapContentFile(ref.refContentFile(), saveToCurrentContentFile));
                byDest.putIfAbsent(dest, ref.objectKey());
            }
        }
        if (liveRefNumIndex != null) {
            for (Map.Entry<ItemRefNum, String> row : liveRefNumIndex.entrySet()) {
                ItemRefNum dest = row.getKey();
                String objectKey = row.getValue();
                if (dest == null || !dest.isSet() || objectKey == null || objectKey.isBlank()) {
                    continue;
                }
                byDest.putIfAbsent(dest, objectKey);
            }
        }
        return new LuaDestResolver(Map.copyOf(byDest));
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    // Upstream hasContentFile gate + miss-keeps-verbatim
    // (formid.hpp:18, luaevents.cpp:91-93 @ f4bec41), matching
    // LuaRefNumRemap's destination handling.
    static int remapContentFile(int contentFile, Map<Integer, Integer> saveToCurrent) {
        if (contentFile < 0 || saveToCurrent == null) {
            return contentFile;
        }
        Integer current = saveToCurrent.get(contentFile);
        return current == null ? contentFile : current;
    }

    /** Number of destinations indexed (integrator logging/tests). */
    public int size() {
        return objectKeyByDest.size();
    }

    /**
     * The pipe object key for {@code (destRefIndex, destRefContentFile)},
     * or null when unknown or unset: the host then skips the event
     * fail-open ({@code LuaGameHost.java:964-967}).
     */
    @Override
    public String resolve(int destRefIndex, int destRefContentFile) {
        if (!new ItemRefNum(destRefIndex, destRefContentFile).isSet()) {
            return null;
        }
        return objectKeyByDest.get(new ItemRefNum(destRefIndex, destRefContentFile));
    }
}

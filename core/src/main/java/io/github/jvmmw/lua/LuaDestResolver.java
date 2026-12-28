package io.github.jvmmw.lua;

import io.github.jvmmw.esm.ItemRefNum;
import io.github.jvmmw.save.RefLuaScriptsDecoder;

import java.util.Collection;
import java.util.LinkedHashMap;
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
 * equivalent lookup. DIFFERS: a destination ref with no saved Lua
 * scripts (no holder entry) resolves to null here and is skipped,
 * where upstream would find the pointer if runtime scripts were
 * attached by then. Fail-open is preserved either way.</p>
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

package io.github.jvmmw.luasvc;

import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.EsmFile;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Long-handle registry for cells, placed refs, and the player.
 *
 * <p>Handles are the long ids Lua code carries in
 * {@code ObjectBindings.HANDLE_KEY} tables and passes back to the
 * {@code lua/} callback seams. One counter per registry instance,
 * sequential from 1, shared by cell and ref handles so a handle value
 * is never ambiguous between the two kinds. Re-registering the same
 * object (identity, {@link IdentityHashMap}) returns the same handle.</p>
 *
 * <p>Stable handles across cell loads: when the app calls
 * {@link #bindCurrentCell} for a freshly loaded cell, that cell and its
 * refs are keyed by stable identity (cell key + {@link CellRef#takeKey()}).
 * A handle minted for an object therefore keeps resolving after the cell
 * is unloaded and reloaded (OpenMW keeps native pointers to the same
 * CellStore objects across visits; this is the Java equivalent).
 * Lookups refresh to the current load's instances; an object whose cell
 * is not the bound one resolves to null, which adapters already treat as
 * unknown. {@link #clear()} remains a full reset (tests, host restart);
 * the id counter keeps advancing so stale handles never alias.</p>
 *
 * <p>Single-thread confinement: unsynchronized, Lua thread only.</p>
 */
public final class LuaHandleRegistry {
    private long nextHandle = 1;
    private final IdentityHashMap<Object, Long> handleOf = new IdentityHashMap<>();
    private final Map<Long, EsmFile.LoadedCell> cells = new HashMap<>();
    private final Map<Long, CellRef> refs = new HashMap<>();
    private final Map<String, Long> cellHandleByKey = new HashMap<>();
    private final Map<Long, String> cellKeyByHandle = new HashMap<>();
    private final Map<String, Long> refHandleByKey = new HashMap<>();
    private final Map<Long, String> refKeyByHandle = new HashMap<>();
    private EsmFile.LoadedCell currentCell;
    private String currentCellKey;
    private long playerHandle;
    // Per-load takeKey index for refreshRef. Rebuilt when the bound cell
    // instance changes; building it costs one takeKey() per ref, while a
    // rescan per lookup stringifies floats for every candidate and made
    // script attach crawl on large cells.
    private EsmFile.LoadedCell indexedCell;
    private final Map<String, CellRef> refsByTakeKey = new HashMap<>();

    public LuaHandleRegistry() {
    }

    /** Stable key of a loaded cell: {@code i:<lower name>} or {@code e:<gridX>,<gridY>}. */
    public static String cellKeyOf(EsmFile.LoadedCell cell) {
        if (cell == null) {
            return "";
        }
        if (cell.interior) {
            return "i:" + (cell.name == null ? "" : cell.name.toLowerCase(Locale.ROOT));
        }
        return "e:" + cell.gridX + "," + cell.gridY;
    }

    /** Stable key of a placed ref inside its cell (cell key + save identity). */
    public static String refKeyOf(CellRef ref, String cellKey) {
        if (ref == null) {
            return "";
        }
        return cellKey + "|" + ref.takeKey();
    }

    /**
     * Bind the freshly loaded cell: mints (or reuses) its stable handle and
     * makes it the resolution target for stable ref handles. Returns the
     * cell handle, 0 for null.
     */
    public long bindCurrentCell(EsmFile.LoadedCell cell) {
        if (cell == null) {
            return 0;
        }
        currentCell = cell;
        currentCellKey = cellKeyOf(cell);
        Long handle = cellHandleByKey.get(currentCellKey);
        if (handle == null) {
            handle = nextHandle++;
            cellHandleByKey.put(currentCellKey, handle);
            cellKeyByHandle.put(handle, currentCellKey);
        }
        cells.put(handle, cell);
        handleOf.put(cell, handle);
        return handle;
    }

    public String currentCellKey() {
        return currentCellKey;
    }

    public EsmFile.LoadedCell currentCell() {
        return currentCell;
    }

    /** Handle for {@code cell}, minting a fresh id on first sight; 0 for null. */
    public long registerLoadedCell(EsmFile.LoadedCell cell) {
        if (cell == null) {
            return 0;
        }
        Long existing = handleOf.get(cell);
        if (existing != null) {
            return existing;
        }
        if (cell == currentCell && currentCellKey != null) {
            return bindCurrentCell(cell);
        }
        long handle = nextHandle++;
        handleOf.put(cell, handle);
        cells.put(handle, cell);
        return handle;
    }

    /** Handle for {@code ref}, minting a fresh id on first sight; 0 for null. */
    public long registerRef(CellRef ref) {
        if (ref == null) {
            return 0;
        }
        Long existing = handleOf.get(ref);
        if (existing != null) {
            refreshRef(existing);
            return existing;
        }
        if (currentCell != null && currentCellKey != null) {
            String key = refKeyOf(ref, currentCellKey);
            Long byKey = refHandleByKey.get(key);
            if (byKey != null) {
                handleOf.put(ref, byKey);
                refs.put(byKey, ref);
                return byKey;
            }
            long handle = nextHandle++;
            handleOf.put(ref, handle);
            refs.put(handle, ref);
            refHandleByKey.put(key, handle);
            refKeyByHandle.put(handle, key);
            return handle;
        }
        long handle = nextHandle++;
        handleOf.put(ref, handle);
        refs.put(handle, ref);
        return handle;
    }

    /** Player handle (minted once), for player-object tables given to Lua. */
    public long playerHandle() {
        if (playerHandle == 0) {
            playerHandle = nextHandle++;
        }
        return playerHandle;
    }

    public boolean isPlayerHandle(long handle) {
        return playerHandle != 0 && handle == playerHandle;
    }

    /** The cell for {@code handle}, or null when unknown, stale, or not the bound cell. */
    public EsmFile.LoadedCell loadedCellOf(long handle) {
        String key = cellKeyByHandle.get(handle);
        if (key != null) {
            return key.equals(currentCellKey) ? currentCell : null;
        }
        return cells.get(handle);
    }

    /** The ref for {@code handle}, refreshed to the current load; null when absent. */
    public CellRef refOf(long handle) {
        if (refKeyByHandle.containsKey(handle)) {
            return refreshRef(handle);
        }
        return refs.get(handle);
    }

    public boolean isCellHandle(long handle) {
        return cellKeyByHandle.containsKey(handle) || cells.containsKey(handle);
    }

    public boolean isRefHandle(long handle) {
        return refKeyByHandle.containsKey(handle) || refs.containsKey(handle);
    }

    /** Stable key minted for {@code handle} (cell, ref, or "player"), or null. */
    public String keyOfHandle(long handle) {
        String refKey = refKeyByHandle.get(handle);
        if (refKey != null) {
            return refKey;
        }
        String cellKey = cellKeyByHandle.get(handle);
        if (cellKey != null) {
            return cellKey;
        }
        return isPlayerHandle(handle) ? "player" : null;
    }

    /** Handle previously minted for a stable key; 0 when none. */
    public long handleForKey(String key) {
        if (key == null) {
            return 0;
        }
        if ("player".equals(key)) {
            return playerHandle();
        }
        Long ref = refHandleByKey.get(key);
        if (ref != null) {
            return ref;
        }
        Long cell = cellHandleByKey.get(key);
        return cell == null ? 0 : cell;
    }

    /** Invalidate all handles (full reset); the id counter continues. */
    public void clear() {
        handleOf.clear();
        cells.clear();
        refs.clear();
        cellHandleByKey.clear();
        cellKeyByHandle.clear();
        refHandleByKey.clear();
        refKeyByHandle.clear();
        currentCell = null;
        currentCellKey = null;
        playerHandle = 0;
        indexedCell = null;
        refsByTakeKey.clear();
    }

    // Re-resolve a stable ref handle against the bound cell's current load.
    // Returns the fresh instance, or null when the ref is not in this load.
    private CellRef refreshRef(long handle) {
        String key = refKeyByHandle.get(handle);
        if (key == null) {
            return refs.get(handle);
        }
        if (currentCell == null || currentCellKey == null) {
            return null;
        }
        String prefix = currentCellKey + "|";
        if (!key.startsWith(prefix)) {
            return null;
        }
        String takeKey = key.substring(prefix.length());
        if (indexedCell != currentCell) {
            refsByTakeKey.clear();
            if (currentCell.refs != null) {
                for (CellRef candidate : currentCell.refs) {
                    if (candidate != null) {
                        // First in list order wins, as the old scan did.
                        refsByTakeKey.putIfAbsent(candidate.takeKey(), candidate);
                    }
                }
            }
            indexedCell = currentCell;
        }
        CellRef candidate = refsByTakeKey.get(takeKey);
        if (candidate != null) {
            refs.put(handle, candidate);
            handleOf.put(candidate, handle);
        }
        return candidate;
    }
}

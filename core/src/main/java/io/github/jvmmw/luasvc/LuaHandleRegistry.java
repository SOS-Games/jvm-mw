package io.github.jvmmw.luasvc;

import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.EsmFile;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Long-handle registry for the loaded cell and its placed refs.
 *
 * <p>Handles are the long ids Lua code carries in
 * {@code ObjectBindings.HANDLE_KEY} tables and passes back to the
 * {@code lua/} callback seams. One counter per registry instance,
 * sequential from 1, shared by cell and ref handles so a handle value
 * is never ambiguous between the two kinds. Re-registering the same
 * object (identity, {@link IdentityHashMap}) returns the same handle.
 * {@link #clear()} invalidates every handle on cell change while the
 * counter keeps advancing, so stale Lua userdata can never alias a
 * newly registered object.</p>
 *
 * <p>No upstream counterpart (OpenMW keeps native pointers); this is
 * the Java handle table the frozen {@code lua/} seams were designed
 * against. Single-thread confinement: unsynchronized, Lua thread
 * only.</p>
 */
public final class LuaHandleRegistry {
    private long nextHandle = 1;
    private final IdentityHashMap<Object, Long> handleOf = new IdentityHashMap<>();
    private final Map<Long, EsmFile.LoadedCell> cells = new HashMap<>();
    private final Map<Long, CellRef> refs = new HashMap<>();

    public LuaHandleRegistry() {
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
            return existing;
        }
        long handle = nextHandle++;
        handleOf.put(ref, handle);
        refs.put(handle, ref);
        return handle;
    }

    /** The cell for {@code handle}, or null when unknown or stale. Never throws. */
    public EsmFile.LoadedCell loadedCellOf(long handle) {
        return cells.get(handle);
    }

    /** The ref for {@code handle}, or null when unknown or stale. Never throws. */
    public CellRef refOf(long handle) {
        return refs.get(handle);
    }

    public boolean isCellHandle(long handle) {
        return cells.containsKey(handle);
    }

    public boolean isRefHandle(long handle) {
        return refs.containsKey(handle);
    }

    /** Invalidate all handles (cell change); the id counter continues. */
    public void clear() {
        handleOf.clear();
        cells.clear();
        refs.clear();
    }
}

package io.github.jvmmw.luasvc;

import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.EsmFile;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Handle minting, identity reuse and clear semantics. */
class LuaHandleRegistryTest {
    @Test
    void sequentialIdsFromOneSharedAcrossKinds() {
        LuaHandleRegistry registry = new LuaHandleRegistry();
        EsmFile.LoadedCell cell = new EsmFile.LoadedCell();
        CellRef ref = new CellRef();
        assertEquals(1, registry.registerLoadedCell(cell));
        assertEquals(2, registry.registerRef(ref));
        assertTrue(registry.isCellHandle(1));
        assertTrue(registry.isRefHandle(2));
        assertFalse(registry.isCellHandle(2));
        assertFalse(registry.isRefHandle(1));
    }

    @Test
    void identityReRegisterReturnsSameHandle() {
        LuaHandleRegistry registry = new LuaHandleRegistry();
        EsmFile.LoadedCell cell = new EsmFile.LoadedCell();
        CellRef ref = new CellRef();
        long cellHandle = registry.registerLoadedCell(cell);
        long refHandle = registry.registerRef(ref);
        assertEquals(cellHandle, registry.registerLoadedCell(cell));
        assertEquals(refHandle, registry.registerRef(ref));
        assertSame(cell, registry.loadedCellOf(cellHandle));
        assertSame(ref, registry.refOf(refHandle));
        // A distinct instance mints a distinct handle.
        assertEquals(refHandle + 1, registry.registerRef(new CellRef()));
    }

    @Test
    void clearInvalidatesButCounterContinues() {
        LuaHandleRegistry registry = new LuaHandleRegistry();
        long cellHandle = registry.registerLoadedCell(new EsmFile.LoadedCell());
        long refHandle = registry.registerRef(new CellRef());
        registry.clear();
        assertNull(registry.loadedCellOf(cellHandle));
        assertNull(registry.refOf(refHandle));
        assertFalse(registry.isCellHandle(cellHandle));
        assertFalse(registry.isRefHandle(refHandle));
        // No reuse: the next id continues past the cleared range.
        assertEquals(refHandle + 1, registry.registerRef(new CellRef()));
    }

    @Test
    void unknownHandlesLookUpNullAndFalse() {
        LuaHandleRegistry registry = new LuaHandleRegistry();
        assertNull(registry.loadedCellOf(99));
        assertNull(registry.refOf(99));
        assertNull(registry.loadedCellOf(0));
        assertFalse(registry.isCellHandle(99));
        assertFalse(registry.isRefHandle(99));
        assertEquals(0, registry.registerLoadedCell(null));
        assertEquals(0, registry.registerRef(null));
    }
}

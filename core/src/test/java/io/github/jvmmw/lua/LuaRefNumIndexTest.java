package io.github.jvmmw.lua;

import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.esm.ItemRefNum;
import io.github.jvmmw.luasvc.LuaHandleRegistry;
import io.github.jvmmw.save.RefLuaScriptsDecoder;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Live RefNum index (Slice W1): a placed ESM ref's raw FRMR becomes
 * its upstream RefNum only with reader context (content-file index
 * plus parent slots, {@code adjustRefNum}, loadcell.cpp:19-37 @
 * f4bec41); the minted object key embeds the raw FRMR but no
 * content file, so the index is built through
 * {@code LuaHandleRegistry} derivation, never parsed back out of
 * the key. Resolver precedence pins decoded, then save-verbatim
 * fallback, then live rows; deleted refs are excluded (no live
 * pointer), disabled refs included (upstream registration ignores
 * the enabled flag, cellstore.cpp:291 @ f4bec41).
 */
class LuaRefNumIndexTest {

    /** CellRef-shaped row: FRMR + id + start pose drive takeKey. */
    private static CellRef cellRef(int frmr, String refId) {
        CellRef ref = new CellRef();
        ref.frmr = frmr;
        ref.refId = refId;
        ref.startPos[0] = 1.0f;
        ref.startPos[1] = 2.0f;
        ref.startPos[2] = 3.0f;
        ref.pos[0] = 1.0f;
        ref.pos[1] = 2.0f;
        ref.pos[2] = 3.0f;
        return ref;
    }

    private static EsmFile.LoadedCell interiorCell(String name, CellRef... refs) {
        EsmFile.LoadedCell cell = new EsmFile.LoadedCell();
        cell.interior = true;
        cell.name = name;
        for (CellRef ref : refs) {
            cell.refs.add(ref);
        }
        return cell;
    }

    private static final RefLuaScriptsDecoder.DecodedRef CRATE =
            new RefLuaScriptsDecoder.DecodedRef("I:abode", "9:crate01:1.0, 2.0, 3.0",
                    9, 1, "crate01", List.of());
    private static final RefLuaScriptsDecoder.DecodedRef PLAYER =
            new RefLuaScriptsDecoder.DecodedRef("PLAY", "12:player:0.0, 0.0, 0.0",
                    12, 0, "player", List.of());

    @Test
    void refNumOfMatchesUpstreamAdjustRefNum() {
        // Addition by the present file (slot byte 0): index verbatim,
        // content file is the reader index (loadcell.cpp:32-36).
        assertEquals(new ItemRefNum(9, 2),
                LuaHandleRegistry.refNumOf(9, 2, new int[] {5, 7}));
        assertEquals(new ItemRefNum(9, 0),
                LuaHandleRegistry.refNumOf(9, 0, null));
        assertEquals(new ItemRefNum(9, 0),
                LuaHandleRegistry.refNumOf(9, 0, new int[0]));
        // Override of a parent ref (slot 1-2): low 24 bits kept,
        // content file is the parent at that slot (loadcell.cpp:25-31).
        assertEquals(new ItemRefNum(9, 5),
                LuaHandleRegistry.refNumOf((1 << 24) | 9, 2, new int[] {5, 7}));
        assertEquals(new ItemRefNum(9, 7),
                LuaHandleRegistry.refNumOf((2 << 24) | 9, 2, new int[] {5, 7}));
        // Slot past the parents (faulty-plugin addition): verbatim
        // index including the top byte, present file owns it.
        int faulty = (250 << 24) | 9;
        assertEquals(new ItemRefNum(faulty, 3),
                LuaHandleRegistry.refNumOf(faulty, 3, new int[] {5, 7}));
        // Slot exactly at the parent count still overrides.
        assertEquals(new ItemRefNum(9, 7),
                LuaHandleRegistry.refNumOf((2 << 24) | 9, 4, new int[] {5, 7}));
    }

    @Test
    void indexBuildFromCellRefRowsMatchesMintedObjectKey() {
        LuaHandleRegistry handles = new LuaHandleRegistry();
        CellRef crate = cellRef(9, "crate01");
        CellRef override = cellRef((1 << 24) | 10, "barrel01");
        EsmFile.LoadedCell cell = interiorCell("Abode", crate, override);

        int inserted = handles.indexLoadedCell(cell, 2, new int[] {5, 7});
        assertEquals(2, inserted);
        // Object key is the minted cellKey|takeKey, raw FRMR included.
        assertEquals("i:abode|9:crate01:1.0:2.0:3.0",
                LuaHandleRegistry.refKeyOf(crate, "i:abode"));
        assertEquals("i:abode|9:crate01:1.0:2.0:3.0",
                handles.objectKeyForRefNum(9, 2));
        // Override row: index masked to 24 bits, parent content file 5.
        assertEquals("i:abode|" + ((1 << 24) | 10) + ":barrel01:1.0:2.0:3.0",
                handles.objectKeyForRefNum(10, 5));
        assertNull(handles.objectKeyForRefNum(10, 2));
        assertEquals(2, handles.refNumIndex().size());
    }

    @Test
    void deletedExcludedDisabledIncluded() {
        LuaHandleRegistry handles = new LuaHandleRegistry();
        CellRef dead = cellRef(9, "crate01");
        dead.deleted = true;
        CellRef disabled = cellRef(10, "barrel01");
        disabled.enabled = false;
        CellRef live = cellRef(11, "sack01");
        EsmFile.LoadedCell cell = interiorCell("Abode", dead, disabled, live);

        assertEquals(2, handles.indexLoadedCell(cell, 0, null));
        assertNull(handles.objectKeyForRefNum(9, 0));
        assertEquals("i:abode|10:barrel01:1.0:2.0:3.0",
                handles.objectKeyForRefNum(10, 0));
        assertFalse(handles.indexCellRef(dead, "i:abode", 0, null));
        assertFalse(handles.indexCellRef(null, "i:abode", 0, null));
        assertFalse(handles.indexCellRef(live, " ", 0, null));
        assertEquals(0, handles.indexLoadedCell(null, 0, null));
    }

    @Test
    void firstWinsAmongIndexRowsAndGuards() {
        LuaHandleRegistry handles = new LuaHandleRegistry();
        assertTrue(handles.indexRefNum(new ItemRefNum(9, 1), "i:abode|first"));
        assertFalse(handles.indexRefNum(new ItemRefNum(9, 1), "i:abode|second"));
        assertEquals("i:abode|first", handles.objectKeyForRefNum(9, 1));
        // Unset, null and blank rows never enter the index.
        assertFalse(handles.indexRefNum(ItemRefNum.UNSET, "i:abode|unset"));
        assertFalse(handles.indexRefNum(null, "i:abode|null"));
        assertFalse(handles.indexRefNum(new ItemRefNum(10, 1), null));
        assertFalse(handles.indexRefNum(new ItemRefNum(10, 1), " "));
        assertNull(handles.objectKeyForRefNum(ItemRefNum.UNSET));
        assertNull(handles.objectKeyForRefNum((ItemRefNum) null));
        assertEquals(1, handles.refNumIndex().size());
        // clear() is a full reset, index included.
        handles.clear();
        assertEquals(0, handles.refNumIndex().size());
        assertNull(handles.objectKeyForRefNum(9, 1));
    }

    @Test
    void playerKeyHandling() {
        LuaHandleRegistry handles = new LuaHandleRegistry();
        handles.indexLoadedCell(interiorCell("Abode", cellRef(12, "crate01")), 0, null);
        // Cell indexing never produces the player key.
        assertEquals("i:abode|12:crate01:1.0:2.0:3.0",
                handles.objectKeyForRefNum(12, 0));
        // The player row is explicit and ordinary (first-wins: the
        // cell row above already owns this RefNum here).
        assertFalse(handles.indexRefNum(new ItemRefNum(12, 0), "player"));
        LuaHandleRegistry playerHandles = new LuaHandleRegistry();
        assertTrue(playerHandles.indexRefNum(new ItemRefNum(12, 0), "player"));
        assertEquals("player", playerHandles.objectKeyForRefNum(12, 0));
        LuaDestResolver resolver = LuaDestResolver.fromDecodedRefsWithLiveIndex(
                List.of(), List.of(), playerHandles.refNumIndex());
        assertEquals("player", resolver.resolve(12, 0));
        // Decoded player-self entry still wins over a live row.
        LuaDestResolver decodedFirst = LuaDestResolver.fromDecodedRefsWithLiveIndex(
                List.of(PLAYER), List.of(),
                Map.of(new ItemRefNum(12, 0), "i:abode|impostor"));
        assertEquals("player", decodedFirst.resolve(12, 0));
    }

    @Test
    void resolverMergePrecedenceDecodedThenFallbackThenLive() {
        Map<ItemRefNum, String> live = new LinkedHashMap<>();
        live.put(new ItemRefNum(9, 1), "i:abode|live-crate");
        live.put(new ItemRefNum(10, 1), "i:abode|live-barrel");
        live.put(new ItemRefNum(11, 1), "i:abode|live-sack");
        List<LuaDestResolver.FallbackRef> fallback = List.of(
                new LuaDestResolver.FallbackRef(10, 1, "i:abode|fallback-barrel"),
                new LuaDestResolver.FallbackRef(9, 1, "i:abode|fallback-crate"));
        LuaDestResolver resolver = LuaDestResolver.fromDecodedRefsWithLiveIndex(
                List.of(CRATE), fallback, live);
        // Decoded beats fallback and live on the same RefNum.
        assertEquals(CRATE.objectKey(), resolver.resolve(9, 1));
        // Save-verbatim fallback beats the derived live row.
        assertEquals("i:abode|fallback-barrel", resolver.resolve(10, 1));
        // Untouched ref known only to the live index resolves.
        assertEquals("i:abode|live-sack", resolver.resolve(11, 1));
        assertNull(resolver.resolve(999, 1));
        assertNull(resolver.resolve(0, -1));
        // Null live input is the decoded-plus-fallback resolver.
        LuaDestResolver noLive = LuaDestResolver.fromDecodedRefsWithLiveIndex(
                List.of(CRATE), fallback, null);
        assertEquals(2, noLive.size());
        assertNull(noLive.resolve(11, 1));
        // Null/unset/blank live rows are skipped, never thrown on.
        Map<ItemRefNum, String> ragged = new HashMap<>();
        ragged.put(null, "i:abode|null-key");
        ragged.put(new ItemRefNum(0, -1), "i:abode|unset");
        ragged.put(new ItemRefNum(11, 1), null);
        ragged.put(new ItemRefNum(11, 1), " ");
        assertEquals(0, LuaDestResolver.fromDecodedRefsWithLiveIndex(
                List.of(), List.of(), ragged).size());
    }

    @Test
    void liveRowsStayVerbatimUnderRemapMap() {
        // Map factory translates decoded/fallback save->current;
        // live keys are current-order already and pass through.
        Map<ItemRefNum, String> live = Map.of(
                new ItemRefNum(11, 3), "i:abode|live-sack");
        LuaDestResolver resolver = LuaDestResolver.fromDecodedRefsWithLiveIndex(
                List.of(CRATE), Map.of(1, 3), List.of(), live);
        assertEquals(CRATE.objectKey(), resolver.resolve(9, 3));
        assertNull(resolver.resolve(9, 1));
        assertEquals("i:abode|live-sack", resolver.resolve(11, 3));
        assertNull(resolver.resolve(11, 1));
    }

    @Test
    void untouchedEsmRefResolvesThroughLiveIndexEndToEnd() {
        // The slice headline: an ESM ref with no decoded holder
        // entry and no fallback row still resolves its addressed
        // event destination through the live registry index.
        LuaHandleRegistry handles = new LuaHandleRegistry();
        CellRef untouched = cellRef(42, "statue01");
        handles.indexLoadedCell(interiorCell("Abode", untouched), 1, new int[] {0});
        ItemRefNum dest = LuaHandleRegistry.refNumOf(untouched.frmr, 1, new int[] {0});
        LuaDestResolver resolver = LuaDestResolver.fromDecodedRefsWithLiveIndex(
                List.of(CRATE), List.of(), handles.refNumIndex());
        assertEquals("i:abode|42:statue01:1.0:2.0:3.0",
                resolver.resolve(dest.index, dest.contentFile));
        // Without the live tier the same destination stays null
        // (the pre-W1 fail-open skip).
        assertNull(LuaDestResolver.fromDecodedRefsWithFallback(
                List.of(CRATE), List.of()).resolve(dest.index, dest.contentFile));
    }
}

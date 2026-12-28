package io.github.jvmmw.lua;

import io.github.jvmmw.esm.ItemRefNum;
import io.github.jvmmw.esm.ItemUnit;
import io.github.sosgames.engine.lua.LuaOutput;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Batch BG W2: {@link LuaRefNumGeneratorHolder} is the app-owned
 * minting counter behind the Batch BC {@code _lastGeneratedRef}
 * slots (upstream {@code PtrRegistry::mLastGenerated},
 * ptrregistry.hpp:73 @ f4bec41; load/write at
 * luamanagerimp.cpp:733/751-754 @ f4bec41). Seed -&gt; next is
 * monotonic at the seeded content file, reseed replaces, and the
 * unseeded holder is honestly absent (no invented seed) so the
 * {@link LuaGameHost} supplier slot falls back to its held value
 * and unwired saves keep the pre-slot shape.
 */
class LuaRefNumGeneratorHolderTest {

    private static LuaGameHost hostWithNoPackages() {
        LuaGameHost game = new LuaGameHost(List.of());
        game.setOutput(LuaOutput.discard());
        game.init();
        return game;
    }

    private static Map<String, Object> stateWithRef(Object ref) {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("global", Map.of());
        state.put("local", Map.of());
        if (ref != null) {
            state.put(LuaGameHost.KEY_LAST_GENERATED_REF, ref);
        }
        return state;
    }

    @Test
    void unseededHolderReportsAbsentAndMintsNothing() {
        LuaRefNumGeneratorHolder holder = new LuaRefNumGeneratorHolder();

        assertFalse(holder.isSeeded());
        assertNull(holder.lastAssigned());
        assertNull(holder.generator());
        // No invented seed: minting fails loudly instead of
        // silently restarting the counter at the unset value.
        assertThrows(IllegalStateException.class, holder::next);
        assertThrows(IllegalStateException.class, () -> holder.getOrAssign(ItemRefNum.UNSET));
        // A set current needs no counter and returns as-is.
        assertEquals(new ItemRefNum(3, 0), holder.getOrAssign(new ItemRefNum(3, 0)));
    }

    @Test
    void seedThenNextIsMonotonicAtSeededContentFile() {
        LuaRefNumGeneratorHolder holder = new LuaRefNumGeneratorHolder();
        holder.seed(new ItemRefNum(42, -1));

        assertTrue(holder.isSeeded());
        assertEquals(new ItemRefNum(42, -1), holder.lastAssigned());
        assertEquals(new ItemRefNum(43, -1), holder.next());
        assertEquals(new ItemRefNum(44, -1), holder.next());
        assertEquals(new ItemRefNum(44, -1), holder.lastAssigned());

        // The seeded (negative) content file carries through minting.
        holder.seed(new ItemRefNum(7, -3));
        assertEquals(new ItemRefNum(8, -3), holder.next());
    }

    @Test
    void reseedReplacesCounterAndNullSeedClears() {
        LuaRefNumGeneratorHolder holder = new LuaRefNumGeneratorHolder();
        holder.seed(new ItemRefNum(42, -1));
        assertEquals(new ItemRefNum(43, -1), holder.next());

        // Replace-semantics: a reseed discards the advanced counter.
        holder.seed(new ItemRefNum(10, -1));
        assertEquals(new ItemRefNum(10, -1), holder.lastAssigned());
        assertEquals(new ItemRefNum(11, -1), holder.next());

        holder.seed(null);
        assertFalse(holder.isSeeded());
        assertNull(holder.lastAssigned());

        holder.seed(new ItemRefNum(1, -1));
        holder.clear();
        assertFalse(holder.isSeeded());
        assertThrows(IllegalStateException.class, holder::next);
    }

    @Test
    void contentFileSeedIsRefusedAndStatePreserved() {
        LuaRefNumGeneratorHolder holder = new LuaRefNumGeneratorHolder();
        holder.seed(new ItemRefNum(42, -1));

        assertThrows(IllegalArgumentException.class, () -> holder.seed(new ItemRefNum(5, 0)));
        assertEquals(new ItemRefNum(42, -1), holder.lastAssigned());
        assertEquals(new ItemRefNum(43, -1), holder.next());
    }

    @Test
    void getOrAssignMirrorsPerUnitSemantics() {
        LuaRefNumGeneratorHolder holder = new LuaRefNumGeneratorHolder();
        holder.seed(new ItemRefNum(42, -1));

        // Set current: returned as-is, counter does not advance.
        assertEquals(new ItemRefNum(9, 2), holder.getOrAssign(new ItemRefNum(9, 2)));
        assertEquals(new ItemRefNum(42, -1), holder.lastAssigned());
        // Unset current: draws the next generated value.
        assertEquals(new ItemRefNum(43, -1), holder.getOrAssign(ItemRefNum.UNSET));
    }

    @Test
    void overflowWrapsLikeGenerator() {
        LuaRefNumGeneratorHolder holder = new LuaRefNumGeneratorHolder();
        holder.seed(new ItemRefNum(-1, -1));

        // Unsigned index max increments to 0, content file drops: (0, -2).
        assertEquals(new ItemRefNum(0, -2), holder.next());
    }

    @Test
    void generatorViewDrivesItemUnitMinting() {
        LuaRefNumGeneratorHolder holder = new LuaRefNumGeneratorHolder();
        holder.seed(new ItemRefNum(42, -1));

        ItemUnit first = new ItemUnit("a", null, 1);
        ItemUnit second = new ItemUnit("b", null, 1);
        assertEquals(new ItemRefNum(43, -1), first.getOrAssignRefNum(holder.generator()));
        assertEquals(new ItemRefNum(44, -1), second.getOrAssignRefNum(holder.generator()));
        assertEquals(new ItemRefNum(44, -1), holder.lastAssigned());
    }

    @Test
    void slotRoundTripThroughLuaGameHostSaveAllLoadAll() {
        LuaRefNumGeneratorHolder holder = new LuaRefNumGeneratorHolder();
        LuaGameHost game = hostWithNoPackages();
        game.setLastGeneratedRefGenerator(holder);

        // Load seeds the holder from the slot (luamanagerimp.cpp:754).
        game.loadAll(stateWithRef(Map.of("index", 42L, "contentFile", -1L)));
        assertEquals(new ItemRefNum(42, -1), holder.lastAssigned());

        // Minting advances the live value saveAll writes (:733);
        // the live supplier wins over the held slot.
        assertEquals(new ItemRefNum(43, -1), holder.next());
        Map<String, Object> saved = game.saveAll();
        assertEquals(Map.of("index", 43L, "contentFile", -1L),
            saved.get(LuaGameHost.KEY_LAST_GENERATED_REF));

        // A fresh host+holder pair restores the advanced counter.
        LuaRefNumGeneratorHolder restored = new LuaRefNumGeneratorHolder();
        LuaGameHost game2 = hostWithNoPackages();
        game2.setLastGeneratedRefGenerator(restored);
        game2.loadAll(saved);
        assertEquals(new ItemRefNum(43, -1), restored.lastAssigned());
        assertEquals(new ItemRefNum(44, -1), restored.next());

        game.dispose();
        game2.dispose();
    }

    @Test
    void unseededHolderWiringFailsOpenToHeldAndAbsent() {
        LuaRefNumGeneratorHolder holder = new LuaRefNumGeneratorHolder();
        LuaGameHost game = hostWithNoPackages();
        game.setLastGeneratedRefGenerator(holder);

        // Unseeded supplier reports absent: no slot is emitted, so
        // the save keeps the exact pre-slot shape.
        assertEquals(Set.of("global", "local"), game.saveAll().keySet());

        // A content-file slot is refused by the host before seeding
        // (luamanagerimp.cpp:752-754): the holder stays unseeded.
        game.loadAll(stateWithRef(Map.of("index", 5L, "contentFile", 0L)));
        assertFalse(holder.isSeeded());
        assertEquals(Set.of("global", "local"), game.saveAll().keySet());

        // Unwiring (null) restores seat-by-seat fail-open: a held
        // slot still replays, and the holder no longer receives it.
        game.loadAll(stateWithRef(Map.of("index", 7L, "contentFile", -2L)));
        assertEquals(new ItemRefNum(7, -2), holder.lastAssigned());
        game.setLastGeneratedRefGenerator(null);
        game.loadAll(stateWithRef(Map.of("index", 8L, "contentFile", -2L)));
        assertEquals(new ItemRefNum(7, -2), holder.lastAssigned());
        assertEquals(Map.of("index", 8L, "contentFile", -2L),
            game.saveAll().get(LuaGameHost.KEY_LAST_GENERATED_REF));

        game.dispose();
    }
}

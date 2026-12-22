package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Faction reaction base lookup plus Mod/Set overrides
 * (dialoguemanagerimp.cpp:702-754 @ f4bec41).
 */
class FactionReactionStoreTest {
    private static FactionReactionStore store() {
        Map<String, Map<String, Integer>> base = new LinkedHashMap<>();
        base.put("Fighters Guild", Map.of("Mages Guild", 10, "Fighters Guild", 5));
        base.put("Mages Guild", Map.of("Fighters Guild", -10));
        return new FactionReactionStore(base);
    }

    @Test
    void baseReactionIsDirectedAndCaseInsensitive() {
        FactionReactionStore store = store();
        assertEquals(10, store.getFactionReaction("fighters guild", "MAGES GUILD"));
        assertEquals(-10, store.getFactionReaction("Mages Guild", "Fighters Guild"));
        assertEquals(5, store.getFactionReaction("Fighters Guild", "Fighters Guild"));
        assertEquals(0, store.getFactionReaction("Fighters Guild", "Thieves Guild"));
        assertEquals(0, store.getFactionReaction("Unknown", "Mages Guild"));
    }

    @Test
    void exportImportOverridesRoundTripsAndReplaces() {
        FactionReactionStore store = store();
        store.modFactionReaction("Fighters Guild", "Mages Guild", 3); // base 10 -> 13
        store.setFactionReaction("Mages Guild", "Thieves Guild", -7);
        Map<String, Map<String, Integer>> exported = store.exportOverrides();
        assertEquals(Map.of("mages guild", 13), exported.get("fighters guild"));
        assertEquals(Map.of("thieves guild", -7), exported.get("mages guild"));
        // Import replaces the whole override map (save load).
        FactionReactionStore restored = store();
        restored.setFactionReaction("East Empire Co", "Mages Guild", 99);
        restored.importOverrides(exported);
        assertEquals(13, restored.getFactionReaction("Fighters Guild", "Mages Guild"));
        assertEquals(-7, restored.getFactionReaction("Mages Guild", "Thieves Guild"));
        assertEquals(0, restored.getFactionReaction("East Empire Co", "Mages Guild"));
    }

    @Test
    void modAddsToEffectiveValueAndStoresOverride() {
        FactionReactionStore store = store();
        // OpenMW :708: newValue = getFactionReaction(f1, f2) + diff.
        // Base 10 + 3 = 13, stored absolute in the override map.
        store.modFactionReaction("Fighters Guild", "Mages Guild", 3);
        assertEquals(13, store.getFactionReaction("Fighters Guild", "Mages Guild"));
        // A second mod builds on the override: 13 - 20 = -7.
        store.modFactionReaction("Fighters Guild", "Mages Guild", -20);
        assertEquals(-7, store.getFactionReaction("Fighters Guild", "Mages Guild"));
        assertEquals(Map.of("mages guild", -7),
            store.getFactionReactionOverrides("FIGHTERS GUILD"));
    }

    @Test
    void modOnUnknownPairStartsFromZero() {
        FactionReactionStore store = store();
        store.modFactionReaction("Thieves Guild", "Mages Guild", 4);
        assertEquals(4, store.getFactionReaction("Thieves Guild", "Mages Guild"));
    }

    @Test
    void setStoresAbsoluteOverride() {
        FactionReactionStore store = store();
        store.setFactionReaction("Mages Guild", "Fighters Guild", 42);
        assertEquals(42, store.getFactionReaction("Mages Guild", "Fighters Guild"));
        // Reverse direction untouched (reactions are directed).
        assertEquals(10, store.getFactionReaction("Fighters Guild", "Mages Guild"));
    }

    @Test
    void overridesEmptyWhenNoneAndReadOnly() {
        FactionReactionStore store = store();
        assertTrue(store.getFactionReactionOverrides("Fighters Guild").isEmpty());
        store.setFactionReaction("Fighters Guild", "Mages Guild", 1);
        Map<String, Integer> overrides = store.getFactionReactionOverrides("Fighters Guild");
        assertThrows(UnsupportedOperationException.class, () -> overrides.put("x", 1));
    }

    @Test
    void constructorCopiesBaseMap() {
        Map<String, Integer> inner = new LinkedHashMap<>();
        inner.put("B", 7);
        Map<String, Map<String, Integer>> base = new LinkedHashMap<>();
        base.put("A", inner);
        FactionReactionStore store = new FactionReactionStore(base);
        inner.put("B", 99);
        base.put("C", Map.of("B", 1));
        assertEquals(7, store.getFactionReaction("a", "b"));
        assertEquals(0, store.getFactionReaction("c", "b"));
    }

    @Test
    void nullBaseMeansAllZero() {
        FactionReactionStore store = new FactionReactionStore(null);
        assertEquals(0, store.getFactionReaction("A", "B"));
    }
}

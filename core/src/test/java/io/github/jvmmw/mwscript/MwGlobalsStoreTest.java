package io.github.jvmmw.mwscript;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Global-variable store: s/l/f coercion over one float store (interpretercontext.cpp:203-251 @ f4bec41). */
class MwGlobalsStoreTest {

    @Test
    void seededValuesReadBackWithTruncatingIntCast() {
        // (int) 41.0f = 41; (int) 2.5f = 2 (trunc toward zero, interpretercontext.cpp:210).
        MwGlobalsStore store = new MwGlobalsStore(
            Map.of("counter", 41.0f, "rate", 2.5f),
            Map.of("counter", 'l', "rate", 'f'));
        assertEquals(41, store.getInt("counter"));
        assertEquals(41.0f, store.getFloat("counter"), 0.0f);
        assertEquals(2, store.getInt("rate"));
        assertEquals(2.5f, store.getFloat("rate"), 0.0f);
        assertEquals('l', store.getGlobalType("counter"));
        assertEquals('f', store.getGlobalType("rate"));
    }

    @Test
    void keysAreLowercase() {
        MwGlobalsStore store = new MwGlobalsStore(Map.of("Counter", 3.0f), Map.of("COUNTER", 'l'));
        assertEquals(3, store.getInt("counter"));
        assertEquals(3, store.getInt("COUNTER"));
        assertEquals('l', store.getGlobalType("Counter"));
        assertEquals(List.of("counter"), store.getGlobals());
    }

    @Test
    void missingTypeReadsFloatAndMissingNameReadsSpace() {
        // Value present, no type supplied: reads 'f' (documented DIFFERS in MwGlobalsStore).
        MwGlobalsStore store = new MwGlobalsStore(Map.of("mystery", 1.0f), null);
        assertEquals('f', store.getGlobalType("mystery"));
        // No value and no type: the variable does not exist.
        assertEquals(' ', store.getGlobalType("absent"));
    }

    @Test
    void absentNameReadsThrow() {
        MwGlobalsStore store = new MwGlobalsStore(Map.of(), Map.of());
        assertThrows(IllegalStateException.class, () -> store.getInt("absent"));
        assertThrows(IllegalStateException.class, () -> store.getFloat("absent"));
    }

    @Test
    void writesStampTheType() {
        MwGlobalsStore store = new MwGlobalsStore(null, null);
        store.setInt("x", 7);
        // setInt stores (float) 7 and stamps 'l'.
        assertEquals(7, store.getInt("x"));
        assertEquals(7.0f, store.getFloat("x"), 0.0f);
        assertEquals('l', store.getGlobalType("x"));
        store.setFloat("x", 1.5f);
        // setFloat stamps 'f'; getInt truncates (int) 1.5f = 1.
        assertEquals('f', store.getGlobalType("x"));
        assertEquals(1, store.getInt("x"));
        assertEquals(1.5f, store.getFloat("x"), 0.0f);
    }

    @Test
    void getGlobalsIsSorted() {
        MwGlobalsStore store = new MwGlobalsStore(Map.of("beta", 1.0f, "alpha", 2.0f), null);
        assertEquals(List.of("alpha", "beta"), store.getGlobals());
    }

    @Test
    void valuesSnapshotIsIsolatedBothWays() {
        MwGlobalsStore store = new MwGlobalsStore(Map.of("a", 1.0f), null);
        Map<String, Float> snapshot = store.values();
        snapshot.put("a", 99.0f);
        snapshot.put("b", 2.0f);
        // Mutating the snapshot must not reach the store.
        assertEquals(1.0f, store.getFloat("a"), 0.0f);
        assertThrows(IllegalStateException.class, () -> store.getFloat("b"));
        store.setInt("a", 5);
        // Mutating the store must not reach the earlier snapshot.
        assertEquals(99.0f, snapshot.get("a"), 0.0f);
        assertEquals(new TreeMap<>(Map.of("a", 5.0f)), store.values());
    }

    @Test
    void resetToReplacesStoreAndMirror() {
        Map<String, Float> mirror = new TreeMap<>();
        MwGlobalsStore store = new MwGlobalsStore(
            Map.of("counter", 41.0f), Map.of("counter", 'l'));
        store.mirrorTo(mirror);
        store.setFloat("scriptcreated", 9f);
        assertEquals(9.0f, mirror.get("scriptcreated"), 0.0f);
        // New-game reseed replaces: the script-created global vanishes
        // from store and mirror; seeded values take the new defaults.
        store.resetTo(Map.of("counter", 1.0f, "fresh", 2.0f), Map.of("counter", 'l'));
        assertEquals(1.0f, store.getFloat("counter"), 0.0f);
        assertEquals(2.0f, store.getFloat("fresh"), 0.0f);
        assertEquals('l', store.getGlobalType("counter"));
        assertEquals(' ', store.getGlobalType("scriptcreated"));
        assertThrows(IllegalStateException.class, () -> store.getFloat("scriptcreated"));
        assertEquals(new TreeMap<>(Map.of("counter", 1.0f, "fresh", 2.0f)), mirror);
        // Null reseed empties both maps.
        store.resetTo(null, null);
        assertTrue(store.values().isEmpty());
        assertTrue(mirror.isEmpty());
    }
}

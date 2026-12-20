package io.github.jvmmw.luasvc;

import io.github.jvmmw.lua.SettingsBindings;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** In-memory section store semantics (storage.cpp @ f4bec41). */
class LuaSectionStoresTest {
    @Test
    void setGetAndEraseOnNull() {
        LuaSectionStores.InMemoryStore store = LuaSectionStores.playerStore();
        assertNull(store.get("s", "k"));
        store.set("s", "k", 7);
        assertEquals(7, store.get("s", "k"));
        // storage.cpp:90-97: a nil value erases the key.
        store.set("s", "k", null);
        assertNull(store.get("s", "k"));
    }

    @Test
    void sectionValuesCopyIsIsolated() {
        LuaSectionStores.InMemoryStore store = LuaSectionStores.globalStore();
        store.set("s", "k", "v");
        Map<String, Object> copy = store.sectionValues("s");
        copy.put("k", "changed");
        copy.put("extra", 1);
        assertEquals("v", store.get("s", "k"));
        assertNull(store.get("s", "extra"));
    }

    @Test
    void resetReplacesAndNullClears() {
        LuaSectionStores.InMemoryStore store = new LuaSectionStores.InMemoryStore();
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("a", 1);
        store.reset("s", values);
        // reset copies: later caller mutation must not leak in.
        values.put("a", 2);
        assertEquals(1, store.get("s", "a"));
        store.reset("s", null);
        assertNull(store.get("s", "a"));
        assertTrue(store.sectionValues("s").isEmpty());
    }

    @Test
    void lifeTimeDefaultsPersistentAndStoresOverride() {
        LuaSectionStores.InMemoryStore store = LuaSectionStores.globalStore();
        assertEquals(SettingsBindings.LIFE_TIME_PERSISTENT, store.lifeTime("s"));
        store.setLifeTime("s", SettingsBindings.LIFE_TIME_TEMPORARY);
        assertEquals(SettingsBindings.LIFE_TIME_TEMPORARY, store.lifeTime("s"));
        assertEquals(SettingsBindings.LIFE_TIME_PERSISTENT, store.lifeTime("other"));
    }

    @Test
    void sectionNamesKeepInsertionOrderAndFactoriesAreFresh() {
        LuaSectionStores.InMemoryStore store = LuaSectionStores.playerStore();
        store.set("b", "k", 1);
        store.set("a", "k", 2);
        assertEquals(java.util.List.of("b", "a"), store.sectionNames());
        assertTrue(store.active());
        assertNull(LuaSectionStores.globalStore().get("b", "k"));
    }
}

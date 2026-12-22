package io.github.jvmmw.lua;

import io.github.sosgames.engine.lua.LuaHost;
import io.github.sosgames.engine.lua.LuaOutput;
import io.github.sosgames.engine.lua.LuaScriptException;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** openmw.storage (components/lua/storage.cpp @ f4bec41) over fake stores. */
class SettingsBindingsTest {
    private int counter;

    /** In-memory Store mirroring Section set/reset semantics (storage.cpp:86-116). */
    private static final class FakeStore implements SettingsBindings.Store {
        final Map<String, Map<String, Object>> sections = new LinkedHashMap<>();
        final Map<String, Integer> lifeTimes = new LinkedHashMap<>();
        boolean active = true;

        @Override public boolean active() { return active; }

        @Override public Object get(String section, String key) {
            return sections.getOrDefault(section, Map.of()).get(key);
        }

        @Override public void set(String section, String key, Object value) {
            Map<String, Object> values = sections.computeIfAbsent(section, s -> new LinkedHashMap<>());
            if (value != null) {
                values.put(key, value);
            } else {
                values.remove(key);
            }
        }

        @Override public Map<String, Object> sectionValues(String section) {
            return sections.getOrDefault(section, Map.of());
        }

        @Override public List<String> sectionNames() { return new ArrayList<>(sections.keySet()); }

        @Override public void reset(String section, Map<String, Object> values) {
            if (values == null) {
                sections.remove(section);
            } else {
                sections.put(section, new LinkedHashMap<>(values));
            }
        }

        @Override public int lifeTime(String section) {
            return lifeTimes.getOrDefault(section, SettingsBindings.LIFE_TIME_PERSISTENT);
        }

        @Override public void setLifeTime(String section, int lifeTime) {
            lifeTimes.put(section, lifeTime);
        }
    }

    private final FakeStore global = new FakeStore();
    private final FakeStore player = new FakeStore();

    private List<Object> eval(SettingsBindings bindings, String source) {
        LuaHost host = new LuaHost();
        host.setOutput(LuaOutput.discard());
        bindings.register(host);
        return host.load("t" + (++counter) + ".lua", source).returns();
    }

    private SettingsBindings playerMode() {
        return new SettingsBindings(global, player, SettingsBindings.Mode.PLAYER);
    }

    @Test
    void lifeTimeAndPlayerRoundTrip() {
        // storage.cpp:22-30 + storage.hpp:84-89: Persistent/GameSession/
        // Temporary are the enum ordinals 0/1/2.
        List<Object> values = eval(playerMode(),
                "return openmw.storage.LIFE_TIME.Persistent, openmw.storage.LIFE_TIME.GameSession, "
                        + "openmw.storage.LIFE_TIME.Temporary");
        assertEquals(0L, ((Number) values.get(0)).longValue());
        assertEquals(1L, ((Number) values.get(1)).longValue());
        assertEquals(2L, ((Number) values.get(2)).longValue());

        eval(playerMode(), "openmw.storage.playerSectionSet('SettingsTest', 'Greeting', 'Hello')");
        assertEquals("Hello", eval(playerMode(),
                "return openmw.storage.playerSectionGet('SettingsTest', 'Greeting')").get(0));
        // Snapshot read: playerSection returns the asTable copy (storage.cpp:118-125).
        assertEquals("Hello", eval(playerMode(),
                "return openmw.storage.playerSection('SettingsTest').Greeting").get(0));
        assertNull(eval(playerMode(), "return openmw.storage.playerSectionGet('SettingsTest', 'Nope')").get(0));
    }

    @Test
    void globalIsReadOnlyInPlayerMode() {
        global.set("G", "k", "v");
        assertEquals("v", eval(playerMode(), "return openmw.storage.globalSectionGet('G', 'k')").get(0));
        // storage.cpp:200-202: PLAYER-mode globalSection is read-only, so
        // no flattened setter is registered for it.
        assertNull(eval(playerMode(), "return openmw.storage.globalSectionSet").get(0));
        assertNull(eval(playerMode(), "return openmw.storage.globalSectionReset").get(0));
    }

    @Test
    void resetAndLifeTimeOps() {
        eval(playerMode(), "openmw.storage.playerSectionSet('S', 'old', 1)");
        eval(playerMode(), "openmw.storage.playerSectionReset('S', {A=10, B='x'})");
        // setAll replaces wholesale (storage.cpp:103-116): 'old' is gone.
        assertNull(eval(playerMode(), "return openmw.storage.playerSectionGet('S', 'old')").get(0));
        assertEquals(10L, ((Number) eval(playerMode(),
                "return openmw.storage.playerSectionGet('S', 'A')").get(0)).longValue());
        eval(playerMode(), "openmw.storage.playerSectionReset('S')");
        assertTrue(player.sectionValues("S").isEmpty());
        // removeOnExit == setLifeTime(Temporary) (storage.cpp:154-158).
        eval(playerMode(), "openmw.storage.playerSectionRemoveOnExit('S')");
        assertEquals(SettingsBindings.LIFE_TIME_TEMPORARY, player.lifeTime("S"));
        eval(playerMode(), "openmw.storage.playerSectionSetLifeTime('S', openmw.storage.LIFE_TIME.GameSession)");
        assertEquals(SettingsBindings.LIFE_TIME_GAME_SESSION, player.lifeTime("S"));
    }

    @Test
    void allSectionsAndModes() {
        player.set("A", "k", 1L);
        player.set("B", "k", 2L);
        Object all = eval(playerMode(), "return openmw.storage.allPlayerSections()").get(0);
        assertEquals(2, ((Map<?, ?>) all).size());
        assertEquals(1L, ((Number) ((Map<?, ?>) ((Map<?, ?>) all).get("A")).get("k")).longValue());

        // GLOBAL mode (storage.cpp:171-181): mutable global, no player side.
        SettingsBindings globalMode = new SettingsBindings(global, player, SettingsBindings.Mode.GLOBAL);
        assertEquals("function", eval(globalMode, "return type(openmw.storage.globalSectionSet)").get(0));
        assertNull(eval(globalMode, "return openmw.storage.playerSection").get(0));
        eval(globalMode, "openmw.storage.globalSectionSet('G2', 'k', 'v2')");
        assertEquals("v2", global.get("G2", "k"));

        // LOAD mode (storage.cpp:225-234): read-only playerSection only.
        SettingsBindings loadMode = new SettingsBindings(global, player, SettingsBindings.Mode.LOAD);
        player.set("L", "k", "lv");
        assertEquals("lv", eval(loadMode, "return openmw.storage.playerSection('L').k").get(0));
        assertNull(eval(loadMode, "return openmw.storage.playerSectionSet").get(0));
        assertNull(eval(loadMode, "return openmw.storage.globalSection").get(0));
    }

    @Test
    void inactiveStorageThrows() {
        // storage.hpp:127-131: "Trying to access inactive storage".
        player.active = false;
        LuaScriptException ex = assertThrows(LuaScriptException.class,
                () -> eval(playerMode(), "return openmw.storage.playerSection('S')"));
        assertTrue(ex.getMessage().contains("Trying to access inactive storage"), ex.getMessage());
    }

    @Test
    void defaultsAreEmptyAndActive() {
        SettingsBindings bindings = new SettingsBindings();
        assertEquals(0L, ((Number) eval(bindings,
                "return openmw.storage.LIFE_TIME.Persistent").get(0)).longValue());
        // An empty section still carries its methods (Section usertype):
        // no data keys, but get() exists and reads nil.
        Object empty = eval(bindings, "return openmw.storage.playerSection('X')").get(0);
        assertTrue(empty instanceof Map<?, ?> map && !map.containsKey("k"));
        assertEquals("function",
            eval(bindings, "return type(openmw.storage.playerSection('X').get)").get(0));
        assertNull(eval(bindings, "return openmw.storage.playerSectionGet('X', 'k')").get(0));
    }
}

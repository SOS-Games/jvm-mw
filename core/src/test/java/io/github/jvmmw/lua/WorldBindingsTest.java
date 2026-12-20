package io.github.jvmmw.lua;

import io.github.sosgames.engine.lua.LuaHost;
import io.github.sosgames.engine.lua.LuaOutput;
import io.github.sosgames.engine.lua.LuaScriptException;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** World table (worldbindings.cpp @ f4bec41) over fake callbacks. */
class WorldBindingsTest {
    private int counter;
    private final List<String> calls = new ArrayList<>();

    private final WorldBindings.Callbacks fake = new WorldBindings.Callbacks() {
        @Override public boolean gameInitialized() { return true; }
        @Override public void advanceTime(double h) { calls.add("advance=" + h); }
        @Override public void pause(String tag) { calls.add("pause=" + tag); }
        @Override public List<String> pausedTags() { return List.of("paused", "menu"); }
        @Override public Map<String, Object> cellByName(String n) {
            return Map.of("handle", 4L, "name", n);
        }
        @Override public Map<String, Object> createObject(String id, int count) {
            calls.add("create=" + id + ":" + count);
            return Map.of("handle", 8L, "recordId", id);
        }
        @Override public void vfxSpawn(String model, double[] pos, String texture, double scale,
                                       boolean magic, boolean ambient, String id, boolean loop) {
            // pos z 30 + scale 2 = 32 shows both options crossed over.
            calls.add("vfx:" + pos[2] + ":" + scale + ":" + magic + ":" + ambient + ":" + texture);
        }
    };

    private List<Object> eval(String source) {
        LuaHost host = new LuaHost();
        host.setOutput(LuaOutput.discard());
        new WorldBindings(fake).register(host);
        return host.load("t" + (++counter) + ".lua", source).returns();
    }

    @Test
    void advanceTimeOnlyGoesForward() {
        // worldbindings.cpp:75-76.
        LuaScriptException ex = assertThrows(LuaScriptException.class,
                () -> eval("openmw.world.advanceTime(0)"));
        assertTrue(ex.getMessage().contains("Time may only be advanced forward"), ex.getMessage());
        eval("openmw.world.advanceTime(1.5)");
        assertEquals(List.of("advance=1.5"), calls);
    }

    @Test
    void pauseDefaultsTagToPaused() {
        // worldbindings.cpp:90 value_or("paused").
        eval("openmw.world.pause()");
        eval("openmw.world.pause('menu')");
        assertEquals(List.of("pause=paused", "pause=menu"), calls);
        // getPausedTags maps each tag to itself (93-98).
        Object tags = eval("return openmw.world.getPausedTags()").get(0);
        assertEquals("menu", ((Map<?, ?>) tags).get("menu"));
        assertEquals(2, ((Map<?, ?>) tags).size());
    }

    @Test
    void createObjectDefaultsCountToOne() {
        // worldbindings.cpp:175 count.value_or(1).
        eval("openmw.world.createObject('iron candle')");
        assertEquals(List.of("create=iron candle:1"), calls);
    }

    @Test
    void vfxSpawnOptionsDefaults() {
        // animationbindings.cpp:304-309 defaults with only scale given:
        // pos {10,20,30}, scale 2 -> magic true, ambient true, texture "".
        eval("openmw.world.vfx.spawn('model', {10,20,30}, {scale=2})");
        assertEquals(List.of("vfx:30.0:2.0:true:true:"), calls);
    }

    @Test
    void defaultsBlockCreationUntilInitialized() {
        // Default-backed: gameInitialized false, so createObject throws
        // (worldbindings.cpp:60-65) and cell getters return nil.
        LuaHost host = new LuaHost();
        host.setOutput(LuaOutput.discard());
        new WorldBindings().register(host);
        LuaScriptException ex = assertThrows(LuaScriptException.class,
                () -> host.load("d1.lua", "openmw.world.createObject('x')"));
        assertTrue(ex.getMessage().contains("fully initialized"), ex.getMessage());
        assertEquals(null, host.load("d2.lua", "return openmw.world.getCellByName('x')").returns().get(0));
    }
}

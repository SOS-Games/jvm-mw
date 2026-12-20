package io.github.jvmmw.lua;

import io.github.jvmmw.settings.SettingsCatalog;
import io.github.jvmmw.settings.SettingsStore;
import io.github.sosgames.engine.lua.LuaBindings;
import io.github.sosgames.engine.lua.LuaHost;
import io.github.sosgames.engine.lua.LuaOutput;
import io.github.sosgames.engine.lua.LuaScriptException;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** openmw.core (corebindings.cpp @ f4bec41) over a fake seam. */
class CoreBindingsTest {
    private int counter;
    private final List<Object> events = new ArrayList<>();
    private int quitCount;

    private final class Fake implements CoreBindings.CoreSeam {
        boolean menu;
        boolean load;
        boolean global;
        boolean loaded = true;

        @Override public List<String> contentFiles() { return List.of("Morrowind.esm", "Tribunal.esm"); }
        @Override public double simulationTime() { return 12.5; }
        @Override public double simulationTimeScale() { return 2.0; }
        @Override public double gameTime() { return 100.0; }
        @Override public double gameTimeScale() { return 1.5; }
        @Override public boolean worldPaused() { return true; }
        @Override public double realFrameDuration() { return 0.016; }
        @Override public int gameDifficulty() { return 0; }
        @Override public Object gmst(String setting) {
            return switch (setting) {
                case "fMin" -> 1.5;
                case "iCount" -> 42L;
                case "sName" -> "x";
                default -> null;
            };
        }
        @Override public void quit() { quitCount++; }
        @Override public void sendGlobalEvent(String name, Object data) { events.add(name); events.add(data); }
        @Override public boolean gameLoaded() { return loaded; }
        @Override public boolean menuContext() { return menu; }
        @Override public boolean loadContext() { return load; }
        @Override public boolean globalContext() { return global; }
        @Override public Consumer<LuaBindings> magicInstaller() {
            return api -> api.function("x", args -> 7L);
        }
    }

    private final Fake fake = new Fake();

    private List<Object> eval(String source) {
        return eval(new CoreBindings(fake), source);
    }

    private List<Object> eval(CoreBindings bindings, String source) {
        LuaHost host = new LuaHost();
        host.setOutput(LuaOutput.discard());
        bindings.register(host);
        return host.load("t" + (++counter) + ".lua", source).returns();
    }

    private static long asLong(Object value) {
        return ((Number) value).longValue();
    }

    private static double asDouble(Object value) {
        return ((Number) value).doubleValue();
    }

    @Test
    void apiRevisionAndContentFiles() {
        // corebindings.cpp:84 + CMakeLists.txt:85: revision 129.
        assertEquals(129L, asLong(eval("return openmw.core.API_REVISION").get(0)));
        List<?> list = (List<?>) eval("return openmw.core.contentFiles.list()").get(0);
        // corebindings.cpp:41: each entry lowerCase()d (lower.hpp: A-Z only).
        assertEquals(List.of("morrowind.esm", "tribunal.esm"), list);
        // indexOf: ciEqual match -> toLuaIndex(i) = i+1 (util.hpp:18-21);
        // Tribunal is i=1, so 2. Miss -> nil.
        assertEquals(2L, asLong(eval("return openmw.core.contentFiles.indexOf('TRIBUNAL.ESM')").get(0)));
        assertNull(eval("return openmw.core.contentFiles.indexOf('nope.esm')").get(0));
        assertEquals(true, eval("return openmw.core.contentFiles.has('MORROWIND.ESM')").get(0));
        assertEquals(false, eval("return openmw.core.contentFiles.has('x.esm')").get(0));
    }

    @Test
    void getFormIdSerializesAndThrows() {
        // corebindings.cpp:90: FormId{0x123, contentIndex 1} (Tribunal is
        // the 2nd file, i=1): value = 0x123 | (1 << 24) = 0x1000123,
        // serialized "FormId:0x1000123" (refid.cpp:116, formid.cpp:17,26).
        assertEquals("FormId:0x1000123", eval("return openmw.core.getFormId('Tribunal.esm', 291)").get(0));
        LuaScriptException ex = assertThrows(LuaScriptException.class,
                () -> eval("return openmw.core.getFormId('nope.esm', 1)"));
        assertTrue(ex.getMessage().contains("Content file not found: nope.esm"), ex.getMessage());
        // formid.cpp:15-16: top byte of the index set is rejected.
        LuaScriptException bad = assertThrows(LuaScriptException.class,
                () -> eval("return openmw.core.getFormId('Morrowind.esm', 16777216)"));
        assertTrue(bad.getMessage().contains("Invalid FormId index value: 16777216"), bad.getMessage());
    }

    @Test
    void timeBindingsAndQuit() {
        List<Object> values = eval("return openmw.core.getSimulationTime(), openmw.core.getSimulationTimeScale(), "
                + "openmw.core.getGameTime(), openmw.core.getGameTimeScale(), openmw.core.isWorldPaused(), "
                + "openmw.core.getRealFrameDuration(), openmw.core.getRealTime() > 0");
        assertEquals(12.5, asDouble(values.get(0)), 1e-9);
        assertEquals(2.0, asDouble(values.get(1)), 1e-9);
        assertEquals(100.0, asDouble(values.get(2)), 1e-9);
        assertEquals(1.5, asDouble(values.get(3)), 1e-9);
        assertEquals(true, values.get(4));
        assertEquals(0.016, asDouble(values.get(5)), 1e-9);
        assertEquals(true, values.get(6));
        eval("openmw.core.quit()");
        assertEquals(1, quitCount);
    }

    @Test
    void gmstAndSubpackageSeam() {
        assertEquals(1.5, asDouble(eval("return openmw.core.getGMST('fMin')").get(0)), 1e-9);
        assertEquals(42L, asLong(eval("return openmw.core.getGMST('iCount')").get(0)));
        assertEquals("x", eval("return openmw.core.getGMST('sName')").get(0));
        assertNull(eval("return openmw.core.getGMST('missing')").get(0));
        // Sub-package installer seam (corebindings.cpp:101-121).
        assertEquals(7L, asLong(eval("return openmw.core.magic.x()").get(0)));
    }

    @Test
    void sendGlobalEventMenuGate() {
        eval("openmw.core.sendGlobalEvent('Ev', {n=3})");
        assertEquals("Ev", events.get(0));
        assertEquals(3L, asLong(((java.util.Map<?, ?>) events.get(1)).get("n")));
        // Menu context with no game loaded: corebindings.cpp:159-162.
        fake.menu = true;
        fake.loaded = false;
        LuaScriptException ex = assertThrows(LuaScriptException.class,
                () -> eval("openmw.core.sendGlobalEvent('Ev', 1)"));
        assertTrue(ex.getMessage().contains("Can't send global events when no game is loaded"), ex.getMessage());
    }

    @Test
    void contextOmissions() {
        // Load context (corebindings.cpp:93): no quit/GMST, but
        // API_REVISION, contentFiles and difficulty stay (84,85,171).
        fake.load = true;
        assertNull(eval("return openmw.core.quit").get(0));
        assertNull(eval("return openmw.core.getGMST").get(0));
        assertEquals(129L, asLong(eval("return openmw.core.API_REVISION").get(0)));
        assertEquals(0L, asLong(eval("return openmw.core.getGameDifficulty()").get(0)));
        fake.load = false;
        // Global context (corebindings.cpp:72-73): no getRealFrameDuration.
        fake.global = true;
        assertNull(eval("return openmw.core.getRealFrameDuration").get(0));
        fake.global = false;
        assertEquals(0.016, asDouble(eval("return openmw.core.getRealFrameDuration()").get(0)), 1e-9);
    }

    @Test
    void settingsStoreBacksDifficulty() {
        SettingsStore store = new SettingsStore(SettingsCatalog.slice1());
        // Catalog default Game/difficulty = 0; setInt -25 is inside the
        // declaration clamp -500..500 (game.hpp:27), so it sticks.
        CoreBindings bindings = CoreBindings.withSettingsStore(store, fake);
        assertEquals(0L, asLong(eval(bindings, "return openmw.core.getGameDifficulty()").get(0)));
        store.setInt("difficulty", "Game", -25);
        assertEquals(-25L, asLong(eval(bindings, "return openmw.core.getGameDifficulty()").get(0)));
    }

    @Test
    void defaultsAreSafe() {
        CoreBindings bindings = new CoreBindings();
        assertEquals(129L, asLong(eval(bindings, "return openmw.core.API_REVISION").get(0)));
        assertTrue(((List<?>) eval(bindings, "return openmw.core.contentFiles.list()").get(0)).isEmpty());
        assertNull(eval(bindings, "return openmw.core.getGMST('fMin')").get(0));
        assertEquals(0L, asLong(eval(bindings, "return openmw.core.getGameDifficulty()").get(0)));
        assertEquals(2L, asLong(eval(bindings, "return type(openmw.core.getRealTime()) == 'number' and 2 or 0").get(0)));
    }
}

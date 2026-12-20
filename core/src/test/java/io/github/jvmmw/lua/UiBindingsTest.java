package io.github.jvmmw.lua;

import io.github.jvmmw.settings.SettingsCatalog;
import io.github.jvmmw.settings.SettingsStore;
import io.github.sosgames.engine.lua.LuaHost;
import io.github.sosgames.engine.lua.LuaOutput;
import io.github.sosgames.engine.lua.LuaScriptException;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** openmw.ui (uibindings.cpp @ f4bec41) over a fake seam. */
class UiBindingsTest {
    private int counter;

    private static final class Fake implements UiBindings.UiSeam {
        boolean hud = true;
        String consoleMode = "Default";
        UiBindings.ShowMode lastShowMode;
        String lastMessage;
        UiBindings.Color lastConsoleColor;
        Object lastSelected = "unset";
        boolean lastInteractive = true;
        final List<String> layers = new ArrayList<>(List.of("Bottom", "Middle", "Top"));
        final List<String> stack = new ArrayList<>(List.of("Interface"));
        Map<String, Object> lastPage;
        String lastDisabledWindow;
        boolean lastDisabled;

        @Override public boolean hudVisible() { return hud; }
        @Override public void setHudVisible(boolean visible) { hud = visible; }
        @Override public int defaultFontSize() { return 14; }
        @Override public double menuTransparency() { return 0.5; }
        @Override public void showMessage(String message, UiBindings.ShowMode mode) {
            lastMessage = message;
            lastShowMode = mode;
        }
        @Override public void printToConsole(String message, UiBindings.Color color) {
            lastMessage = message;
            lastConsoleColor = color;
        }
        @Override public void setConsoleMode(String mode) { consoleMode = mode; }
        @Override public String consoleMode() { return consoleMode; }
        @Override public void setConsoleSelectedObject(Object object) { lastSelected = object; }
        @Override public int layerCount() { return layers.size(); }
        @Override public int layerIndexOf(String name) {
            int index = layers.indexOf(name);
            return index < 0 ? layers.size() : index;
        }
        @Override public void insertLayerAt(int index, String name, boolean interactive) {
            layers.add(index, name);
            lastInteractive = interactive;
        }
        @Override public Object registerTexture(String path, Object offset, Object size) {
            return "tex:" + path;
        }
        @Override public int screenWidth() { return 1920; }
        @Override public int screenHeight() { return 1080; }
        @Override public void registerSettingsPage(Map<String, Object> options) { lastPage = options; }
        @Override public List<String> uiModeStack() { return stack; }
        @Override public void setUiModeStack(List<String> modes, Object arg) {
            stack.clear();
            stack.addAll(modes);
        }
        @Override public List<String> allWindowIds() { return List.of("Hud", "Console"); }
        @Override public List<String> allowedWindowIds(String uiMode) { return List.of("Hud"); }
        @Override public void setWindowDisabled(String window, boolean disabled) {
            lastDisabledWindow = window;
            lastDisabled = disabled;
        }
        @Override public boolean windowVisible(String window) { return "Hud".equals(window); }
    }

    private final Fake fake = new Fake();

    private List<Object> eval(String source) {
        return eval(new UiBindings(fake), source);
    }

    private List<Object> eval(UiBindings bindings, String source) {
        LuaHost host = new LuaHost();
        host.setOutput(LuaOutput.discard());
        bindings.register(host);
        return host.load("t" + (++counter) + ".lua", source).returns();
    }

    private static double asDouble(Object value) {
        return ((Number) value).doubleValue();
    }

    @Test
    void hudFontAndTransparency() {
        assertEquals(true, eval("return openmw.ui._isHudVisible()").get(0));
        eval("openmw.ui._setHudVisibility(false)");
        assertEquals(false, fake.hud);
        assertEquals(14L, ((Number) eval("return openmw.ui._getDefaultFontSize()").get(0)).longValue());
        assertEquals(0.5, asDouble(eval("return openmw.ui._getMenuTransparency()").get(0)), 1e-9);
    }

    @Test
    void settingsStoreBacking() {
        SettingsStore store = new SettingsStore(SettingsCatalog.slice1());
        UiBindings bindings = UiBindings.withSettingsStore(store, fake);
        // Catalog defaults: GUI/font size 16, GUI/menu transparency 0.84.
        assertEquals(16L, ((Number) eval(bindings, "return openmw.ui._getDefaultFontSize()").get(0)).longValue());
        assertEquals(0.84, asDouble(eval(bindings, "return openmw.ui._getMenuTransparency()").get(0)), 1e-6);
        store.setInt("font size", "GUI", 13);
        assertEquals(13L, ((Number) eval(bindings, "return openmw.ui._getDefaultFontSize()").get(0)).longValue());
        // No Video/resolution keys in the slice catalog: delegate 1920x1080.
        Object size = eval(bindings, "return openmw.ui.screenSize()").get(0);
        assertEquals(1920.0, asDouble(((Map<?, ?>) size).get("x")), 1e-9);
        assertEquals(1080.0, asDouble(((Map<?, ?>) size).get("y")), 1e-9);
    }

    @Test
    void showMessageModes() {
        // uibindings.cpp:83-94: default IfPossible; true->Only; false->Never.
        eval("openmw.ui.showMessage('a')");
        assertEquals(UiBindings.ShowMode.IF_POSSIBLE, fake.lastShowMode);
        eval("openmw.ui.showMessage('b', {showInDialogue=true})");
        assertEquals(UiBindings.ShowMode.ONLY, fake.lastShowMode);
        eval("openmw.ui.showMessage('c', {showInDialogue=false})");
        assertEquals(UiBindings.ShowMode.NEVER, fake.lastShowMode);
        assertEquals("c", fake.lastMessage);
    }

    @Test
    void consoleColorsAndMode() {
        // windowmanager.hpp:176-179 + color.cpp:25-41: Error #FF2222 ->
        // r=255/255=1, g=b=0x22/255=34/255, a=1.
        Object error = eval("return openmw.ui.CONSOLE_COLOR.Error").get(0);
        assertEquals(1.0, asDouble(((Map<?, ?>) error).get("r")), 1e-9);
        assertEquals(34.0 / 255.0, asDouble(((Map<?, ?>) error).get("g")), 1e-6);
        assertEquals(1.0, asDouble(((Map<?, ?>) error).get("a")), 1e-9);
        eval("openmw.ui.printToConsole('hi', {r=1, g=0, b=0, a=1})");
        assertEquals(new UiBindings.Color(1, 0, 0, 1), fake.lastConsoleColor);
        eval("openmw.ui.printToConsole('plain')");
        assertEquals(new UiBindings.Color(1, 1, 1, 1), fake.lastConsoleColor);
        eval("openmw.ui.setConsoleMode('Extended')");
        assertEquals("Extended", eval("return openmw.ui.getConsoleMode()").get(0));
        eval("openmw.ui.setConsoleSelectedObject(nil)");
        assertNull(fake.lastSelected);
    }

    @Test
    void layersIndexInsert() {
        // 0-based Middle is i=1 -> toLuaIndex = 2 (uibindings.cpp:147-153).
        assertEquals(2L, ((Number) eval("return openmw.ui.layers.indexOf('Middle')").get(0)).longValue());
        assertNull(eval("return openmw.ui.layers.indexOf('Nope')").get(0));
        // insertAfter inserts at i+1 (uibindings.cpp:154-166).
        eval("openmw.ui.layers.insertAfter('Middle', 'New', {interactive=false})");
        assertEquals(List.of("Bottom", "Middle", "New", "Top"), fake.layers);
        assertEquals(false, fake.lastInteractive);
        eval("openmw.ui.layers.insertBefore('Bottom', 'First')");
        assertEquals(List.of("First", "Bottom", "Middle", "New", "Top"), fake.layers);
        assertEquals(true, fake.lastInteractive);
        LuaScriptException ex = assertThrows(LuaScriptException.class,
                () -> eval("openmw.ui.layers.insertAfter('Nope', 'X')"));
        assertTrue(ex.getMessage().contains("Couldn't insert after non-existent layer Nope"), ex.getMessage());
    }

    @Test
    void typeAlignmentTextureScreenSize() {
        // util.cpp:36-44 inverted at uibindings.cpp:205-208.
        assertEquals("LuaTextEdit", eval("return openmw.ui.TYPE.TextEdit").get(0));
        assertEquals("LuaWidget", eval("return openmw.ui.TYPE.Widget").get(0));
        // alignment.hpp:10-12: Start=0, Center=1, End=2.
        assertEquals(2L, ((Number) eval("return openmw.ui.ALIGNMENT.End").get(0)).longValue());
        assertEquals("tex:icons/x.dds", eval("return openmw.ui.texture({path='icons/x.dds'})").get(0));
        LuaScriptException ex = assertThrows(LuaScriptException.class,
                () -> eval("return openmw.ui.texture({})"));
        assertTrue(ex.getMessage().contains("Invalid texture path"), ex.getMessage());
        Object size = eval("return openmw.ui.screenSize()").get(0);
        assertEquals(1920.0, asDouble(((Map<?, ?>) size).get("x")), 1e-9);
        assertEquals(1080.0, asDouble(((Map<?, ?>) size).get("y")), 1e-9);
    }

    @Test
    void uiModesAndWindows() {
        // uibindings.cpp:25-58 lists 32 mode names; _getAllUiModes maps
        // each name to itself (238-243).
        Object modes = eval("return openmw.ui._getAllUiModes()").get(0);
        assertEquals(32, ((Map<?, ?>) modes).size());
        assertEquals("Interface", ((Map<?, ?>) modes).get("Interface"));
        assertEquals(List.of("Interface"), eval("return openmw.ui._getUiModeStack()").get(0));
        eval("openmw.ui._setUiModeStack({'Interface', 'Container'})");
        assertEquals(List.of("Interface", "Container"), fake.stack);
        LuaScriptException ex = assertThrows(LuaScriptException.class,
                () -> eval("openmw.ui._setUiModeStack({'Bogus'})"));
        assertTrue(ex.getMessage().contains("unknown UI mode: Bogus"), ex.getMessage());
        assertEquals("Hud", ((Map<?, ?>) eval("return openmw.ui._getAllowedWindows('Interface')").get(0)).get("Hud"));
        assertThrows(LuaScriptException.class, () -> eval("return openmw.ui._getAllowedWindows('Bogus')"));
        assertEquals("Console", ((Map<?, ?>) eval("return openmw.ui._getAllWindowIds()").get(0)).get("Console"));
        assertEquals(true, eval("return openmw.ui._isWindowVisible('Hud')").get(0));
        eval("openmw.ui._setWindowDisabled('Hud', true)");
        assertEquals("Hud", fake.lastDisabledWindow);
        assertEquals(true, fake.lastDisabled);
    }

    @Test
    void settingsPageRegistration() {
        eval("openmw.ui.registerSettingsPage({name='My Page'})");
        assertEquals("My Page", fake.lastPage.get("name"));
    }

    @Test
    void defaultsAreSafe() {
        UiBindings bindings = new UiBindings();
        assertEquals(true, eval(bindings, "return openmw.ui._isHudVisible()").get(0));
        assertEquals(16L, ((Number) eval(bindings, "return openmw.ui._getDefaultFontSize()").get(0)).longValue());
        assertEquals(0.84, asDouble(eval(bindings, "return openmw.ui._getMenuTransparency()").get(0)), 1e-6);
        assertTrue(((List<?>) eval(bindings, "return openmw.ui._getUiModeStack()").get(0)).isEmpty());
        assertNull(eval(bindings, "return openmw.ui.layers.indexOf('X')").get(0));
    }
}

package io.github.jvmmw.lua;

import io.github.sosgames.engine.lua.LuaHost;
import io.github.sosgames.engine.lua.LuaOutput;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Input table (inputbindings.cpp @ f4bec41) over fake callbacks. */
class InputBindingsTest {
    private int counter;

    private final InputBindings.Callbacks fake = new InputBindings.Callbacks() {
        @Override public int keyStateLength() { return 512; }
        @Override public boolean isKeyDown(int code) { return code == 4; }
        // KMOD_LSHIFT (1) | KMOD_RCTRL (128).
        @Override public int modifiers() { return 129; }
        @Override public double actionValue(int action) { return action == 44 ? 0.75 : 0; }
        @Override public List<Map<String, Object>> actions() {
            return List.of(Map.of("key", "jump", "name", "Jump"));
        }
    };

    private List<Object> eval(String source) {
        LuaHost host = new LuaHost();
        host.setOutput(LuaOutput.discard());
        new InputBindings(fake).register(host);
        return host.load("t" + (++counter) + ".lua", source).returns();
    }

    @Test
    void constantsMatchOpenMwTables() {
        // SDL scancodes: A=4, _1=30, _0=39, F1=58 (SDL_scancode.h pin).
        assertEquals(4L, ((Number) eval("return openmw.input.KEY.A").get(0)).longValue());
        assertEquals(39L, ((Number) eval("return openmw.input.KEY._0").get(0)).longValue());
        // MWInput ids (actions.hpp): Jump=11, Sneak=24, TogglePOV=30.
        assertEquals(11L, ((Number) eval("return openmw.input.ACTION.Jump").get(0)).longValue());
        assertEquals(30L, ((Number) eval("return openmw.input.ACTION.TogglePOV").get(0)).longValue());
        // Controller axes: MAX 6 + LookUpDown action 44 = 50 (inputbindings.cpp:366).
        assertEquals(50L, ((Number) eval("return openmw.input.CONTROLLER_AXIS.LookUpDown").get(0)).longValue());
        // CONTROL_SWITCH strings (inputbindings.cpp:321).
        assertEquals("playermagic", eval("return openmw.input.CONTROL_SWITCH.Magic").get(0));
    }

    @Test
    void keyPressedChecksRangeFirst() {
        // inputbindings.cpp:229-232: 0 <= code < max and state set.
        assertEquals(true, eval("return openmw.input.isKeyPressed(openmw.input.KEY.A)").get(0));
        assertEquals(false, eval("return openmw.input.isKeyPressed(9999)").get(0));
        assertEquals(false, eval("return openmw.input.isKeyPressed(-1)").get(0));
    }

    @Test
    void modifiersUseKmodMasks() {
        // mod 129 = 1 (LSHIFT) + 128 (RCTRL): SHIFT mask 3 hits, CTRL mask 192 hits,
        // ALT mask 768 and GUI mask 3072 miss (inputbindings.cpp:234-237).
        assertEquals(true, eval("return openmw.input.isShiftPressed()").get(0));
        assertEquals(true, eval("return openmw.input.isCtrlPressed()").get(0));
        assertEquals(false, eval("return openmw.input.isAltPressed()").get(0));
        assertEquals(false, eval("return openmw.input.isSuperPressed()").get(0));
    }

    @Test
    void actionAxisMapsThroughTwoTimesMinusOne() {
        // Axis 50 = MAX 6 + action 44; value 0.75 * 2 - 1 = 0.5 (inputbindings.cpp:254-255).
        assertEquals(0.5, ((Number) eval("return openmw.input.getAxisValue(50)").get(0)).doubleValue(), 1e-9);
    }

    @Test
    void keyEventSymbolRule() {
        // inputbindings.cpp:51-52: 1..255 keeps the char, else empty string.
        assertEquals("A", InputBindings.keySymbol(65));
        assertEquals("", InputBindings.keySymbol(0));
        assertEquals("", InputBindings.keySymbol(256));
        Map<String, Object> event = InputBindings.keyEventTable(65, 4, 0x0001 | 0x0040);
        assertEquals(true, event.get("withShift"));
        assertEquals(true, event.get("withCtrl"));
        assertEquals(false, event.get("withAlt"));
    }

    @Test
    void scriptCallbackRegistrationIsNotInstalled() {
        // SKIPPED: engine-lua cannot cross Lua functions into Java.
        assertNull(eval("return openmw.input.bindAction").get(0));
        assertNull(eval("return openmw.input.registerActionHandler").get(0));
        assertNull(eval("return openmw.input.registerTriggerHandler").get(0));
    }

    @Test
    void defaultsAreIdleAndUnpressed() {
        // Default-backed: idle true, key state length 0 so nothing is pressed.
        LuaHost host = new LuaHost();
        host.setOutput(LuaOutput.discard());
        new InputBindings().register(host);
        assertEquals(true, host.load("d1.lua", "return openmw.input.isIdle()").returns().get(0));
        assertEquals(false, host.load("d2.lua", "return openmw.input.isKeyPressed(4)").returns().get(0));
        assertEquals(0, ((List<?>) host.load("d3.lua", "return openmw.input.actions()").returns().get(0)).size());
    }
}

package io.github.jvmmw.ui;

import com.badlogic.gdx.Input;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Pure gamepad mapping: deadzone, edge triggers, auto-repeat. */
class GamepadNavTest {
    private static boolean[] buttons(int... pressed) {
        boolean[] out = new boolean[15];
        for (int b : pressed) {
            out[b] = true;
        }
        return out;
    }

    @Test
    void stickDeadzoneAndDirection() {
        List<Integer> keys = new ArrayList<>();
        GamepadNav nav = new GamepadNav(keys::add);
        nav.update(0.2f, 0.1f, buttons(), 0.016f);
        assertEquals(List.of(), keys);
        nav.update(0.9f, 0.1f, buttons(), 0.016f);
        assertEquals(List.of(Input.Keys.RIGHT), keys);
        nav.update(0.9f, -0.9f, buttons(), 0.016f); // tie goes horizontal, unchanged
        assertEquals(List.of(Input.Keys.RIGHT), keys);
        nav.update(0.0f, -0.9f, buttons(), 0.016f);
        assertEquals(List.of(Input.Keys.RIGHT, Input.Keys.UP), keys);
        nav.update(0.0f, 0.0f, buttons(), 0.016f);
        assertEquals(2, keys.size());
    }

    @Test
    void dpadEdgeAndAutoRepeat() {
        List<Integer> keys = new ArrayList<>();
        GamepadNav nav = new GamepadNav(keys::add);
        nav.update(0, 0, buttons(GamepadNav.DPAD_DOWN), 0.016f);
        assertEquals(List.of(Input.Keys.DOWN), keys);
        nav.update(0, 0, buttons(GamepadNav.DPAD_DOWN), 0.1f); // held, no repeat yet
        assertEquals(1, keys.size());
        for (int i = 0; i < 5; i++) {
            nav.update(0, 0, buttons(GamepadNav.DPAD_DOWN), 0.1f);
        }
        assertEquals(3, keys.size()); // repeats at 0.35s then every 0.12s while held
        nav.update(0, 0, buttons(), 0.016f);
        assertEquals(3, keys.size());
    }

    @Test
    void buttonsEdgeTriggered() {
        List<Integer> keys = new ArrayList<>();
        GamepadNav nav = new GamepadNav(keys::add);
        nav.update(0, 0, buttons(GamepadNav.BUTTON_A), 0.016f);
        nav.update(0, 0, buttons(GamepadNav.BUTTON_A), 0.016f);
        nav.update(0, 0, buttons(GamepadNav.BUTTON_A, GamepadNav.BUTTON_B), 0.016f);
        nav.update(0, 0, buttons(), 0.016f);
        nav.update(0, 0, buttons(GamepadNav.BUTTON_B), 0.016f);
        assertEquals(List.of(Input.Keys.ENTER, Input.Keys.ESCAPE, Input.Keys.ESCAPE), keys);
    }
}

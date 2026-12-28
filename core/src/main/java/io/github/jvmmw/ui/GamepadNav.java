package io.github.jvmmw.ui;

import com.badlogic.gdx.Input;

import java.util.function.IntConsumer;

/**
 * Pure gamepad-to-menu-navigation logic (standard GLFW gamepad
 * mapping): D-pad or left stick directions emit arrow keys with
 * edge trigger plus auto-repeat, A emits Enter (activate), B
 * emits Escape (back). The platform poller feeds raw state in;
 * the app routes keycodes into the UI stack. No platform calls
 * here, so the mapping is unit-testable headless.
 */
public final class GamepadNav {
    public static final int BUTTON_A = 0;
    public static final int BUTTON_B = 1;
    public static final int BUTTON_X = 2;
    public static final int BUTTON_Y = 3;
    public static final int BUTTON_BACK = 6;
    public static final int BUTTON_START = 7;
    public static final int DPAD_UP = 11;
    public static final int DPAD_DOWN = 12;
    public static final int DPAD_LEFT = 13;
    public static final int DPAD_RIGHT = 14;

    private static final float DEADZONE = 0.35f;
    private static final float REPEAT_DELAY = 0.35f;
    private static final float REPEAT_INTERVAL = 0.12f;

    private final IntConsumer keySink;
    private int heldDirection;
    private float directionTimer;
    private boolean prevA;
    private boolean prevB;

    public GamepadNav(IntConsumer keySink) {
        this.keySink = keySink;
    }

    /**
     * Feeds one pad sample. {@code buttons} indexes the standard
     * mapping constants above (short arrays read as released).
     */
    public void update(float axisX, float axisY, boolean[] buttons, float delta) {
        int direction = direction(axisX, axisY, buttons);
        if (direction != heldDirection) {
            heldDirection = direction;
            directionTimer = 0;
            if (direction != 0) {
                keySink.accept(direction);
            }
        } else if (direction != 0) {
            directionTimer += delta;
            if (directionTimer >= REPEAT_DELAY) {
                keySink.accept(direction);
                directionTimer = REPEAT_DELAY - REPEAT_INTERVAL;
            }
        }
        boolean a = button(buttons, BUTTON_A);
        if (a && !prevA) {
            keySink.accept(Input.Keys.ENTER);
        }
        prevA = a;
        boolean b = button(buttons, BUTTON_B);
        if (b && !prevB) {
            keySink.accept(Input.Keys.ESCAPE);
        }
        prevB = b;
    }

    private static boolean button(boolean[] buttons, int index) {
        return index < buttons.length && buttons[index];
    }

    /** Active direction keycode (0 = none); D-pad wins over the stick. */
    private static int direction(float axisX, float axisY, boolean[] buttons) {
        if (button(buttons, DPAD_UP)) {
            return Input.Keys.UP;
        }
        if (button(buttons, DPAD_DOWN)) {
            return Input.Keys.DOWN;
        }
        if (button(buttons, DPAD_LEFT)) {
            return Input.Keys.LEFT;
        }
        if (button(buttons, DPAD_RIGHT)) {
            return Input.Keys.RIGHT;
        }
        if (Math.abs(axisX) > DEADZONE && Math.abs(axisX) >= Math.abs(axisY)) {
            return axisX > 0 ? Input.Keys.RIGHT : Input.Keys.LEFT;
        }
        if (Math.abs(axisY) > DEADZONE) {
            return axisY > 0 ? Input.Keys.DOWN : Input.Keys.UP;
        }
        return 0;
    }
}

package io.github.jvmmw.lwjgl3;

import io.github.jvmmw.JvmMwApp;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWGamepadState;

/**
 * Desktop gamepad sampling through GLFW's standard mapping
 * (already linked by the LWJGL3 backend, so no extra library
 * is needed): the first connected gamepad drives menu
 * navigation through {@link JvmMwApp#handleGamepadInput}.
 */
final class GlfwGamepadPoller implements io.github.jvmmw.GamepadPoller {
    private static final int MAX_BUTTONS = 15;
    private static final GLFWGamepadState STATE = GLFWGamepadState.create();
    private static final boolean[] BUTTONS = new boolean[MAX_BUTTONS];

    private final JvmMwApp app;

    GlfwGamepadPoller(JvmMwApp app) {
        this.app = app;
    }

    @Override
    public void poll(float deltaSeconds) {
        for (int jid = 0; jid <= GLFW.GLFW_JOYSTICK_LAST; jid++) {
            if (!GLFW.glfwJoystickIsGamepad(jid)) {
                continue;
            }
            if (GLFW.glfwGetGamepadState(jid, STATE)) {
                for (int i = 0; i < MAX_BUTTONS; i++) {
                    BUTTONS[i] = STATE.buttons(i) != 0;
                }
                app.handleGamepadInput(
                    STATE.axes(GLFW.GLFW_GAMEPAD_AXIS_LEFT_X),
                    STATE.axes(GLFW.GLFW_GAMEPAD_AXIS_LEFT_Y),
                    BUTTONS, deltaSeconds);
            }
            return;
        }
    }
}

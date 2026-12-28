package io.github.jvmmw;

/**
 * Platform gamepad sampling hook, installed by the desktop
 * launcher (GLFW polling). The app calls it once per frame;
 * the default (headless, other backends) is no polling.
 */
public interface GamepadPoller {
    void poll(float deltaSeconds);
}

package io.github.jvmmw.ui;

import com.badlogic.gdx.scenes.scene2d.Actor;

/** One screen on the UI stack: a name plus its actor subtree. */
public class UiScreen {
    private final String name;
    private final Actor root;

    public UiScreen(String name, Actor root) {
        this.name = name;
        this.root = root;
    }

    public String name() {
        return name;
    }

    public Actor root() {
        return root;
    }

    /** Called when this screen becomes the top modal screen. */
    public void onEnter() {
    }

    /** Called when this screen is popped off the stack. */
    public void onExit() {
    }
}

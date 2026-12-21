package io.github.jvmmw.ui;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;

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

    /**
     * Wheel scrolling in libGDX goes to the pane that last received
     * a click (scroll focus). Grab it on hover instead, so a pane
     * scrolls as soon as the pointer is over it.
     */
    public static void hoverScrollFocus(ScrollPane pane) {
        pane.addListener(new InputListener() {
            @Override
            public void enter(InputEvent event, float x, float y, int pointer, Actor fromActor) {
                if (pointer == -1 && pane.getStage() != null) {
                    pane.getStage().setScrollFocus(pane);
                }
            }
        });
    }

    /** Called when this screen becomes the top modal screen. */
    public void onEnter() {
    }

    /** Called when this screen is popped off the stack. */
    public void onExit() {
    }

    /**
     * Whether this screen can be popped right now. A screen that
     * refuses (for example a conversation still running) vetoes both
     * the close key and programmatic pops; force pops bypass it.
     */
    public boolean canExit() {
        return true;
    }

    /** Pinnable windows stay shown after pop instead of detaching (windowpinnablebase.cpp @ f4bec41). */
    public boolean isPinned() {
        return false;
    }

    /** Per-frame tick while this screen is the top modal screen. */
    public void onFrame(float dt) {
    }
}

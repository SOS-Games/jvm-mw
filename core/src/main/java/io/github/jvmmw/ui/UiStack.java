package io.github.jvmmw.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Screen stack over one container (the stage in the app). The base
 * actor (the debug overlay) always sits at the bottom. Modal screens
 * stack above it; while one is open the camera must not take input,
 * which the app checks through {@link #modalOpen()}.
 */
public final class UiStack {
    private final Group container;
    private final Actor base;
    private final Deque<UiScreen> modal = new ArrayDeque<>();

    public UiStack(Group container, Actor base) {
        this.container = container;
        this.base = base;
        if (base != null && base.getParent() != container) {
            container.addActor(base);
        }
    }

    public void push(UiScreen screen) {
        if (screen == null || screen.root() == null) {
            return;
        }
        modal.push(screen);
        screen.root().setVisible(true);
        container.addActor(screen.root());
        screen.onEnter();
        releaseCursor();
    }

    /** Pop the top modal screen. Returns its name, or null when none was open. */
    public String pop() {
        UiScreen top = modal.poll();
        if (top == null) {
            return null;
        }
        top.root().remove();
        top.onExit();
        if (modal.isEmpty()) {
            catchCursor();
        }
        return top.name();
    }

    /** Esc closes the top screen first. True when a screen took the key. */
    public boolean handleEscape() {
        return pop() != null;
    }

    public boolean modalOpen() {
        return !modal.isEmpty();
    }

    public int depth() {
        return modal.size();
    }

    /** Name of the top modal screen, or "-" when only the base overlay shows. */
    public String currentName() {
        UiScreen top = modal.peek();
        return top == null ? "-" : top.name();
    }

    /** Back to the camera when the last modal closes: no extra click needed. */
    private void catchCursor() {
        try {
            if (Gdx.input != null) {
                Gdx.input.setCursorCatched(true);
            }
        } catch (RuntimeException e) {
            // Headless or no window yet: nothing to catch.
        }
    }

    private void releaseCursor() {
        try {
            if (Gdx.input != null) {
                Gdx.input.setCursorCatched(false);
            }
        } catch (RuntimeException e) {
            // Headless or no window yet: no cursor to release.
        }
    }
}

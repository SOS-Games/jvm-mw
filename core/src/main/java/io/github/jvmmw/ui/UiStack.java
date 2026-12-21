package io.github.jvmmw.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;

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
    /** Always-on-top layer for drag ghosts and tooltips (above every modal). */
    private final Group topLayer = new Group();
    /** Layer holding retained (pinnable) screens below every modal. */
    private final Group pinnedLayer = new Group();
    /** Retained screens by name, shown in the pinned layer after pop. */
    private final Map<String, UiScreen> retained = new HashMap<>();
    /** Keyboard focus to restore when each screen leaves the stack. */
    private final Map<UiScreen, Actor> savedFocus = new IdentityHashMap<>();
    /** Optional per-push resize dispatch (concrete onResize lives on screens). */
    private java.util.function.Consumer<UiScreen> resizeDispatch;

    public UiStack(Group container, Actor base) {
        this.container = container;
        this.base = base;
        if (base != null && base.getParent() != container) {
            container.addActor(base);
        }
        container.addActor(pinnedLayer);
        container.addActor(topLayer);
    }

    /** The always-on-top layer above all modal screens. */
    public Group topLayer() {
        return topLayer;
    }

    /** Hook called after every push so the app can lay the screen out. */
    public void setResizeDispatch(java.util.function.Consumer<UiScreen> dispatch) {
        this.resizeDispatch = dispatch;
    }

    public void push(UiScreen screen) {
        if (screen == null || screen.root() == null) {
            return;
        }
        retained.values().removeIf(s -> s == screen);
        saveFocus(screen);
        modal.push(screen);
        screen.root().setVisible(true);
        container.addActor(screen.root());
        topLayer.toFront();
        screen.onEnter();
        if (resizeDispatch != null) {
            resizeDispatch.accept(screen);
        }
        releaseCursor();
    }

    /**
     * Pop the top modal screen. Returns its name, or null when none was
     * open or the top screen vetoed the exit ({@link UiScreen#canExit()}).
     */
    public String pop() {
        UiScreen top = modal.peek();
        if (top == null || !top.canExit()) {
            return null;
        }
        modal.poll();
        if (top.isPinned()) {
            retain(top);
        } else {
            detach(top);
        }
        return top.name();
    }

    /** Keep a pinned screen shown in the pinned layer instead of detaching (no onExit). */
    private void retain(UiScreen screen) {
        pinnedLayer.addActor(screen.root());
        retained.put(screen.name(), screen);
        if (modal.isEmpty()) {
            catchCursor();
        }
    }

    /** Whether a screen is currently retained in the pinned layer. */
    public boolean isRetained(String name) {
        return name != null && retained.containsKey(name);
    }

    /** Detach a retained screen (unpin cleanup); unknown/null names are no-ops. */
    public void removePinned(String name) {
        if (name == null) {
            return;
        }
        UiScreen screen = retained.remove(name);
        if (screen != null) {
            detach(screen);
        }
    }

    /** Pop the top modal screen ignoring its exit veto. */
    public String forcePop() {
        UiScreen top = modal.poll();
        if (top == null) {
            return null;
        }
        detach(top);
        return top.name();
    }

    private void detach(UiScreen screen) {
        if (retained.get(screen.name()) == screen) {
            retained.remove(screen.name());
        }
        screen.root().remove();
        screen.onExit();
        restoreFocus(screen);
        if (modal.isEmpty()) {
            catchCursor();
        }
    }

    /** Whether a modal screen with this name is anywhere in the stack. */
    public boolean containsMode(String name) {
        if (name == null) {
            return false;
        }
        for (UiScreen screen : modal) {
            if (name.equals(screen.name())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Remove the topmost screen with this name, wherever it sits.
     * Returns its name, or null when no such screen is open.
     */
    public String removeMode(String name) {
        if (name == null) {
            return null;
        }
        Iterator<UiScreen> it = modal.iterator();
        while (it.hasNext()) {
            UiScreen screen = it.next();
            if (name.equals(screen.name())) {
                it.remove();
                detach(screen);
                return screen.name();
            }
        }
        return null;
    }

    /** The top modal screen, or null when only the base overlay shows. */
    public UiScreen topScreen() {
        return modal.peek();
    }

    /** Forward one frame tick to the top modal screen, if any. */
    public void onFrame(float dt) {
        UiScreen top = modal.peek();
        if (top != null) {
            top.onFrame(dt);
        }
    }

    /** True while a text field holds keyboard focus (typing owns the keys). */
    public boolean textFieldFocused() {
        var stage = container.getStage();
        return stage != null && stage.getKeyboardFocus() instanceof TextField;
    }

    private void saveFocus(UiScreen screen) {
        var stage = screen.root().getStage();
        if (stage != null) {
            savedFocus.put(screen, stage.getKeyboardFocus());
        }
    }

    private void restoreFocus(UiScreen screen) {
        Actor saved = savedFocus.remove(screen);
        if (saved == null) {
            return;
        }
        var stage = saved.getStage();
        if (stage != null) {
            stage.setKeyboardFocus(saved);
        }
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

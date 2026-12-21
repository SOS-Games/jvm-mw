package io.github.jvmmw.ui;

import com.badlogic.gdx.scenes.scene2d.Group;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Slice 2 (Area B) of batch-next17, appended: pinnable map window --
 * stack retention for a pinned screen.
 *
 * <p>Upstream anchors @ f4bec41: apps/openmw/mwgui/windowpinnablebase.cpp:17-30
 * (left-button press flips mPinned, swaps PinDown/PinUp skin, calls
 * onPinToggled(); setPinned at :32-36 routes through the same press path);
 * apps/openmw/mwgui/mapwindow.cpp:1267-1272 (onPinToggled persists mMapPin
 * and flips minimap visibility -- vacuous here, no HUD minimap exists);
 * apps/openmw/mwgui/windowmanagerimp.cpp:674-683 (in game mode, pinned
 * windows stay visible -- the retention analogue pinned below).
 *
 * <p>Parent-owned wiring (this append mirrors it, never claims it exists):
 * UiScreen gains {@code public boolean isPinned()} defaulting false beside
 * canExit()/onEnter()/onExit() (ui/UiScreen.java:42-57 today); UiStack gains
 * a pinnedLayer Group created in the ctor (ui/UiStack.java:31-38 today) and
 * added to the container after base, below topLayer, a retention branch in
 * pop() (:70-78 today: poll the modal, reparent the root into pinnedLayer
 * visible, skip onExit() and focus restore, still catchCursor() when the
 * modal empties), forcePop() (:81-88 today) always detaching, push()
 * (:50-64 today) reparenting a retained root back to the container, plus
 * {@code boolean isRetained(String)} and {@code void removePinned(String)}
 * (detach + onExit() + focus restore; unknown/null name is a no-op).
 * MapScreen's pinState field, pin button, and setSettingsStore loadPin
 * wiring, MenuTextures.pinUp()/pinDown(), and the JvmMwApp toggle callback
 * (saveSettingsUser flush + removePinned("map") on unpin) are parent-owned
 * GL-manual halves, not exercised here. This test therefore does not
 * compile until the parent adds isPinned/isRetained/removePinned.
 *
 * <p>Limitation: bare-Group construction only (precedent above), no Stage,
 * GL, DDS art, or MapScreen instance. Cursor catch/release is unobservable
 * headless (Gdx.input null-guarded at ui/UiStack.java:189-207) and stays
 * GL-manual with the pin button skin flip, window drag, settings flush,
 * and the frozen retained-map data feed.
 */
class UiStackTest {
    @Test
    void pushPopAndEscapeOrder() {
        Group container = new Group();
        Group base = new Group();
        UiStack stack = new UiStack(container, base);
        assertEquals("-", stack.currentName());
        assertFalse(stack.modalOpen());
        assertNull(stack.pop());
        assertFalse(stack.handleEscape());

        UiScreen first = new UiScreen("first", new Group());
        UiScreen second = new UiScreen("second", new Group());
        stack.push(first);
        stack.push(second);
        assertTrue(stack.modalOpen());
        assertEquals(2, stack.depth());
        assertEquals("second", stack.currentName());
        assertEquals(first.root().getParent(), container);
        assertEquals(second.root().getParent(), container);

        assertTrue(stack.handleEscape());
        assertEquals("first", stack.currentName());
        assertNull(second.root().getParent());
        assertEquals("first", stack.pop());
        assertFalse(stack.modalOpen());
        assertEquals(container, base.getParent());
    }

    @Test
    void enterAndExitFireOncePerPushPop() {
        boolean[] flags = {false, false};
        UiScreen screen = new UiScreen("x", new Group()) {
            @Override
            public void onEnter() {
                flags[0] = true;
            }

            @Override
            public void onExit() {
                flags[1] = true;
            }
        };
        UiStack stack = new UiStack(new Group(), new Group());
        stack.push(screen);
        assertTrue(flags[0]);
        assertFalse(flags[1]);
        stack.pop();
        assertTrue(flags[1]);
    }

    // --- Slice 2 (batch-next17) pinned retention, appended. ---

    private static final class CountingScreen extends UiScreen {
        boolean pinned;
        boolean exitAllowed = true;
        int enters;
        int exits;

        CountingScreen(String name, boolean pinned) {
            super(name, new Group());
            this.pinned = pinned;
        }

        @Override
        public boolean isPinned() {
            return pinned;
        }

        @Override
        public boolean canExit() {
            return exitAllowed;
        }

        @Override
        public void onEnter() {
            enters++;
        }

        @Override
        public void onExit() {
            exits++;
        }
    }

    @Test
    void defaultScreenIsNotPinned() {
        assertFalse(new UiScreen("plain", new Group()).isPinned());
    }

    @Test
    void pinnedPopRetainsRootInPinnedLayer() {
        Group container = new Group();
        Group base = new Group();
        UiStack stack = new UiStack(container, base);
        CountingScreen map = new CountingScreen("map", true);
        stack.push(map);
        // Depth after one push: 0 + 1 = 1. onEnter fired once per push: 1.
        assertEquals(1, stack.depth());
        assertEquals(1, map.enters);
        assertEquals(0, map.exits);
        assertEquals(container, map.root().getParent());

        assertEquals("map", stack.pop());
        // Depth after the poll: 1 - 1 = 0, so no modal is open.
        assertEquals(0, stack.depth());
        assertFalse(stack.modalOpen());
        assertEquals("-", stack.currentName());
        // Retained, not detached: parent is the pinned layer, which is
        // neither the container nor the base, and the root stays visible.
        assertNotNull(map.root().getParent());
        assertNotSame(container, map.root().getParent());
        assertNotSame(base, map.root().getParent());
        assertTrue(map.root().isVisible());
        // Retention skips onExit: still 0 exits, still 1 enter.
        assertEquals(0, map.exits);
        assertEquals(1, map.enters);
        assertTrue(stack.isRetained("map"));
        assertFalse(stack.isRetained("nope"));
        // Container children: base (1) + pinnedLayer (1) + topLayer (1) = 3;
        // the retained root moved out of the container into pinnedLayer.
        assertEquals(3, container.getChildren().size);
    }

    @Test
    void pinnedPopAboveUnpinnedKeepsBelowModal() {
        Group container = new Group();
        UiStack stack = new UiStack(container, new Group());
        CountingScreen below = new CountingScreen("below", false);
        CountingScreen top = new CountingScreen("map", true);
        stack.push(below);
        stack.push(top);
        // Depth after two pushes: 0 + 1 + 1 = 2.
        assertEquals(2, stack.depth());

        assertEquals("map", stack.pop());
        // Depth after polling the pinned top: 2 - 1 = 1 (the screen below).
        assertEquals(1, stack.depth());
        assertTrue(stack.modalOpen());
        assertEquals("below", stack.currentName());
        assertEquals(container, below.root().getParent());
        assertNotNull(top.root().getParent());
        assertNotSame(container, top.root().getParent());
        assertEquals(0, top.exits);
        assertEquals(0, below.exits);
        assertTrue(stack.isRetained("map"));
        assertFalse(stack.isRetained("below"));
    }

    @Test
    void pinnedHandleEscapeRetains() {
        UiStack stack = new UiStack(new Group(), new Group());
        CountingScreen map = new CountingScreen("map", true);
        stack.push(map);

        // handleEscape() is pop() != null (ui/UiStack.java:170-172 today),
        // so Esc takes the same retention branch as a programmatic pop.
        assertTrue(stack.handleEscape());
        assertFalse(stack.modalOpen());
        assertEquals(0, map.exits);
        assertTrue(stack.isRetained("map"));
        assertNotNull(map.root().getParent());
    }

    @Test
    void unpinnedPopDetachesExactlyAsBefore() {
        UiStack stack = new UiStack(new Group(), new Group());
        CountingScreen screen = new CountingScreen("plain", false);
        stack.push(screen);

        assertEquals("plain", stack.pop());
        assertNull(screen.root().getParent());
        assertEquals(1, screen.exits);
        assertFalse(stack.modalOpen());
        assertFalse(stack.isRetained("plain"));
    }

    @Test
    void forcePopOnPinnedScreenDetaches() {
        UiStack stack = new UiStack(new Group(), new Group());
        CountingScreen map = new CountingScreen("map", true);
        stack.push(map);

        assertEquals("map", stack.forcePop());
        assertNull(map.root().getParent());
        assertEquals(1, map.exits);
        assertFalse(stack.modalOpen());
        assertFalse(stack.isRetained("map"));
    }

    @Test
    void canExitVetoBlocksPinnedPopThenForcePopDetaches() {
        Group container = new Group();
        UiStack stack = new UiStack(container, new Group());
        CountingScreen map = new CountingScreen("map", true);
        map.exitAllowed = false;
        stack.push(map);

        // Vetoed pop is a no-op: name null, depth still 1, root still in
        // the container, no onExit, nothing retained.
        assertNull(stack.pop());
        assertEquals(1, stack.depth());
        assertTrue(stack.modalOpen());
        assertEquals("map", stack.currentName());
        assertEquals(container, map.root().getParent());
        assertEquals(0, map.exits);
        assertFalse(stack.isRetained("map"));

        // forcePop bypasses both the veto and retention: 0 + 1 = 1 exit.
        assertEquals("map", stack.forcePop());
        assertNull(map.root().getParent());
        assertEquals(1, map.exits);
        assertFalse(stack.modalOpen());
        assertFalse(stack.isRetained("map"));
    }

    @Test
    void rePushRetainedScreenReparentsToContainer() {
        Group container = new Group();
        UiStack stack = new UiStack(container, new Group());
        CountingScreen map = new CountingScreen("map", true);
        stack.push(map);
        assertEquals("map", stack.pop());
        assertTrue(stack.isRetained("map"));

        stack.push(map);
        // Re-push moves the single root back to the container (no duplicate
        // parent), clears retention, and fires onEnter once per push:
        // 1 (first push) + 1 (re-push) = 2 enters, still 0 exits.
        assertEquals(container, map.root().getParent());
        assertTrue(map.root().isVisible());
        assertEquals(2, map.enters);
        assertEquals(0, map.exits);
        assertFalse(stack.isRetained("map"));
        assertEquals(1, stack.depth());
        assertEquals("map", stack.currentName());

        // Popping the re-pushed pinned screen retains it again.
        assertEquals("map", stack.pop());
        assertEquals(0, map.exits);
        assertTrue(stack.isRetained("map"));
        assertNotSame(container, map.root().getParent());
    }

    @Test
    void removePinnedDetachesRetainedScreen() {
        UiStack stack = new UiStack(new Group(), new Group());
        CountingScreen map = new CountingScreen("map", true);
        stack.push(map);
        assertEquals("map", stack.pop());
        assertTrue(stack.isRetained("map"));

        stack.removePinned("map");
        assertNull(map.root().getParent());
        // removePinned detaches with onExit: 0 + 1 = 1 exit.
        assertEquals(1, map.exits);
        assertFalse(stack.isRetained("map"));

        // Removing again is a no-op: exit count stays 1.
        stack.removePinned("map");
        assertEquals(1, map.exits);
        assertNull(map.root().getParent());
    }

    @Test
    void removePinnedUnknownAndNullNamesAreNoOps() {
        UiStack stack = new UiStack(new Group(), new Group());
        CountingScreen map = new CountingScreen("map", true);
        stack.push(map);
        assertEquals("map", stack.pop());
        assertTrue(stack.isRetained("map"));

        stack.removePinned("nope");
        stack.removePinned(null);
        // The retained screen is untouched by unknown/null removals.
        assertTrue(stack.isRetained("map"));
        assertEquals(0, map.exits);
        assertNotNull(map.root().getParent());
        assertFalse(stack.modalOpen());
        assertEquals(0, stack.depth());
    }

    @Test
    void nullScreenAndNullRootPushesAreNoOps() {
        UiStack stack = new UiStack(new Group(), new Group());
        stack.push(null);
        stack.push(new UiScreen("noroot", null));
        assertEquals(0, stack.depth());
        assertFalse(stack.modalOpen());
        assertEquals("-", stack.currentName());
        assertNull(stack.pop());
    }
}

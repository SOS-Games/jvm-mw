package io.github.jvmmw.ui;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Touchable;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Slice 2 (Area B) of batch-next19, brand-new file: pinned windows
 * hide under modals, retained screens keep receiving per-frame
 * ticks, and persisted pins restore at boot without a push.
 *
 * <p>Upstream anchors @ f4bec41: apps/openmw/mwgui/windowmanagerimp.cpp:651-702
 * (game-mode visibility machine: InputBlocker :655, cursor hidden :660,
 * pinned windows shown :677-683, map/stats/spells force-hidden while any
 * GUI mode is open :694-702); :2214-2241 updatePinnedWindows applies
 * persisted pins at boot (the retainRestored analogue pinned below).
 * // OpenMW apps/openmw/mwgui/windowmanagerimp.cpp:694-702 @ f4bec41
 *
 * <p>Parent-owned wiring (this file mirrors it, never claims it exists):
 * UiStack.onFrame(float) (ui/UiStack.java:177-182 today) first derives
 * pinnedLayer.setVisible(modal.isEmpty()), then forwards dt to the top
 * modal as today AND to every retained screen; new
 * UiStack.retainRestored(UiScreen) beside removePinned (:106-114 today)
 * parents a never-pushed root into the pinned layer visible and
 * touchable-disabled, marks it retained, and fires the resize dispatch
 * (:52-54) once, with no onEnter and no cursor catch; null screen/root,
 * an already-retained same instance, and a currently-modal screen are
 * no-ops. Slice 1's push-side touchable restore (retained screens made
 * inert in retain) is parent-owned too and composed with below. The
 * JvmMwApp feed/boot wiring (feedMapData extraction, feedRetainedWindows
 * modal guard, restorePinnedWindows + pinnedRestored latch) is
 * parent-owned GL-manual, not exercised here. This test therefore does
 * not compile until the parent adds retainRestored, and its onFrame
 * rows fail until the parent lands the visibility/feed forward.
 *
 * <p>Limitation: bare-Group construction only (UiStackTest precedent),
 * no Stage, GL, DDS art, Skin, or concrete screen instance. Cursor
 * state at boot, actual layer hiding on screen, the per-frame map
 * feed, and chargen/main-menu suppression stay GL-manual.
 */
class PinnedWindowFeedTest {

    /** Pinned-flag screen recording onEnter/onExit and onFrame dt sums. */
    private static final class FrameScreen extends UiScreen {
        boolean pinned;
        int enters;
        int exits;
        int frames;
        float dtSum;

        FrameScreen(String name, boolean pinned) {
            super(name, new Group());
            this.pinned = pinned;
        }

        @Override
        public boolean isPinned() {
            return pinned;
        }

        @Override
        public void onEnter() {
            enters++;
        }

        @Override
        public void onExit() {
            exits++;
        }

        @Override
        public void onFrame(float dt) {
            frames++;
            dtSum += dt;
        }
    }

    @Test
    void pinnedLayerShownInGameModeHiddenUnderModalShownAgain() {
        Group container = new Group();
        UiStack stack = new UiStack(container, new Group());
        FrameScreen map = new FrameScreen("map", true);
        stack.push(map);
        assertEquals("map", stack.pop());
        assertTrue(stack.isRetained("map"));
        Group layer = (Group) map.root().getParent();
        assertNotNull(layer);
        assertNotSame(container, layer);

        // No modal open: the derive shows the pinned layer.
        stack.onFrame(0f);
        assertTrue(layer.isVisible());

        // Any modal open: the derive hides the layer, but parentage and
        // retention are untouched (next17 rows stay green in UiStackTest).
        FrameScreen modal = new FrameScreen("dialog", false);
        stack.push(modal);
        stack.onFrame(0f);
        assertFalse(layer.isVisible());
        assertTrue(stack.isRetained("map"));
        assertSame(layer, map.root().getParent());

        // Modal closed (unpinned pop detaches it): layer shows again.
        assertEquals("dialog", stack.pop());
        stack.onFrame(0f);
        assertTrue(layer.isVisible());
        assertTrue(stack.isRetained("map"));
    }

    @Test
    void retainedAndTopModalAccumulateDtBelowTopGetsNothing() {
        Group container = new Group();
        UiStack stack = new UiStack(container, new Group());
        FrameScreen spells = new FrameScreen("spelllist", true);
        stack.push(spells);
        assertEquals("spelllist", stack.pop());
        assertTrue(stack.isRetained("spelllist"));

        // Modal empty: 0.25 + 0.50 = 0.75 over 2 frames to the retained screen.
        stack.onFrame(0.25f);
        stack.onFrame(0.5f);
        assertEquals(2, spells.frames);
        assertEquals(0.75f, spells.dtSum, 1e-6f);

        FrameScreen below = new FrameScreen("below", false);
        FrameScreen top = new FrameScreen("top", false);
        stack.push(below);
        stack.push(top);

        // Top modal still ticks and every retained screen ticks too, per
        // the unconditional forward: top 0.25 (1 frame); retained
        // 0.75 + 0.25 = 1.00 (3 frames); below-top modal untouched: 0.
        stack.onFrame(0.25f);
        assertEquals(1, top.frames);
        assertEquals(0.25f, top.dtSum, 1e-6f);
        assertEquals(3, spells.frames);
        assertEquals(1.0f, spells.dtSum, 1e-6f);
        assertEquals(0, below.frames);
        assertEquals(0f, below.dtSum, 1e-6f);
    }

    @Test
    void retainedScreenStopsAccumulatingAfterRemovePinned() {
        Group container = new Group();
        UiStack stack = new UiStack(container, new Group());
        FrameScreen inventory = new FrameScreen("inventory", true);
        stack.push(inventory);
        assertEquals("inventory", stack.pop());
        assertTrue(stack.isRetained("inventory"));

        stack.onFrame(0.5f);
        assertEquals(1, inventory.frames);
        assertEquals(0.5f, inventory.dtSum, 1e-6f);

        stack.removePinned("inventory");
        assertFalse(stack.isRetained("inventory"));
        assertNull(inventory.root().getParent());

        // Two more frames change nothing: 0.5 stays 0.5, frames stay 1.
        stack.onFrame(0.5f);
        stack.onFrame(0.5f);
        assertEquals(1, inventory.frames);
        assertEquals(0.5f, inventory.dtSum, 1e-6f);
    }

    @Test
    void retainRestoredShowsInertRetainedWithoutEnterOrPush() {
        Group container = new Group();
        UiStack stack = new UiStack(container, new Group());
        List<UiScreen> dispatched = new ArrayList<>();
        stack.setResizeDispatch(dispatched::add);
        FrameScreen stats = new FrameScreen("character", true);

        stack.retainRestored(stats);

        // Never pushed: 0 enters, 0 exits, depth 0, resize fired 0 + 1 = 1 time.
        assertEquals(0, stats.enters);
        assertEquals(0, stats.exits);
        assertEquals(0, stack.depth());
        assertFalse(stack.modalOpen());
        assertEquals(1, dispatched.size());
        assertSame(stats, dispatched.get(0));
        // Root visible, inert, retained, parented in the pinned layer
        // (outside the container, beneath where modals are added).
        assertTrue(stats.root().isVisible());
        assertEquals(Touchable.disabled, stats.root().getTouchable());
        assertTrue(stack.isRetained("character"));
        assertNotNull(stats.root().getParent());
        assertNotSame(container, stats.root().getParent());

        // Game-mode derive shows the layer, and the restored screen ticks.
        stack.onFrame(0.25f);
        assertTrue(stats.root().getParent().isVisible());
        assertEquals(1, stats.frames);
        assertEquals(0.25f, stats.dtSum, 1e-6f);
    }

    @Test
    void retainRestoredSecondCallAndNullCallsAreNoOps() {
        Group container = new Group();
        UiStack stack = new UiStack(container, new Group());
        List<UiScreen> dispatched = new ArrayList<>();
        stack.setResizeDispatch(dispatched::add);
        FrameScreen map = new FrameScreen("map", true);
        stack.retainRestored(map);
        Group layer = (Group) map.root().getParent();
        assertNotNull(layer);
        assertEquals(1, dispatched.size());

        // Second call on the same instance: same parent, dispatch
        // stays 1 + 0 = 1, still no enter.
        stack.retainRestored(map);
        assertSame(layer, map.root().getParent());
        assertEquals(1, dispatched.size());
        assertEquals(0, map.enters);
        assertTrue(stack.isRetained("map"));

        // Null screen and null-root screen: nothing retained, no dispatch.
        stack.retainRestored(null);
        stack.retainRestored(new UiScreen("noroot", null));
        assertFalse(stack.isRetained("noroot"));
        assertEquals(1, dispatched.size());
        assertEquals(0, stack.depth());
        assertFalse(stack.modalOpen());
    }

    @Test
    void retainRestoredLeavesCurrentlyModalScreenModal() {
        Group container = new Group();
        UiStack stack = new UiStack(container, new Group());
        List<UiScreen> dispatched = new ArrayList<>();
        stack.setResizeDispatch(dispatched::add);
        FrameScreen spells = new FrameScreen("spelllist", true);
        stack.push(spells);
        // The push fired the dispatch once: 0 + 1 = 1.
        assertEquals(1, dispatched.size());
        assertEquals(1, spells.enters);

        stack.retainRestored(spells);

        // Left modal: depth still 1, root still in the container, not
        // retained, no extra dispatch (1 + 0 = 1), no extra enter.
        assertEquals(1, stack.depth());
        assertEquals("spelllist", stack.currentName());
        assertSame(container, spells.root().getParent());
        assertFalse(stack.isRetained("spelllist"));
        assertEquals(1, dispatched.size());
        assertEquals(1, spells.enters);
    }

    @Test
    void restoreThenPushReparentsClearsRetentionRestoresTouchable() {
        Group container = new Group();
        UiStack stack = new UiStack(container, new Group());
        List<UiScreen> dispatched = new ArrayList<>();
        stack.setResizeDispatch(dispatched::add);
        FrameScreen inventory = new FrameScreen("inventory", true);
        stack.retainRestored(inventory);
        assertEquals(Touchable.disabled, inventory.root().getTouchable());
        assertTrue(stack.isRetained("inventory"));

        stack.push(inventory);

        // Push re-parents to the container, clears retention, and
        // Slice 1's push-side restore re-enables touchability.
        // Dispatch: 1 (restore) + 1 (push) = 2; enters: 0 + 1 = 1.
        assertSame(container, inventory.root().getParent());
        assertFalse(stack.isRetained("inventory"));
        assertEquals(Touchable.enabled, inventory.root().getTouchable());
        assertEquals(1, inventory.enters);
        assertEquals(2, dispatched.size());
        assertEquals(1, stack.depth());
        assertTrue(stack.modalOpen());
    }
}


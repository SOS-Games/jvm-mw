package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiStack;

import io.github.sosgames.engine.ui.UiScreen;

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
 *
 * <p>Slice 3 (R3 Slice A) of batch-next20, appended: inventory-mode
 * co-visibility of pinned windows. Upstream anchors @ f4bec41:
 * apps/openmw/mwgui/windowmanagerimp.cpp:677-683 (pinned windows
 * shown in game mode), :694-702 (map/stats/spells force-hidden
 * while any GUI mode is open), :708-718 (inventory-mode eff
 * exception co-shows them beside the inventory).
 * // OpenMW apps/openmw/mwgui/windowmanagerimp.cpp:708-718 @ f4bec41
 *
 * <p>Parent-owned wiring (these rows mirror it, never claim it
 * exists in the tree as read at 37875c6): UiStack.onFrame
 * (ui/UiStack.java:242-243 today, pinnedLayer.setVisible(
 * modal.isEmpty())) derives visible iff no modal OR the top modal
 * (peek, the getMode() analogue) is named "inventory"; and
 * JvmMwApp.feedRetainedWindows (JvmMwApp.java:7540-7541 today,
 * uiStack.modalOpen() early-return) allows the retained feed when
 * the top modal is inventory. The new rows below compile today but
 * fail until the parent lands the onFrame derive; the feed guard
 * is parent-owned GL-manual, not exercised here. Known top-only
 * divergence: pushing map above inventory makes the top "map", so
 * siblings hide, whereas upstream eff would co-show -- inherent
 * to Java's non-composite per-window modal model. [Windows] hidden
 * parity (Slice B) and retained-pane interactivity in inventory
 * mode stay deferred/GL-manual: Slice A is layer visibility only,
 * retained roots stay touchable-disabled beside the modal.
 *
 * <p>Slice 3 (R3 Slice B hidden parity) of batch-next21, appended:
 * per-screen hidden derive + toggle, seeding last and gated.
 * Upstream anchors @ f4bec41:
 * apps/openmw/mwgui/windowmanagerimp.cpp:677-683 (pinned windows
 * shown in game mode), :708-718 (inventory-mode exception);
 * components/settings/categories/windows.hpp:29,40,51,62 ([Windows]
 * pin/hidden keys, Java cites at WindowRectSettings.java:197-198).
 * // OpenMW apps/openmw/mwgui/windowmanagerimp.cpp:677-683 @ f4bec41
 *
 * <p>Parent-owned wiring (these rows mirror it, never claim it
 * exists in the tree as read at 37875c6+next20): UiScreen hidden
 * state (isHidden/setHidden beside isPinned, UiScreen.java:59-62
 * today); UiStack.onFrame per-retained-root derive
 * root.setVisible(!invTop || !screen.isHidden()) beside the
 * existing layer derive (UiStack.java:249-259 today), plus new
 * UiStack.toggleVisible(screen) flipping hidden only (null
 * no-op); the four screens' setSettingsStore saveHidden writer
 * (ungated by pin) in the parent edits, with loadHidden seeding
 * gated on the GL unhide loop and droppable as a deferred half.
 * These rows do not compile until the parent adds the hidden
 * accessors and toggleVisible, and fail until the derive lands.
 * Existing rows stay green because default hidden=false makes
 * the derive setVisible(true) for every retained root. The
 * [Windows] hidden settings round-trip is already pinned by
 * WindowRectSettingsTest:147-156; the screens' writer/seeding
 * wiring is parent-owned GL-manual, not exercised here.
 *
 * <p>Slice 2 (R3 boot seeding) of batch-next22, appended: one
 * combo row composing the seams above (hidden + pinned ->
 * retainRestored -> game-mode derive -> beside-inventory
 * derive -> own-modal push). Upstream anchors @ f4bec41:
 * apps/openmw/mwgui/windowmanagerimp.cpp:2214-2241
 * updatePinnedWindows (boot seeding: setPinned + hidden XOR
 * mShown per window; ctor call :534-537), :677-683 (game mode
 * shows pinned regardless of hidden), :708-718 (inventory-mode
 * co-show honoring hidden).
 * // OpenMW apps/openmw/mwgui/windowmanagerimp.cpp:2214-2241 @ f4bec41
 *
 * <p>Parent-owned wiring (not exercised here, never claimed
 * present in the tree as read at 37875c6+next20/next21): the
 * four screens' setSettingsStore seeding lines
 * setHidden(WindowRectSettings.loadHidden(store, Window.*))
 * after each pin load, needing skin/stage construction; same
 * GL-manual status as the next21 writer above. The combo row
 * compiles and passes on today's seams (UiScreen hidden
 * accessors, UiStack.retainRestored, the onFrame derive at
 * UiStack.java:257/:262, the push bypass); it proves the
 * brick-relevant derive composition a seeded hidden=true
 * depends on, not the seeding itself. The [Windows] hidden
 * round-trip stays pinned by WindowRectSettingsTest:147-156.
 */
class PinnedWindowFeedTest {

    /** Pinned-flag screen recording onEnter/onExit and onFrame dt sums. */
    private static final class FrameScreen extends UiScreen {
        boolean pinned;
        boolean hidden;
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

        // Batch-next21 slice 3: hidden overrides both accessors so
        // UiStack.toggleVisible's setHidden lands in the same field
        // isHidden reads (the pinned-field pattern above, plus the
        // parent-owned setter).
        @Override
        public boolean isHidden() {
            return hidden;
        }

        @Override
        public void setHidden(boolean hidden) {
            this.hidden = hidden;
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

    @Test
    void pinnedLayerStaysVisibleBesideInventoryHidesUnderDialogAbove() {
        Group container = new Group();
        UiStack stack = new UiStack(container, new Group());
        FrameScreen map = new FrameScreen("map", true);
        stack.push(map);
        assertEquals("map", stack.pop());
        FrameScreen character = new FrameScreen("character", true);
        stack.push(character);
        assertEquals("character", stack.pop());
        assertTrue(stack.isRetained("map"));
        assertTrue(stack.isRetained("character"));
        Group layer = (Group) map.root().getParent();
        assertNotNull(layer);
        assertNotSame(container, layer);
        assertSame(layer, character.root().getParent());

        // Top modal is inventory: the exception keeps the pinned
        // layer visible beside it.
        FrameScreen inventory = new FrameScreen("inventory", true);
        stack.push(inventory);
        stack.onFrame(0f);
        assertTrue(layer.isVisible());

        // Dialog pushed above inventory: top is dialog, so hidden.
        FrameScreen dialog = new FrameScreen("dialog", false);
        stack.push(dialog);
        stack.onFrame(0f);
        assertFalse(layer.isVisible());

        // Dialog popped: inventory is top again, visible beside it.
        assertEquals("dialog", stack.pop());
        stack.onFrame(0f);
        assertTrue(layer.isVisible());

        // Inventory popped (pinned, so it retains; no modal): still visible.
        assertEquals("inventory", stack.pop());
        assertTrue(stack.isRetained("inventory"));
        stack.onFrame(0f);
        assertTrue(layer.isVisible());
    }

    @Test
    void retainedInventoryRepushKeepsLayerVisibleBesideModalInventory() {
        Group container = new Group();
        UiStack stack = new UiStack(container, new Group());
        FrameScreen inventory = new FrameScreen("inventory", true);
        stack.push(inventory);
        assertEquals("inventory", stack.pop());
        FrameScreen map = new FrameScreen("map", true);
        stack.push(map);
        assertEquals("map", stack.pop());
        assertTrue(stack.isRetained("inventory"));
        assertTrue(stack.isRetained("map"));
        Group layer = (Group) map.root().getParent();
        assertNotNull(layer);
        assertNotSame(container, layer);

        // Re-push moves the retained inventory root back to the
        // container and clears retention (the precedent row above).
        stack.push(inventory);
        assertFalse(stack.isRetained("inventory"));
        assertSame(container, inventory.root().getParent());

        // Layer holds only the map sibling now; top is inventory,
        // so it stays visible beside the modal inventory.
        stack.onFrame(0f);
        assertTrue(layer.isVisible());

        // Pop retains it again, back in the pinned layer.
        assertEquals("inventory", stack.pop());
        assertTrue(stack.isRetained("inventory"));
        assertSame(layer, inventory.root().getParent());
    }

    // Batch-next21 slice 3 row (i): retained hidden pane beside
    // inventory. invTop=true, so the per-root derive is
    // setVisible(!true || !isHidden): hidden map -> false,
    // unhidden character -> true. The layer itself stays visible
    // under the inventory top (next20 derive, unchanged).
    @Test
    void hiddenRetainedInvisibleBesideInventoryLayerStillVisible() {
        Group container = new Group();
        UiStack stack = new UiStack(container, new Group());
        FrameScreen map = new FrameScreen("map", true);
        map.setHidden(true);
        stack.push(map);
        assertEquals("map", stack.pop());
        FrameScreen character = new FrameScreen("character", true);
        stack.push(character);
        assertEquals("character", stack.pop());
        assertTrue(stack.isRetained("map"));
        assertTrue(stack.isRetained("character"));
        Group layer = (Group) map.root().getParent();
        assertNotNull(layer);
        assertNotSame(container, layer);
        assertSame(layer, character.root().getParent());

        FrameScreen inventory = new FrameScreen("inventory", true);
        stack.push(inventory);
        stack.onFrame(0f);

        assertFalse(map.root().isVisible());
        assertTrue(character.root().isVisible());
        assertTrue(layer.isVisible());
        assertTrue(stack.isRetained("map"));
        assertSame(layer, map.root().getParent());
    }

    // Batch-next21 slice 3 row (ii), the anti-brick row: popping
    // inventory leaves no modal, so invTop=false and the derive is
    // setVisible(!false || !isHidden) = true even for a hidden
    // retained root. Game mode never hides a retained pane for
    // hidden alone (windowmanagerimp.cpp:677-683 @ f4bec41).
    @Test
    void hiddenRetainedVisibleInGameModeAfterInventoryPop() {
        Group container = new Group();
        UiStack stack = new UiStack(container, new Group());
        FrameScreen map = new FrameScreen("map", true);
        map.setHidden(true);
        stack.push(map);
        assertEquals("map", stack.pop());
        assertTrue(stack.isRetained("map"));
        Group layer = (Group) map.root().getParent();
        assertNotNull(layer);

        FrameScreen inventory = new FrameScreen("inventory", true);
        stack.push(inventory);
        stack.onFrame(0f);
        assertFalse(map.root().isVisible());

        // Pinned pop retains inventory; no modal remains.
        assertEquals("inventory", stack.pop());
        assertTrue(stack.isRetained("map"));
        stack.onFrame(0f);

        assertTrue(map.root().isVisible());
        assertTrue(layer.isVisible());
        assertSame(layer, map.root().getParent());
    }

    // Batch-next21 slice 3 row (iii): hidden retained pane under a
    // non-inventory modal. Layer derive (modal empty OR invTop)
    // is false, so the layer hides. The per-root derive
    // setVisible(!invTop || !isHidden) with invTop=false and
    // isHidden=true evaluates !false || !true = true: the root flag
    // stays visible and the layer invisibility carries the hiding
    // (root flag moot under a non-inventory modal). Parent fix per
    // adversarial critic: the assertion follows the contract formula.
    @Test
    void hiddenRetainedLayerHiddenUnderNonInventoryModal() {
        Group container = new Group();
        UiStack stack = new UiStack(container, new Group());
        FrameScreen map = new FrameScreen("map", true);
        map.setHidden(true);
        stack.push(map);
        assertEquals("map", stack.pop());
        assertTrue(stack.isRetained("map"));
        Group layer = (Group) map.root().getParent();
        assertNotNull(layer);

        FrameScreen dialog = new FrameScreen("dialog", false);
        stack.push(dialog);
        stack.onFrame(0f);

        assertFalse(layer.isVisible());
        assertTrue(map.root().isVisible());
        assertTrue(stack.isRetained("map"));
        assertSame(layer, map.root().getParent());
    }

    // Batch-next21 slice 3 row (iv): modal bypass. push sets the
    // root visible (UiStack.java:67, untouched by the slice) and
    // the onFrame derive loops retained screens only, so a hidden
    // screen pushed as a modal stays visible after a frame.
    @Test
    void pushHiddenScreenShowsRootAsModalBypass() {
        Group container = new Group();
        UiStack stack = new UiStack(container, new Group());
        FrameScreen map = new FrameScreen("map", true);
        map.setHidden(true);

        stack.push(map);
        assertTrue(map.root().isVisible());
        assertSame(container, map.root().getParent());
        assertFalse(stack.isRetained("map"));
        assertEquals(1, stack.depth());

        stack.onFrame(0f);
        assertTrue(map.root().isVisible());
        assertSame(container, map.root().getParent());
    }

    // Batch-next21 slice 3 row (v): toggleVisible flips hidden
    // only, both ways, and the next derive follows beside
    // inventory (invTop=true): hidden -> root invisible;
    // toggle -> isHidden false -> setVisible(!true || !false)
    // = true; toggle again -> isHidden true -> false. Retained
    // and pinned state are untouched; null is a no-op.
    @Test
    void toggleVisibleFlipsHiddenDeriveBothWaysBesideInventory() {
        Group container = new Group();
        UiStack stack = new UiStack(container, new Group());
        FrameScreen map = new FrameScreen("map", true);
        map.setHidden(true);
        stack.push(map);
        assertEquals("map", stack.pop());
        FrameScreen inventory = new FrameScreen("inventory", true);
        stack.push(inventory);
        stack.onFrame(0f);
        assertFalse(map.root().isVisible());

        stack.toggleVisible(map);
        assertFalse(map.isHidden());
        assertTrue(map.isPinned());
        assertTrue(stack.isRetained("map"));
        stack.onFrame(0f);
        assertTrue(map.root().isVisible());

        stack.toggleVisible(map);
        assertTrue(map.isHidden());
        assertTrue(map.isPinned());
        assertTrue(stack.isRetained("map"));
        stack.onFrame(0f);
        assertFalse(map.root().isVisible());

        stack.toggleVisible(null);
        stack.onFrame(0f);
        assertTrue(map.isHidden());
        assertFalse(map.root().isVisible());
        assertTrue(stack.isRetained("map"));
    }

    // Batch-next22 slice 2 combo row: a seeded hidden+pinned
    // pane (FrameScreen.setHidden(true) stands in for the
    // parent-owned loadHidden seeding line, not exercised here)
    // composes retainRestored + the onFrame derive + the push
    // bypass. Game mode: invTop=false, so the per-root derive
    // setVisible(!false || !isHidden) = true even hidden
    // (windowmanagerimp.cpp:677-683 @ f4bec41) -- not a brick.
    // Beside inventory: invTop=true and isHidden=true, so
    // setVisible(!true || !true) = false -- the hidden state.
    // Own-modal push (map): push sets the root visible
    // (UiStack.java:67) and the derive loops retained screens
    // only, so the pane shows again as a modal.
    @Test
    void seededHiddenPinnedGameVisibleBesideInventoryInvisibleModalVisible() {
        Group container = new Group();
        UiStack stack = new UiStack(container, new Group());
        FrameScreen map = new FrameScreen("map", true);
        map.setHidden(true);

        stack.retainRestored(map);
        assertTrue(stack.isRetained("map"));
        stack.onFrame(0f);
        assertTrue(map.root().isVisible());

        FrameScreen inventory = new FrameScreen("inventory", true);
        stack.push(inventory);
        stack.onFrame(0f);
        assertFalse(map.root().isVisible());

        assertEquals("inventory", stack.pop());
        stack.push(map);
        assertTrue(map.root().isVisible());
        assertSame(container, map.root().getParent());
        assertFalse(stack.isRetained("map"));
    }
}


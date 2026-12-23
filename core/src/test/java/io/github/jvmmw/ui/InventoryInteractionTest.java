package io.github.jvmmw.ui;

import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.ItemModel;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Synthetic-input tests for the inventory window: plain clicks equip,
 * drags onto the avatar preview equip, hover drives the tooltip, and
 * no actor may leak outside its parent's borders at any stage size.
 * Events go through a real Stage, so hit-testing and consumption
 * behave as in game. The window drag listener is only attached when
 * a settings store is present (not in tests); "click does not start
 * a window drag" is therefore asserted as event consumption instead.
 */
class InventoryInteractionTest {
    private static ItemModel.ItemStack stack(String id, int count, ItemModel.ItemStack.Type type) {
        EsmObject obj = new EsmObject();
        obj.id = id;
        obj.rec = "WEAP";
        obj.name = id;
        ItemModel.ItemStack stack = new ItemModel.ItemStack(obj, null, count, false);
        stack.type = type;
        return stack;
    }

    private static final class Recorder implements InventoryWindow.Listener {
        final List<ItemModel.ItemStack> used = new ArrayList<>();
        final List<Integer> usedCounts = new ArrayList<>();
        int drops;
        int transfers;
        int sells;
        int drags;
        int closes;
        int slotClicks;

        @Override public void onCloseRequest() {
            closes++;
        }

        @Override public void onUseEquip(ItemModel.ItemStack stack, int count) {
            used.add(stack);
            usedCounts.add(count);
        }

        @Override public void onDropItem(ItemModel.ItemStack stack, int count) {
            drops++;
        }

        @Override public void onTransferItem(ItemModel.ItemStack stack, int count) {
            transfers++;
        }

        @Override public void onSellItem(ItemModel.ItemStack stack, int count) {
            sells++;
        }

        @Override public void onDragItem(ItemModel.ItemStack stack, int count) {
            drags++;
        }

        @Override public void onSlotClicked(String slotLabel) {
            slotClicks++;
        }
    }

    private static Object fieldOf(Object target, String name) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(target);
    }

    private static Vector2 centerOf(Actor actor) {
        return actor.localToStageCoordinates(new Vector2(actor.getWidth() / 2f, actor.getHeight() / 2f));
    }


    // The headless Stage constructor resizes its viewport from the
    // (zero-sized) headless graphics; resize properly so project and
    // unproject round-trip between stage and device pixels.
    private static void primeViewport(Stage stage) {
        // The 2-arg update never centers the camera (centerCamera=false);
        // the game centers on resize, so do the same here.
        stage.getViewport().update((int) UiTestSupport.STAGE_W, (int) UiTestSupport.STAGE_H, true);
    }

    // Stage input takes device pixels (y down); Camera.project gives
    // y-up screen coords, so flip Y. (unproject flips it back using
    // Gdx.graphics height, which the harness sets to the stage height.)
    private static Vector2 screenCoords(Stage stage, float x, float y) {
        Vector2 p = stage.getViewport().project(new Vector2(x, y));
        return new Vector2(p.x, stage.getViewport().getScreenHeight() - p.y);
    }

    private static boolean touchDown(Stage stage, Vector2 stagePos) {
        Vector2 s = screenCoords(stage, stagePos.x, stagePos.y);
        return stage.touchDown((int) s.x, (int) s.y, 0, 0);
    }

    private static void touchUp(Stage stage, Vector2 stagePos) {
        Vector2 s = screenCoords(stage, stagePos.x, stagePos.y);
        stage.touchUp((int) s.x, (int) s.y, 0, 0);
    }

    private static void touchDragged(Stage stage, float x, float y) {
        Vector2 s = screenCoords(stage, x, y);
        stage.touchDragged((int) s.x, (int) s.y, 0);
    }

    private static void mouseMoved(Stage stage, Vector2 stagePos) {
        Vector2 s = screenCoords(stage, stagePos.x, stagePos.y);
        stage.mouseMoved((int) s.x, (int) s.y);
    }

    private static void mouseMoved(Stage stage, float x, float y) {
        mouseMoved(stage, new Vector2(x, y));
    }

    private InventoryWindow windowWith(Skin skin, Recorder recorder, List<ItemModel.ItemStack> stacks) {
        InventoryWindow w = new InventoryWindow(skin, null, null, null);
        w.setListener(recorder);
        w.updatePlayer(stacks, List.of(), 10, 100, 21);
        return w;
    }

    @Test
    void plainClickEquipsAndHoverDrivesTooltip() throws Exception {
        Skin skin = UiTestSupport.testSkin();
        Recorder recorder = new Recorder();
        ItemModel.ItemStack sword = stack("iron_sword", 1, ItemModel.ItemStack.Type.Normal);
        ItemModel.ItemStack shield = stack("iron_shield", 1, ItemModel.ItemStack.Type.Equipped);
        InventoryWindow w = windowWith(skin, recorder,
            List.of(sword, stack("potion", 5, ItemModel.ItemStack.Type.Normal), shield));
        Stage stage = UiTestSupport.layout(w);
        primeViewport(stage);
        for (int pass = 0; pass < 2; pass++) {
            for (com.badlogic.gdx.scenes.scene2d.ui.Table t : UiTestSupport.findAll(w.root(), com.badlogic.gdx.scenes.scene2d.ui.Table.class)) {
                t.validate();
            }
        }

        // Grid order = drag-area child order = displayed model order.
        Group dragArea = (Group) fieldOf(w.getItemView(), "dragArea");
        List<ItemWidget> cells = new ArrayList<>();
        for (Actor child : dragArea.getChildren()) {
            cells.add((ItemWidget) child);
        }
        assertEquals(3, cells.size());
        assertEquals(w.getItemView().displayed().size(), cells.size());
        // The sort filter reorders the grid (equipped first); map by record id.
        java.util.function.Function<String, Integer> indexOf = id -> {
            for (int i = 0; i < w.getItemView().displayed().size(); i++) {
                if (id.equals(w.getItemView().displayed().get(i).recordId)) {
                    return i;
                }
            }
            return -1;
        };
        int swordCell = indexOf.apply("iron_sword");
        int potionCell = indexOf.apply("potion");
        int shieldCell = indexOf.apply("iron_shield");
        assertTrue(swordCell >= 0 && potionCell >= 0 && shieldCell >= 0, "all stacks displayed");

        // Hover the sword: tooltip pending, then visible after the delay tick.
        ItemTooltip tooltip = (ItemTooltip) fieldOf(w, "itemTooltip");
        Vector2 swordCenter = centerOf(cells.get(swordCell));
        mouseMoved(stage, swordCenter);
        stage.act(0f); // enter/exit fire during act, not on the move call
        tooltip.onFrame(1f);
        assertTrue(tooltip.isVisible(), "tooltip visible after hover");
        // Moving off the cell clears it.
        mouseMoved(stage, 4f, 4f);
        stage.act(0f);
        assertFalse(tooltip.isVisible(), "tooltip cleared after hover exit");

        // Plain click equips exactly once, and the press is consumed so a
        // hosting drag handler never sees it.
        assertTrue(touchDown(stage, swordCenter), "item press consumed");
        touchUp(stage, swordCenter);
        assertEquals(1, recorder.used.size(), "one equip call");
        assertEquals("iron_sword", recorder.used.get(0).recordId, "equipped stack is the sword");
        assertEquals(1, recorder.usedCounts.get(0).intValue());

        // Clicking the equipped shield reports through the same path
        // (the app toggles to unequip).
        Vector2 shieldCenter = centerOf(cells.get(shieldCell));
        assertTrue(touchDown(stage, shieldCenter));
        touchUp(stage, shieldCenter);
        assertEquals(2, recorder.used.size(), "equipped click also routed");
        assertEquals("iron_shield", recorder.used.get(1).recordId, "second equip call is the shield");

        // Multi-count plain click opens the count dialog instead of equipping.
        Vector2 potionCenter = centerOf(cells.get(potionCell));
        assertTrue(touchDown(stage, potionCenter));
        touchUp(stage, potionCenter);
        assertEquals(2, recorder.used.size(), "multi-count click does not equip outright");
        UiScreen countDialog = (UiScreen) fieldOf(w, "countDialog");
        assertTrue(countDialog.root().isVisible(), "count dialog opened for multi-count stack");

        // Empty window area: nothing consumes the press.
        Actor window = (Actor) fieldOf(w, "window");
        Vector2 corner = window.localToStageCoordinates(new Vector2(6f, window.getHeight() - 6f));
        assertFalse(touchDown(stage, corner), "empty area press not consumed by items");
    }

    @Test
    void dragOntoAvatarEquipsDragElsewhereDoesNot() throws Exception {
        Skin skin = UiTestSupport.testSkin();
        Recorder recorder = new Recorder();
        ItemModel.ItemStack sword = stack("iron_sword", 1, ItemModel.ItemStack.Type.Normal);
        InventoryWindow w = windowWith(skin, recorder, List.of(sword));
        Stage stage = UiTestSupport.layout(w);
        primeViewport(stage);
        for (int pass = 0; pass < 2; pass++) {
            for (com.badlogic.gdx.scenes.scene2d.ui.Table t : UiTestSupport.findAll(w.root(), com.badlogic.gdx.scenes.scene2d.ui.Table.class)) {
                t.validate();
            }
        }
        stage.act(0f);

        Group dragArea = (Group) fieldOf(w.getItemView(), "dragArea");
        ItemWidget cell = (ItemWidget) dragArea.getChildren().get(0);
        Vector2 start = centerOf(cell);
        Actor avatarBox = (Actor) fieldOf(w, "avatarBox");
        Vector2 avatarCenter = centerOf(avatarBox);

        // Drag sword onto the avatar preview: equips.
        assertTrue(touchDown(stage, start));
        touchDragged(stage, start.x + 40f, start.y + 40f);
        touchUp(stage, avatarCenter);
        assertEquals(1, recorder.used.size(), "drop on avatar equips");
        assertEquals("iron_sword", recorder.used.get(0).recordId);

        // Drag sword to a window corner (not the avatar): no equip.
        Actor window = (Actor) fieldOf(w, "window");
        Vector2 corner = window.localToStageCoordinates(new Vector2(10f, 10f));
        assertTrue(touchDown(stage, start));
        touchDragged(stage, start.x + 40f, start.y + 40f);
        touchUp(stage, corner);
        assertEquals(1, recorder.used.size(), "drop away from avatar does not equip");
    }

    @Test
    void noActorLeaksOutsideItsParentAtAnySize() throws Exception {
        for (float[] size : new float[][] {{1280f, 720f}, {800f, 600f}}) {
            Skin skin = UiTestSupport.testSkin();
            Recorder recorder = new Recorder();
            InventoryWindow w = windowWith(skin, recorder, List.of(
                stack("iron_sword", 1, ItemModel.ItemStack.Type.Normal),
                stack("potion", 5, ItemModel.ItemStack.Type.Normal),
                stack("iron_shield", 1, ItemModel.ItemStack.Type.Equipped),
                stack("ebony_boots", 1, ItemModel.ItemStack.Type.Equipped)));
            Stage stage = UiTestSupport.layoutAt(w, size[0], size[1]);
            for (com.badlogic.gdx.scenes.scene2d.ui.Table t : UiTestSupport.findAll(w.root(), com.badlogic.gdx.scenes.scene2d.ui.Table.class)) {
                t.validate();
            }
            stage.act(0f);

            List<String> violations = new ArrayList<>();
            Actor window = (Actor) fieldOf(w, "window");
            collectViolations(window, violations);
            // Ultimate border: everything visible must also stay inside
            // the window frame itself (a wide table can contain its
            // children while the table itself leaks out of the window).
            collectWindowViolations(window, window, violations);
            assertTrue(violations.isEmpty(),
                "leaks at " + size[0] + "x" + size[1] + ":\n" + String.join("\n", violations));
        }
    }

    private static void collectViolations(Actor actor, List<String> violations) {
        if (!actor.isVisible()) {
            return;
        }
        Actor parent = actor.getParent();
        if (parent != null && actor.getStage() != null) {
            // Scroll-pane content scrolls by design; overlays (tooltip,
            // count dialog) anchor to the stage, not their parent.
            boolean exempt = actor instanceof ScrollPane
                || parent instanceof ScrollPane
                || actor instanceof ItemTooltip;
            if (!exempt && !isDescendantOfScrollPane(actor)) {
                Vector2 a0 = actor.localToStageCoordinates(new Vector2(0, 0));
                Vector2 a1 = actor.localToStageCoordinates(new Vector2(actor.getWidth(), actor.getHeight()));
                Vector2 p0 = parent.localToStageCoordinates(new Vector2(0, 0));
                Vector2 p1 = parent.localToStageCoordinates(new Vector2(parent.getWidth(), parent.getHeight()));
                float eps = 1.5f;
                float minX = Math.min(a0.x, a1.x), maxX = Math.max(a0.x, a1.x);
                float minY = Math.min(a0.y, a1.y), maxY = Math.max(a0.y, a1.y);
                float pMinX = Math.min(p0.x, p1.x), pMaxX = Math.max(p0.x, p1.x);
                float pMinY = Math.min(p0.y, p1.y), pMaxY = Math.max(p0.y, p1.y);
                if (minX < pMinX - eps || maxX > pMaxX + eps || minY < pMinY - eps || maxY > pMaxY + eps) {
                    violations.add(actor.getClass().getSimpleName()
                        + " [" + minX + "," + minY + " -> " + maxX + "," + maxY + "] outside parent "
                        + parent.getClass().getSimpleName()
                        + " [" + pMinX + "," + pMinY + " -> " + pMaxX + "," + pMaxY + "]");
                }
            }
        }
        if (actor instanceof Group group) {
            for (Actor child : group.getChildren()) {
                collectViolations(child, violations);
            }
        }
    }

    private static void collectWindowViolations(Actor actor, Actor window, List<String> violations) {
        if (!actor.isVisible()) {
            return;
        }
        boolean exempt = actor instanceof ItemTooltip
            || actor.getClass().getSimpleName().contains("TitlePlate")
            || actor.getClass().getSimpleName().contains("CountDialog")
            || isDescendantOfScrollPane(actor);
        if (!exempt && actor != window) {
            Vector2 a0 = actor.localToStageCoordinates(new Vector2(0, 0));
            Vector2 a1 = actor.localToStageCoordinates(new Vector2(actor.getWidth(), actor.getHeight()));
            Vector2 w0 = window.localToStageCoordinates(new Vector2(0, 0));
            Vector2 w1 = window.localToStageCoordinates(new Vector2(window.getWidth(), window.getHeight()));
            float eps = 1.5f;
            if (Math.min(a0.x, a1.x) < Math.min(w0.x, w1.x) - eps
                    || Math.max(a0.x, a1.x) > Math.max(w0.x, w1.x) + eps
                    || Math.min(a0.y, a1.y) < Math.min(w0.y, w1.y) - eps
                    || Math.max(a0.y, a1.y) > Math.max(w0.y, w1.y) + eps) {
                violations.add("WINDOW " + actor.getClass().getSimpleName()
                    + " [" + Math.min(a0.x, a1.x) + "," + Math.min(a0.y, a1.y)
                    + " -> " + Math.max(a0.x, a1.x) + "," + Math.max(a0.y, a1.y) + "] outside window "
                    + " [" + Math.min(w0.x, w1.x) + "," + Math.min(w0.y, w1.y)
                    + " -> " + Math.max(w0.x, w1.x) + "," + Math.max(w0.y, w1.y) + "]");
            }
        }
        if (actor instanceof Group group) {
            for (Actor child : group.getChildren()) {
                collectWindowViolations(child, window, violations);
            }
        }
    }

    private static boolean isDescendantOfScrollPane(Actor actor) {
        Actor p = actor.getParent();
        while (p != null) {
            if (p instanceof ScrollPane) {
                return true;
            }
            p = p.getParent();
        }
        return false;
    }
}

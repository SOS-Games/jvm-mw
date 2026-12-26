package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiTestSupport;

import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import io.github.jvmmw.actor.PaperDollRules;
import io.github.jvmmw.esm.EquipRules;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.ItemModel;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Synthetic-input paper-doll tests: with no listener a drop on the
 * avatar preview keeps the whole-box equip; with one, drops resolve
 * to slot rects (accept on the item's slot, refusal message on a
 * wrong rect) and clicking a worn rect unequips. Real Stage events,
 * mirroring InventoryInteractionTest's harness.
 */
class PaperDollInteractionTest {
    private static ItemModel.ItemStack stack(String id, int count) {
        EsmObject obj = new EsmObject();
        obj.id = id;
        obj.rec = "WEAP";
        obj.name = id;
        obj.weaponType = 0;
        ItemModel.ItemStack stack = new ItemModel.ItemStack(obj, null, count, false);
        stack.type = ItemModel.ItemStack.Type.Normal;
        return stack;
    }

    private static final class Recorder implements InventoryWindow.Listener,
            InventoryWindow.PaperDollListener, InventoryWindow.MessageCallback {
        final List<ItemModel.ItemStack> used = new ArrayList<>();
        final List<Integer> paperEquips = new ArrayList<>();
        final List<Integer> paperUnequips = new ArrayList<>();
        final List<String> messages = new ArrayList<>();

        @Override public void onCloseRequest() {
        }

        @Override public void onUseEquip(ItemModel.ItemStack stack, int count) {
            used.add(stack);
        }

        @Override public void onDropItem(ItemModel.ItemStack stack, int count) {
        }

        @Override public void onTransferItem(ItemModel.ItemStack stack, int count) {
        }

        @Override public void onSellItem(ItemModel.ItemStack stack, int count) {
        }

        @Override public void onDragItem(ItemModel.ItemStack stack, int count) {
        }

        @Override public void onSlotClicked(String slotLabel) {
        }

        @Override public void onPaperEquip(ItemModel.ItemStack stack, int count, int targetSlot) {
            paperEquips.add(targetSlot);
        }

        @Override public void onPaperUnequip(int slot) {
            paperUnequips.add(slot);
        }

        @Override public void message(String key) {
            messages.add(key);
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

    private static void primeViewport(Stage stage) {
        stage.getViewport().update((int) UiTestSupport.STAGE_W, (int) UiTestSupport.STAGE_H, true);
    }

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

    private static Stage laidOut(InventoryWindow w) {
        Stage stage = UiTestSupport.layout(w);
        primeViewport(stage);
        for (int pass = 0; pass < 2; pass++) {
            for (com.badlogic.gdx.scenes.scene2d.ui.Table t :
                    UiTestSupport.findAll(w.root(), com.badlogic.gdx.scenes.scene2d.ui.Table.class)) {
                t.validate();
            }
        }
        stage.act(0f);
        return stage;
    }

    private static Vector2 slotStagePoint(Actor avatarBox, int slot) {
        PaperDollRules.SlotRect rect = PaperDollRules.rectFor(slot);
        return avatarBox.localToStageCoordinates(new Vector2(
            rect.centerX() * avatarBox.getWidth(), rect.centerY() * avatarBox.getHeight()));
    }

    private static void dragCellTo(Stage stage, InventoryWindow w, Vector2 target) throws Exception {
        Group dragArea = (Group) fieldOf(w.getItemView(), "dragArea");
        Actor cell = dragArea.getChildren().get(0);
        Vector2 start = centerOf(cell);
        assertTrue(touchDown(stage, start), "item press consumed");
        touchDragged(stage, start.x + 40f, start.y + 40f);
        touchUp(stage, target);
    }

    @Test
    void nullListenerKeepsWholeBoxEquip() throws Exception {
        Skin skin = UiTestSupport.testSkin();
        Recorder recorder = new Recorder();
        InventoryWindow w = new InventoryWindow(skin, null, null, null);
        w.setListener(recorder);
        w.updatePlayer(List.of(stack("iron_sword", 1)), List.of(), 10, 100, 21);
        Stage stage = laidOut(w);
        Actor avatarBox = (Actor) fieldOf(w, "avatarBox");

        dragCellTo(stage, w, centerOf(avatarBox));

        assertEquals(1, recorder.used.size(), "whole-box drop still equips without a listener");
        assertEquals(0, recorder.paperEquips.size(), "no paper routing without a listener");
    }

    @Test
    void paperDropOnAcceptingRectReportsSlotAndWrongRectRefuses() throws Exception {
        Skin skin = UiTestSupport.testSkin();
        Recorder recorder = new Recorder();
        InventoryWindow w = new InventoryWindow(skin, null, null, null);
        w.setListener(recorder);
        w.setMessageCallback(recorder);
        w.setPaperDollListener(recorder);
        w.updatePlayer(List.of(stack("iron_sword", 1)), List.of(), 10, 100, 21);
        Stage stage = laidOut(w);
        Actor avatarBox = (Actor) fieldOf(w, "avatarBox");

        // Weapon type 0 wears in CarriedRight; drop on that rect.
        dragCellTo(stage, w, slotStagePoint(avatarBox, EquipRules.SLOT_CARRIED_RIGHT));
        assertEquals(List.of(EquipRules.SLOT_CARRIED_RIGHT), recorder.paperEquips);
        assertEquals(0, recorder.used.size(), "paper path replaces the whole-box equip");

        // Same sword onto the helmet rect: refused with a message.
        dragCellTo(stage, w, slotStagePoint(avatarBox, EquipRules.SLOT_HELMET));
        assertEquals(1, recorder.paperEquips.size(), "wrong rect does not equip");
        assertEquals(0, recorder.used.size(), "wrong rect falls back to nothing");
        assertEquals(1, recorder.messages.size(), "refusal reported");
        assertTrue(recorder.messages.get(0).contains("Helmet"),
            "refusal names the slot: " + recorder.messages.get(0));
    }

    @Test
    void paperClickOnWornRectUnequips() throws Exception {
        Skin skin = UiTestSupport.testSkin();
        Recorder recorder = new Recorder();
        InventoryWindow w = new InventoryWindow(skin, null, null, null);
        w.setListener(recorder);
        w.setPaperDollListener(recorder);
        w.updatePlayer(List.of(stack("iron_sword", 1)),
            List.of(new InventoryWindow.WornSlot("0", "Iron Helm")), 10, 100, 21);
        Stage stage = laidOut(w);
        Actor avatarBox = (Actor) fieldOf(w, "avatarBox");

        touchDown(stage, slotStagePoint(avatarBox, EquipRules.SLOT_HELMET));
        touchUp(stage, slotStagePoint(avatarBox, EquipRules.SLOT_HELMET));
        stage.act(0f);
        assertEquals(List.of(EquipRules.SLOT_HELMET), recorder.paperUnequips);

        // Empty worn rect click: nothing to unequip.
        touchDown(stage, slotStagePoint(avatarBox, EquipRules.SLOT_BOOTS));
        touchUp(stage, slotStagePoint(avatarBox, EquipRules.SLOT_BOOTS));
        stage.act(0f);
        assertEquals(1, recorder.paperUnequips.size(), "empty rect click unequips nothing");
    }
}

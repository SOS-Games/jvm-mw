package io.github.jvmmw.esm;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntSupplier;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jvmmw.esm.ItemModel.ItemStack;
import io.github.jvmmw.esm.PickpocketItemModel.Inputs;

/** Pickpocket hiding, filtering and detection rolls (pickpocketitemmodel.cpp @ f4bec41). */
class PickpocketItemModelTest {
    // Thief 50/40/30/1, victim 50/40/20/1: x = 44, base y = 34 (see PickpocketRulesTest).
    private static final Inputs STANDARD = new Inputs(50f, 40f, 30f, 1f, 50f, 40f, 20f, 1f);

    /** Queue-backed rolls; fails if over-drawn so exact consumption is pinned. */
    private static final class RollQueue implements IntSupplier {
        private final ArrayDeque<Integer> rolls = new ArrayDeque<>();
        private int drawn;

        RollQueue(int... values) {
            for (int value : values) {
                rolls.addLast(value);
            }
        }

        @Override
        public int getAsInt() {
            Integer next = rolls.pollFirst();
            if (next == null) {
                throw new AssertionError("roll0to99 over-drawn after " + drawn + " draws");
            }
            drawn++;
            return next;
        }
    }

    private static final class RecordingListener implements PickpocketItemModel.Listener {
        private final List<String> calls = new ArrayList<>();
        private ItemStack takenItem;
        private int takenCount;
        private int crimeCount;
        private int skillCount;
        private int closeCount;
        private int takeCount;

        @Override
        public void onCommitCrimePickpocket() {
            crimeCount++;
            calls.add("crime");
        }

        @Override
        public void onItemTaken(ItemStack item, int count) {
            takeCount++;
            takenItem = item;
            takenCount = count;
            calls.add("taken");
        }

        @Override
        public void onSkillUsageSucceeded() {
            skillCount++;
            calls.add("skill");
        }

        @Override
        public void onCloseContainer() {
            closeCount++;
            calls.add("close");
        }
    }

    private static ItemStack stack(String recordId) {
        return new ItemStack(recordId, null, 1, false, false);
    }

    private static List<String> recordIds(List<ItemStack> stacks) {
        List<String> ids = new ArrayList<>(stacks.size());
        for (ItemStack stack : stacks) {
            ids.add(stack.recordId);
        }
        return ids;
    }

    @Test
    void hidesOnlyRollAboveChance() {
        // Sneak 30 (cpp:36): rolls 10,31,30,99 hide only 31 and 99; 30 is not > 30.
        ItemStack a = stack("item_a");
        ItemStack b = stack("item_b");
        ItemStack c = stack("item_c");
        ItemStack d = stack("item_d");
        RollQueue rolls = new RollQueue(10, 31, 30, 99);
        PickpocketItemModel model = new PickpocketItemModel(
            List.of(a, b, c, d), STANDARD, () -> false, true, rolls, null);
        assertEquals(List.of("item_a", "item_c"), recordIds(model.visibleItems()));
        assertEquals(4, rolls.drawn);
    }

    @Test
    void hideItemsFalseConsumesNoRolls() {
        // Knocked-down open (hideItems=false): no rolls consumed, all visible.
        RollQueue rolls = new RollQueue();
        PickpocketItemModel model = new PickpocketItemModel(
            List.of(stack("item_a"), stack("item_b")), STANDARD, () -> true, false, rolls, null);
        assertEquals(List.of("item_a", "item_b"), recordIds(model.visibleItems()));
        assertEquals(0, rolls.drawn);
    }

    @Test
    void updateSkipsBoundEquippedHiddenInOrder() {
        // Ctor rolls are consumed for bound/equipped too (cpp:34-38):
        // rolls 0,0,99,0,0 hide only the third stack.
        ItemStack bound = new ItemStack("bound_sword", null, 1, false, true);
        ItemStack equipped = stack("worn_shirt");
        equipped.type = ItemStack.Type.Equipped;
        ItemStack hidden = stack("hidden_gem");
        ItemStack first = stack("first_visible");
        ItemStack second = stack("second_visible");
        List<ItemStack> source = List.of(bound, equipped, hidden, first, second);
        RollQueue rolls = new RollQueue(0, 0, 99, 0, 0);
        PickpocketItemModel model = new PickpocketItemModel(
            source, STANDARD, () -> false, true, rolls, null);
        model.update(source);
        assertEquals(List.of("first_visible", "second_visible"), recordIds(model.visibleItems()));
        assertEquals(5, rolls.drawn);
        assertEquals(2, model.getItemCount());
        assertSame(first, model.getItem(0));
    }

    @Test
    void hiddenMatchUsesStacksEqual() {
        // Hidden A (ref token X). Update source: B same record, different ref,
        // full/no-script defaults -> hidden via stacks() (itemmodel.cpp:34-54);
        // C a copy of A -> hidden via sameBase. D differs -> stays visible.
        Object tokenX = new Object();
        ItemStack a = stack("gem");
        a.ref = tokenX;
        RollQueue rolls = new RollQueue(99);
        PickpocketItemModel model = new PickpocketItemModel(
            List.of(a), STANDARD, () -> false, true, rolls, null);
        ItemStack b = stack("gem");
        b.ref = new Object();
        ItemStack c = new ItemStack(a);
        ItemStack d = stack("other_gem");
        model.update(List.of(b, c, d));
        assertEquals(List.of("other_gem"), recordIds(model.visibleItems()));
    }

    @Test
    void getItemBoundsThrowLiteralMessages() {
        PickpocketItemModel model = new PickpocketItemModel(
            List.of(stack("item_a")), STANDARD, () -> false, false, new RollQueue(), null);
        IllegalArgumentException negative = assertThrows(IllegalArgumentException.class, () -> model.getItem(-1));
        assertEquals("Invalid index supplied", negative.getMessage());
        IllegalArgumentException atSize = assertThrows(IllegalArgumentException.class, () -> model.getItem(1));
        assertEquals("Item index out of range", atSize.getMessage());
    }

    @Test
    void allowedToUseItemsFalse_and_onDropItemFalse() {
        PickpocketItemModel model = new PickpocketItemModel(
            List.of(), STANDARD, () -> false, false, new RollQueue(), null);
        assertFalse(model.allowedToUseItems());
        assertFalse(model.onDropItem(stack("item_a"), 1));
    }

    @Test
    void knockedDownTakeSkipsRollsAndCrime() {
        // cpp:106-107 delegates to the source model; no roll, no callbacks here.
        ItemStack item = stack("item_a");
        RollQueue rolls = new RollQueue();
        RecordingListener listener = new RecordingListener();
        PickpocketItemModel model = new PickpocketItemModel(
            List.of(item), STANDARD, () -> true, false, rolls, listener);
        assertTrue(model.onTakeItem(item, 1));
        assertEquals(0, rolls.drawn);
        assertEquals(List.of(), listener.calls);
        assertFalse(model.pickpocketDetected());
    }

    @Test
    void successfulStealTrainsAndReportsTaken() {
        // valueTerm = 10 * 0.3 * 0 = 0; y = 34, x = 44, t = 54;
        // pcSneak / 5 = 6, t not < 6, t = min(75, 54) = 54: roll 54 safe.
        ItemStack item = stack("item_a");
        RecordingListener listener = new RecordingListener();
        PickpocketItemModel model = new PickpocketItemModel(
            List.of(item), STANDARD, () -> false, false, new RollQueue(54), listener);
        assertTrue(model.onTakeItem(item, 1));
        assertEquals(List.of("skill", "taken"), listener.calls);
        assertSame(item, listener.takenItem);
        assertEquals(1, listener.takenCount);
        assertEquals(0, listener.crimeCount);
        assertEquals(0, listener.closeCount);
        assertFalse(model.pickpocketDetected());
    }

    @Test
    void detectedStealRefusesCrimeAndCloses() {
        // Same arithmetic as above; roll 55 > 54 detected (cpp:123-129).
        ItemStack item = stack("item_a");
        RecordingListener listener = new RecordingListener();
        PickpocketItemModel model = new PickpocketItemModel(
            List.of(item), STANDARD, () -> false, false, new RollQueue(55), listener);
        assertFalse(model.onTakeItem(item, 1));
        assertEquals(List.of("crime", "close"), listener.calls);
        assertEquals(0, listener.takeCount);
        assertEquals(0, listener.skillCount);
        assertTrue(model.pickpocketDetected());
    }

    @Test
    void detectedStealDoesNotRetriggerOnClose() {
        // After a detected take, onClose returns on the detected guard (cpp:90)
        // and draws no roll (queue is empty; any draw would fail).
        ItemStack item = stack("item_a");
        RecordingListener listener = new RecordingListener();
        PickpocketItemModel model = new PickpocketItemModel(
            List.of(item), STANDARD, () -> false, false, new RollQueue(55), listener);
        assertFalse(model.onTakeItem(item, 1));
        model.onClose(false);
        assertEquals(List.of("crime", "close"), listener.calls);
    }

    @Test
    void cleanCloseRollsFinish() {
        // finish() valueTerm 0: t = 54 as above; roll 54 safe, nothing fires (cpp:95).
        RecordingListener listener = new RecordingListener();
        RollQueue rolls = new RollQueue(54);
        PickpocketItemModel model = new PickpocketItemModel(
            List.of(), STANDARD, () -> false, false, rolls, listener);
        model.onClose(false);
        assertEquals(List.of(), listener.calls);
        assertEquals(1, rolls.drawn);
        assertFalse(model.pickpocketDetected());
    }

    @Test
    void detectedCloseCommitsCrimeOnce() {
        // Roll 55 > 54: crime + close once (cpp:98-100); second close is guarded.
        RecordingListener listener = new RecordingListener();
        PickpocketItemModel model = new PickpocketItemModel(
            List.of(), STANDARD, () -> false, false, new RollQueue(55), listener);
        model.onClose(false);
        assertEquals(List.of("crime", "close"), listener.calls);
        assertTrue(model.pickpocketDetected());
        model.onClose(false);
        assertEquals(List.of("crime", "close"), listener.calls);
    }

    @Test
    void closeWhileContainerActiveIsNoOp() {
        // Temporarily hidden guard (cpp:88-89): no roll, no state change;
        // a later real close still rolls finish().
        RecordingListener listener = new RecordingListener();
        RollQueue rolls = new RollQueue(55);
        PickpocketItemModel model = new PickpocketItemModel(
            List.of(), STANDARD, () -> false, false, rolls, listener);
        model.onClose(true);
        assertEquals(List.of(), listener.calls);
        assertEquals(0, rolls.drawn);
        model.onClose(false);
        assertEquals(List.of("crime", "close"), listener.calls);
        assertEquals(1, rolls.drawn);
    }

    @Test
    void pickScalesWithStackValueThroughModel() {
        // stackValue = 100 * 2 = 200; valueTerm = 10 * 0.3 * 200 = 600.
        // y = 600 + 34 = 634; x = 44: t = 88 - 634 = -546 < 6: threshold 6.
        EsmObject valuable = new EsmObject();
        valuable.value = 100;
        ItemStack item = stack("valuable");
        item.obj = valuable;
        PickpocketItemModel safe = new PickpocketItemModel(
            List.of(item), STANDARD, () -> false, false, new RollQueue(6), null);
        assertTrue(safe.onTakeItem(item, 2));
        PickpocketItemModel caught = new PickpocketItemModel(
            List.of(item), STANDARD, () -> false, false, new RollQueue(7), null);
        assertFalse(caught.onTakeItem(item, 2));
        assertTrue(caught.pickpocketDetected());
    }
}

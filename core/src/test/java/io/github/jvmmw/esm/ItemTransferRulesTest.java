package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import io.github.jvmmw.esm.EsmObject.ContItem;
import io.github.jvmmw.esm.ItemModel.ItemStack;
import io.github.jvmmw.esm.ItemTransferRules.TransferResult;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Partial add/copy/remove/move, container contents, drop checks, profit. */
class ItemTransferRulesTest {
    private static Map<String, Integer> counts(Object... entries) {
        Map<String, Integer> result = new LinkedHashMap<>();
        for (int i = 0; i < entries.length; i += 2) {
            result.put((String) entries[i], (Integer) entries[i + 1]);
        }
        return result;
    }

    private static EsmObject obj(String rec, String id) {
        EsmObject obj = new EsmObject();
        obj.rec = rec;
        obj.id = id;
        return obj;
    }

    @Test
    void countsAddRemoveAndEraseAtZero() {
        Map<String, Integer> inv = counts("sword", 5);
        ItemTransferRules.addToCounts(inv, "Sword", 2);
        assertEquals(counts("sword", 7), inv);
        ItemTransferRules.copyToCounts(inv, "potion", 3);
        assertEquals(counts("sword", 7, "potion", 3), inv);

        assertTrue(ItemTransferRules.removeFromCounts(inv, "sword", 4));
        assertEquals(3, inv.get("sword"));
        // Removing the last units erases the entry (store.remove semantics).
        assertTrue(ItemTransferRules.removeFromCounts(inv, "sword", 3));
        assertFalse(inv.containsKey("sword"));
    }

    @Test
    void removeTooManyRefusesWithoutChange() {
        // OpenMW removeItem throws (inventoryitemmodel.cpp:84-94);
        // Java refuses and changes nothing.
        Map<String, Integer> inv = counts("sword", 2);
        assertFalse(ItemTransferRules.removeFromCounts(inv, "sword", 3));
        assertEquals(counts("sword", 2), inv);
        assertFalse(ItemTransferRules.removeFromCounts(inv, "missing", 1));
        assertEquals(counts("sword", 2), inv);
    }

    @Test
    void moveWholeVsPartialFollowsStackEmptying() {
        // ItemModel::moveItem: emptied source transfers the ref,
        // otherwise a copy is made (itemmodel.cpp:58-65).
        Map<String, Integer> src = counts("sword", 5);
        Map<String, Integer> dst = counts();
        assertEquals(TransferResult.COPIED_PARTIAL,
            ItemTransferRules.moveItem(src, dst, "sword", 2, false));
        assertEquals(counts("sword", 3), src);
        assertEquals(counts("sword", 2), dst);

        assertEquals(TransferResult.MOVED_WHOLE,
            ItemTransferRules.moveItem(src, dst, "sword", 3, false));
        assertTrue(src.isEmpty());
        assertEquals(counts("sword", 5), dst);
    }

    @Test
    void moveRefusalsChangeNothing() {
        Map<String, Integer> src = counts("sword", 2);
        Map<String, Integer> dst = counts("potion", 1);
        // Bound items never move (inventoryitemmodel.cpp:97-106).
        assertEquals(TransferResult.REFUSED,
            ItemTransferRules.moveItem(src, dst, "sword", 1, true));
        // More than present refuses.
        assertEquals(TransferResult.REFUSED,
            ItemTransferRules.moveItem(src, dst, "sword", 3, false));
        assertEquals(counts("sword", 2), src);
        assertEquals(counts("potion", 1), dst);
    }

    @Test
    void containerPartialTakeAndPutBack() {
        List<ContItem> contents = new ArrayList<>(List.of(
            new ContItem("iron sword", 5), new ContItem("potion", 2)));
        // Partial take leaves the remainder in place.
        assertTrue(ItemTransferRules.removeFromContents(contents, "Iron Sword", 2, false));
        assertEquals(3, contents.get(0).count);
        // Taking the rest drops the entry entirely.
        assertTrue(ItemTransferRules.removeFromContents(contents, "iron sword", 3, false));
        assertEquals(1, contents.size());
        assertEquals("potion", contents.get(0).item);
        // Too many refuses without change.
        assertFalse(ItemTransferRules.removeFromContents(contents, "potion", 5, false));
        assertEquals(2, contents.get(0).count);
        // Put-back merges into the existing entry, casing kept.
        ItemTransferRules.addToContents(contents, "POTION", 4);
        assertEquals(1, contents.size());
        assertEquals(new ContItem("potion", 6).count, contents.get(0).count);
        assertEquals("potion", contents.get(0).item);
        // A new id appends.
        ItemTransferRules.addToContents(contents, "scroll", 1);
        assertEquals(2, contents.size());
        assertEquals("scroll", contents.get(1).item);
    }

    @Test
    void merchantRestockQuantityOffsetsRemovalOnlyWhenTrading() {
        // Negative quantity + trading: toRemove 10 + (-100) = -90 <= 0,
        // satisfied, nothing removed (containeritemmodel.cpp:134-141).
        List<ContItem> contents = new ArrayList<>(List.of(new ContItem("arrow", -100)));
        assertTrue(ItemTransferRules.removeFromContents(contents, "arrow", 10, true));
        assertEquals(-100, contents.get(0).count);
        // Not trading: the negative stack supplies nothing.
        assertFalse(ItemTransferRules.removeFromContents(contents, "arrow", 10, false));
        assertEquals(-100, contents.get(0).count);
    }

    @Test
    void dropChecksFollowOnDropItemOrder() {
        // Weight table: anvil 6, sword 3 (containeritemmodel.cpp:243-250
        // arithmetic: newEncumbrance = current + weight * count).
        ItemTransferRules.WeightOf weights = id -> "anvil".equals(id) ? 6f : 3f;
        List<ContItem> contents = List.of(new ContItem("anvil", 2)); // current 12
        // No target refuses outright (line 219-220).
        assertFalse(ItemTransferRules.canDropIntoContainer(
            contents, "sword", 1, false, true, false, 100f, weights));
        // Non-container targets always accept (line 224-225).
        assertTrue(ItemTransferRules.canDropIntoContainer(
            contents, "sword", 1, true, false, true, 0f, weights));
        // Organic refuses (229-233), zero capacity refuses (236-241).
        assertFalse(ItemTransferRules.canDropIntoContainer(
            contents, "sword", 1, true, true, true, 100f, weights));
        assertFalse(ItemTransferRules.canDropIntoContainer(
            contents, "sword", 1, true, true, false, 0f, weights));
        // Exact fit passes: 12 + 3*1 = 15 <= nextUp(15) (246-250).
        assertTrue(ItemTransferRules.canDropIntoContainer(
            contents, "sword", 1, true, true, false, 15f, weights));
        // One over refuses: 12 + 3*2 = 18 > nextUp(15).
        assertFalse(ItemTransferRules.canDropIntoContainer(
            contents, "sword", 2, true, true, false, 15f, weights));
    }

    @Test
    void companionProfitCreditDebitGatedByHasProfit() {
        // modifyProfit(+value*count) on give, -(value*count) on take,
        // only with a minimumprofit local (companionitemmodel.cpp:28-50).
        int[] profit = {0};
        Map<String, Integer> inv = counts();
        ItemTransferRules.companionAdd(inv, "sword", 3, 100, true, d -> profit[0] += d);
        assertEquals(300, profit[0]); // 100 * 3
        assertEquals(counts("sword", 3), inv);

        assertTrue(ItemTransferRules.companionRemove(inv, "sword", 1, 100, true, d -> profit[0] += d));
        assertEquals(200, profit[0]); // 300 - 100*1
        assertEquals(counts("sword", 2), inv);

        // Without the local nothing is credited or debited.
        ItemTransferRules.companionAdd(inv, "sword", 1, 100, false, d -> profit[0] += d);
        assertEquals(200, profit[0]);
        assertTrue(ItemTransferRules.companionRemove(inv, "sword", 1, 100, false, d -> profit[0] += d));
        assertEquals(200, profit[0]);
        assertEquals(counts("sword", 2), inv);
    }

    @Test
    void buildStacksMarksWornAndSkipsHidden() {
        // InventoryItemModel::update: Equipped type for worn units,
        // showsInInventory filter, unresolved records skipped
        // (inventoryitemmodel.cpp:108-132).
        Map<String, EsmObject> records = Map.of(
            "sword", obj("WEAP", "sword"),
            "potion", obj("ALCH", "potion"),
            "werewolfrobe", obj("CLOT", "werewolfrobe"));
        Map<String, Integer> inv = counts("sword", 1, "potion", 4, "werewolfrobe", 1);
        Map<Integer, String> worn = Map.of(EquipRules.SLOT_CARRIED_RIGHT, "sword");
        List<ItemStack> stacks = ItemTransferRules.buildStacks(inv, worn, records::get);
        assertEquals(2, stacks.size());
        assertEquals(ItemStack.Type.Equipped, stacks.get(0).type);
        assertEquals("sword", stacks.get(0).recordId);
        assertEquals(ItemStack.Type.Normal, stacks.get(1).type);
        assertEquals(4, stacks.get(1).count);
    }
}

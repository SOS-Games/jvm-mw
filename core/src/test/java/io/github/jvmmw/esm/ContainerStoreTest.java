package io.github.jvmmw.esm;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jvmmw.esm.ContainerStore.EnchantChargeOf;
import io.github.jvmmw.esm.EsmObject.ContItem;

/** ContainerStore ops: every stacks clause, gold folding, signed counts, recharge, transfers. */
class ContainerStoreTest {
    private static final EnchantChargeOf MAX_100 = unit -> 100f;

    private static EsmObject object(String id, String rec) {
        EsmObject obj = new EsmObject();
        obj.id = id.toLowerCase();
        obj.rec = rec;
        return obj;
    }

    private static EsmObject sword() {
        EsmObject obj = object("iron_sword", "WEAP");
        obj.weaponType = 1;
        obj.weaponHealth = 100;
        obj.weight = 1f;
        return obj;
    }

    private static ItemUnit unit(String recordId, EsmObject obj, int count) {
        return new ItemUnit(recordId, obj, count);
    }

    @Test
    void stacksBaseClauses() {
        ContainerStore store = new ContainerStore();
        ItemUnit a = unit("iron_sword", sword(), 1);
        ItemUnit b = unit("iron_sword", sword(), 1);
        // Same record, both untouched (full health via the -1 sentinel), no soul/script: stacks.
        assertTrue(store.stacks(a, b, MAX_100));
        // An item never stacks onto itself.
        assertFalse(store.stacks(a, a, MAX_100));
        // Different record ids never stack.
        assertFalse(store.stacks(a, unit("steel_sword", sword(), 1), MAX_100));
    }

    @Test
    void stacksEnchantClause() {
        ContainerStore store = new ContainerStore();
        EsmObject enchanted = sword();
        enchanted.enchantId = "ench1";
        ItemUnit full = unit("iron_sword", enchanted, 1); // enchant charge -1 reads as the 100 max
        ItemUnit partial = unit("iron_sword", enchanted, 1);
        partial.setEnchantmentCharge(50f);
        ItemUnit alsoFull = unit("iron_sword", enchanted, 1);
        alsoFull.setEnchantmentCharge(100f);
        // One side below the 100 max blocks stacking, either way round.
        assertFalse(store.stacks(full, partial, MAX_100));
        assertFalse(store.stacks(partial, alsoFull, MAX_100));
        // Both at the max (one via the -1 sentinel) stacks.
        assertTrue(store.stacks(full, alsoFull, MAX_100));
    }

    @Test
    void stacksSoulAndScriptClauses() {
        ContainerStore store = new ContainerStore();
        ItemUnit filled = unit("misc_soulgem", object("misc_soulgem", "MISC"), 1);
        filled.setSoul("scamp");
        ItemUnit empty = unit("misc_soulgem", object("misc_soulgem", "MISC"), 1);
        ItemUnit alsoFilled = unit("misc_soulgem", object("misc_soulgem", "MISC"), 1);
        alsoFilled.setSoul("scamp");
        // Different souls never stack; equal souls do.
        assertFalse(store.stacks(filled, empty, MAX_100));
        assertTrue(store.stacks(filled, alsoFilled, MAX_100));

        EsmObject scriptedObj = object("iron_sword", "WEAP");
        scriptedObj.weaponType = 1;
        scriptedObj.weaponHealth = 100;
        scriptedObj.scriptId = "swordscript";
        ItemUnit scripted = unit("iron_sword", scriptedObj, 1);
        ItemUnit plain = unit("iron_sword", sword(), 1);
        ItemUnit plain2 = unit("iron_sword", sword(), 1);
        // Any scripted side blocks stacking.
        assertFalse(store.stacks(scripted, plain, MAX_100));
        assertFalse(store.stacks(plain, scripted, MAX_100));
        assertTrue(store.stacks(plain, plain2, MAX_100));
    }

    @Test
    void stacksHealthAndLightClauses() {
        ContainerStore store = new ContainerStore();
        ItemUnit full = unit("iron_sword", sword(), 1); // charge -1 reads as max health 100
        ItemUnit worn = unit("iron_sword", sword(), 1);
        worn.setCharge(50);
        // Partly used items never stack: the left health gate needs both sides full.
        assertFalse(store.stacks(full, worn, MAX_100));
        assertFalse(store.stacks(worn, full, MAX_100));

        // Literal left-side gate: a left entry with no item health passes
        // the clause even when the right side is partly used.
        ItemUnit noHealthLeft = unit("iron_sword", object("iron_sword", "MISC"), 1);
        assertTrue(store.stacks(noHealthLeft, worn, MAX_100));

        // Lights compare remaining usage: untouched reads the record time (60),
        // touched reads chargeFloat.
        EsmObject lightObj = object("lamp", "LIGH");
        lightObj.lightUsageTime = 60;
        ItemUnit untouched = unit("lamp", lightObj, 1);
        ItemUnit sixtyLeft = unit("lamp", lightObj, 1);
        sixtyLeft.setCharge(5);
        sixtyLeft.setChargeFloat(60f);
        ItemUnit thirtyLeft = unit("lamp", lightObj, 1);
        thirtyLeft.setCharge(5);
        thirtyLeft.setChargeFloat(30f);
        assertTrue(store.stacks(untouched, sixtyLeft, MAX_100)); // 60 == 60
        assertFalse(store.stacks(untouched, thirtyLeft, MAX_100)); // 60 != 30
        assertTrue(store.stacks(sixtyLeft, unit("lamp", lightObj, 1), MAX_100)); // 60 vs untouched 60
    }

    @Test
    void stacksInventoryWornClause() {
        ContainerStore inventory = new ContainerStore(true);
        ItemUnit wornUnit = unit("iron_ring", object("iron_ring", "CLOT"), 1);
        ItemUnit carried = unit("iron_ring", object("iron_ring", "CLOT"), 1);
        inventory.setWornUnits(List.of(wornUnit));
        // Either side worn in a non-stackable slot blocks inventory stacking.
        assertFalse(inventory.stacks(wornUnit, carried, MAX_100));
        assertFalse(inventory.stacks(carried, wornUnit, MAX_100));
        inventory.setStackWhenEquipped(unit -> true);
        assertTrue(inventory.stacks(wornUnit, carried, MAX_100));
        // A plain store has no worn set: stacking is unaffected.
        ContainerStore plain = new ContainerStore();
        assertTrue(plain.stacks(wornUnit, carried, MAX_100));
    }

    @Test
    void goldFolding() {
        ContainerStore store = new ContainerStore();
        ItemUnit gold = store.add("gold_100", 5, MAX_100);
        // Any gold id lands as a fresh gold_001 entry.
        assertEquals("gold_001", gold.recordId);
        assertEquals(5, gold.getCount(false));

        ItemUnit again = store.add("gold_025", 3, MAX_100);
        // 5 + 3 = 8 folds into the same entry.
        assertSame(gold, again);
        assertEquals(8, gold.getCount(false));
        assertEquals(8, store.count("gold_001"));
        assertEquals(1, store.entries().size());

        assertTrue(ContainerStore.isGoldId("gold_005"));
        assertTrue(ContainerStore.isGoldId("GOLD_010"));
        assertFalse(ContainerStore.isGoldId("gold_050"));
        assertFalse(ContainerStore.isGoldId("iron_sword"));
    }

    @Test
    void addStacksPlainAndSkipsWornInInventory() {
        ContainerStore plain = new ContainerStore();
        ItemUnit first = plain.add(unit("iron_sword", sword(), 1), 1, MAX_100);
        ItemUnit merged = plain.add(unit("iron_sword", sword(), 1), 2, MAX_100);
        // 1 + 2 = 3 in one entry.
        assertSame(first, merged);
        assertEquals(3, first.getCount(false));

        ItemUnit partial = unit("iron_sword", sword(), 1);
        partial.setCharge(50);
        ItemUnit separate = plain.add(partial, 1, MAX_100);
        // Partly used swords never stack onto the full entry.
        assertNotSame(first, separate);
        assertEquals(2, plain.entries().size());

        ContainerStore inventory = new ContainerStore(true);
        ItemUnit wornUnit = inventory.add(unit("iron_sword", sword(), 1), 1, MAX_100);
        inventory.setWornUnits(List.of(wornUnit));
        ItemUnit carried = inventory.add(unit("iron_sword", sword(), 1), 2, MAX_100);
        // Equipped entries are skipped while stacking: a second entry forms.
        assertNotSame(wornUnit, carried);
        assertEquals(1, wornUnit.getCount(false));
        assertEquals(2, carried.getCount(false));
    }

    @Test
    void addResetsLandedEntryAndNotifies() {
        ContainerStore store = new ContainerStore();
        int[] addedCount = {0};
        store.setContListener(new ContainerStore.ContainerStoreListener() {
            @Override
            public void itemAdded(ItemUnit item, int count) {
                addedCount[0] += count;
            }
        });
        ItemUnit prototype = unit("iron_sword", sword(), 1);
        prototype.setOwner("npc1");
        prototype.setFaction("fighters");
        prototype.setFactionRank(3);
        prototype.globalVariable = "rentvar";
        ItemUnit landed = store.add(prototype, 4, MAX_100);
        // add() clears owner/faction/global and stamps faction rank -2 (containerstore.cpp:432-436).
        assertEquals("", landed.getOwner());
        assertEquals("", landed.getFaction());
        assertEquals(-2, landed.getFactionRank());
        assertEquals("", landed.getGlobalVariable());
        assertEquals(4, landed.getCount(false));
        assertEquals(4, addedCount[0]);

        // Inventory-style stores suppress the listener (the C++ typeid check).
        ContainerStore inventory = new ContainerStore(true);
        int[] inventoryAdded = {0};
        inventory.setContListener(new ContainerStore.ContainerStoreListener() {
            @Override
            public void itemAdded(ItemUnit item, int count) {
                inventoryAdded[0] += count;
            }
        });
        inventory.add(unit("iron_sword", sword(), 1), 1, MAX_100);
        assertEquals(0, inventoryAdded[0]);
    }

    @Test
    void unstackSplitsWithFreshIdentity() {
        ContainerStore store = new ContainerStore();
        ItemUnit entry = store.addNewStack(unit("iron_sword", sword(), 5), 5);
        entry.setRefNum(new ItemRefNum(4, 1));

        ItemUnit split = store.unstack(entry, 2);
        // 5 - 2 = 3 in the new entry, 2 remain in the source; identity and refnum are fresh/unset.
        assertNotSame(entry, split);
        assertEquals(3, split.getCount(false));
        assertEquals(2, entry.getCount(false));
        assertFalse(split.getRefNum().isSet());
        assertTrue(split.unitId > 0 && split.unitId != entry.unitId);

        // Count 2 against 2 left: no-op, end() in OpenMW, null here.
        assertNull(store.unstack(entry, 2));
        assertEquals(2, entry.getCount(false));

        // Default count is 1: 2 - 1 = 1 lands in the new entry.
        ItemUnit single = store.unstack(entry);
        assertEquals(1, single.getCount(false));
        assertEquals(1, entry.getCount(false));
    }

    @Test
    void restackAbsorbsDonor() {
        ContainerStore store = new ContainerStore();
        ItemUnit partner = store.addNewStack(unit("iron_sword", sword(), 2), 2);
        ItemUnit donor = store.addNewStack(unit("iron_sword", sword(), 3), 3);
        ItemUnit landed = store.restack(donor, MAX_100);
        // 2 + 3 = 5 in the partner; the donor zeroes and stays in the list.
        assertSame(partner, landed);
        assertEquals(5, partner.getCount(false));
        assertEquals(0, donor.getCount(false));
        assertEquals(1, store.liveEntries().size());
        assertEquals(2, store.entries().size());

        // No partner: the donor returns untouched.
        ContainerStore solo = new ContainerStore();
        ItemUnit only = solo.addNewStack(unit("iron_sword", sword(), 1), 1);
        assertSame(only, solo.restack(only, MAX_100));
        assertEquals(1, only.getCount(false));

        // A foreign entry throws (runtime_error in OpenMW).
        ItemUnit foreign = unit("iron_sword", sword(), 1);
        assertThrows(IllegalArgumentException.class, () -> solo.restack(foreign, MAX_100));
    }

    @Test
    void signedRestockCounts() {
        ContainerStore store = new ContainerStore();
        ItemUnit entry = store.addNewStack(unit("gold_001", object("gold_001", "MISC"), -4), -4);
        // count(id) sums absolute counts: |-4| = 4.
        assertEquals(4, store.count("gold_001"));
        // Merging -1: addItems(-4, -1) = -(|-4| + |-1|) = -5 (negativity is infectious).
        store.add(unit("gold_001", object("gold_001", "MISC"), -1), -1, MAX_100);
        assertEquals(-5, entry.getCount(false));
        assertEquals(5, store.count("gold_001"));
        // Removing 3: subtractItems(-5, 3) = -(|-5| - |3|) = -2; removed reports 3.
        assertEquals(3, store.remove("gold_001", 3));
        assertEquals(-2, entry.getCount(false));
        assertEquals(2, store.count("gold_001"));
    }

    @Test
    void removeMutatesThenReports() {
        ContainerStore store = new ContainerStore();
        ItemUnit first = store.addNewStack(unit("iron_sword", sword(), 2), 2);
        ItemUnit second = store.addNewStack(unit("iron_sword", sword(), 3), 3);
        store.setSelectedEnchantItem(second);

        // Removing 4 drains the first entry (2) and 2 of the second (3 - 2 = 1 left).
        assertEquals(4, store.remove("iron_sword", 4));
        assertEquals(0, first.getCount(false));
        assertEquals(1, second.getCount(false));
        assertSame(second, store.getSelectedEnchantItem());

        // Removing 1 more empties the second entry and clears the selected enchant item.
        assertEquals(1, store.remove("iron_sword", 1));
        assertEquals(0, second.getCount(false));
        assertNull(store.getSelectedEnchantItem());

        // Shortfall reports what was there (0) instead of refusing: nothing left to take.
        assertEquals(0, store.remove("iron_sword", 99));
        // Entries are retained at zero, filtered from the live view.
        assertEquals(2, store.entries().size());
        assertEquals(0, store.liveEntries().size());
    }

    @Test
    void findReplacementPrefersLowestPositiveHealth() {
        ContainerStore store = new ContainerStore();
        ItemUnit health30 = store.addNewStack(unit("iron_sword", sword(), 1), 1);
        health30.setCharge(30);
        ItemUnit health10 = store.addNewStack(unit("iron_sword", sword(), 1), 1);
        health10.setCharge(10);
        ItemUnit health0 = store.addNewStack(unit("iron_sword", sword(), 1), 1);
        health0.setCharge(0);
        ItemUnit health20 = store.addNewStack(unit("iron_sword", sword(), 1), 1);
        health20.setCharge(20);
        // 30 sets the bar; 10 undercuts it; 0 never wins while a positive exists; 20 stays above 10.
        assertSame(health10, store.findReplacement("iron_sword"));

        ContainerStore brokenOnly = new ContainerStore();
        ItemUnit zero = brokenOnly.addNewStack(unit("iron_sword", sword(), 1), 1);
        zero.setCharge(0);
        ItemUnit five = brokenOnly.addNewStack(unit("iron_sword", sword(), 1), 1);
        five.setCharge(5);
        // Zero health holds the slot only until a positive-health entry appears (5 -> replace).
        assertSame(five, brokenOnly.findReplacement("iron_sword"));
        assertNull(brokenOnly.findReplacement("steel_sword"));
    }

    @Test
    void rechargeTicksAndRestacksAtFull() {
        ContainerStore store = new ContainerStore();
        EsmObject enchantedSword = sword();
        enchantedSword.enchantId = "ench1";
        ItemUnit draining = store.addNewStack(unit("iron_sword", enchantedSword, 1), 1);
        draining.setEnchantmentCharge(90f);
        ItemUnit full = store.addNewStack(unit("iron_sword", enchantedSword, 1), 1); // -1 sentinel reads full
        ItemUnit untouched = store.addNewStack(unit("steel_sword", enchantedSword, 1), 1);

        EsmObject castOnceObj = object("amulet", "CLOT");
        castOnceObj.enchantId = "ench2";
        ItemUnit castOnce = store.addNewStack(unit("amulet", castOnceObj, 1), 1);
        castOnce.setEnchantmentCharge(10f);

        EsmEnchantment whenUsed = new EsmEnchantment();
        whenUsed.type = EsmEnchantment.WHEN_USED;
        EsmEnchantment castOnceEnch = new EsmEnchantment();
        castOnceEnch.type = EsmEnchantment.CAST_ONCE;
        ContainerStore.EnchantmentOf enchantmentOf = entry ->
            "ench2".equals(entry.obj.enchantId) ? castOnceEnch : whenUsed;

        // Rate 1.0/s for 20 s adds 20: 90 + 20 caps at the 100 max, then restack folds draining into full.
        store.rechargeItems(20f, enchantmentOf, MAX_100, 1.0f);
        assertEquals(100f, draining.getEnchantmentCharge(), 0.0001f);
        assertEquals(0, draining.getCount(false));
        // addItems(1, 1) = 2 in the full partner.
        assertEquals(2, full.getCount(false));
        // The -1 sentinel never ticks.
        assertEquals(-1f, untouched.getEnchantmentCharge(), 0.0001f);
        // CastOnce enchantments are not on the recharge list.
        assertEquals(10f, castOnce.getEnchantmentCharge(), 0.0001f);
    }

    @Test
    void moveItemWholeVersusCopy() {
        ContainerStore source = new ContainerStore();
        ContainerStore target = new ContainerStore();
        ItemUnit entry = source.addNewStack(unit("iron_sword", sword(), 3), 3);
        entry.setCharge(40);
        entry.setRefNum(new ItemRefNum(4, 1));

        // Partial move of 1: the source keeps 2, a copy with count 1 lands (fresh refnum unset).
        ItemUnit copied = source.moveItem(entry, 1, target, MAX_100);
        assertNotSame(entry, copied);
        assertEquals(2, entry.getCount(false));
        assertEquals(1, copied.getCount(false));
        assertEquals(40, copied.getCharge());
        assertFalse(copied.getRefNum().isSet());

        // Whole move of the remaining 2: the entry object itself transfers, refnum kept.
        ItemUnit moved = source.moveItem(entry, 2, target, MAX_100);
        assertSame(entry, moved);
        assertEquals(2, moved.getCount(false));
        assertEquals(new ItemRefNum(4, 1), moved.getRefNum());
        assertEquals(0, source.liveEntries().size());
        assertEquals(2, target.liveEntries().size());
    }

    @Test
    void weightClearAndSearch() {
        ContainerStore store = new ContainerStore();
        EsmObject misc = object("misc_item", "MISC");
        misc.weight = 2.5f;
        store.addNewStack(unit("misc_item", misc, 3), 3);
        store.addNewStack(unit("misc_item", misc, -2), -2);
        ItemUnit empty = store.addNewStack(unit("misc_item", misc, 1), 1);
        empty.setCount(0);
        // getTotalWeight sums the absolute count when positive: 3 * 2.5 + 2 * 2.5 = 12.5; the zero entry adds 0.
        assertEquals(12.5f, store.getWeight(), 0.0001f);
        // search skips the zero-count tail and takes the first live entry.
        assertSame(store.entries().get(0), store.search("misc_item"));
        assertNull(store.search("absent"));

        store.clear();
        // clear() zeroes counts and keeps the entries.
        assertEquals(3, store.entries().size());
        assertEquals(0, store.liveEntries().size());
        assertEquals(0, store.count("misc_item"));
        assertEquals(0f, store.getWeight(), 0.0001f);
    }

    @Test
    void copyAndClone() {
        ContainerStore store = new ContainerStore();
        ItemUnit entry = store.addNewStack(unit("iron_sword", sword(), 1), 1);
        entry.setRefNum(new ItemRefNum(4, 1));
        store.setSelectedEnchantItem(entry);

        ContainerStore copy = new ContainerStore(store);
        ItemUnit copiedEntry = copy.entries().get(0);
        assertNotSame(entry, copiedEntry);
        // The copy constructor keeps refnums; the selected item remaps to the copy.
        assertEquals(new ItemRefNum(4, 1), copiedEntry.getRefNum());
        assertSame(copiedEntry, copy.getSelectedEnchantItem());

        ContainerStore clone = store.clone();
        // clone() additionally unsets every refnum (updateRefNums).
        assertFalse(clone.entries().get(0).getRefNum().isSet());
        assertEquals(new ItemRefNum(4, 1), entry.getRefNum());
    }

    @Test
    void fillScriptedSplitAndLeveledSkip() {
        EsmObject scriptedObj = object("scripted_thing", "MISC");
        scriptedObj.scriptId = "somescript";
        EsmObject plainObj = object("plain_thing", "MISC");
        EsmLevi list = new EsmLevi();
        list.id = "some_list";
        ItemStoreFill.Resolver resolver = new ItemStoreFill.Resolver() {
            @Override
            public EsmObject resolve(String recordId) {
                return switch (recordId) {
                    case "scripted_thing" -> scriptedObj;
                    case "plain_thing" -> plainObj;
                    default -> null;
                };
            }

            @Override
            public EsmLevi levelledList(String recordId) {
                return "some_list".equals(recordId) ? list : null;
            }
        };

        ContainerStore store = new ContainerStore();
        ItemStoreFill.fill(store,
            List.of(new ContItem("scripted_thing", 3), new ContItem("plain_thing", 2),
                new ContItem("some_list", 1), new ContItem("plain_thing", 0)),
            "owner1", resolver, listId -> "plain_thing", MAX_100);
        // Scripted items land one by one (3 single entries, never stacked); plain folds 2 + 1 (rolled) = 3;
        // the zero-count template entry adds nothing.
        assertEquals(3, store.count("scripted_thing"));
        assertEquals(4, store.entries().size());
        assertEquals(3, store.count("plain_thing"));
        assertEquals("owner1", store.search("plain_thing").getOwner());

        ContainerStore nonRandom = new ContainerStore();
        ItemStoreFill.fillNonRandom(nonRandom,
            List.of(new ContItem("some_list", 1), new ContItem("plain_thing", 1)),
            "", resolver, MAX_100);
        // Without a roll the leveled entry is skipped entirely.
        assertEquals(1, nonRandom.entries().size());
        assertEquals(1, nonRandom.count("plain_thing"));
    }
}

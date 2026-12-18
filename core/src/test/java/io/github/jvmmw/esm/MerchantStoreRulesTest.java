package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jvmmw.esm.ContainerStore.EnchantChargeOf;

/** Merchant exact-entry transfers, gold both ways, and the timed gold restock. */
class MerchantStoreRulesTest {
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
        obj.enchantId = "ench1";
        obj.weight = 1f;
        return obj;
    }

    private static ItemUnit unit(String recordId, EsmObject obj, int count) {
        return new ItemUnit(recordId, obj, count);
    }

    private static ContainerStore playerStore() {
        return new ContainerStore(true);
    }

    private static ItemUnit damagedSword(ContainerStore store, int count, int charge) {
        ItemUnit entry = store.addNewStack(unit("iron_sword", sword(), count), count);
        entry.setCharge(charge);
        entry.setEnchantmentCharge(30f);
        return entry;
    }

    private static int signedCount(ContainerStore store, String recordId) {
        int total = 0;
        for (ItemUnit entry : store.entries()) {
            if (entry.recordId.equals(recordId)) {
                total += entry.getCount(false);
            }
        }
        return total;
    }

    @Test
    void damagedSwordBuysWholeAndStaysExact() {
        ContainerStore merchant = new ContainerStore();
        ContainerStore player = playerStore();
        ItemUnit full = player.addNewStack(unit("iron_sword", sword(), 1), 1); // untouched, charge -1
        ItemUnit damaged = damagedSword(merchant, 1, 40);
        damaged.setRefNum(new ItemRefNum(4, 1));

        ItemUnit landed = MerchantStoreRules.buyFromMerchant(merchant, player, damaged, 1, MAX_100);

        // Whole-entry move: same object, damage and enchant charge intact,
        // and no merge into the player's full sword (partly used never stacks).
        assertSame(damaged, landed);
        assertEquals(40, landed.getCharge());
        assertEquals(30f, landed.getEnchantmentCharge(), 0.0001f);
        assertEquals(new ItemRefNum(4, 1), landed.getRefNum());
        assertEquals(-1, full.getCharge());
        assertEquals(1, full.getCount(false));
        assertEquals(0, merchant.liveEntries().size());
        assertEquals(2, player.liveEntries().size());
    }

    @Test
    void partialBuyCopiesConditionAndCharge() {
        ContainerStore merchant = new ContainerStore();
        ContainerStore player = playerStore();
        ItemUnit stack = damagedSword(merchant, 3, 40);

        ItemUnit landed = MerchantStoreRules.buyFromMerchant(merchant, player, stack, 1, MAX_100);

        // The source keeps 2; the copy carries the same condition and charges.
        assertNotSame(stack, landed);
        assertEquals(2, stack.getCount(false));
        assertEquals(40, stack.getCharge());
        assertEquals(1, landed.getCount(false));
        assertEquals(40, landed.getCharge());
        assertEquals(30f, landed.getEnchantmentCharge(), 0.0001f);
        assertFalse(landed.getRefNum().isSet());
    }

    @Test
    void filledSoulGemMovesWithItsSoul() {
        ContainerStore merchant = new ContainerStore();
        ContainerStore player = playerStore();
        ItemUnit empty = player.addNewStack(unit("misc_soulgem", object("misc_soulgem", "MISC"), 1), 1);
        ItemUnit filled = merchant.addNewStack(unit("misc_soulgem", object("misc_soulgem", "MISC"), 1), 1);
        filled.setSoul("scamp");

        ItemUnit landed = MerchantStoreRules.buyFromMerchant(merchant, player, filled, 1, MAX_100);

        // Different souls never stack: the filled gem lands as its own entry.
        assertSame(filled, landed);
        assertEquals("scamp", landed.getSoul());
        assertEquals("", empty.getSoul());
        assertEquals(2, player.liveEntries().size());
    }

    @Test
    void restockBuyNeverDecrementsNegativeStack() {
        ContainerStore merchant = new ContainerStore();
        ContainerStore player = playerStore();
        ItemUnit supply = damagedSword(merchant, -5, 40);

        ItemUnit first = MerchantStoreRules.buyFromMerchant(merchant, player, supply, 2, MAX_100);
        ItemUnit second = MerchantStoreRules.buyFromMerchant(merchant, player, supply, 2, MAX_100);

        // Buying from a restocking quantity copies fresh items and leaves
        // the negative stack untouched (containeritemmodel.cpp:134-141).
        assertEquals(-5, supply.getCount(false));
        assertEquals(5, MerchantStoreRules.availableCount(supply));
        assertNotSame(supply, first);
        assertEquals(2, first.getCount(false));
        assertEquals(40, first.getCharge());
        assertEquals(2, second.getCount(false));
        assertEquals(4, signedCount(player, "iron_sword"));

        // Beyond the restocking magnitude refuses with no change.
        assertNull(MerchantStoreRules.buyFromMerchant(merchant, player, supply, 6, MAX_100));
        assertEquals(-5, supply.getCount(false));
        assertEquals(4, signedCount(player, "iron_sword"));
    }

    @Test
    void sellDamagedSwordKeepsExactEntryAtMerchant() {
        ContainerStore player = playerStore();
        ContainerStore merchant = new ContainerStore();
        ItemUnit merchantFull = merchant.addNewStack(unit("iron_sword", sword(), 1), 1);
        ItemUnit held = damagedSword(player, 2, 55);
        held.setRefNum(new ItemRefNum(7, 2));

        ItemUnit landed = MerchantStoreRules.sellToMerchant(player, merchant, held, 1, MAX_100);

        // Partial sale: the merchant gains a separate damaged entry,
        // not a merge into its full sword.
        assertNotSame(held, landed);
        assertEquals(1, held.getCount(false));
        assertEquals(1, landed.getCount(false));
        assertEquals(55, landed.getCharge());
        assertEquals(-1, merchantFull.getCharge());
        assertEquals(2, merchant.liveEntries().size());

        // Selling the remainder transfers the entry object itself.
        ItemUnit moved = MerchantStoreRules.sellToMerchant(player, merchant, held, 1, MAX_100);
        assertSame(held, moved);
        assertEquals(new ItemRefNum(7, 2), moved.getRefNum());
        assertEquals(0, player.liveEntries().size());
    }

    @Test
    void goldMovesBothWaysAsGold001Entries() {
        ContainerStore player = playerStore();
        ContainerStore merchant = new ContainerStore();
        player.add(ContainerStore.GOLD_ID, 100, MAX_100);
        merchant.add("gold_100", 50, MAX_100); // any gold id folds to gold_001

        // Player pays the merchant.
        assertTrue(MerchantStoreRules.transferGoldToMerchant(player, merchant, 30, MAX_100));
        assertEquals(70, MerchantStoreRules.goldAmount(player));
        assertEquals(80, MerchantStoreRules.goldAmount(merchant));
        assertEquals(1, player.liveEntries().size());
        assertEquals(1, merchant.liveEntries().size());
        assertEquals(ContainerStore.GOLD_ID, merchant.liveEntries().get(0).recordId);

        // The merchant pays the player, draining its pile to zero.
        assertTrue(MerchantStoreRules.transferGoldToPlayer(merchant, player, 80, MAX_100));
        assertEquals(150, MerchantStoreRules.goldAmount(player));
        assertEquals(0, MerchantStoreRules.goldAmount(merchant));

        // Insufficient funds refuse with no mutation either way.
        assertFalse(MerchantStoreRules.transferGoldToPlayer(merchant, player, 1, MAX_100));
        assertFalse(MerchantStoreRules.transferGoldToMerchant(player, merchant, 151, MAX_100));
        assertEquals(150, MerchantStoreRules.goldAmount(player));
        assertEquals(0, MerchantStoreRules.goldAmount(merchant));

        // Zero is a no-op success; negative amounts refuse.
        assertTrue(MerchantStoreRules.transferGoldToMerchant(player, merchant, 0, MAX_100));
        assertFalse(MerchantStoreRules.transferGoldToMerchant(player, merchant, -5, MAX_100));
        assertEquals(150, MerchantStoreRules.goldAmount(player));
    }

    @Test
    void itemTransferRefusalsChangeNothing() {
        ContainerStore merchant = new ContainerStore();
        ContainerStore player = playerStore();
        ItemUnit swordEntry = damagedSword(merchant, 1, 40);
        ItemUnit goldEntry = merchant.add(ContainerStore.GOLD_ID, 50, MAX_100);
        ItemUnit foreign = damagedSword(playerStore(), 1, 10);

        // Gold never trades as an item, in either direction.
        assertNull(MerchantStoreRules.buyFromMerchant(merchant, player, goldEntry, 1, MAX_100));
        assertNull(MerchantStoreRules.sellToMerchant(player, merchant,
            player.add(ContainerStore.GOLD_ID, 5, MAX_100), 1, MAX_100));
        // Entries from another store, overdraws and non-positive counts refuse.
        assertNull(MerchantStoreRules.buyFromMerchant(merchant, player, foreign, 1, MAX_100));
        assertNull(MerchantStoreRules.buyFromMerchant(merchant, player, swordEntry, 2, MAX_100));
        assertNull(MerchantStoreRules.buyFromMerchant(merchant, player, swordEntry, 0, MAX_100));
        assertNull(MerchantStoreRules.buyFromMerchant(merchant, player, null, 1, MAX_100));
        assertEquals(1, swordEntry.getCount(false));
        assertEquals(40, swordEntry.getCharge());
        assertEquals(50, MerchantStoreRules.goldAmount(merchant));
        assertEquals(5, MerchantStoreRules.goldAmount(player)); // only the refused gold add landed
    }

    @Test
    void restockClassification() {
        ItemUnit negative = unit("iron_sword", sword(), -3);
        ItemUnit positive = unit("iron_sword", sword(), 3);
        ItemUnit zero = unit("iron_sword", sword(), 0);

        assertTrue(MerchantStoreRules.isRestocking(negative));
        assertFalse(MerchantStoreRules.isRestocking(positive));
        assertFalse(MerchantStoreRules.isRestocking(zero));
        assertFalse(MerchantStoreRules.isRestocking(null));
        assertEquals(3, MerchantStoreRules.availableCount(negative));
        assertEquals(3, MerchantStoreRules.availableCount(positive));
        assertEquals(0, MerchantStoreRules.availableCount(zero));
        assertEquals(0, MerchantStoreRules.availableCount(null));
    }

    @Test
    void goldRestockDueBoundaryIsInclusive() {
        // dialogue.cpp:535 compares with >= against last + delay.
        assertFalse(MerchantStoreRules.goldRestockDue(23.5, 0.0, 24.0));
        assertTrue(MerchantStoreRules.goldRestockDue(24.0, 0.0, 24.0));
        assertFalse(MerchantStoreRules.goldRestockDue(47.5, 24.0, 24.0));
        assertTrue(MerchantStoreRules.goldRestockDue(48.0, 24.0, 24.0));
        // A zero delay is due immediately, at the same instant.
        assertTrue(MerchantStoreRules.goldRestockDue(10.0, 10.0, 0.0));
        // Long overdue is still simply due.
        assertTrue(MerchantStoreRules.goldRestockDue(1000.0, 0.0, 24.0));
        assertEquals(24.0, MerchantStoreRules.BARTER_GOLD_RESET_DELAY_HOURS, 0.0001);
    }

    @Test
    void restockGoldResetsToBaseOnlyWhenDue() {
        ContainerStore merchant = new ContainerStore();
        ItemUnit gold = merchant.add(ContainerStore.GOLD_ID, 10, MAX_100);

        // Not due (29 < 24 + 24): gold and last-restock time stand.
        MerchantStoreRules.RestockDecision early =
            MerchantStoreRules.restockGold(merchant, 200, 29.0, 24.0, 24.0);
        assertFalse(early.restocked());
        assertEquals(10, early.goldAfter());
        assertEquals(24.0, early.lastRestockTimeHours(), 0.0001);
        assertEquals(10, MerchantStoreRules.goldAmount(merchant));

        // Due at exactly last + delay: reset up to base, stamp becomes now.
        MerchantStoreRules.RestockDecision due =
            MerchantStoreRules.restockGold(merchant, 200, 48.0, 24.0, 24.0);
        assertTrue(due.restocked());
        assertEquals(200, due.goldAfter());
        assertEquals(48.0, due.lastRestockTimeHours(), 0.0001);
        assertSame(gold, merchant.liveEntries().get(0));
        assertEquals(200, gold.getCount(false));

        // Above base coming due resets DOWN to base: setGoldPool is a
        // reset, not a top-up or a max (dialogue.cpp:537).
        gold.setCount(500);
        MerchantStoreRules.RestockDecision down =
            MerchantStoreRules.restockGold(merchant, 200, 72.0, 48.0, 24.0);
        assertTrue(down.restocked());
        assertEquals(200, down.goldAfter());
        assertEquals(200, MerchantStoreRules.goldAmount(merchant));
    }

    @Test
    void restockGoldCreatesEntryAndHonoursZeroBase() {
        ContainerStore merchant = new ContainerStore();

        // No gold entry yet: the reset creates the gold_001 pile.
        MerchantStoreRules.RestockDecision created =
            MerchantStoreRules.restockGold(merchant, 150, 24.0, 0.0, 24.0);
        assertTrue(created.restocked());
        assertEquals(150, created.goldAfter());
        assertEquals(1, merchant.liveEntries().size());
        assertEquals(ContainerStore.GOLD_ID, merchant.liveEntries().get(0).recordId);
        assertEquals(150, merchant.liveEntries().get(0).getCount(false));

        // A zero base gold empties the pile when the reset fires.
        MerchantStoreRules.RestockDecision zeroed =
            MerchantStoreRules.restockGold(merchant, 0, 48.0, 24.0, 24.0);
        assertTrue(zeroed.restocked());
        assertEquals(0, zeroed.goldAfter());
        assertEquals(0, MerchantStoreRules.goldAmount(merchant));
        assertEquals(0, merchant.liveEntries().size());
    }
}

package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jvmmw.esm.ContainerStore.EnchantChargeOf;

/**
 * Upstream merchant restocking: negative (restocking) stacks are
 * perpetual and untimed, finite stacks never refill, and only the
 * gold pool resets on its timer (dialogue.cpp:525-541,
 * containeritemmodel.cpp:134-141 @ f4bec41).
 */
class MerchantRestockRulesTest {
    private static final EnchantChargeOf MAX_100 = unit -> 100f;
    private static final double DELAY = 24.0;

    private static EsmObject plainSword() {
        EsmObject obj = new EsmObject();
        obj.id = "iron_sword";
        obj.rec = "WEAP";
        obj.weaponType = 1;
        obj.weaponHealth = 100;
        obj.weight = 1f;
        return obj;
    }

    private static ItemUnit unit(String recordId, EsmObject obj, int count) {
        return new ItemUnit(recordId, obj, count);
    }

    private static int signedTotal(ContainerStore store, String recordId) {
        int total = 0;
        for (ItemUnit entry : store.entries()) {
            if (entry.recordId.equals(recordId)) {
                total += entry.getCount(false);
            }
        }
        return total;
    }

    @Test
    void restockingCommonItemStaysAtInitialMagnitudeAfterBuysAndElapsedTime() {
        ContainerStore merchant = new ContainerStore();
        ContainerStore player = new ContainerStore(true);
        ItemUnit supply = merchant.addNewStack(unit("iron_sword", plainSword(), -5), -5);

        // Buying copies fresh items; the negative stack never decrements
        // (containeritemmodel.cpp:112-120, :134-141 @ f4bec41).
        MerchantStoreRules.buyFromMerchant(merchant, player, supply, 2, MAX_100);
        MerchantStoreRules.buyFromMerchant(merchant, player, supply, 3, MAX_100);
        assertEquals(5, signedTotal(player, "iron_sword"));

        // Any elapsed time later the available magnitude is still the
        // template level: perpetual supply, not a timed refill rate.
        MerchantStoreRules.RestockDecision decision =
            MerchantRestockRules.applyDialogueOpenRestock(merchant, 200, 1000.0, 0.0, DELAY);
        assertEquals(-5, supply.getCount(false));
        assertEquals(5, MerchantRestockRules.availableCount(supply));
        assertTrue(MerchantRestockRules.isRestocking(supply));
        assertTrue(decision.restocked()); // gold side fired; inventory untouched
        assertEquals(-5, MerchantRestockRules.restockedSignedCount(-5, 0.0));
        assertEquals(-5, MerchantRestockRules.restockedSignedCount(-5, 24.0));
        assertEquals(-5, MerchantRestockRules.restockedSignedCount(-5, 100000.0));
    }

    @Test
    void soldOutFiniteItemNeverRefillsOverElapsedTime() {
        ContainerStore merchant = new ContainerStore();
        ItemUnit stack = merchant.addNewStack(unit("iron_sword", plainSword(), 3), 3);
        merchant.remove(stack, 3);
        assertEquals(0, stack.getCount(false));

        // Upstream has no inventory timer: dialogue restock resets gold
        // only (dialogue.cpp:525-541), so a spent finite stack stays spent.
        MerchantRestockRules.applyDialogueOpenRestock(merchant, 0, 10000.0, 0.0, DELAY);
        assertEquals(0, stack.getCount(false));
        assertEquals(0, MerchantRestockRules.availableCount(stack));
        assertEquals(0, merchant.liveEntries().size());
        assertEquals(0, MerchantRestockRules.restockedSignedCount(0, 10000.0));
        assertEquals(3, MerchantRestockRules.restockedSignedCount(3, 10000.0));
    }

    @Test
    void uniqueItemNeverExceedsInitialCount() {
        ContainerStore merchant = new ContainerStore();
        ContainerStore player = new ContainerStore(true);
        ItemUnit unique = merchant.addNewStack(unit("iron_sword", plainSword(), 1), 1);

        ItemUnit landed = MerchantStoreRules.buyFromMerchant(merchant, player, unique, 1, MAX_100);
        assertSame(unique, landed);
        assertEquals(0, signedTotal(merchant, "iron_sword"));
        assertNull(merchant.search("iron_sword"));

        // After any elapsed time the unique item does not come back,
        // and while held its count never grows past the initial 1.
        MerchantRestockRules.applyDialogueOpenRestock(merchant, 0, 5000.0, 0.0, DELAY);
        assertEquals(0, signedTotal(merchant, "iron_sword"));
        assertEquals(1, MerchantRestockRules.restockedSignedCount(1, 5000.0));
        assertFalse(MerchantRestockRules.isRestocking(unique));
    }

    @Test
    void goldResetsToBaseOnlyWhenDueIncludingDownwardReset() {
        ContainerStore merchant = new ContainerStore();
        merchant.add(ContainerStore.GOLD_ID, 10, MAX_100);

        // Not due (10 < 0 + 24): pool and last-restock time stand.
        MerchantStoreRules.RestockDecision early =
            MerchantRestockRules.applyDialogueOpenRestock(merchant, 200, 10.0, 0.0, DELAY);
        assertFalse(early.restocked());
        assertEquals(10, early.goldAfter());
        assertEquals(0.0, early.lastRestockTimeHours(), 0.0001);
        assertEquals(10, MerchantStoreRules.goldAmount(merchant));

        // Due at exactly last + delay, inclusive (dialogue.cpp:535):
        // reset up to base and stamp becomes now (dialogue.cpp:537-539).
        MerchantStoreRules.RestockDecision due =
            MerchantRestockRules.applyDialogueOpenRestock(merchant, 200, 24.0, 0.0, DELAY);
        assertTrue(due.restocked());
        assertEquals(200, due.goldAfter());
        assertEquals(24.0, due.lastRestockTimeHours(), 0.0001);
        assertEquals(200, MerchantStoreRules.goldAmount(merchant));

        // Above-base pool coming due resets DOWN to base: setGoldPool is a reset.
        merchant.liveEntries().get(0).setCount(500);
        MerchantStoreRules.RestockDecision down =
            MerchantRestockRules.applyDialogueOpenRestock(merchant, 200, 48.0, 24.0, DELAY);
        assertTrue(down.restocked());
        assertEquals(200, down.goldAfter());
        assertEquals(200, MerchantStoreRules.goldAmount(merchant));

        // Pure readings agree, boundary inclusive.
        assertFalse(MerchantRestockRules.goldRestockDue(23.5, 0.0, DELAY));
        assertTrue(MerchantRestockRules.goldRestockDue(24.0, 0.0, DELAY));
        assertEquals(200, MerchantRestockRules.goldAfterRestock(10, 200, 24.0, 0.0, DELAY));
        assertEquals(10, MerchantRestockRules.goldAfterRestock(10, 200, 10.0, 0.0, DELAY));
        assertEquals(DELAY, MerchantRestockRules.BARTER_GOLD_RESET_DELAY_HOURS, 0.0001);
    }

    @Test
    void noElapsedTimeMeansNoChange() {
        ContainerStore merchant = new ContainerStore();
        ItemUnit supply = merchant.addNewStack(unit("iron_sword", plainSword(), -5), -5);
        ItemUnit finite = merchant.addNewStack(unit("steel_dagger", plainSword(), 2), 2);
        merchant.add(ContainerStore.GOLD_ID, 10, MAX_100);

        MerchantStoreRules.RestockDecision decision =
            MerchantRestockRules.applyDialogueOpenRestock(merchant, 200, 100.0, 100.0, DELAY);
        assertFalse(decision.restocked());
        assertEquals(10, MerchantStoreRules.goldAmount(merchant));
        assertEquals(100.0, decision.lastRestockTimeHours(), 0.0001);
        assertEquals(-5, supply.getCount(false));
        assertEquals(2, finite.getCount(false));
        // Negative and non-finite elapsed never invent stock either.
        assertEquals(-5, MerchantRestockRules.restockedSignedCount(-5, -50.0));
        assertEquals(2, MerchantRestockRules.restockedSignedCount(2, Double.NaN));
    }

    @Test
    void playerSoldFiniteItemStaysAfterRestock() {
        ContainerStore merchant = new ContainerStore();
        ContainerStore player = new ContainerStore(true);
        ItemUnit held = player.addNewStack(unit("iron_sword", plainSword(), 1), 1);

        // Whole-entry sale moves the entry itself into the merchant store.
        ItemUnit landed = MerchantStoreRules.sellToMerchant(player, merchant, held, 1, MAX_100);
        assertSame(held, landed);
        assertEquals(1, signedTotal(merchant, "iron_sword"));

        // Restock never clears player-added stock: it stays finite and sellable.
        MerchantRestockRules.applyDialogueOpenRestock(merchant, 100, 1000.0, 0.0, DELAY);
        assertEquals(1, landed.getCount(false));
        assertFalse(MerchantRestockRules.isRestocking(landed));
        assertEquals(1, MerchantRestockRules.availableCount(landed));
        assertEquals(1, signedTotal(merchant, "iron_sword"));
    }

    @Test
    void partialSaleOntoRestockingStackGrowsItsMagnitude() {
        ContainerStore merchant = new ContainerStore();
        ContainerStore player = new ContainerStore(true);
        ItemUnit supply = merchant.addNewStack(unit("iron_sword", plainSword(), -5), -5);
        ItemUnit held = player.addNewStack(unit("iron_sword", plainSword(), 2), 2);

        // Partial sale lands through addImp and stacks onto the negative
        // entry; negativity is infectious (containerstore.cpp:1030-1036),
        // so -5 absorbs 1 as -6 rather than the sale clearing supply.
        ItemUnit landed = MerchantStoreRules.sellToMerchant(player, merchant, held, 1, MAX_100);
        assertSame(supply, landed);
        assertEquals(-6, supply.getCount(false));
        assertEquals(6, MerchantRestockRules.availableCount(supply));
        assertEquals(1, held.getCount(false));

        MerchantRestockRules.applyDialogueOpenRestock(merchant, 100, 1000.0, 0.0, DELAY);
        assertEquals(-6, supply.getCount(false));
    }

    @Test
    void restockLeavesConditionAndChargePoolsUntouched() {
        ContainerStore merchant = new ContainerStore();
        ItemUnit entry = merchant.addNewStack(unit("iron_sword", plainSword(), 2), 2);
        entry.setCharge(40);
        entry.setEnchantmentCharge(30f);
        merchant.add(ContainerStore.GOLD_ID, 10, MAX_100);

        // Inventory counts do not move, so the store seam must not flag
        // modified state or disturb condition/enchantment pools.
        MerchantRestockRules.applyDialogueOpenRestock(merchant, 200, 1000.0, 0.0, DELAY);
        assertEquals(2, entry.getCount(false));
        assertEquals(40, entry.getCharge());
        assertEquals(30f, entry.getEnchantmentCharge(), 0.0001f);
        assertEquals(200, MerchantStoreRules.goldAmount(merchant));
    }

    @Test
    void magnitudesSaturateAndRestockAmountsNeverGoNegative() {
        // Math.abs(Integer.MIN_VALUE) wraps negative; magnitude saturates.
        assertEquals(Integer.MAX_VALUE, MerchantRestockRules.magnitude(Integer.MIN_VALUE));
        assertEquals(7, MerchantRestockRules.magnitude(-7));
        assertEquals(0, MerchantRestockRules.magnitude(0));
        ItemUnit extreme = unit("iron_sword", plainSword(), Integer.MIN_VALUE);
        assertEquals(Integer.MAX_VALUE, MerchantRestockRules.availableCount(extreme));
        assertTrue(MerchantRestockRules.isRestocking(extreme));
        assertEquals(Integer.MIN_VALUE,
            MerchantRestockRules.restockedSignedCount(Integer.MIN_VALUE, 1.0e9));

        // Gold: a negative base clamps to zero when due, a negative
        // current pool clamps to zero when not due, and the largest
        // base passes through without overflow.
        assertEquals(0, MerchantRestockRules.goldAfterRestock(50, -10, 24.0, 0.0, DELAY));
        assertEquals(0, MerchantRestockRules.goldAfterRestock(-5, 100, 10.0, 0.0, DELAY));
        assertEquals(Integer.MAX_VALUE,
            MerchantRestockRules.goldAfterRestock(0, Integer.MAX_VALUE, 24.0, 0.0, DELAY));
    }

    @Test
    void delayParsesNumbersAndStringsWithUpstreamDefaultFallbacks() {
        // Live FLTV arm: GmstLookup values are Float for fBarterGoldResetDelay;
        // the string arm is the same seam fed textually (dialogue.cpp:528-532,
        // defaultgmsts.cpp:1643 @ f4bec41).
        assertEquals(48.0, MerchantRestockRules.parseDelayHours(48), 0.0001);
        assertEquals(12.5, MerchantRestockRules.parseDelayHours(12.5f), 0.0001);
        assertEquals(48.0, MerchantRestockRules.parseDelayHours("48"), 0.0001);
        assertEquals(12.5, MerchantRestockRules.parseDelayHours(" 12.5 "), 0.0001);
        assertEquals(0.0, MerchantRestockRules.parseDelayHours("0"), 0.0001);
        // Finite values pass through unclamped, as upstream feeds the GMST
        // float straight into the comparison (dialogue.cpp:535).
        assertEquals(-6.0, MerchantRestockRules.parseDelayHours("-6"), 0.0001);
        // Missing, blank, unparsable, non-finite and non-numeric -> 24h default.
        assertEquals(DELAY, MerchantRestockRules.parseDelayHours(null), 0.0001);
        assertEquals(DELAY, MerchantRestockRules.parseDelayHours(""), 0.0001);
        assertEquals(DELAY, MerchantRestockRules.parseDelayHours("   "), 0.0001);
        assertEquals(DELAY, MerchantRestockRules.parseDelayHours("twenty-four"), 0.0001);
        assertEquals(DELAY, MerchantRestockRules.parseDelayHours("24h"), 0.0001);
        assertEquals(DELAY, MerchantRestockRules.parseDelayHours("NaN"), 0.0001);
        assertEquals(DELAY, MerchantRestockRules.parseDelayHours("Infinity"), 0.0001);
        assertEquals(DELAY, MerchantRestockRules.parseDelayHours(Double.NaN), 0.0001);
        assertEquals(DELAY, MerchantRestockRules.parseDelayHours(Float.POSITIVE_INFINITY), 0.0001);
        assertEquals(DELAY, MerchantRestockRules.parseDelayHours(Boolean.TRUE), 0.0001);
    }

    @Test
    void parsedCustomDelayDrivesDueBoundaries() {
        double custom = MerchantRestockRules.parseDelayHours("48");
        assertFalse(MerchantRestockRules.goldRestockDue(47.999, 0.0, custom));
        assertTrue(MerchantRestockRules.goldRestockDue(48.0, 0.0, custom));
        // Zero delay is due at once. A negative delay is unclamped and
        // just moves the boundary earlier: due iff now >= last + delay
        // (dialogue.cpp:535 @ f4bec41), so a future stamp still waits.
        assertTrue(MerchantRestockRules.goldRestockDue(0.0, 0.0,
            MerchantRestockRules.parseDelayHours("0")));
        assertTrue(MerchantRestockRules.goldRestockDue(0.0, 0.0,
            MerchantRestockRules.parseDelayHours("-6")));
        assertFalse(MerchantRestockRules.goldRestockDue(0.0, 100.0,
            MerchantRestockRules.parseDelayHours("-6")));
        // Missing GMST -> default 24h boundary.
        double fallback = MerchantRestockRules.parseDelayHours(null);
        assertFalse(MerchantRestockRules.goldRestockDue(23.999, 0.0, fallback));
        assertTrue(MerchantRestockRules.goldRestockDue(24.0, 0.0, fallback));
    }

    @Test
    void neverRestedMerchantReadsAsStampedAtEpoch() {
        // Upstream mLastRestock default-constructs to TimeStamp(0, 0)
        // (timestamp.hpp:20 @ f4bec41): unstamped and stamped-at-epoch
        // are the same reading, due only once now >= 0 + delay.
        assertEquals(0.0, MerchantRestockRules.UNSTAMPED_LAST_RESTOCK_HOURS, 0.0001);
        assertEquals(0.0, MerchantRestockRules.lastRestockTimeOrEpoch(null), 0.0001);
        assertEquals(0.0, MerchantRestockRules.lastRestockTimeOrEpoch(0.0), 0.0001);
        assertEquals(200.25, MerchantRestockRules.lastRestockTimeOrEpoch(200.25), 0.0001);

        assertFalse(MerchantRestockRules.goldRestockDue(0.0, (Double) null, DELAY));
        assertFalse(MerchantRestockRules.goldRestockDue(23.999, (Double) null, DELAY));
        assertTrue(MerchantRestockRules.goldRestockDue(24.0, (Double) null, DELAY));
        // Null (never rested) and stamped 0.0 agree at every clock reading.
        assertEquals(MerchantRestockRules.goldRestockDue(10.0, (Double) null, DELAY),
            MerchantRestockRules.goldRestockDue(10.0, Double.valueOf(0.0), DELAY));
        assertEquals(MerchantRestockRules.goldRestockDue(30.0, (Double) null, DELAY),
            MerchantRestockRules.goldRestockDue(30.0, Double.valueOf(0.0), DELAY));
        // The former NEGATIVE_INFINITY sentinel differs exactly here: it
        // forced a reset at first contact even at now == 0.
        assertTrue(MerchantRestockRules.goldRestockDue(0.0, Double.NEGATIVE_INFINITY, DELAY));
    }

    @Test
    void freshMerchantSkipsResetUntilEpochPlusDelayThenFiresAtDialogueOpen() {
        ContainerStore merchant = new ContainerStore();
        merchant.add(ContainerStore.GOLD_ID, 10, MAX_100);
        double epoch = MerchantRestockRules.lastRestockTimeOrEpoch(null);

        // First dialogue before the delay elapses since the epoch: no
        // reset, pool stands, and no first-contact stamp is taken —
        // the timer runs from the epoch, not from first contact.
        MerchantStoreRules.RestockDecision early =
            MerchantRestockRules.applyDialogueOpenRestock(merchant, 200, 10.0, epoch, DELAY);
        assertFalse(early.restocked());
        assertEquals(10, early.goldAfter());
        assertEquals(0.0, early.lastRestockTimeHours(), 0.0001);
        assertEquals(10, MerchantStoreRules.goldAmount(merchant));

        // At epoch + delay the reset still fires at dialogue open and
        // stamps now (dialogue.cpp:535-539 @ f4bec41).
        MerchantStoreRules.RestockDecision due =
            MerchantRestockRules.applyDialogueOpenRestock(merchant, 200, 24.0, epoch, DELAY);
        assertTrue(due.restocked());
        assertEquals(200, due.goldAfter());
        assertEquals(24.0, due.lastRestockTimeHours(), 0.0001);
        assertEquals(200, MerchantStoreRules.goldAmount(merchant));
    }

    @Test
    void nullAndEmptyInputsChangeNothing() {
        MerchantStoreRules.RestockDecision decision =
            MerchantRestockRules.applyDialogueOpenRestock(null, 100, 48.0, 24.0, DELAY);
        assertFalse(decision.restocked());
        assertEquals(0, decision.goldAfter());
        assertEquals(24.0, decision.lastRestockTimeHours(), 0.0001);
        assertEquals(0, MerchantRestockRules.availableCount(null));
        assertFalse(MerchantRestockRules.isRestocking(null));
        assertFalse(MerchantRestockRules.isRestockingSigned(0));
        assertTrue(MerchantRestockRules.isRestockingSigned(-1));

        ContainerStore merchant = new ContainerStore();
        merchant.applyRestockedCount(null, 5);
        ItemUnit foreign = unit("iron_sword", plainSword(), 1);
        merchant.applyRestockedCount(foreign, 9);
        assertEquals(1, foreign.getCount(false));
        assertEquals(0, merchant.liveEntries().size());
    }
}


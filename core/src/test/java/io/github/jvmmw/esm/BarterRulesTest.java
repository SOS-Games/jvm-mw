package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** BarterRules pricing, sellable stock, and transfers on synthetic state. */
class BarterRulesTest {
    private static Map<String, Integer> counts(Object... entries) {
        Map<String, Integer> result = new LinkedHashMap<>();
        for (int i = 0; i < entries.length; i += 2) {
            result.put((String) entries[i], (Integer) entries[i + 1]);
        }
        return result;
    }

    private static int totalCount(Map<String, Integer> counts) {
        int total = 0;
        for (Integer count : counts.values()) {
            total += count;
        }
        return total;
    }

    // mechanicsmanagerimp.cpp:578 @ f4bec41: only a zero base price returns
    // early; a negative base flows to the one-gold floor.
    @Test
    void zeroBaseStaysZero() {
        assertEquals(0, BarterRules.buyPrice(0, 50, 50, 80, 50, 50, 50, 50, 1.25f, 1.25f, false));
        assertEquals(0, BarterRules.sellPrice(0, 50, 50, 80, 50, 50, 50, 50, 1.25f, 1.25f, false));
        assertEquals(1, BarterRules.buyPrice(-5, 50, 50, 80, 50, 50, 50, 50, 1.25f, 1.25f, false));
        assertEquals(1, BarterRules.sellPrice(-5, 50, 50, 80, 50, 50, 50, 50, 1.25f, 1.25f, false));
    }

    @Test
    void floorAtOne() {
        int buy = BarterRules.buyPrice(1, 100, 0, 100, 100, 50, 0, 0, 1.25f, 1.25f, false);
        int sell = BarterRules.sellPrice(1, 100, 0, 100, 100, 50, 0, 0, 1.25f, 1.25f, false);
        assertEquals(1, buy);
        assertTrue(sell >= 1);
        assertEquals(1, BarterRules.sellPrice(1, 0, 100, 0, 0, 0, 100, 50, 1.25f, 1.25f, false));
    }

    @Test
    void mercantileDirection() {
        int buyLowPlayer = BarterRules.buyPrice(1000, 0, 0, 50, 0, 0, 0, 0, 1.25f, 1.25f, false);
        int buyHighPlayer = BarterRules.buyPrice(1000, 50, 0, 50, 0, 0, 0, 0, 1.25f, 1.25f, false);
        int sellLowPlayer = BarterRules.sellPrice(1000, 0, 0, 50, 0, 0, 0, 0, 1.25f, 1.25f, false);
        int sellHighPlayer = BarterRules.sellPrice(1000, 50, 0, 50, 0, 0, 0, 0, 1.25f, 1.25f, false);
        assertTrue(buyHighPlayer < buyLowPlayer);
        assertTrue(sellHighPlayer > sellLowPlayer);

        int buyLowSeller = BarterRules.buyPrice(1000, 0, 0, 50, 0, 0, 0, 0, 1.25f, 1.25f, false);
        int buyHighSeller = BarterRules.buyPrice(1000, 0, 50, 50, 0, 0, 0, 0, 1.25f, 1.25f, false);
        int sellLowSeller = BarterRules.sellPrice(1000, 0, 0, 50, 0, 0, 0, 0, 1.25f, 1.25f, false);
        int sellHighSeller = BarterRules.sellPrice(1000, 0, 50, 50, 0, 0, 0, 0, 1.25f, 1.25f, false);
        assertTrue(buyHighSeller > buyLowSeller);
        assertTrue(sellHighSeller < sellLowSeller);
    }

    @Test
    void dispositionDirection() {
        int buyLowDisposition = BarterRules.buyPrice(1000, 0, 0, 0, 0, 0, 0, 0, 1.25f, 1.25f, false);
        int buyHighDisposition = BarterRules.buyPrice(1000, 0, 0, 100, 0, 0, 0, 0, 1.25f, 1.25f, false);
        int sellLowDisposition = BarterRules.sellPrice(1000, 0, 0, 0, 0, 0, 0, 0, 1.25f, 1.25f, false);
        int sellHighDisposition = BarterRules.sellPrice(1000, 0, 0, 100, 0, 0, 0, 0, 1.25f, 1.25f, false);
        assertTrue(buyHighDisposition < buyLowDisposition);
        assertTrue(sellHighDisposition > sellLowDisposition);
    }

    @Test
    void buyBeatsSellSpread() {
        int buy = BarterRules.buyPrice(100, 0, 0, 50, 0, 0, 0, 0, 1.25f, 1.25f, false);
        int sell = BarterRules.sellPrice(100, 0, 0, 50, 0, 0, 0, 0, 1.25f, 1.25f, false);
        assertEquals(100, buy);
        assertEquals(50, sell);
        assertTrue(buy > sell);
    }

    // mechanicsmanagerimp.cpp:595-598 @ f4bec41: both terms scale by fatigue.
    // Player Mercantile 50 alone: rested term 62.5 gives raw 687, but the
    // 75 percent offer cap holds the charge at 750; tired term 37.5 gives
    // raw 812, above the cap.
    @Test
    void fatigueChangesPrices() {
        assertEquals(750, BarterRules.buyPrice(1000, 50, 0, 50, 0, 0, 0, 0, 1.25f, 1.25f, false));
        assertEquals(812, BarterRules.buyPrice(1000, 50, 0, 50, 0, 0, 0, 0, 0.75f, 1.25f, false));
    }

    // mechanicsmanagerimp.cpp:578 @ f4bec41: creature merchants return the
    // base price in both directions (and skip the sell cap).
    @Test
    void creatureMerchantPaysBase() {
        assertEquals(1000, BarterRules.buyPrice(1000, 50, 50, 50, 50, 50, 50, 50, 1.25f, 1.25f, true));
        assertEquals(1000, BarterRules.sellPrice(1000, 50, 50, 50, 50, 50, 50, 50, 1.25f, 1.25f, true));
    }

    // tradewindow.cpp:624-638 @ f4bec41: the 75 percent cap binds both ways
    // at this base: buyTerm underflows, sellTerm overflows, each lands on 750.
    @Test
    void offerCapsBind() {
        assertEquals(750, BarterRules.buyPrice(1000, 100, 0, 100, 100, 50, 0, 0, 1.25f, 1.25f, false));
        assertEquals(750, BarterRules.sellPrice(1000, 100, 0, 100, 100, 50, 0, 0, 1.25f, 1.25f, false));
    }

    // mechanicsmanagerimp.cpp:590-591 @ f4bec41: terms cap above only.
    // Luck -1000 slices to -100 (no lower clamp): buyTerm 1.5, price 1500.
    @Test
    void noLowerClampOnTerms() {
        assertEquals(1500, BarterRules.buyPrice(1000, 0, 0, 50, -1000, 0, 0, 0, 1f, 1f, false));
    }

    // tradewindow.cpp:48-116 @ f4bec41 (haggle). Selling: demanding 110
    // against 100 gives d = 9, x = -4*9 + 50 + 50 = 64, so roll 64 accepts
    // and 65 rejects.
    @Test
    void haggleGate() {
        assertTrue(BarterRules.haggle(50, 100, true, 50, 0, 0, 0, 0, 0, 0, 1f, 1f, 100));
        assertFalse(BarterRules.haggle(150, 100, false, 50, 50, 0, 0, 0, 0, 0, 1f, 1f, 1));
        assertTrue(BarterRules.haggle(110, 100, true, 50, 50, 0, 0, 0, 0, 0, 1f, 1f, 64));
        assertFalse(BarterRules.haggle(110, 100, true, 50, 50, 0, 0, 0, 0, 0, 1f, 1f, 65));
        // Buying while demanding money back always rejects.
        assertFalse(BarterRules.haggle(10, -100, true, 50, 100, 0, 0, 0, 0, 0, 1f, 1f, 1));
    }

    // tradewindow.cpp:104-111 @ f4bec41: gain is the percent saved, floored.
    @Test
    void skillGainMath() {
        assertEquals(9, BarterRules.mercantileSkillGain(110, 100));
        assertEquals(50, BarterRules.mercantileSkillGain(-50, -100));
        assertEquals(0, BarterRules.mercantileSkillGain(100, 100));
        assertEquals(0, BarterRules.mercantileSkillGain(-100, -100));
    }

    @Test
    void sellableStockDropsWornAndNonPositive() {
        Map<String, Integer> inventory = counts(
            "sword", 2, "robe", 1, "potion", 3, "junk", 0, "neg", -1);
        Map<String, Integer> before = new LinkedHashMap<>(inventory);
        Map<String, Integer> sellable = BarterRules.sellableStock(inventory, Set.of("ROBE"));
        assertEquals(counts("sword", 2, "potion", 3), sellable);
        assertFalse(sellable.containsKey("robe"));
        assertFalse(sellable.containsKey("junk"));
        assertFalse(sellable.containsKey("neg"));
        assertEquals(before, inventory);
        assertTrue(BarterRules.sellableStock(null, null).isEmpty());
        assertEquals(counts("sword", 2, "robe", 1, "potion", 3),
            BarterRules.sellableStock(inventory, null));
    }

    @Test
    void buyTransfersGoldAndStock() {
        Map<String, Integer> merchantStock = counts("sword", 2);
        Map<String, Integer> playerCounts = counts();
        int[] merchantGold = {100};
        int[] playerGold = {50};
        assertTrue(BarterRules.buy(merchantStock, playerCounts, merchantGold, playerGold,
            "SWORD", 30));
        assertEquals(counts("sword", 1), merchantStock);
        assertEquals(counts("sword", 1), playerCounts);
        assertArrayEquals(new int[] {130}, merchantGold);
        assertArrayEquals(new int[] {20}, playerGold);
    }

    @Test
    void buyRefusesWithoutStock() {
        Map<String, Integer> merchantStock = counts();
        Map<String, Integer> playerCounts = counts("potion", 1);
        int[] merchantGold = {100};
        int[] playerGold = {50};
        Map<String, Integer> merchantBefore = new LinkedHashMap<>(merchantStock);
        Map<String, Integer> playerBefore = new LinkedHashMap<>(playerCounts);
        int[] merchantGoldBefore = merchantGold.clone();
        int[] playerGoldBefore = playerGold.clone();
        assertFalse(BarterRules.buy(merchantStock, playerCounts, merchantGold, playerGold,
            "sword", 10));
        assertEquals(merchantBefore, merchantStock);
        assertEquals(playerBefore, playerCounts);
        assertArrayEquals(merchantGoldBefore, merchantGold);
        assertArrayEquals(playerGoldBefore, playerGold);
    }

    @Test
    void buyRefusesWithoutGold() {
        Map<String, Integer> merchantStock = counts("sword", 1);
        Map<String, Integer> playerCounts = counts();
        int[] merchantGold = {100};
        int[] playerGold = {10};
        Map<String, Integer> merchantBefore = new LinkedHashMap<>(merchantStock);
        Map<String, Integer> playerBefore = new LinkedHashMap<>(playerCounts);
        int[] merchantGoldBefore = merchantGold.clone();
        int[] playerGoldBefore = playerGold.clone();
        assertFalse(BarterRules.buy(merchantStock, playerCounts, merchantGold, playerGold,
            "sword", 30));
        assertEquals(merchantBefore, merchantStock);
        assertEquals(playerBefore, playerCounts);
        assertArrayEquals(merchantGoldBefore, merchantGold);
        assertArrayEquals(playerGoldBefore, playerGold);
    }

    @Test
    void sellTransfersReverse() {
        Map<String, Integer> merchantStock = counts();
        Map<String, Integer> playerCounts = counts("potion", 2);
        int[] merchantGold = {100};
        int[] playerGold = {10};
        assertTrue(BarterRules.sell(merchantStock, playerCounts, merchantGold, playerGold,
            "Potion", 25));
        assertEquals(counts("potion", 1), playerCounts);
        assertEquals(counts("potion", 1), merchantStock);
        assertArrayEquals(new int[] {75}, merchantGold);
        assertArrayEquals(new int[] {35}, playerGold);
    }

    @Test
    void sellRefusesWhenMerchantShort() {
        Map<String, Integer> merchantStock = counts();
        Map<String, Integer> playerCounts = counts("potion", 1);
        int[] merchantGold = {10};
        int[] playerGold = {50};
        Map<String, Integer> merchantBefore = new LinkedHashMap<>(merchantStock);
        Map<String, Integer> playerBefore = new LinkedHashMap<>(playerCounts);
        int[] merchantGoldBefore = merchantGold.clone();
        int[] playerGoldBefore = playerGold.clone();
        assertFalse(BarterRules.sell(merchantStock, playerCounts, merchantGold, playerGold,
            "potion", 25));
        assertEquals(merchantBefore, merchantStock);
        assertEquals(playerBefore, playerCounts);
        assertArrayEquals(merchantGoldBefore, merchantGold);
        assertArrayEquals(playerGoldBefore, playerGold);
    }

    @Test
    void sellRefusesWithoutItem() {
        Map<String, Integer> merchantStock = counts("sword", 1);
        Map<String, Integer> playerCounts = counts();
        int[] merchantGold = {100};
        int[] playerGold = {50};
        Map<String, Integer> merchantBefore = new LinkedHashMap<>(merchantStock);
        Map<String, Integer> playerBefore = new LinkedHashMap<>(playerCounts);
        int[] merchantGoldBefore = merchantGold.clone();
        int[] playerGoldBefore = playerGold.clone();
        assertFalse(BarterRules.sell(merchantStock, playerCounts, merchantGold, playerGold,
            "potion", 10));
        assertEquals(merchantBefore, merchantStock);
        assertEquals(playerBefore, playerCounts);
        assertArrayEquals(merchantGoldBefore, merchantGold);
        assertArrayEquals(playerGoldBefore, playerGold);
    }

    @Test
    void conservationAcrossSequence() {
        Map<String, Integer> merchantStock = counts("sword", 2, "potion", 1);
        Map<String, Integer> playerCounts = counts("potion", 2);
        int[] merchantGold = {100};
        int[] playerGold = {100};
        assertTrue(BarterRules.buy(merchantStock, playerCounts, merchantGold, playerGold,
            "sword", 20));
        assertTrue(BarterRules.buy(merchantStock, playerCounts, merchantGold, playerGold,
            "potion", 15));
        assertTrue(BarterRules.sell(merchantStock, playerCounts, merchantGold, playerGold,
            "potion", 10));
        assertTrue(BarterRules.sell(merchantStock, playerCounts, merchantGold, playerGold,
            "sword", 8));
        assertEquals(200, merchantGold[0] + playerGold[0]);
        assertEquals(5, totalCount(merchantStock) + totalCount(playerCounts));
        assertEquals(counts("sword", 2, "potion", 1), merchantStock);
        assertEquals(counts("potion", 2), playerCounts);
        assertArrayEquals(new int[] {117}, merchantGold);
        assertArrayEquals(new int[] {83}, playerGold);
    }

    // mechanicsmanagerimp.cpp:486-572 @ f4bec41 (getDerivedDisposition).
    // Vanilla GMSTs: race +5, personality 0.5*(p-50), faction term
    // (0.5*rank+1)*3*reaction, disease -10, drawn weapon -5, crime mod 0.0
    // so bounty never counts, charm added raw, then clamped [0,100] with
    // truncation toward zero.
    @Test
    void derivedDispositionCases() {
        assertEquals(50, BarterRules.derivedDisposition(50, 0, false, 50, 0f, 0, 0, false, false, 0f));
        assertEquals(55, BarterRules.derivedDisposition(50, 0, true, 50, 0f, 0, 0, false, false, 0f));
        assertEquals(60, BarterRules.derivedDisposition(50, 0, false, 70, 0f, 0, 0, false, false, 0f));
        assertEquals(40, BarterRules.derivedDisposition(50, 0, false, 30, 0f, 0, 0, false, false, 0f));
        assertEquals(30, BarterRules.derivedDisposition(50, -20, false, 50, 0f, 0, 0, false, false, 0f));
        assertEquals(59, BarterRules.derivedDisposition(50, 0, false, 50, 1f, 4, 0, false, false, 0f));
        assertEquals(41, BarterRules.derivedDisposition(50, 0, false, 50, -1f, 4, 0, false, false, 0f));
        assertEquals(50, BarterRules.derivedDisposition(50, 0, false, 50, 0f, 0, 5000, false, false, 0f));
        assertEquals(40, BarterRules.derivedDisposition(50, 0, false, 50, 0f, 0, 0, true, false, 0f));
        assertEquals(45, BarterRules.derivedDisposition(50, 0, false, 50, 0f, 0, 0, false, true, 0f));
        assertEquals(62, BarterRules.derivedDisposition(50, 0, false, 50, 0f, 0, 0, false, false, 12.5f));
        assertEquals(100, BarterRules.derivedDisposition(95, 0, true, 100, 0f, 0, 0, false, false, 0f));
        assertEquals(0, BarterRules.derivedDisposition(5, 0, false, 50, 0f, 0, 0, true, false, 0f));
    }

    @Test
    void derivedDispositionUnclampedCases() {
        // Same sums as derivedDispositionCases without the [0,100] clamp:
        // base 0 with personality 30 gives 0.5*(30-50) = -10;
        // base 100, same race (+5), personality 100 (+25) gives 130.
        assertEquals(-10, BarterRules.derivedDispositionUnclamped(0, 0, false, 30, 0f, 0, 0, false, false, 0f));
        assertEquals(130, BarterRules.derivedDispositionUnclamped(100, 0, true, 100, 0f, 0, 0, false, false, 0f));
        assertEquals(50, BarterRules.derivedDispositionUnclamped(50, 0, false, 50, 0f, 0, 0, false, false, 0f));
    }
}

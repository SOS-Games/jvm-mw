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

    @Test
    void zeroBaseStaysZero() {
        assertEquals(0, BarterRules.buyPrice(0, 50, 50, 80, 50, 50, 50, 50));
        assertEquals(0, BarterRules.sellPrice(0, 50, 50, 80, 50, 50, 50, 50));
        assertEquals(0, BarterRules.buyPrice(-5, 50, 50, 80, 50, 50, 50, 50));
        assertEquals(0, BarterRules.sellPrice(-5, 50, 50, 80, 50, 50, 50, 50));
    }

    @Test
    void floorAtOne() {
        int buy = BarterRules.buyPrice(1, 100, 0, 100, 100, 50, 0, 0);
        int sell = BarterRules.sellPrice(1, 100, 0, 100, 100, 50, 0, 0);
        assertEquals(1, buy);
        assertTrue(sell >= 1);
        assertEquals(1, BarterRules.sellPrice(1, 0, 100, 0, 0, 0, 100, 50));
    }

    @Test
    void mercantileDirection() {
        int buyLowPlayer = BarterRules.buyPrice(1000, 0, 0, 50, 0, 0, 0, 0);
        int buyHighPlayer = BarterRules.buyPrice(1000, 50, 0, 50, 0, 0, 0, 0);
        int sellLowPlayer = BarterRules.sellPrice(1000, 0, 0, 50, 0, 0, 0, 0);
        int sellHighPlayer = BarterRules.sellPrice(1000, 50, 0, 50, 0, 0, 0, 0);
        assertTrue(buyHighPlayer < buyLowPlayer);
        assertTrue(sellHighPlayer > sellLowPlayer);

        int buyLowSeller = BarterRules.buyPrice(1000, 0, 0, 50, 0, 0, 0, 0);
        int buyHighSeller = BarterRules.buyPrice(1000, 0, 50, 50, 0, 0, 0, 0);
        int sellLowSeller = BarterRules.sellPrice(1000, 0, 0, 50, 0, 0, 0, 0);
        int sellHighSeller = BarterRules.sellPrice(1000, 0, 50, 50, 0, 0, 0, 0);
        assertTrue(buyHighSeller > buyLowSeller);
        assertTrue(sellHighSeller < sellLowSeller);
    }

    @Test
    void dispositionDirection() {
        int buyLowDisposition = BarterRules.buyPrice(1000, 0, 0, 0, 0, 0, 0, 0);
        int buyHighDisposition = BarterRules.buyPrice(1000, 0, 0, 100, 0, 0, 0, 0);
        int sellLowDisposition = BarterRules.sellPrice(1000, 0, 0, 0, 0, 0, 0, 0);
        int sellHighDisposition = BarterRules.sellPrice(1000, 0, 0, 100, 0, 0, 0, 0);
        assertTrue(buyHighDisposition < buyLowDisposition);
        assertTrue(sellHighDisposition > sellLowDisposition);
    }

    @Test
    void buyBeatsSellSpread() {
        int buy = BarterRules.buyPrice(100, 0, 0, 50, 0, 0, 0, 0);
        int sell = BarterRules.sellPrice(100, 0, 0, 50, 0, 0, 0, 0);
        assertEquals(100, buy);
        assertEquals(50, sell);
        assertTrue(buy > sell);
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
}

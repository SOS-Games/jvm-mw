package io.github.jvmmw.esm;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * OpenMW barter pricing (fatigue factors at full value) and one-unit
 * gold and stock transfers between a merchant and the player.
 */
public final class BarterRules {
    private BarterRules() {
    }

    public static int buyPrice(int baseValue, int playerMercantile, int sellerMercantile,
                               int disposition, int playerLuck, int playerPersonality,
                               int sellerLuck, int sellerPersonality) {
        if (baseValue <= 0) {
            return 0;
        }
        float pcTerm = pcTerm(playerMercantile, disposition, playerLuck, playerPersonality);
        float npcTerm = npcTerm(sellerMercantile, sellerLuck, sellerPersonality);
        int price = (int) (baseValue * 0.01f * (100f - 0.5f * (pcTerm - npcTerm)));
        return Math.max(1, price);
    }

    public static int sellPrice(int baseValue, int playerMercantile, int sellerMercantile,
                                int disposition, int playerLuck, int playerPersonality,
                                int sellerLuck, int sellerPersonality) {
        if (baseValue <= 0) {
            return 0;
        }
        float pcTerm = pcTerm(playerMercantile, disposition, playerLuck, playerPersonality);
        float npcTerm = npcTerm(sellerMercantile, sellerLuck, sellerPersonality);
        int price = (int) (baseValue * 0.01f * (50f - 0.5f * (npcTerm - pcTerm)));
        return Math.max(1, price);
    }

    public static Map<String, Integer> sellableStock(Map<String, Integer> inventoryCounts,
                                                     Set<String> wornIds) {
        Map<String, Integer> result = new LinkedHashMap<>();
        if (inventoryCounts == null || inventoryCounts.isEmpty()) {
            return result;
        }
        Set<String> worn = new HashSet<>();
        if (wornIds != null) {
            for (String wornId : wornIds) {
                if (wornId != null) {
                    worn.add(wornId.toLowerCase(Locale.ROOT));
                }
            }
        }
        for (Map.Entry<String, Integer> entry : inventoryCounts.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                continue;
            }
            int count = entry.getValue();
            if (count <= 0) {
                continue;
            }
            String key = entry.getKey().toLowerCase(Locale.ROOT);
            int sellable = count - (worn.contains(key) ? 1 : 0);
            if (sellable > 0) {
                result.merge(key, sellable, Integer::sum);
            }
        }
        return result;
    }

    public static boolean buy(Map<String, Integer> merchantStock, Map<String, Integer> playerCounts,
                              int[] merchantGold, int[] playerGold, String itemId, int price) {
        if (merchantStock == null || playerCounts == null || merchantGold == null
            || playerGold == null || itemId == null || price < 0
            || merchantGold.length == 0 || playerGold.length == 0) {
            return false;
        }
        String key = itemId.toLowerCase(Locale.ROOT);
        int stock = valueOrZero(merchantStock, key);
        if (stock < 1 || playerGold[0] < price) {
            return false;
        }
        decrement(merchantStock, key, stock);
        increment(playerCounts, key);
        playerGold[0] -= price;
        merchantGold[0] += price;
        return true;
    }

    public static boolean sell(Map<String, Integer> merchantStock, Map<String, Integer> playerCounts,
                               int[] merchantGold, int[] playerGold, String itemId, int price) {
        if (merchantStock == null || playerCounts == null || merchantGold == null
            || playerGold == null || itemId == null || price < 0
            || merchantGold.length == 0 || playerGold.length == 0) {
            return false;
        }
        String key = itemId.toLowerCase(Locale.ROOT);
        int owned = valueOrZero(playerCounts, key);
        if (owned < 1 || merchantGold[0] < price) {
            return false;
        }
        decrement(playerCounts, key, owned);
        increment(merchantStock, key);
        merchantGold[0] -= price;
        playerGold[0] += price;
        return true;
    }

    private static float pcTerm(int playerMercantile, int disposition, int playerLuck,
                                int playerPersonality) {
        int clampedDisposition = Math.max(0, Math.min(disposition, 100));
        return (clampedDisposition - 50) + clampMercantile(playerMercantile)
            + luckTerm(playerLuck) + personalityTerm(playerPersonality);
    }

    private static float npcTerm(int sellerMercantile, int sellerLuck, int sellerPersonality) {
        return clampMercantile(sellerMercantile) + luckTerm(sellerLuck)
            + personalityTerm(sellerPersonality);
    }

    private static int clampMercantile(int value) {
        return Math.max(0, Math.min(value, 100));
    }

    private static float luckTerm(int luck) {
        return Math.min(0.1f * Math.max(0, luck), 10f);
    }

    private static float personalityTerm(int personality) {
        return Math.min(0.2f * Math.max(0, personality), 10f);
    }

    private static int valueOrZero(Map<String, Integer> counts, String key) {
        Integer value = counts.get(key);
        return value == null ? 0 : value;
    }

    private static void decrement(Map<String, Integer> counts, String key, int current) {
        if (current <= 1) {
            counts.remove(key);
        } else {
            counts.put(key, current - 1);
        }
    }

    private static void increment(Map<String, Integer> counts, String key) {
        counts.put(key, valueOrZero(counts, key) + 1);
    }
}

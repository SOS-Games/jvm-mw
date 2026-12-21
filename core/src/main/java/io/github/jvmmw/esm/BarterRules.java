package io.github.jvmmw.esm;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * OpenMW barter pricing and one-unit gold and stock transfers between
 * a merchant and the player. Prices follow
 * MechanicsManager::getBarterOffer (mechanicsmanagerimp.cpp:574-601
 * @ f4bec41) with the 75 percent offer caps from
 * TradeWindow::updateOffer (tradewindow.cpp:608-645 @ f4bec41).
 */
public final class BarterRules {
    /** GMST fBargainOfferBase (tradewindow.cpp:87 @ f4bec41). */
    public static final float BARGAIN_OFFER_BASE = 50f;
    /** GMST fBargainOfferMulti (tradewindow.cpp:86 @ f4bec41); negative in vanilla data. */
    public static final float BARGAIN_OFFER_MULTI = -4f;
    /** GMST fDispositionMod (tradewindow.cpp:83 @ f4bec41). */
    public static final float DISPOSITION_MOD = 1f;
    /** GMST iBarterSuccessDisposition (tradewindow.cpp:452 @ f4bec41). */
    public static final int BARTER_SUCCESS_DISPOSITION = 1;
    /** GMST iBarterFailDisposition (tradewindow.cpp:453 @ f4bec41). */
    public static final int BARTER_FAIL_DISPOSITION = -1;
    /** Offer cap share of base price (tradewindow.cpp:624, 635 @ f4bec41). */
    public static final float OFFER_CAP_FRACTION = 0.75f;
    /** GMST fDispRaceMod (mechanicsmanagerimp.cpp:498 @ f4bec41). */
    public static final float DISP_RACE_MOD = 5f;
    /** GMST fDispPersonalityMult (mechanicsmanagerimp.cpp:502 @ f4bec41). */
    public static final float DISP_PERSONALITY_MULT = 0.5f;
    /** GMST fDispPersonalityBase (mechanicsmanagerimp.cpp:503 @ f4bec41). */
    public static final float DISP_PERSONALITY_BASE = 50f;
    /** GMST fDispFactionRankMult (mechanicsmanagerimp.cpp:548 @ f4bec41). */
    public static final float DISP_FACTION_RANK_MULT = 0.5f;
    /** GMST fDispFactionRankBase (mechanicsmanagerimp.cpp:549 @ f4bec41). */
    public static final float DISP_FACTION_RANK_BASE = 1f;
    /** GMST fDispFactionMod (mechanicsmanagerimp.cpp:550 @ f4bec41). */
    public static final float DISP_FACTION_MOD = 3f;
    /** GMST fDispCrimeMod (mechanicsmanagerimp.cpp:553 @ f4bec41); zero in vanilla data. */
    public static final float DISP_CRIME_MOD = 0f;
    /** GMST fDispDiseaseMod (mechanicsmanagerimp.cpp:554 @ f4bec41). */
    public static final float DISP_DISEASE_MOD = -10f;
    /** GMST fDispWeaponDrawn (mechanicsmanagerimp.cpp:559 @ f4bec41). */
    public static final float DISP_WEAPON_DRAWN = -5f;

    /** Faction selection outcome for derived disposition: reaction term and rank term. */
    public record FactionTerms(float reaction, int rank) {
    }

    /**
     * Faction reaction/rank selection (mechanicsmanagerimp.cpp:507-551
     * @ f4bec41), literal port including the {@code begin()} baseline:
     * member of the NPC faction (and not expelled) takes the self
     * reaction and rank; an expelled member stays neutral (the
     * upstream else-if binds to the membership test, so no fallthrough
     * to the minimum scan); a non-member scans the player's factions
     * skipping expelled ones, auto-selecting the first iterated entry
     * and keeping the strictly lowest reaction after it. Null maps,
     * sets and functions read as empty/zero.
     */
    public static FactionTerms factionTerms(String npcFaction, Map<String, Integer> ranks,
                                            Set<String> expelled,
                                            Function<String, Integer> reactionFn) {
        String npcKey = npcFaction == null ? "" : npcFaction.toLowerCase(Locale.ROOT);
        Map<String, Integer> safeRanks = ranks == null ? Map.of() : ranks;
        Set<String> safeExpelled = expelled == null ? Set.of() : expelled;
        if (safeRanks.containsKey(npcKey)) {
            if (!safeExpelled.contains(npcKey)) {
                return new FactionTerms(reaction(npcKey, reactionFn),
                    safeRanks.get(npcKey) == null ? 0 : safeRanks.get(npcKey));
            }
            return new FactionTerms(0f, 0);
        }
        if (npcKey.isEmpty()) {
            return new FactionTerms(0f, 0);
        }
        float reaction = 0f;
        int rank = 0;
        int index = 0;
        for (Map.Entry<String, Integer> entry : safeRanks.entrySet()) {
            String otherKey = entry.getKey() == null ? "" : entry.getKey().toLowerCase(Locale.ROOT);
            int itRank = entry.getValue() == null ? 0 : entry.getValue();
            boolean baseline = index == 0;
            index++;
            if (safeExpelled.contains(otherKey)) {
                continue;
            }
            float itReaction = reaction(otherKey, reactionFn);
            if (baseline || itReaction < reaction) {
                reaction = itReaction;
                rank = itRank;
            }
        }
        return new FactionTerms(reaction, rank);
    }

    private static float reaction(String otherKey, Function<String, Integer> reactionFn) {
        Integer value = reactionFn == null ? null : reactionFn.apply(otherKey);
        return value == null ? 0f : value.floatValue();
    }

    /**
     * OpenMW mechanicsmanagerimp.cpp:486-572 @ f4bec41
     * (getDerivedDisposition). The bounty term Java cannot supply
     * yet arrives as a neutral input from the caller (same-race
     * is wired in the app calc);
     * faction reaction and rank come from {@link #factionTerms}.
     */
    public static int derivedDisposition(int baseDisposition, int crimeDispositionModifier,
                                         boolean sameRace, int playerPersonality,
                                         float factionReaction, int factionRank,
                                         int bounty, boolean diseased,
                                         boolean weaponDrawn, float charmMagnitude) {
        float x = derivedRaw(baseDisposition, crimeDispositionModifier, sameRace,
            playerPersonality, factionReaction, factionRank, bounty, diseased,
            weaponDrawn, charmMagnitude);
        return Math.max(0, Math.min(100, (int) x));
    }

    /**
     * The same sum without the 0..100 clamp, for goodbyeSelected's
     * derived-minus-charm reading (dialoguemanagerimp.cpp:441-462
     * @ f4bec41; plan T9a).
     */
    public static int derivedDispositionUnclamped(int baseDisposition, int crimeDispositionModifier,
                                                  boolean sameRace, int playerPersonality,
                                                  float factionReaction, int factionRank,
                                                  int bounty, boolean diseased,
                                                  boolean weaponDrawn, float charmMagnitude) {
        return (int) derivedRaw(baseDisposition, crimeDispositionModifier, sameRace,
            playerPersonality, factionReaction, factionRank, bounty, diseased,
            weaponDrawn, charmMagnitude);
    }

    private static float derivedRaw(int baseDisposition, int crimeDispositionModifier,
                                    boolean sameRace, int playerPersonality,
                                    float factionReaction, int factionRank,
                                    int bounty, boolean diseased,
                                    boolean weaponDrawn, float charmMagnitude) {
        float x = baseDisposition + crimeDispositionModifier;
        if (sameRace) {
            x += DISP_RACE_MOD;
        }
        x += DISP_PERSONALITY_MULT * (playerPersonality - DISP_PERSONALITY_BASE);
        x += (DISP_FACTION_RANK_MULT * factionRank + DISP_FACTION_RANK_BASE) * DISP_FACTION_MOD * factionReaction;
        x -= DISP_CRIME_MOD * bounty;
        if (diseased) {
            x += DISP_DISEASE_MOD;
        }
        if (weaponDrawn) {
            x += DISP_WEAPON_DRAWN;
        }
        x += charmMagnitude;
        return x;
    }

    private BarterRules() {
    }

    /**
     * Price the player pays. OpenMW mechanicsmanagerimp.cpp:574-601
     * @ f4bec41 (getBarterOffer, buying branch): zero base prices and
     * creature merchants return the base price unchanged, the result
     * floors at 1 gold, and the offer cap keeps the price at or above
     * 75 percent of base (tradewindow.cpp:627 @ f4bec41).
     */
    public static int buyPrice(int baseValue, int playerMercantile, int sellerMercantile,
                               int disposition, int playerLuck, int playerPersonality,
                               int sellerLuck, int sellerPersonality,
                               float playerFatigueTerm, float sellerFatigueTerm,
                               boolean creatureMerchant) {
        if (baseValue == 0 || creatureMerchant) {
            return baseValue;
        }
        float pcTerm = pcTerm(playerMercantile, disposition, playerLuck, playerPersonality, playerFatigueTerm);
        float npcTerm = npcTerm(sellerMercantile, sellerLuck, sellerPersonality, sellerFatigueTerm);
        float buyTerm = 0.01f * (100f - 0.5f * (pcTerm - npcTerm));
        int price = Math.max(1, (int) (baseValue * buyTerm));
        int cap = (int) Math.max(1f, OFFER_CAP_FRACTION * baseValue);
        return Math.max(cap, price);
    }

    /**
     * Price the merchant pays the player. OpenMW
     * mechanicsmanagerimp.cpp:598-600 @ f4bec41 (selling branch): the
     * one-gold floor applies, and NPC merchants cap the price at 75
     * percent of base (tradewindow.cpp:638 @ f4bec41). Creature
     * merchants return the base price through the early return, so
     * the cap never binds for them, as in OpenMW.
     */
    public static int sellPrice(int baseValue, int playerMercantile, int sellerMercantile,
                                int disposition, int playerLuck, int playerPersonality,
                                int sellerLuck, int sellerPersonality,
                                float playerFatigueTerm, float sellerFatigueTerm,
                                boolean creatureMerchant) {
        if (baseValue == 0 || creatureMerchant) {
            return baseValue;
        }
        float pcTerm = pcTerm(playerMercantile, disposition, playerLuck, playerPersonality, playerFatigueTerm);
        float npcTerm = npcTerm(sellerMercantile, sellerLuck, sellerPersonality, sellerFatigueTerm);
        float sellTerm = 0.01f * (50f - 0.5f * (npcTerm - pcTerm));
        int price = Math.max(1, (int) (baseValue * sellTerm));
        int cap = (int) Math.max(1f, OFFER_CAP_FRACTION * baseValue);
        return Math.min(cap, price);
    }

    /**
     * Whether the merchant accepts the player's counter-offer.
     * OpenMW tradewindow.cpp:48-116 @ f4bec41 (haggle). Offers are
     * signed: a negative merchant offer means the player is buying.
     * The roll runs 1 to 100. Terms here take raw skill and attribute
     * values with no caps, unlike getBarterOffer.
     */
    public static boolean haggle(int playerOffer, int merchantOffer, boolean merchantIsNpc,
                                 int disposition, int playerMercantile, int playerLuck,
                                 int playerPersonality, int merchantMercantile, int merchantLuck,
                                 int merchantPersonality, float playerFatigueTerm,
                                 float merchantFatigueTerm, int roll) {
        // accept if merchant offer is better than player offer
        if (playerOffer <= merchantOffer) {
            return true;
        }
        // reject if npc is a creature
        if (!merchantIsNpc) {
            return false;
        }
        boolean buying = merchantOffer < 0;
        int a = Math.abs(merchantOffer);
        int b = Math.abs(playerOffer);
        int d = buying ? 100 * (a - b) / a : 100 * (b - a) / b;
        int clampedDisposition = Math.max(0, Math.min(disposition, 100));
        float dispositionTerm = DISPOSITION_MOD * (clampedDisposition - 50);
        float pcTerm = (dispositionTerm + playerMercantile + 0.1f * playerLuck
            + 0.2f * playerPersonality) * playerFatigueTerm;
        float npcTerm = (merchantMercantile + 0.1f * merchantLuck
            + 0.2f * merchantPersonality) * merchantFatigueTerm;
        float x = BARGAIN_OFFER_MULTI * d + BARGAIN_OFFER_BASE + (int) (pcTerm - npcTerm);
        // reject if roll fails (or if player tries to buy things and get money)
        return !(roll > x || (merchantOffer < 0 && 0 < playerOffer));
    }

    /**
     * Mercantile skill gain from a successful haggle.
     * OpenMW tradewindow.cpp:99-113 @ f4bec41. Zero when the player
     * pays the full merchant offer.
     */
    public static int mercantileSkillGain(int playerOffer, int merchantOffer) {
        boolean buying = merchantOffer < 0;
        int finalPrice = Math.abs(playerOffer);
        int initialMerchantOffer = Math.abs(merchantOffer);
        if (!buying && finalPrice > initialMerchantOffer) {
            return (int) Math.floor(100f * (finalPrice - initialMerchantOffer) / finalPrice);
        }
        if (buying && finalPrice < initialMerchantOffer) {
            return (int) Math.floor(100f * (initialMerchantOffer - finalPrice) / initialMerchantOffer);
        }
        return 0;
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

    // OpenMW mechanicsmanagerimp.cpp:589-596 @ f4bec41: each term caps
    // above only (skill 100, luck and personality slices 10); there is
    // no lower clamp, then the fatigue term scales the whole sum.
    private static float pcTerm(int playerMercantile, int disposition, int playerLuck,
                                int playerPersonality, float fatigueTerm) {
        int clampedDisposition = Math.max(0, Math.min(disposition, 100));
        return ((clampedDisposition - 50) + Math.min(playerMercantile, 100)
            + Math.min(0.1f * playerLuck, 10f)
            + Math.min(0.2f * playerPersonality, 10f)) * fatigueTerm;
    }

    private static float npcTerm(int sellerMercantile, int sellerLuck, int sellerPersonality,
                                 float fatigueTerm) {
        return (Math.min(sellerMercantile, 100)
            + Math.min(0.1f * sellerLuck, 10f)
            + Math.min(0.2f * sellerPersonality, 10f)) * fatigueTerm;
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

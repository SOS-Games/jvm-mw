/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.List;

import io.github.jvmmw.esm.ContainerStore.EnchantChargeOf;

/**
 * Exact-entry trade between a player and a merchant
 * {@link ContainerStore}, plus the merchant gold restock decision.
 * The item moves mirror {@code TradeItemModel::transferItems}
 * (tradeitemmodel.cpp:146-166 @ f4bec41) over
 * {@code ItemModel::moveItem} (itemmodel.cpp:58-65 @ f4bec41):
 * remove first, then the emptied entry itself transfers, else a
 * copy lands in the target — delegated to {@link ContainerStore#moveItem}.
 * Per-entry condition, charges and soul ride along unchanged
 * ({@link ItemUnit#copy}); prices, haggling, the stolen-item check
 * and the borrow piles stay integrator-side (tradewindow.cpp:
 * 388-467 @ f4bec41). The integrator commits items first and gold
 * after, as OpenMW does (tradewindow.cpp:465-475 @ f4bec41), and
 * checks affordability before calling (tradewindow.cpp:413-426
 * @ f4bec41); every method here also refuses (null/false, no
 * mutation) on a null, foreign, gold, empty or overdrawn entry.
 *
 * <p>Merchant gold: OpenMW keeps it outside the inventory as the
 * CreatureStats gold pool (creaturestats.hpp:72-73 @ f4bec41,
 * tradewindow.cpp:655-659 @ f4bec41) and moves only the player's
 * gold_001 pile (tradewindow.cpp:367-379 @ f4bec41). Here the
 * merchant side also holds gold_001 entries, per the Java store
 * design, so both directions move entries and
 * {@link #goldAmount} reads the pool.</p>
 *
 * <p>Restock has two unlike halves upstream. Inventory supply is
 * untimed: a negative-count template entry is a restocking
 * quantity that buying never decrements
 * (containeritemmodel.cpp:134-141 @ f4bec41), copied fresh to the
 * buyer instead (containeritemmodel.cpp:112-120 @ f4bec41).
 * Gold is timed: at dialogue open (dialogue.cpp:522 @ f4bec41)
 * the pool resets to base gold once the timestamp reaches the
 * last-restock time plus fBarterGoldResetDelay
 * (dialogue.cpp:525-541 @ f4bec41). Java has no world timestamp
 * surface, so elapsed in-game hours arrive as parameters
 * (timestamp.hpp:47-48 @ f4bec41: differences read in hours).</p>
 */
public final class MerchantStoreRules {
    /** GMST fBarterGoldResetDelay default in hours (defaultgmsts.cpp:1643 @ f4bec41). */
    public static final double BARTER_GOLD_RESET_DELAY_HOURS = 24.0;

    /**
     * Outcome of {@link #restockGold}: whether the reset fired, the
     * merchant gold afterwards, and the last-restock time to store
     * (now when fired, unchanged otherwise; dialogue.cpp:537-540
     * @ f4bec41).
     */
    public record RestockDecision(boolean restocked, int goldAfter, double lastRestockTimeHours) {
    }

    private MerchantStoreRules() {
    }

    /** A negative signed count: restocking supply, never decremented by a sale. */
    // OpenMW containeritemmodel.cpp:134-137 @ f4bec41
    public static boolean isRestocking(ItemUnit entry) {
        return entry != null && entry.getCount(false) < 0;
    }

    /** Units a buyer can take: the signed count, or its magnitude when restocking. */
    public static int availableCount(ItemUnit entry) {
        return entry == null ? 0 : Math.abs(entry.getCount(false));
    }

    /**
     * Signed gold_001 total of a store (the Java gold-pool reading).
     * OpenMW counts sGoldId entries (containerstore.cpp:286-293
     * @ f4bec41); Java entry counts are absolute there, so the
     * signed sum is taken here to keep a negative stack honest.
     */
    public static int goldAmount(ContainerStore store) {
        int total = 0;
        if (store != null) {
            for (ItemUnit entry : store.entries()) {
                if (ContainerStore.GOLD_ID.equals(entry.recordId)) {
                    total += entry.getCount(false);
                }
            }
        }
        return total;
    }

    /**
     * Buy exact units from the merchant (player receives). Finite
     * entries move via {@link ContainerStore#moveItem} unchanged.
     * Restocking (negative) entries stay put and a fresh copy —
     * refnum unset, charges and soul kept — lands with the buyer,
     * as the OpenMW copy arm does (containeritemmodel.cpp:112-120,
     * :134-141 @ f4bec41). Gold entries never trade as items
     * (tradeitemmodel.cpp:184-185 @ f4bec41). Returns the entry now
     * held by the player (which may be an existing stackable entry
     * that absorbed a partial copy), or null on refusal.
     */
    public static ItemUnit buyFromMerchant(ContainerStore merchant, ContainerStore player, ItemUnit entry,
                                           int count, EnchantChargeOf maxChargeOf) {
        if (!tradeable(merchant, entry, count) || merchant == player) {
            return null;
        }
        int signed = entry.getCount(false);
        if (signed == 0 || count > Math.abs(signed)) {
            return null;
        }
        if (signed < 0) {
            return player.addImp(entry.copy(), count, maxChargeOf);
        }
        return merchant.moveItem(entry, count, player, maxChargeOf);
    }

    /**
     * Sell exact units to the merchant. The player's entry moves
     * via {@link ContainerStore#moveItem} unchanged. Negative
     * (restocking) player entries refuse: restocking quantities
     * are merchant-side supply only (containeritemmodel.cpp:
     * 134-141 @ f4bec41). Returns the entry now held by the
     * merchant, or null on refusal.
     */
    public static ItemUnit sellToMerchant(ContainerStore player, ContainerStore merchant, ItemUnit entry,
                                          int count, EnchantChargeOf maxChargeOf) {
        if (!tradeable(player, entry, count) || player == merchant) {
            return null;
        }
        int signed = entry.getCount(false);
        if (signed <= 0 || count > signed) {
            return null;
        }
        return player.moveItem(entry, count, merchant, maxChargeOf);
    }

    /**
     * Pay the merchant: gold_001 units move player to merchant.
     * Mirrors the negative arm of addOrRemoveGold
     * (tradewindow.cpp:375-378 @ f4bec41) behind the affordability
     * check (tradewindow.cpp:413-418 @ f4bec41): insufficient
     * gold refuses with no mutation. Zero is a no-op success, as
     * the balance-zero skip (tradewindow.cpp:470 @ f4bec41).
     */
    public static boolean transferGoldToMerchant(ContainerStore player, ContainerStore merchant, int amount,
                                                 EnchantChargeOf maxChargeOf) {
        return transferGold(player, merchant, amount, maxChargeOf);
    }

    /**
     * Be paid by the merchant: gold_001 units move merchant to
     * player. Mirrors the positive arm of addOrRemoveGold
     * (tradewindow.cpp:371-374 @ f4bec41) behind the merchant
     * affordability check against the gold pool
     * (tradewindow.cpp:421-426, :655-659 @ f4bec41).
     */
    public static boolean transferGoldToPlayer(ContainerStore merchant, ContainerStore player, int amount,
                                               EnchantChargeOf maxChargeOf) {
        return transferGold(merchant, player, amount, maxChargeOf);
    }

    /**
     * Whether the gold reset is due: now has reached the last
     * restock time plus the delay, inclusive
     * (dialogue.cpp:535 @ f4bec41). Hours are in-game elapsed
     * hours (timestamp.hpp:47-48 @ f4bec41); the caller supplies
     * the clock, its last-restock reading and the GMST delay
     * (default {@link #BARTER_GOLD_RESET_DELAY_HOURS}).
     */
    // OpenMW dialogue.cpp:528-535 @ f4bec41
    public static boolean goldRestockDue(double nowHours, double lastRestockTimeHours, double delayHours) {
        return nowHours >= lastRestockTimeHours + delayHours;
    }

    /**
     * Apply the dialogue-open restock to the merchant store: when
     * due, merchant gold resets to exactly base gold — a reset,
     * not a top-up, so an above-base pool comes down too
     * (dialogue.cpp:537 @ f4bec41) — and the last-restock time
     * becomes now (dialogue.cpp:539 @ f4bec41). When not due,
     * nothing changes and the old last-restock time stands.
     * Inventory entries never change here: negative restocking
     * stacks are perpetual and finite stacks stay spent
     * (containeritemmodel.cpp:134-141 @ f4bec41).
     */
    // OpenMW dialogue.cpp:525-541 @ f4bec41
    public static RestockDecision restockGold(ContainerStore merchant, int baseGold, double nowHours,
                                              double lastRestockTimeHours, double delayHours) {
        if (merchant == null) {
            return new RestockDecision(false, 0, lastRestockTimeHours);
        }
        int current = goldAmount(merchant);
        if (!goldRestockDue(nowHours, lastRestockTimeHours, delayHours)) {
            return new RestockDecision(false, current, lastRestockTimeHours);
        }
        int target = Math.max(0, baseGold);
        List<ItemUnit> goldEntries = new ArrayList<>();
        for (ItemUnit entry : merchant.entries()) {
            if (ContainerStore.GOLD_ID.equals(entry.recordId)) {
                goldEntries.add(entry);
            }
        }
        if (target == 0) {
            for (ItemUnit entry : goldEntries) {
                entry.setCount(0);
            }
        } else if (!goldEntries.isEmpty()) {
            goldEntries.get(0).setCount(target);
            for (int i = 1; i < goldEntries.size(); i++) {
                goldEntries.get(i).setCount(0);
            }
        } else {
            merchant.appendLoadedEntry(new ItemUnit(ContainerStore.GOLD_ID, null, target));
        }
        merchant.flagAsModified();
        return new RestockDecision(true, target, nowHours);
    }

    // Shared refusal prefix: both stores present, entry held by the
    // source, a positive count, and never a gold pile as an item.
    private static boolean tradeable(ContainerStore source, ItemUnit entry, int count) {
        return source != null && entry != null && count >= 1
            && !ContainerStore.isGoldId(entry.recordId)
            && source.entries().contains(entry);
    }

    // addOrRemoveGold (tradewindow.cpp:367-379 @ f4bec41) with the
    // pre-checked drain: removal by id folds gold_001 entries
    // (containerstore.cpp:488-506, :648-662 @ f4bec41).
    private static boolean transferGold(ContainerStore from, ContainerStore to, int amount,
                                        EnchantChargeOf maxChargeOf) {
        if (from == null || to == null || from == to || amount < 0) {
            return false;
        }
        if (amount == 0) {
            return true;
        }
        if (goldAmount(from) < amount) {
            return false;
        }
        from.remove(ContainerStore.GOLD_ID, amount);
        to.add(ContainerStore.GOLD_ID, amount, maxChargeOf);
        return true;
    }
}

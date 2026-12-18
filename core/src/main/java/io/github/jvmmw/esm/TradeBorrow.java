package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import io.github.jvmmw.esm.ItemModel.ItemStack;

/**
 * Barter borrow piles, extracted from {@code TradeItemModel}
 * (tradeitemmodel.cpp:38-146 @ f4bec41) over {@link ItemStack} values.
 * The merchant offer is previewed by borrowing stacks into two piles
 * ({@code borrowedToUs} bought from the merchant side,
 * {@code borrowedFromUs} sold from the player side) without moving any
 * inventory; {@link #abort()} discards both, and transferItems (the
 * integrator's execution step) commits the to-us pile.
 *
 * <p>OpenMW keys piles by physical ref identity. Java piles key by ref
 * token when both stacks carry one, else by record id: merged counts
 * have no per-unit refs yet (per-unit rebuild deferred). Returns that
 * overdraw a pile refuse with {@code false} and no change, where
 * unborrowImpl throws.</p>
 */
public final class TradeBorrow {
    /** Per-unit weight lookup (C++ getWeight) for one borrowed stack. */
    @FunctionalInterface
    public interface WeightOf {
        float weightOf(ItemStack stack);
    }

    private final List<ItemStack> borrowedFromUs = new ArrayList<>();
    private final List<ItemStack> borrowedToUs = new ArrayList<>();

    /** borrowItemFromUs (tradeitemmodel.cpp:75-80 @ f4bec41). */
    public void borrowFromUs(ItemStack item, int count) {
        borrowImpl(item, count, borrowedFromUs);
    }

    /** borrowItemToUs (tradeitemmodel.cpp:82-87 @ f4bec41). */
    public void borrowToUs(ItemStack item, int count) {
        borrowImpl(item, count, borrowedToUs);
    }

    /** returnItemBorrowedToUs (tradeitemmodel.cpp:89-93 @ f4bec41). */
    public boolean returnToUs(ItemStack item, int count) {
        return unborrowImpl(item, count, borrowedToUs);
    }

    /** returnItemBorrowedFromUs (tradeitemmodel.cpp:95-99 @ f4bec41). */
    public boolean returnFromUs(ItemStack item, int count) {
        return unborrowImpl(item, count, borrowedFromUs);
    }

    /**
     * Adjusts encumbrance by borrowed weight
     * (tradeitemmodel.cpp:101-114 @ f4bec41): to-us weight adds,
     * from-us weight subtracts, result clamps at zero.
     */
    public float adjustEncumbrance(float encumbrance, WeightOf weightOf) {
        float result = encumbrance;
        if (weightOf != null) {
            for (ItemStack stack : borrowedToUs) {
                result += weightOf.weightOf(stack) * stack.count;
            }
            for (ItemStack stack : borrowedFromUs) {
                result -= weightOf.weightOf(stack) * stack.count;
            }
        }
        return Math.max(0f, result);
    }

    /**
     * Clamps piles to live counts and erases emptied stacks
     * (tradeitemmodel.cpp:116-133 @ f4bec41). {@code actualCounts} is
     * the live counted inventory (lowercase id to units); an id absent
     * there reads as zero, as a consumed ref does in OpenMW.
     */
    public void updateBorrowed(Map<String, Integer> actualCounts) {
        clamp(borrowedFromUs, actualCounts);
        clamp(borrowedToUs, actualCounts);
    }

    /** abort (tradeitemmodel.cpp:135-139 @ f4bec41): clears both piles. */
    public void abort() {
        borrowedFromUs.clear();
        borrowedToUs.clear();
    }

    /** Snapshot of the to-us pile (getItemsBorrowedToUs, tradeitemmodel.cpp:141-144). */
    public List<ItemStack> borrowedToUs() {
        return Collections.unmodifiableList(new ArrayList<>(borrowedToUs));
    }

    /** Snapshot of the from-us pile, for the sell-side execution step. */
    public List<ItemStack> borrowedFromUs() {
        return Collections.unmodifiableList(new ArrayList<>(borrowedFromUs));
    }

    // borrowImpl (tradeitemmodel.cpp:38-52 @ f4bec41): merge into the
    // matching stack, else append a copy carrying the borrowed count.
    private static void borrowImpl(ItemStack item, int count, List<ItemStack> out) {
        if (item == null || count < 0) {
            return;
        }
        for (ItemStack stack : out) {
            if (sameBase(stack, item)) {
                stack.count += count;
                return;
            }
        }
        ItemStack copy = new ItemStack(item);
        copy.count = count;
        out.add(copy);
    }

    // unborrowImpl (tradeitemmodel.cpp:54-73 @ f4bec41): decrement, erase
    // at zero. Throws there become refusals here.
    private static boolean unborrowImpl(ItemStack item, int count, List<ItemStack> out) {
        if (item == null || count < 0) {
            return false;
        }
        Iterator<ItemStack> it = out.iterator();
        while (it.hasNext()) {
            ItemStack stack = it.next();
            if (sameBase(stack, item)) {
                if (stack.count < count) {
                    return false;
                }
                stack.count -= count;
                if (stack.count == 0) {
                    it.remove();
                }
                return true;
            }
        }
        return false;
    }

    private static void clamp(List<ItemStack> pile, Map<String, Integer> actualCounts) {
        Iterator<ItemStack> it = pile.iterator();
        while (it.hasNext()) {
            ItemStack stack = it.next();
            int actual = Math.max(0, actualOf(actualCounts, stack.recordId));
            if (actual < stack.count) {
                stack.count = actual;
            }
            if (stack.count == 0) {
                it.remove();
            }
        }
    }

    private static int actualOf(Map<String, Integer> actualCounts, String recordId) {
        if (actualCounts == null || recordId == null) {
            return 0;
        }
        for (Map.Entry<String, Integer> entry : actualCounts.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(recordId)) {
                return entry.getValue() == null ? 0 : entry.getValue();
            }
        }
        return 0;
    }

    // Pile identity: ref token when both stacks carry one, else record id.
    private static boolean sameBase(ItemStack left, ItemStack right) {
        if (left.ref != null && right.ref != null) {
            return left.ref == right.ref;
        }
        return left.recordId != null && right.recordId != null
            && left.recordId.equalsIgnoreCase(right.recordId);
    }
}

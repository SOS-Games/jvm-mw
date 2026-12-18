package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import io.github.jvmmw.esm.ItemModel.ItemStack;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** TradeItemModel borrow piles: merge, return, clamp, encumbrance, abort. */
class TradeBorrowTest {
    private static ItemStack stack(String id, Object ref) {
        ItemStack stack = new ItemStack(id, null, 1, false, false);
        stack.ref = ref;
        return stack;
    }

    @Test
    void borrowMergesByBaseAndKeepsCallerCount() {
        // borrowImpl merges mCount into the matching stack
        // (tradeitemmodel.cpp:38-52); the borrowed stack itself is a copy.
        TradeBorrow borrow = new TradeBorrow();
        Object swordUnit = new Object();
        ItemStack sword = stack("sword", swordUnit);
        borrow.borrowToUs(sword, 2);
        borrow.borrowToUs(sword, 3);
        assertEquals(1, borrow.borrowedToUs().size());
        assertEquals(5, borrow.borrowedToUs().get(0).count); // 2 + 3
        assertEquals(1, sword.count); // caller's stack untouched

        // A second physical sword is a distinct pile entry.
        borrow.borrowToUs(stack("sword", new Object()), 1);
        assertEquals(2, borrow.borrowedToUs().size());
    }

    @Test
    void returnDecrementsErasesAndRefusesOverReturn() {
        // unborrowImpl throws on over-return (tradeitemmodel.cpp:54-73);
        // Java refuses without change.
        TradeBorrow borrow = new TradeBorrow();
        ItemStack potion = stack("potion", new Object());
        borrow.borrowFromUs(potion, 5);
        assertTrue(borrow.returnFromUs(potion, 2));
        assertEquals(3, borrow.borrowedFromUs().get(0).count);
        assertFalse(borrow.returnFromUs(potion, 4));
        assertEquals(3, borrow.borrowedFromUs().get(0).count);
        assertFalse(borrow.returnFromUs(stack("scroll", new Object()), 1));
        assertTrue(borrow.returnFromUs(potion, 3));
        assertTrue(borrow.borrowedFromUs().isEmpty());
    }

    @Test
    void updateBorrowedClampsAndErases() {
        // updateBorrowed: borrowed count min(actual, borrowed), erase at
        // zero (tradeitemmodel.cpp:116-133). Absent id reads as zero.
        TradeBorrow borrow = new TradeBorrow();
        borrow.borrowToUs(stack("sword", new Object()), 5);
        borrow.borrowToUs(stack("potion", new Object()), 2);
        borrow.borrowFromUs(stack("arrow", new Object()), 40);
        borrow.updateBorrowed(Map.of("sword", 3, "potion", 10));
        assertEquals(2, borrow.borrowedToUs().size());
        assertEquals(3, borrow.borrowedToUs().get(0).count); // clamped 5 -> 3
        assertEquals(2, borrow.borrowedToUs().get(1).count); // 10 > 2: kept
        assertTrue(borrow.borrowedFromUs().isEmpty()); // arrow absent: erased
    }

    @Test
    void adjustEncumbranceAddsSubtractsAndClampsAtZero() {
        // adjustEncumbrance (tradeitemmodel.cpp:101-114):
        // +2.5*4 (toUs sword) - 0.5*10 (fromUs potion) = +10 - 5.
        TradeBorrow borrow = new TradeBorrow();
        borrow.borrowToUs(stack("sword", new Object()), 4);
        borrow.borrowFromUs(stack("potion", new Object()), 10);
        Map<String, Float> weights = Map.of("sword", 2.5f, "potion", 0.5f);
        float adjusted = borrow.adjustEncumbrance(100f, s -> weights.get(s.recordId));
        assertEquals(105f, adjusted, 0.0001f); // 100 + 10 - 5

        // From-us weight beyond the total clamps at 0 (std::max(0, ...)).
        TradeBorrow heavy = new TradeBorrow();
        heavy.borrowFromUs(stack("sword", new Object()), 4);
        float clamped = heavy.adjustEncumbrance(3f, s -> weights.get(s.recordId));
        assertEquals(0f, clamped, 0.0001f); // 3 - 10 -> 0
    }

    @Test
    void abortClearsBothPiles() {
        // abort (tradeitemmodel.cpp:135-139).
        TradeBorrow borrow = new TradeBorrow();
        borrow.borrowToUs(stack("sword", new Object()), 1);
        borrow.borrowFromUs(stack("potion", new Object()), 1);
        borrow.abort();
        assertTrue(borrow.borrowedToUs().isEmpty());
        assertTrue(borrow.borrowedFromUs().isEmpty());
    }

    @Test
    void snapshotsAreIsolatedFromLaterBorrows() {
        TradeBorrow borrow = new TradeBorrow();
        borrow.borrowToUs(stack("sword", new Object()), 1);
        var snapshot = borrow.borrowedToUs();
        borrow.borrowToUs(stack("potion", new Object()), 1);
        assertEquals(1, snapshot.size());
        assertEquals(2, borrow.borrowedToUs().size());
    }
}

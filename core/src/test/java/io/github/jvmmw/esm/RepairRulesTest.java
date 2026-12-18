package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Merchant price floors, damaged predicates, tool uses, and the repair roll. */
class RepairRulesTest {
    @Test
    void merchantPriceFormulaAndFloors() {
        // p = 100, r = (int)(1000/100) = 10, x = (int)(600/10) = 60, *1 = 60.
        assertEquals(60, RepairRules.merchantPrice(1000, 400, 100));
        // value 0: p = 1, r = 1000, x = (int)(600/1000) = 0 -> floored to 1.
        assertEquals(1, RepairRules.merchantPrice(1000, 400, 0));
        // p = 10000, r = max(1, (int)(100/10000)) = 1, x = 50.
        assertEquals(50, RepairRules.merchantPrice(100, 50, 10000));
        // tiny damage on a cheap item: p = 1, r = 10, x = (int)(1/10) = 0 -> 1.
        assertEquals(1, RepairRules.merchantPrice(10, 9, 1));
    }

    @Test
    void damagedAndToolPredicates() {
        assertTrue(RepairRules.isDamaged(100, 99));
        assertFalse(RepairRules.isDamaged(100, 100));
        assertFalse(RepairRules.isDamaged(0, 0));
        assertTrue(RepairRules.hasUses(1));
        assertFalse(RepairRules.hasUses(0));
        assertEquals(2, RepairRules.usesAfterAttempt(3));
        assertEquals(0, RepairRules.usesAfterAttempt(0));
    }

    @Test
    void repairRollUsesInclusiveChanceAndCapsHealth() {
        // x = (0.1*50 + 0.1*50 + 50) * 1 = 60; roll 60 succeeds (at or under).
        // amount = max(1, (int)(fRepairAmountMult 3 * 2 * 60)) = 360; 90 + 360 caps at 100.
        RepairRules.RepairAttempt ok = RepairRules.repairAttempt(60, 50f, 50f, 50f, 1f, 2f, 90, 100);
        assertTrue(ok.success());
        assertEquals(360, ok.repairedAmount());
        assertEquals(100, ok.newHealth());
        // roll 61 fails: health unchanged, no amount.
        RepairRules.RepairAttempt fail = RepairRules.repairAttempt(61, 50f, 50f, 50f, 1f, 2f, 90, 100);
        assertFalse(fail.success());
        assertEquals(0, fail.repairedAmount());
        assertEquals(90, fail.newHealth());
        // roll 0: amount (int)(3*2*0) = 0 -> floored to 1.
        RepairRules.RepairAttempt zero = RepairRules.repairAttempt(0, 50f, 50f, 50f, 1f, 2f, 90, 100);
        assertEquals(1, zero.repairedAmount());
        assertEquals(91, zero.newHealth());
    }
}

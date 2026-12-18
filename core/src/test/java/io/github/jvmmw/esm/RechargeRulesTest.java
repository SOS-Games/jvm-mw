package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Gem recharge terms, clamps, partial transfer, and the max-charge cap. */
class RechargeRulesTest {
    @Test
    void clampedTerms() {
        // luck 50 -> 5.0 inside [1,10]; luck 5 -> 0.5 resets to 1; luck 200 -> 20 resets to 1.
        assertEquals(5f, RechargeRules.luckTerm(50f), 0.0001f);
        assertEquals(1f, RechargeRules.luckTerm(5f), 0.0001f);
        assertEquals(1f, RechargeRules.luckTerm(200f), 0.0001f);
        // intelligence 50 -> 10; 200 -> 40 capped at 20; 2 -> 0.4 floored at 1.
        assertEquals(10f, RechargeRules.intelligenceTerm(50f), 0.0001f);
        assertEquals(20f, RechargeRules.intelligenceTerm(200f), 0.0001f);
        assertEquals(1f, RechargeRules.intelligenceTerm(2f), 0.0001f);
        // x = (50 + 10 + 5) * 1 = 65.
        assertEquals(65f, RechargeRules.rechargeChanceX(50f, 50f, 50f, 1f), 0.0001f);
    }

    @Test
    void predicates() {
        assertTrue(RechargeRules.canSpendGem(1));
        assertFalse(RechargeRules.canSpendGem(0));
        assertTrue(RechargeRules.hasSoul(100));
        assertFalse(RechargeRules.hasSoul(0));
    }

    @Test
    void partialTransferCapsAtMaxCharge() {
        // x = 65; roll 32 < 65 succeeds: restored = 100 * (32/65) = 49.2307...; 10 + = 59.2307...
        RechargeRules.RechargeAttempt attempt = RechargeRules.rechargeFromGem(10f, 100f, 100, 50f, 50f, 50f, 1f, 32);
        assertTrue(attempt.success());
        assertEquals(59.23077f, attempt.newCharge(), 0.001f);
        // roll 64: restored = 1000 * (64/65) = 984.6; 90 + 984.6 caps at max 100.
        RechargeRules.RechargeAttempt capped = RechargeRules.rechargeFromGem(90f, 100f, 1000, 50f, 50f, 50f, 1f, 64);
        assertTrue(capped.success());
        assertEquals(100f, capped.newCharge(), 0.0001f);
        // roll 65 is not strictly under x = 65: fails, charge unchanged.
        RechargeRules.RechargeAttempt fail = RechargeRules.rechargeFromGem(10f, 100f, 100, 50f, 50f, 50f, 1f, 65);
        assertFalse(fail.success());
        assertEquals(10f, fail.newCharge(), 0.0001f);
    }
}

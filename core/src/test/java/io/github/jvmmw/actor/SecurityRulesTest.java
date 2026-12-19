package io.github.jvmmw.actor;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Lockpick/probe chance terms, impossible branch, and early returns (security.cpp @ f4bec41). */
class SecurityRulesTest {
    @Test
    void pickLockChanceTerm() {
        // x = 0.2*50 + 0.1*40 + 30 = 44; x *= 1.5 * 1 = 66; x += -1 * 10 = 56.
        assertEquals(56f, SecurityRules.pickLockChanceX(50f, 40f, 30f, 1.5f, 1f, 10), 0.001f);
    }

    @Test
    void probeTrapChanceTermIgnoresPointsAtVanillaMult() {
        // x = 44; x += 0 * trapPoints = 44; x *= 1.5 * 1 = 66, either trap points.
        assertEquals(66f, SecurityRules.probeTrapChanceX(50f, 40f, 30f, 1.5f, 1f, 100), 0.001f);
        assertEquals(66f, SecurityRules.probeTrapChanceX(50f, 40f, 30f, 1.5f, 1f, 999), 0.001f);
    }

    @Test
    void pickLockEarlyReturnsLeaveChargeAndMessageAlone() {
        // Lock level 0 (security.cpp:34 @ f4bec41).
        SecurityRules.Attempt noLevel = SecurityRules.pickLock(0, true, 3, 1f, 50f, 40f, 30f, 1f, 0);
        assertFalse(noLevel.attempted());
        assertEquals(3, noLevel.usesAfter());
        assertNull(noLevel.message());
        assertNull(noLevel.sound());
        // No tool tip (security.cpp:34 @ f4bec41).
        assertFalse(SecurityRules.pickLock(10, false, 3, 1f, 50f, 40f, 30f, 1f, 0).attempted());
        // Zero uses (security.cpp:38 @ f4bec41).
        assertFalse(SecurityRules.pickLock(10, true, 0, 1f, 50f, 40f, 30f, 1f, 0).attempted());
    }

    @Test
    void pickLockImpossibleStillSpendsCharge() {
        // x = 0 * 1 * 1 + -1 * 5 = -5 <= 0: impossible, charge --uses (security.cpp:58,74 @ f4bec41).
        SecurityRules.Attempt r = SecurityRules.pickLock(5, true, 1, 1f, 0f, 0f, 0f, 1f, 0);
        assertTrue(r.attempted());
        assertTrue(r.impossible());
        assertFalse(r.success());
        assertEquals(0, r.usesAfter());
        assertEquals("#{sLockImpossible}", r.message());
        assertEquals("Open Lock Fail", r.sound());
    }

    @Test
    void pickLockRollAtOrUnderChanceSucceeds() {
        // x = 56 (see pickLockChanceTerm); roll 56 succeeds, roll 57 fails.
        SecurityRules.Attempt ok = SecurityRules.pickLock(10, true, 3, 1.5f, 50f, 40f, 30f, 1f, 56);
        assertTrue(ok.success());
        assertEquals(2, ok.usesAfter());
        assertEquals("#{sLockSuccess}", ok.message());
        assertEquals("Open Lock", ok.sound());
        SecurityRules.Attempt fail = SecurityRules.pickLock(10, true, 3, 1.5f, 50f, 40f, 30f, 1f, 57);
        assertFalse(fail.success());
        assertFalse(fail.impossible());
        assertEquals("#{sLockFail}", fail.message());
        assertEquals("Open Lock Fail", fail.sound());
    }

    @Test
    void probeTrapEarlyReturnsAndImpossible() {
        // Empty trap (security.cpp:82 @ f4bec41) and zero uses (:86).
        assertFalse(SecurityRules.probeTrap(true, 2, 1f, 50, 50f, 40f, 30f, 1f, 0).attempted());
        assertFalse(SecurityRules.probeTrap(false, 0, 1f, 50, 50f, 40f, 30f, 1f, 0).attempted());
        // x = (0 + 0 * 50) * 1 * 1 = 0 <= 0: impossible (security.cpp:108 @ f4bec41).
        SecurityRules.Attempt r = SecurityRules.probeTrap(false, 2, 1f, 50, 0f, 0f, 0f, 1f, 0);
        assertTrue(r.impossible());
        assertEquals(1, r.usesAfter());
        assertEquals("#{sTrapImpossible}", r.message());
        assertEquals("Disarm Trap Fail", r.sound());
    }

    @Test
    void probeTrapRollAtOrUnderChanceDisarms() {
        // x = 66 (see probeTrapChanceTermIgnoresPointsAtVanillaMult); 66 succeeds, 67 fails.
        SecurityRules.Attempt ok = SecurityRules.probeTrap(false, 2, 1.5f, 100, 50f, 40f, 30f, 1f, 66);
        assertTrue(ok.success());
        assertEquals("#{sTrapSuccess}", ok.message());
        assertEquals("Disarm Trap", ok.sound());
        SecurityRules.Attempt fail = SecurityRules.probeTrap(false, 2, 1.5f, 100, 50f, 40f, 30f, 1f, 67);
        assertFalse(fail.success());
        assertEquals("#{sTrapFail}", fail.message());
    }
}

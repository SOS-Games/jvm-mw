package io.github.jvmmw.actor;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Chance modifiers and the detected threshold branches (pickpocket.cpp @ f4bec41). */
class PickpocketRulesTest {
    @Test
    void chanceModifierAddsThenAppliesFatigue() {
        // (0 + 0.2*50 + 0.1*40 + 30) * 1 = 44; add 10 first: (10 + 44) * 0.5 = 27.
        assertEquals(44f, PickpocketRules.getChanceModifier(50f, 40f, 30f, 1f), 0.001f);
        assertEquals(27f, PickpocketRules.getChanceModifier(50f, 40f, 30f, 0.5f, 10f), 0.001f);
    }

    @Test
    void detectedAtMaxBranchThreshold() {
        // x = 44 (thief 50/40/30), y = 44 (victim 50/40/20 + valueTerm 10): t = 88 - 44 = 44.
        // 30 / 5 = 6, t not < 6, t = min(75, 44) = 44: roll 44 safe, roll 45 detected.
        assertFalse(PickpocketRules.getDetected(50f, 40f, 30f, 1f, 50f, 40f, 20f, 1f, 10f, 44));
        assertTrue(PickpocketRules.getDetected(50f, 40f, 30f, 1f, 50f, 40f, 20f, 1f, 10f, 45));
    }

    @Test
    void detectedBelowMinBranchUsesSneakOverMinChance() {
        // x = 30 (thief sneak 30 only), y = 130 (victim 100/100/100): t = 60 - 130 = -70 < 30/5 = 6.
        // Threshold (int)(30/5) = 6: roll 6 safe, roll 7 detected.
        assertFalse(PickpocketRules.getDetected(0f, 0f, 30f, 1f, 100f, 100f, 100f, 1f, 0f, 6));
        assertTrue(PickpocketRules.getDetected(0f, 0f, 30f, 1f, 100f, 100f, 100f, 1f, 0f, 7));
    }

    @Test
    void detectedClampsAtMaxChance() {
        // x = 0.2*250 + 100 = 150, y = 0: t = 300, min(75, 300) = 75: roll 75 safe, 76 detected.
        assertFalse(PickpocketRules.getDetected(250f, 0f, 100f, 1f, 0f, 0f, 0f, 1f, 0f, 75));
        assertTrue(PickpocketRules.getDetected(250f, 0f, 100f, 1f, 0f, 0f, 0f, 1f, 0f, 76));
    }

    @Test
    void pickScalesDetectionByStackValue() {
        // stackValue = 100 * 2 = 200; valueTerm = 10 * 0.3 * 200 = 600.
        // y = 600 + 0.2*50 + 0.1*40 + 20 = 634; x = 44: t = 88 - 634 = -546 < 6: threshold 6.
        assertFalse(PickpocketRules.pick(100, 2, 50f, 40f, 30f, 1f, 50f, 40f, 20f, 1f, 6));
        assertTrue(PickpocketRules.pick(100, 2, 50f, 40f, 30f, 1f, 50f, 40f, 20f, 1f, 7));
    }

    @Test
    void finishRollsWithZeroValueTerm() {
        // y = 0.2*50 + 0.1*40 + 20 = 34; x = 44: t = 88 - 34 = 54: roll 54 safe, 55 detected.
        assertFalse(PickpocketRules.finish(50f, 40f, 30f, 1f, 50f, 40f, 20f, 1f, 54));
        assertTrue(PickpocketRules.finish(50f, 40f, 30f, 1f, 50f, 40f, 20f, 1f, 55));
    }
}

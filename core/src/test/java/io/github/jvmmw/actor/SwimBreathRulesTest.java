package io.github.jvmmw.actor;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * SwimBreathRules: actors.cpp:963-1024 breath/drowning and
 * character.cpp:2006-2007,2197-2203 plus movementsolver.cpp:161-165
 * vertical intent @ f4bec41. Vanilla GMSTs fHoldBreathTime 20
 * (defaultgmsts.cpp:1734) and fSuffocationDamage 3
 * (defaultgmsts.cpp:1817) unless a test passes live values.
 */
class SwimBreathRulesTest {

    // actors.cpp:995-998: submerged pool drains by duration, no damage while left.
    @Test
    void breathDrainsOnlyWhileHeadUnderwater() {
        SwimBreathRules.BreathTick tick = SwimBreathRules.tickBreath(20f, true, false, 5f);
        assertEquals(15f, tick.breathRemaining(), 1e-6f);
        assertEquals(0f, tick.drownDamage(), 1e-6f);
        assertTrue(tick.submerged());
        assertFalse(tick.drowning());
    }

    // actors.cpp:1022-1023: head out of water refills instantly, whatever the pool.
    @Test
    void breathRefillsAtSurface() {
        SwimBreathRules.BreathTick tick = SwimBreathRules.tickBreath(0.5f, false, false, 0.016f);
        assertEquals(20f, tick.breathRemaining(), 1e-6f);
        assertEquals(0f, tick.drownDamage(), 1e-6f);
        assertFalse(tick.submerged());
        assertFalse(tick.drowning());
    }

    // actors.cpp:974-975 + :995: the -1 sentinel starts full, then drains.
    @Test
    void sentinelStartsFullThenDrains() {
        SwimBreathRules.BreathTick tick = SwimBreathRules.tickBreath(-1f, true, false, 5f);
        assertEquals(15f, tick.breathRemaining(), 1e-6f);
        assertEquals(0f, tick.drownDamage(), 1e-6f);
    }

    // actors.cpp:996-1009: clamped zero pays fSuffocationDamage * duration.
    @Test
    void drownDamageStartsAfterBreathEmptiesAtUpstreamRate() {
        SwimBreathRules.BreathTick stillHolding = SwimBreathRules.tickBreath(2f, true, false, 1f);
        assertEquals(1f, stillHolding.breathRemaining(), 1e-6f);
        assertEquals(0f, stillHolding.drownDamage(), 1e-6f);
        assertFalse(stillHolding.drowning());

        SwimBreathRules.BreathTick empty = SwimBreathRules.tickBreath(1f, true, false, 1f);
        assertEquals(0f, empty.breathRemaining(), 1e-6f);
        assertTrue(empty.drowning());
        assertEquals(3f, empty.drownDamage(), 1e-6f);

        SwimBreathRules.BreathTick staysEmpty = SwimBreathRules.tickBreath(0f, true, false, 0.5f);
        assertEquals(0f, staysEmpty.breathRemaining(), 1e-6f);
        assertEquals(1.5f, staysEmpty.drownDamage(), 1e-6f);
    }

    // Live GMSTs ride the same rule (actors.cpp:969-973,1006-1007 static reads).
    @Test
    void liveGmstsDrivePoolAndRate() {
        SwimBreathRules.BreathTick drained = SwimBreathRules.tickBreath(10f, true, false, 4f, 10f, 5f);
        assertEquals(6f, drained.breathRemaining(), 1e-6f);
        assertEquals(0f, drained.drownDamage(), 1e-6f);

        SwimBreathRules.BreathTick drowning = SwimBreathRules.tickBreath(0f, true, false, 2f, 10f, 5f);
        assertEquals(10f, drowning.drownDamage(), 1e-6f);

        SwimBreathRules.BreathTick refilled = SwimBreathRules.tickBreath(3f, false, false, 1f, 10f, 5f);
        assertEquals(10f, refilled.breathRemaining(), 1e-6f);
    }

    // actors.cpp:987-988,1022-1023: Water Breathing takes the refill branch and never drowns.
    @Test
    void waterBreathingExemptsPoolAndDamage() {
        SwimBreathRules.BreathTick tick = SwimBreathRules.tickBreath(0f, true, true, 10f);
        assertEquals(20f, tick.breathRemaining(), 1e-6f);
        assertEquals(0f, tick.drownDamage(), 1e-6f);
        assertFalse(tick.submerged());
        assertFalse(tick.drowning());
    }

    // No damage while above water, even from an empty pool (actors.cpp:1022-1023).
    @Test
    void noDamageWhileAboveWater() {
        SwimBreathRules.BreathTick tick = SwimBreathRules.tickBreath(0f, false, false, 10f);
        assertEquals(0f, tick.drownDamage(), 1e-6f);
        assertFalse(tick.drowning());
    }

    // movementsolver.cpp:161-165 via SwimRules.pitchVertical: pitch up rises, down sinks.
    @Test
    void verticalIntentSignsWhileSubmerged() {
        assertEquals(100f, SwimBreathRules.verticalIntent(true, 100f, (float) (Math.PI / 2)), 1e-3f);
        assertEquals(-100f, SwimBreathRules.verticalIntent(true, 100f, (float) (-Math.PI / 2)), 1e-3f);
        assertEquals(0f, SwimBreathRules.verticalIntent(true, 100f, 0f), 1e-6f);
        // Idle submerged: no forward speed, no vertical drift (inert float-up is separate).
        assertEquals(0f, SwimBreathRules.verticalIntent(true, 0f, (float) (Math.PI / 2)), 1e-6f);
        // Out of water pitch carries no swim term; jump/sneak add none either
        // (character.cpp:2197-2202,2006-2007).
        assertEquals(0f, SwimBreathRules.verticalIntent(false, 100f, (float) (Math.PI / 2)), 1e-6f);
    }
}

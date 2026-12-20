package io.github.jvmmw.actor;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** RestRules: sleep rates, one-hour restore, hours to heal, interrupt roll, can-rest flags. */
class RestRulesTest {

    // actors.cpp:106-119 @ f4bec41: health 0.1*Endurance, magicka fRestMagicMult*Intelligence.
    @Test
    void restorationPerHourRates() {
        float[] rates = RestRules.restorationPerHour(40f, 50f, 1.5f);
        assertEquals(4f, rates[0], 0.0001f);
        assertEquals(75f, rates[1], 0.0001f);
    }

    // actors.cpp:843-911 @ f4bec41 (sleep branch): one hour of health and magicka.
    @Test
    void restoreOneHourSleepRestoresHealthAndMagicka() {
        ActorVitals vitals = ActorVitals.person();
        vitals.health = 50f;
        vitals.magicka = 50f;
        vitals.fatigue = 50f;

        RestRules.restoreOneHour(vitals, 40f, 50f, 1f, 0f, 0f, 0f, 0f, true, 1.0);

        assertEquals(54f, vitals.health);
        assertEquals(100f, vitals.magicka);
        assertEquals(50f, vitals.fatigue);
    }

    @Test
    void restoreOneHourClampsPoolsAtMaxima() {
        ActorVitals vitals = ActorVitals.person();
        vitals.health = 99f;
        vitals.magicka = 99f;
        vitals.fatigue = 50f;

        RestRules.restoreOneHour(vitals, 40f, 50f, 1f, 0f, 0f, 0f, 0f, true, 1.0);

        assertEquals(100f, vitals.health);
        assertEquals(100f, vitals.magicka);
    }

    // actors.cpp:860-886 @ f4bec41: magicka only restores when restoreHours > 0.
    @Test
    void restoreOneHourStuntedGateBlocksMagicka() {
        ActorVitals vitals = ActorVitals.person();
        vitals.health = 50f;
        vitals.magicka = 40f;
        vitals.fatigue = 50f;

        RestRules.restoreOneHour(vitals, 40f, 50f, 1f, 0f, 0f, 0f, 0f, true, 0.0);
        assertEquals(54f, vitals.health);
        assertEquals(40f, vitals.magicka);

        RestRules.restoreOneHour(vitals, 40f, 50f, 1f, 0f, 0f, 0f, 0f, true, 0.5);
        assertEquals(65f, vitals.magicka);
    }

    // actors.cpp:846-847 @ f4bec41: dead actors restore nothing.
    @Test
    void restoreOneHourDeadIsNoOp() {
        ActorVitals vitals = ActorVitals.person();
        vitals.health = 0f;
        vitals.magicka = 40f;
        vitals.fatigue = 50f;

        RestRules.restoreOneHour(vitals, 40f, 50f, 1f, 0f, 1f, 1f, 1f, true, 1.0);

        assertEquals(0f, vitals.health);
        assertEquals(40f, vitals.magicka);
        assertEquals(50f, vitals.fatigue);
    }

    // actors.cpp:891-893 @ f4bec41: fatigue at/above base stops fatigue restore,
    // after the sleep branch has already run.
    @Test
    void restoreOneHourFatigueAtOrAboveBaseSkipsFatigue() {
        ActorVitals vitals = ActorVitals.person();
        vitals.bonusFatigue = 20f;
        vitals.fatigue = 160f;
        vitals.health = 50f;
        vitals.magicka = 50f;

        RestRules.restoreOneHour(vitals, 40f, 50f, 1f, 0f, 1f, 1f, 1f, true, 1.0);

        assertEquals(54f, vitals.health);
        assertEquals(160f, vitals.fatigue);
    }

    // actors.cpp:906-909 @ f4bec41: fatigue += 3600 * x, x chosen as 1/128 here.
    @Test
    void restoreOneHourFatigueFormulaAndAwakeWait() {
        ActorVitals vitals = ActorVitals.person();
        vitals.health = 50f;
        vitals.magicka = 50f;
        vitals.fatigue = 50f;

        RestRules.restoreOneHour(vitals, 32f, 40f, 1f, 0f, 0.0078125f, 0f, 0.03125f, false, 1.0);

        assertEquals(50f, vitals.health);
        assertEquals(50f, vitals.magicka);
        assertEquals(78.125f, vitals.fatigue);
    }

    // actors.cpp:902-904 @ f4bec41: normalized encumbrance clamps to 1 from above.
    @Test
    void restoreOneHourEncumbranceClampsToOne() {
        ActorVitals vitals = ActorVitals.person();
        vitals.fatigue = 50f;

        RestRules.restoreOneHour(vitals, 32f, 40f, 1f, 2f, 0.0078125f, 0.5f, 0.03125f, false, 1.0);

        assertEquals(78.125f, vitals.fatigue);
    }

    // actors.cpp:1997-2012 @ f4bec41: ceil(max(1, healthHours, magickaHours)).
    @Test
    void hoursToRestCeilAndMaxOne() {
        ActorVitals vitals = ActorVitals.person();
        assertEquals(1, RestRules.hoursToRest(vitals, 40f, 50f, 1f, false));

        vitals.health = 50f;
        assertEquals(13, RestRules.hoursToRest(vitals, 40f, 50f, 1f, false));

        vitals.health = 100f;
        vitals.magicka = 0f;
        assertEquals(2, RestRules.hoursToRest(vitals, 40f, 50f, 1f, false));

        vitals.health = 92f;
        vitals.magicka = 100f;
        assertEquals(2, RestRules.hoursToRest(vitals, 40f, 50f, 1f, false));
    }

    @Test
    void hoursToRestStuntedAndZeroRateFallbacks() {
        ActorVitals vitals = ActorVitals.person();
        vitals.magicka = 0f;
        assertEquals(1, RestRules.hoursToRest(vitals, 40f, 50f, 1f, true));

        vitals.health = 10f;
        vitals.magicka = 10f;
        assertEquals(1, RestRules.hoursToRest(vitals, 0f, 0f, 1f, false));
    }

    // waitdialog.cpp:213-225 @ f4bec41: roll < fSleepRandMod*hours wakes earlier.
    @Test
    void interruptAtRollAndTruncation() {
        assertEquals(-1, RestRules.interruptAtFor(10, 5, 0.5f, 0.3f, true));
        assertEquals(7, RestRules.interruptAtFor(10, 4, 0.5f, 0.3f, true));
        assertEquals(7, RestRules.interruptAtFor(10, 4, 0.5f, 0.35f, true));
    }

    @Test
    void interruptAtZeroGuardAndNoSleepList() {
        assertEquals(-1, RestRules.interruptAtFor(10, 0, 0.5f, 0.05f, true));
        assertEquals(-1, RestRules.interruptAtFor(10, 0, 0.5f, 0.3f, false));
    }

    // worldimp.cpp:2264-2293 + waitdialog.cpp:91-110 @ f4bec41.
    @Test
    void canRestMatrix() {
        RestRules.CanRest clear = RestRules.canRestFlags(false, false, false, false, false, false);
        assertTrue(clear.canRest());
        assertTrue(clear.sleeping());

        assertFalse(RestRules.canRestFlags(false, false, false, true, false, false).sleeping());
        assertFalse(RestRules.canRestFlags(false, false, false, false, true, false).sleeping());
        assertTrue(RestRules.canRestFlags(false, false, false, true, true, true).sleeping());

        assertFalse(RestRules.canRestFlags(true, false, false, false, false, false).canRest());
        assertFalse(RestRules.canRestFlags(false, true, false, false, false, false).canRest());
        assertTrue(RestRules.canRestFlags(false, true, false, false, false, true).canRest());
        assertFalse(RestRules.canRestFlags(false, false, true, false, false, false).canRest());
    }
}

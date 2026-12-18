package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EsmCreature;
import io.github.jvmmw.esm.EsmNpc;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ActorVitalsTest {
    @Test
    void personDefaultsStartFull() {
        ActorVitals vitals = ActorVitals.person();
        assertEquals(vitals.baseHealth, vitals.health);
        assertEquals(vitals.baseMagicka, vitals.magicka);
        assertEquals(vitals.baseFatigue, vitals.fatigue);
        assertTrue(vitals.baseHealth > 0 && vitals.baseMagicka > 0 && vitals.baseFatigue > 0);
        assertFalse(vitals.dead());
    }

    @Test
    void npcStatsBecomeBasesAndCurrent() {
        EsmNpc npc = new EsmNpc();
        npc.hasStats = true;
        npc.health = 123;
        npc.magicka = 45;
        npc.fatigue = 67;
        ActorVitals vitals = ActorVitals.fromNpc(npc);
        assertEquals(123f, vitals.health);
        assertEquals(123f, vitals.baseHealth);
        assertEquals(45f, vitals.magicka);
        assertEquals(67f, vitals.fatigue);
    }

    @Test
    void autocalculatedNpcUsesPersonDefaults() {
        EsmNpc npc = new EsmNpc();
        ActorVitals vitals = ActorVitals.fromNpc(npc);
        ActorVitals person = ActorVitals.person();
        assertEquals(person.baseHealth, vitals.baseHealth);
        assertEquals(person.baseMagicka, vitals.baseMagicka);
        assertEquals(person.baseFatigue, vitals.baseFatigue);
    }

    @Test
    void creatureStatsAndDefaults() {
        EsmCreature crea = new EsmCreature();
        crea.hasStats = true;
        crea.health = 321;
        crea.magicka = 22;
        crea.fatigue = 33;
        ActorVitals fromStats = ActorVitals.fromCreature(crea);
        assertEquals(321f, fromStats.health);
        assertEquals(22f, fromStats.magicka);
        assertEquals(33f, fromStats.fatigue);

        ActorVitals defaults = ActorVitals.fromCreature(new EsmCreature());
        assertEquals(defaults.baseHealth, defaults.health);
        assertTrue(defaults.baseHealth > 0);
    }

    @Test
    void damageReducesClampsAndIgnoresNonPositive() {
        ActorVitals vitals = ActorVitals.person();
        float start = vitals.health;
        vitals.damage(30f);
        assertEquals(start - 30f, vitals.health);
        vitals.damage(0f);
        assertEquals(start - 30f, vitals.health);
        vitals.damage(-5f);
        assertEquals(start - 30f, vitals.health);
        assertFalse(vitals.dead());
        vitals.damage(1_000_000f);
        assertEquals(0f, vitals.health);
        assertTrue(vitals.dead());
    }

    @Test
    void derivedBasesHealthIsHalfStrengthPlusEnduranceFloored() {
        ActorVitals vitals = ActorVitals.person();
        // Odd sum: floor(0.5 * (50 + 41)) = floor(45.5) = 45.
        vitals.applyDerivedBases(50f, 41f, 40f);
        assertEquals(45f, vitals.baseHealth);
    }

    @Test
    void derivedBasesMagickaIsPcMultTimesIntelligence() {
        ActorVitals vitals = ActorVitals.person();
        // Vanilla fPCbaseMagickaMult is 1.0, so magicka tracks Intelligence.
        vitals.applyDerivedBases(40f, 40f, 33f);
        assertEquals(33f, vitals.baseMagicka);
    }

    @Test
    void derivedBasesKeepFatigueBaseAndRestoreCurrents() {
        ActorVitals vitals = ActorVitals.fromNpc(npcWithStats(90, 10, 67));
        vitals.damage(80f);
        vitals.magicka = 2f;
        vitals.applyDerivedBases(60f, 40f, 50f);
        assertEquals(50f, vitals.baseHealth);
        assertEquals(50f, vitals.baseMagicka);
        // Fatigue base is not re-derived.
        assertEquals(67f, vitals.baseFatigue);
        // Currents restore to the new maxima (buildPlayer final loop).
        assertEquals(vitals.baseHealth, vitals.health);
        assertEquals(vitals.baseMagicka, vitals.magicka);
        assertEquals(vitals.baseFatigue, vitals.fatigue);
        assertFalse(vitals.dead());
    }

    @Test
    void derivedBasesZeroAttributesGiveZeroPools() {
        ActorVitals vitals = ActorVitals.person();
        vitals.applyDerivedBases(0f, 0f, 0f);
        assertEquals(0f, vitals.baseHealth);
        assertEquals(0f, vitals.baseMagicka);
        assertTrue(vitals.dead());
    }

    private static EsmNpc npcWithStats(int health, int magicka, int fatigue) {
        EsmNpc npc = new EsmNpc();
        npc.hasStats = true;
        npc.health = health;
        npc.magicka = magicka;
        npc.fatigue = fatigue;
        return npc;
    }

    @Test
    void restoreRefillsPools() {
        ActorVitals vitals = ActorVitals.person();
        vitals.health = 0f;
        vitals.magicka = 3f;
        assertTrue(vitals.dead());
        vitals.restore();
        assertEquals(vitals.baseHealth, vitals.health);
        assertEquals(vitals.baseMagicka, vitals.magicka);
        assertFalse(vitals.dead());
    }
}

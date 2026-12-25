package io.github.jvmmw.actor;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Hand-computed checks for the knockdown roll (npc.cpp:813-822,
 * creature.cpp:444-454 @ f4bec41) and the fatigue knockout predicate
 * (character.cpp:392 @ f4bec41). Vanilla GMSTs: fKnockDownMult 0.5,
 * iKnockDownOddsMult 50, iKnockDownOddsBase 50
 * (defaultgmsts.cpp:1745,1932-1933 @ f4bec41).
 */
class KnockdownRulesTest {

    @Test
    void vanillaGmstsAndTerms() {
        KnockdownRules.Gmsts v = KnockdownRules.Gmsts.VANILLA;
        assertEquals(0.5f, v.knockDownMult(), 0.0001f);
        assertEquals(50, v.knockDownOddsMult());
        assertEquals(50, v.knockDownOddsBase());
        // Agility 40: gate 40 * 0.5 = 20; threshold 40 * 50 * 0.01 + 50 = 70.
        assertEquals(20f, KnockdownRules.agilityTerm(v, 40f), 0.0001f);
        assertEquals(70f, KnockdownRules.knockdownTerm(v, 40f), 0.0001f);
        // Null GMSTs read as vanilla.
        assertEquals(20f, KnockdownRules.agilityTerm(null, 40f), 0.0001f);
        assertEquals(70f, KnockdownRules.knockdownTerm(null, 40f), 0.0001f);
    }

    @Test
    void damageRollGatesAreInclusive() {
        // Agility 40 needs damage >= 20 and roll >= 70 (npc.cpp:819).
        assertTrue(KnockdownRules.knockDownFromDamage(40f, 20f, true, 70));
        assertTrue(KnockdownRules.knockDownFromDamage(40f, 25f, true, 99));
        assertFalse(KnockdownRules.knockDownFromDamage(40f, 19.999f, true, 99));
        assertFalse(KnockdownRules.knockDownFromDamage(40f, 20f, true, 69));
        // Agility 0: gate 0 passes any real damage; threshold is the base 50.
        assertTrue(KnockdownRules.knockDownFromDamage(0f, 0.001f, true, 50));
        assertFalse(KnockdownRules.knockDownFromDamage(0f, 0.001f, true, 49));
    }

    @Test
    void highAgilityRollCanNeverPassVanilla() {
        // Agility 100: threshold 100 * 0.5 + 50 = 100, above the 0-99 roll.
        assertEquals(100f, KnockdownRules.knockdownTerm(null, 100f), 0.0001f);
        assertFalse(KnockdownRules.knockDownFromDamage(100f, 1000f, true, 99));
    }

    @Test
    void attackerAndDamageFloorGates() {
        // No attacker: the whole check is skipped (npc.cpp:800).
        assertFalse(KnockdownRules.knockDownFromDamage(40f, 20f, false, 99));
        // Damage entries under 0.001 never set hasHealthDamage (npc.cpp:774).
        assertFalse(KnockdownRules.knockDownFromDamage(0f, 0.0009f, true, 99));
        assertFalse(KnockdownRules.knockDownFromDamage(40f, 0f, true, 99));
        assertFalse(KnockdownRules.knockDownFromDamage(40f, Float.NaN, true, 99));
    }

    @Test
    void customGmsts() {
        // fKnockDownMult 1.0 (gate = agility), odds mult/base 0 (threshold 0).
        KnockdownRules.Gmsts g = new KnockdownRules.Gmsts(1.0f, 0, 0);
        assertEquals(40f, KnockdownRules.agilityTerm(g, 40f), 0.0001f);
        assertEquals(0f, KnockdownRules.knockdownTerm(g, 40f), 0.0001f);
        assertTrue(KnockdownRules.knockDownFromDamage(g, 40f, 40f, true, 0));
        assertFalse(KnockdownRules.knockDownFromDamage(g, 40f, 39.9f, true, 0));
    }

    @Test
    void knockedOutFatiguePredicate() {
        // Upstream: current < 0 || base == 0 (character.cpp:392); Java
        // pools clamp at 0, so 0 current is the reachable trigger.
        assertTrue(KnockdownRules.isKnockedOut(-5f, 150f));
        assertTrue(KnockdownRules.isKnockedOut(0f, 150f));
        assertTrue(KnockdownRules.isKnockedOut(10f, 0f));
        assertTrue(KnockdownRules.isKnockedOut(0f, 0f));
        assertFalse(KnockdownRules.isKnockedOut(0.5f, 150f));
        assertFalse(KnockdownRules.isKnockedOut(150f, 150f));
    }

    @Test
    void durationIsTheActorStatsStandIn() {
        // Upstream is animation-driven (character.cpp:412-424); the
        // Java timer stand-in is ActorStats.KNOCKDOWN_SECONDS.
        assertEquals(ActorStats.KNOCKDOWN_SECONDS, KnockdownRules.knockdownDurationSeconds(), 0.0001f);
        assertEquals(2.5f, KnockdownRules.knockdownDurationSeconds(), 0.0001f);
    }
}

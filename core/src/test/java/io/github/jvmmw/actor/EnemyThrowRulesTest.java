package io.github.jvmmw.actor;

import io.github.jvmmw.esm.CombatRules;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Enemy thrown-weapon band and fallback decisions (EnemyThrowRules). */
class EnemyThrowRulesTest {
    private static final int THROWN = 11;

    // aicombataction.cpp:397-405 @ f4bec41: non-melee band is
    // fProjectileMaxSpeed; thrown has no ammo-slot item, so no
    // ammunition speed term applies.
    @Test
    void thrownBandIsProjectileMaxSpeed() {
        assertEquals((float) CombatRules.PROJECTILE_MAX_SPEED,
            EnemyThrowRules.thrownMaxAttackDistance(), 0.0001f);
    }

    // aicombat.cpp:256 @ f4bec41: ready when distToTarget <= rangeAttack.
    @Test
    void bandTopEdgeThrowsAndBeyondChases() {
        float band = EnemyThrowRules.thrownMaxAttackDistance();
        EnemyThrowRules.Decision atEdge = EnemyThrowRules.decide(
            THROWN, 3, band, 0f, band, true, false);
        assertEquals(EnemyThrowRules.Action.THROW, atEdge.action);
        assertEquals(1, atEdge.consume);
        assertEquals(2, atEdge.remaining);

        EnemyThrowRules.Decision beyond = EnemyThrowRules.decide(
            THROWN, 3, band + 0.1f, 0f, band, true, false);
        assertEquals(EnemyThrowRules.Action.CHASE, beyond.action);
        assertEquals(0, beyond.consume);
        assertEquals(3, beyond.remaining);

        EnemyThrowRules.Decision heightBeyond = EnemyThrowRules.decide(
            THROWN, 3, 100f, band + 1f, band, true, false);
        assertEquals(EnemyThrowRules.Action.CHASE, heightBeyond.action);
    }

    @Test
    void noThrowableFallsBackToMeleeInReachAndChaseAtRange() {
        EnemyThrowRules.Decision inReach = EnemyThrowRules.decide(
            THROWN, 0, 10f, 0f, 3000f, true, true);
        assertEquals(EnemyThrowRules.Action.MELEE, inReach.action);
        assertEquals(0, inReach.consume);
        assertEquals(0, inReach.remaining);

        EnemyThrowRules.Decision atRange = EnemyThrowRules.decide(
            THROWN, 0, 500f, 0f, 3000f, true, false);
        assertEquals(EnemyThrowRules.Action.CHASE, atRange.action);

        // A negative count reads as spent: never a throw, never negative.
        EnemyThrowRules.Decision negative = EnemyThrowRules.decide(
            THROWN, -2, 500f, 0f, 3000f, true, false);
        assertEquals(EnemyThrowRules.Action.CHASE, negative.action);
        assertEquals(0, negative.consume);
        assertEquals(0, negative.remaining);
    }

    // weaponanimation.cpp:143 @ f4bec41: one unit leaves per throw;
    // the last unit throws, then the stack reads spent.
    @Test
    void consumptionAccountingDrainsStackToZero() {
        assertEquals(4, EnemyThrowRules.remainingAfterThrow(5));
        assertEquals(0, EnemyThrowRules.remainingAfterThrow(1));
        assertEquals(0, EnemyThrowRules.remainingAfterThrow(0));
        assertEquals(0, EnemyThrowRules.remainingAfterThrow(-3));

        int count = 2;
        for (int expectedRemaining = 1; expectedRemaining >= 0; expectedRemaining--) {
            EnemyThrowRules.Decision d = EnemyThrowRules.decide(
                THROWN, count, 400f, 0f, 3000f, true, false);
            assertEquals(EnemyThrowRules.Action.THROW, d.action);
            assertEquals(1, d.consume);
            assertEquals(expectedRemaining, d.remaining);
            count = d.remaining;
        }
        EnemyThrowRules.Decision spent = EnemyThrowRules.decide(
            THROWN, count, 400f, 0f, 3000f, true, false);
        assertEquals(EnemyThrowRules.Action.CHASE, spent.action);
        assertEquals(0, spent.consume);
    }

    @Test
    void nonThrownWeaponsNeverThrowHere() {
        int[] types = {0, 9, 10, 12, 13};
        for (int type : types) {
            EnemyThrowRules.Decision d = EnemyThrowRules.decide(
                type, 5, 400f, 0f, 3000f, true, false);
            assertEquals(EnemyThrowRules.Action.CHASE, d.action, "type " + type);
            assertEquals(0, d.consume, "type " + type);
            assertEquals(5, d.remaining, "type " + type);
        }
    }

    @Test
    void meleeReachAndBlockedLosFallBack() {
        EnemyThrowRules.Decision melee = EnemyThrowRules.decide(
            THROWN, 4, 20f, 0f, 3000f, true, true);
        assertEquals(EnemyThrowRules.Action.MELEE, melee.action);
        assertEquals(0, melee.consume);
        assertEquals(4, melee.remaining);

        EnemyThrowRules.Decision blocked = EnemyThrowRules.decide(
            THROWN, 4, 400f, 0f, 3000f, false, false);
        assertEquals(EnemyThrowRules.Action.CHASE, blocked.action);
        assertEquals(4, blocked.remaining);
    }

    @Test
    void degenerateBandsNeverThrow() {
        assertEquals(EnemyThrowRules.Action.CHASE,
            EnemyThrowRules.decide(THROWN, 2, Float.NaN, 0f, 3000f, true, false).action);
        assertEquals(EnemyThrowRules.Action.CHASE,
            EnemyThrowRules.decide(THROWN, 2, 100f, Float.NaN, 3000f, true, false).action);
        assertEquals(EnemyThrowRules.Action.CHASE,
            EnemyThrowRules.decide(THROWN, 2, 100f, 0f, 0f, true, false).action);
        assertEquals(EnemyThrowRules.Action.CHASE,
            EnemyThrowRules.decide(THROWN, 2, 100f, 0f, Float.NaN, true, false).action);
    }
}

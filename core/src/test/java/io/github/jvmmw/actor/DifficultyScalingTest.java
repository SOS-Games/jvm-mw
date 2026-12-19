package io.github.jvmmw.actor;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** All four difficulty branches plus the untouched cases (difficultyscaling.cpp @ f4bec41). */
class DifficultyScalingTest {
    @Test
    void difficultyTermIsHundredthOfSetting() {
        assertEquals(1f, DifficultyScaling.difficultyTerm(100), 0.001f);
        assertEquals(-2.5f, DifficultyScaling.difficultyTerm(-250), 0.001f);
        assertEquals(0f, DifficultyScaling.difficultyTerm(0), 0.001f);
    }

    @Test
    void positiveDifficultyScalesVictimPlayerUpAndAttackerPlayerDown() {
        // Term = 1. Victim is player: x = 5 * 1 = 5, damage 10 * 6 = 60.
        assertEquals(60f, DifficultyScaling.scaleDamage(10f, false, true, 100), 0.001f);
        // Attacker is player: x = -1 / 5 = -0.2, damage 10 * 0.8 = 8.
        assertEquals(8f, DifficultyScaling.scaleDamage(10f, true, false, 100), 0.001f);
        // Term = 0.5, victim is player: x = 2.5, damage 10 * 3.5 = 35.
        assertEquals(35f, DifficultyScaling.scaleDamage(10f, false, true, 50), 0.001f);
    }

    @Test
    void negativeDifficultyScalesVictimPlayerDownAndAttackerPlayerUp() {
        // Term = -1. Victim is player: x = -1 / 5 = -0.2, damage 10 * 0.8 = 8.
        assertEquals(8f, DifficultyScaling.scaleDamage(10f, false, true, -100), 0.001f);
        // Attacker is player: x = 5 * 1 = 5, damage 10 * 6 = 60.
        assertEquals(60f, DifficultyScaling.scaleDamage(10f, true, false, -100), 0.001f);
    }

    @Test
    void zeroDifficultyAndNeitherPlayerLeaveDamageAlone() {
        // Term = 0 is not > 0: victim x = 0/5 = 0, attacker x = 5 * -0 = 0.
        assertEquals(10f, DifficultyScaling.scaleDamage(10f, false, true, 0), 0.001f);
        assertEquals(10f, DifficultyScaling.scaleDamage(10f, true, false, 0), 0.001f);
        // Neither side is the player: x stays 0 at any difficulty.
        assertEquals(10f, DifficultyScaling.scaleDamage(10f, false, false, 100), 0.001f);
        assertEquals(10f, DifficultyScaling.scaleDamage(10f, false, false, -100), 0.001f);
    }

    @Test
    void victimIsPlayerBranchWinsWhenBothArePlayer() {
        // else-if (difficultyscaling.cpp:28 @ f4bec41): same 60 as victim-only at difficulty 100.
        assertEquals(60f, DifficultyScaling.scaleDamage(10f, true, true, 100), 0.001f);
    }
}

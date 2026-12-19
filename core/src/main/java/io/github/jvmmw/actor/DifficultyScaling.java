package io.github.jvmmw.actor;

/**
 * Difficulty damage scaling. Pure value-in/value-out port of the
 * free function in OpenMW difficultyscaling.cpp @ f4bec41: caller
 * says whether attacker/victim is the player (OpenMW compares each
 * against its player singleton) and hands in the difficulty setting
 * (Settings::game().mDifficulty, sanitizer-clamped to -500..500 in
 * OpenMW components/settings/categories/game.hpp:27 @ f4bec41).
 */
public final class DifficultyScaling {
    /** GMST fDifficultyMult (Morrowind.esm FLTV, difficultyscaling.cpp:15-16 @ f4bec41). */
    public static final float DIFFICULTY_MULT = 5f;

    private DifficultyScaling() {
    }

    // OpenMW difficultyscaling.cpp:18 @ f4bec41.
    public static float difficultyTerm(int difficulty) {
        return 0.01f * difficulty;
    }

    /**
     * Scales damage dealt to the victim. OpenMW
     * difficultyscaling.cpp:11-38 @ f4bec41 (scaleDamage), branch
     * order literal: victim-is-player first, attacker-is-player as
     * else-if, positive difficulty term one way and non-positive the
     * other, then damage *= 1 + x. Argument order matches OpenMW
     * (damage, attacker, victim); neither side being the player
     * leaves x at 0.
     */
    // OpenMW difficultyscaling.cpp:11-38 @ f4bec41.
    public static float scaleDamage(float damage, boolean attackerIsPlayer, boolean victimIsPlayer, int difficulty) {
        float difficultyTerm = difficultyTerm(difficulty);

        float x = 0;
        if (victimIsPlayer) {
            if (difficultyTerm > 0) {
                x = DIFFICULTY_MULT * difficultyTerm;
            } else {
                x = difficultyTerm / DIFFICULTY_MULT;
            }
        } else if (attackerIsPlayer) {
            if (difficultyTerm > 0) {
                x = -difficultyTerm / DIFFICULTY_MULT;
            } else {
                x = DIFFICULTY_MULT * (-difficultyTerm);
            }
        }

        damage *= 1 + x;
        return damage;
    }
}

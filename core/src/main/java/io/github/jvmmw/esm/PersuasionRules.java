package io.github.jvmmw.esm;

/**
 * Persuasion disposition rolls: Admire, Intimidate, Taunt and the
 * three bribes. Pure value-in/value-out port of OpenMW
 * mechanicsmanagerimp.cpp:57-86 (getPersuasionRatings) and :608-755
 * (getPersuasionDispositionChange) @ f4bec41. The die roll arrives
 * as a parameter (OpenMW rolls 0..99 from the world PRNG at :650)
 * and the Intimidate/Taunt AI-setting side effects (:671-681,
 * :716-721) come back as data in {@link Result} for the caller to
 * apply, because Java has no per-actor mutable AI-settings surface.
 *
 * <p>GMST values below are the vanilla Morrowind.esm values,
 * confirmed by walking the shipped GMST records (FLTV/INTV):
 * fPersonalityMod 5, fLuckMod 10, fReputationMod 1, fLevelMod 5,
 * fBribe10Mod 35, fBribe100Mod 75, fBribe1000Mod 150,
 * iPerMinChance 5, iPerMinChange 10, fPerDieRollMult 0.3,
 * fPerTempMult 1. Under GMST mods these diverge; a later GMST
 * store can swap the values behind these constants (batch risk R3).
 */
public final class PersuasionRules {
    /** GMST fPersonalityMod (mechanicsmanagerimp.cpp:64 @ f4bec41). */
    public static final float PERSONALITY_MOD = 5f;
    /** GMST fLuckMod (mechanicsmanagerimp.cpp:66 @ f4bec41). */
    public static final float LUCK_MOD = 10f;
    /** GMST fReputationMod (mechanicsmanagerimp.cpp:67 @ f4bec41). */
    public static final float REPUTATION_MOD = 1f;
    /** GMST fLevelMod (mechanicsmanagerimp.cpp:69 @ f4bec41). */
    public static final float LEVEL_MOD = 5f;
    /** GMST fBribe10Mod (mechanicsmanagerimp.cpp:633 @ f4bec41). */
    public static final float BRIBE_10_MOD = 35f;
    /** GMST fBribe100Mod (mechanicsmanagerimp.cpp:635 @ f4bec41). */
    public static final float BRIBE_100_MOD = 75f;
    /** GMST fBribe1000Mod (mechanicsmanagerimp.cpp:637 @ f4bec41). */
    public static final float BRIBE_1000_MOD = 150f;
    /** GMST iPerMinChance, read as float (mechanicsmanagerimp.cpp:641 @ f4bec41). */
    public static final float PER_MIN_CHANCE = 5f;
    /** GMST iPerMinChange, read as float (mechanicsmanagerimp.cpp:642 @ f4bec41). */
    public static final float PER_MIN_CHANGE = 10f;
    /** GMST fPerDieRollMult (mechanicsmanagerimp.cpp:643 @ f4bec41). */
    public static final float PER_DIE_ROLL_MULT = 0.3f;
    /** GMST fPerTempMult (mechanicsmanagerimp.cpp:644 @ f4bec41). */
    public static final float PER_TEMP_MULT = 1f;

    /** OpenMW MechanicsManager::PersuasionType (mechanicsmanager.hpp:155-163 @ f4bec41). */
    public enum Type {
        ADMIRE, INTIMIDATE, TAUNT, BRIBE_10, BRIBE_100, BRIBE_1000
    }

    /** getPersuasionRatings output triple. */
    public record Ratings(float rating1, float rating2, float rating3) {
    }

    /**
     * getPersuasionDispositionChange output. {@code fleeSetting} and
     * {@code fightSetting} are the NPC AI settings after the
     * Intimidate/Taunt-success side effects (mechanicsmanagerimp.cpp
     * :678-680, :719-721), or the supplied bases unchanged when no
     * side effect applies.
     */
    public record Result(boolean success, int tempChange, int permChange,
                         int fleeSetting, int fightSetting) {
    }

    private PersuasionRules() {
    }

    // OpenMW mechanicsmanagerimp.cpp:57-86 @ f4bec41.
    public static Ratings getPersuasionRatings(float personality, float luck, int reputation,
                                               float fatigueTerm, int level,
                                               float speechcraft, float mercantile,
                                               boolean player) {
        float persTerm = personality / PERSONALITY_MOD;
        float luckTerm = luck / LUCK_MOD;
        float repTerm = reputation * REPUTATION_MOD;
        float levelTerm = level * LEVEL_MOD;

        float rating1 = (repTerm + luckTerm + persTerm + speechcraft) * fatigueTerm;
        float rating2;
        float rating3;
        if (player) {
            rating2 = rating1 + levelTerm;
            rating3 = (mercantile + luckTerm + persTerm) * fatigueTerm;
        } else {
            rating2 = (levelTerm + repTerm + luckTerm + persTerm + speechcraft) * fatigueTerm;
            rating3 = (mercantile + repTerm + luckTerm + persTerm) * fatigueTerm;
        }
        return new Ratings(rating1, rating2, rating3);
    }

    /**
     * OpenMW mechanicsmanagerimp.cpp:608-755 @ f4bec41. Branch order,
     * float arithmetic and the Intimidate marginal-win deviation
     * (:688-692) are literal. {@code roll} is the 0..99 die result.
     */
    public static Result getPersuasionDispositionChange(
            Type type,
            float npcPersonality, float npcLuck, int npcReputation, float npcFatigueTerm,
            int npcLevel, float npcSpeechcraft, float npcMercantile, int npcFlee, int npcFight,
            float playerPersonality, float playerLuck, int playerReputation, float playerFatigueTerm,
            int playerLevel, float playerSpeechcraft, float playerMercantile,
            int currentDisposition, int roll) {
        Ratings npcRatings = getPersuasionRatings(npcPersonality, npcLuck, npcReputation,
            npcFatigueTerm, npcLevel, npcSpeechcraft, npcMercantile, false);
        Ratings playerRatings = getPersuasionRatings(playerPersonality, playerLuck, playerReputation,
            playerFatigueTerm, playerLevel, playerSpeechcraft, playerMercantile, true);

        float d = 1 - 0.02f * Math.abs(currentDisposition - 50);
        float target1 = d * (playerRatings.rating1() - npcRatings.rating1() + 50);
        float target2 = d * (playerRatings.rating2() - npcRatings.rating2() + 50);

        float bribeMod;
        if (type == Type.BRIBE_10) {
            bribeMod = BRIBE_10_MOD;
        } else if (type == Type.BRIBE_100) {
            bribeMod = BRIBE_100_MOD;
        } else {
            bribeMod = BRIBE_1000_MOD;
        }

        float target3 = d * (playerRatings.rating3() - npcRatings.rating3() + 50) + bribeMod;

        float x = 0;
        float y = 0;
        boolean success;
        int fleeSetting = npcFlee;
        int fightSetting = npcFight;

        if (type == Type.ADMIRE) {
            target1 = Math.max(PER_MIN_CHANCE, target1);
            success = roll <= target1;
            float c = (float) Math.floor(PER_DIE_ROLL_MULT * (target1 - roll));
            x = success ? Math.max(PER_MIN_CHANGE, c) : c;
        } else if (type == Type.INTIMIDATE) {
            target2 = Math.max(PER_MIN_CHANCE, target2);
            success = roll <= target2;

            float r;
            if (roll != target2) {
                r = (float) Math.floor(target2 - roll);
            } else {
                r = 1;
            }

            if (roll <= target2) {
                float s = (float) Math.floor(r * PER_DIE_ROLL_MULT * PER_TEMP_MULT);
                fleeSetting = clampSetting(npcFlee + (int) Math.max(PER_MIN_CHANGE, s));
                fightSetting = clampSetting(npcFight + (int) Math.min(-PER_MIN_CHANGE, -s));
            }

            float c = -Math.abs((float) Math.floor(r * PER_DIE_ROLL_MULT));
            if (success) {
                if (Math.abs(c) < PER_MIN_CHANGE) {
                    x = PER_MIN_CHANGE;
                    y = x;
                } else {
                    x = -(float) Math.floor(c * PER_TEMP_MULT);
                    y = c;
                }
            } else {
                x = (float) Math.floor(c * PER_TEMP_MULT);
                y = c;
            }
        } else if (type == Type.TAUNT) {
            target1 = Math.max(PER_MIN_CHANCE, target1);
            success = roll <= target1;

            float c = Math.abs((float) Math.floor(target1 - roll));

            if (success) {
                float s = c * PER_DIE_ROLL_MULT * PER_TEMP_MULT;
                fleeSetting = clampSetting(npcFlee + Math.min(-(int) PER_MIN_CHANGE, (int) (-s)));
                fightSetting = clampSetting(npcFight + Math.max((int) PER_MIN_CHANGE, (int) s));
            }
            x = (float) Math.floor(-c * PER_DIE_ROLL_MULT);

            if (success && Math.abs(x) < PER_MIN_CHANGE) {
                x = -PER_MIN_CHANGE;
            }
        } else {
            target3 = Math.max(PER_MIN_CHANCE, target3);
            success = roll <= target3;
            float c = (float) Math.floor((target3 - roll) * PER_DIE_ROLL_MULT);
            x = success ? Math.max(PER_MIN_CHANGE, c) : c;
        }

        int tempChange;
        int permChange;
        if (type == Type.INTIMIDATE) {
            tempChange = (int) x;
            if (currentDisposition + tempChange > 100) {
                tempChange = 100 - currentDisposition;
            } else if (currentDisposition + tempChange < 0) {
                tempChange = -currentDisposition;
            }
            permChange = success ? -(int) (tempChange / PER_TEMP_MULT) : (int) y;
        } else {
            tempChange = (int) (x * PER_TEMP_MULT);
            if (currentDisposition + tempChange > 100) {
                tempChange = 100 - currentDisposition;
            } else if (currentDisposition + tempChange < 0) {
                tempChange = -currentDisposition;
            }
            permChange = (int) (tempChange / PER_TEMP_MULT);
        }
        return new Result(success, tempChange, permChange, fleeSetting, fightSetting);
    }

    // std::clamp(value, 0, 100) at mechanicsmanagerimp.cpp:678-680 @ f4bec41.
    private static int clampSetting(int value) {
        return Math.max(0, Math.min(100, value));
    }
}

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
 * fPerTempMult 1. The live rolls read these through
 * {@link Gmsts} (supplied by the integrator from the GMST store);
 * {@link Gmsts#VANILLA} keeps the shipped values for callers and
 * tests that pass no settings.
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

    /**
     * The eleven GMST values the rolls read
     * (mechanicsmanagerimp.cpp:63-69, :632-644 @ f4bec41), supplied
     * live by the integrator. {@link #VANILLA} carries the shipped
     * Morrowind.esm values above and backs the legacy signatures.
     */
    public record Gmsts(float personalityMod, float luckMod, float reputationMod, float levelMod,
                        float bribe10Mod, float bribe100Mod, float bribe1000Mod,
                        float perMinChance, float perMinChange, float perDieRollMult, float perTempMult) {
        public static final Gmsts VANILLA = new Gmsts(PERSONALITY_MOD, LUCK_MOD, REPUTATION_MOD, LEVEL_MOD,
            BRIBE_10_MOD, BRIBE_100_MOD, BRIBE_1000_MOD, PER_MIN_CHANCE, PER_MIN_CHANGE,
            PER_DIE_ROLL_MULT, PER_TEMP_MULT);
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
        return getPersuasionRatings(Gmsts.VANILLA, personality, luck, reputation,
            fatigueTerm, level, speechcraft, mercantile, player);
    }

    // OpenMW mechanicsmanagerimp.cpp:57-86 @ f4bec41.
    public static Ratings getPersuasionRatings(Gmsts gmsts, float personality, float luck, int reputation,
                                               float fatigueTerm, int level,
                                               float speechcraft, float mercantile,
                                               boolean player) {
        float persTerm = personality / gmsts.personalityMod();
        float luckTerm = luck / gmsts.luckMod();
        float repTerm = reputation * gmsts.reputationMod();
        float levelTerm = level * gmsts.levelMod();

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
        return getPersuasionDispositionChange(Gmsts.VANILLA, type,
            npcPersonality, npcLuck, npcReputation, npcFatigueTerm,
            npcLevel, npcSpeechcraft, npcMercantile, npcFlee, npcFight,
            playerPersonality, playerLuck, playerReputation, playerFatigueTerm,
            playerLevel, playerSpeechcraft, playerMercantile,
            currentDisposition, roll);
    }

    public static Result getPersuasionDispositionChange(
            Gmsts gmsts,
            Type type,
            float npcPersonality, float npcLuck, int npcReputation, float npcFatigueTerm,
            int npcLevel, float npcSpeechcraft, float npcMercantile, int npcFlee, int npcFight,
            float playerPersonality, float playerLuck, int playerReputation, float playerFatigueTerm,
            int playerLevel, float playerSpeechcraft, float playerMercantile,
            int currentDisposition, int roll) {
        Ratings npcRatings = getPersuasionRatings(gmsts, npcPersonality, npcLuck, npcReputation,
            npcFatigueTerm, npcLevel, npcSpeechcraft, npcMercantile, false);
        Ratings playerRatings = getPersuasionRatings(gmsts, playerPersonality, playerLuck, playerReputation,
            playerFatigueTerm, playerLevel, playerSpeechcraft, playerMercantile, true);

        float d = 1 - 0.02f * Math.abs(currentDisposition - 50);
        float target1 = d * (playerRatings.rating1() - npcRatings.rating1() + 50);
        float target2 = d * (playerRatings.rating2() - npcRatings.rating2() + 50);

        float bribeMod;
        if (type == Type.BRIBE_10) {
            bribeMod = gmsts.bribe10Mod();
        } else if (type == Type.BRIBE_100) {
            bribeMod = gmsts.bribe100Mod();
        } else {
            bribeMod = gmsts.bribe1000Mod();
        }

        float target3 = d * (playerRatings.rating3() - npcRatings.rating3() + 50) + bribeMod;

        float x = 0;
        float y = 0;
        boolean success;
        int fleeSetting = npcFlee;
        int fightSetting = npcFight;

        if (type == Type.ADMIRE) {
            target1 = Math.max(gmsts.perMinChance(), target1);
            success = roll <= target1;
            float c = (float) Math.floor(gmsts.perDieRollMult() * (target1 - roll));
            x = success ? Math.max(gmsts.perMinChange(), c) : c;
        } else if (type == Type.INTIMIDATE) {
            target2 = Math.max(gmsts.perMinChance(), target2);
            success = roll <= target2;

            float r;
            if (roll != target2) {
                r = (float) Math.floor(target2 - roll);
            } else {
                r = 1;
            }

            if (roll <= target2) {
                float s = (float) Math.floor(r * gmsts.perDieRollMult() * gmsts.perTempMult());
                fleeSetting = clampSetting(npcFlee + (int) Math.max(gmsts.perMinChange(), s));
                fightSetting = clampSetting(npcFight + (int) Math.min(-gmsts.perMinChange(), -s));
            }

            float c = -Math.abs((float) Math.floor(r * gmsts.perDieRollMult()));
            if (success) {
                if (Math.abs(c) < gmsts.perMinChange()) {
                    x = gmsts.perMinChange();
                    y = x;
                } else {
                    x = -(float) Math.floor(c * gmsts.perTempMult());
                    y = c;
                }
            } else {
                x = (float) Math.floor(c * gmsts.perTempMult());
                y = c;
            }
        } else if (type == Type.TAUNT) {
            target1 = Math.max(gmsts.perMinChance(), target1);
            success = roll <= target1;

            float c = Math.abs((float) Math.floor(target1 - roll));

            if (success) {
                float s = c * gmsts.perDieRollMult() * gmsts.perTempMult();
                fleeSetting = clampSetting(npcFlee + Math.min(-(int) gmsts.perMinChange(), (int) (-s)));
                fightSetting = clampSetting(npcFight + Math.max((int) gmsts.perMinChange(), (int) s));
            }
            x = (float) Math.floor(-c * gmsts.perDieRollMult());

            if (success && Math.abs(x) < gmsts.perMinChange()) {
                x = -gmsts.perMinChange();
            }
        } else {
            target3 = Math.max(gmsts.perMinChance(), target3);
            success = roll <= target3;
            float c = (float) Math.floor((target3 - roll) * gmsts.perDieRollMult());
            x = success ? Math.max(gmsts.perMinChange(), c) : c;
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
            permChange = success ? -(int) (tempChange / gmsts.perTempMult()) : (int) y;
        } else {
            tempChange = (int) (x * gmsts.perTempMult());
            if (currentDisposition + tempChange > 100) {
                tempChange = 100 - currentDisposition;
            } else if (currentDisposition + tempChange < 0) {
                tempChange = -currentDisposition;
            }
            permChange = (int) (tempChange / gmsts.perTempMult());
        }
        return new Result(success, tempChange, permChange, fleeSetting, fightSetting);
    }

    // std::clamp(value, 0, 100) at mechanicsmanagerimp.cpp:678-680 @ f4bec41.
    private static int clampSetting(int value) {
        return Math.max(0, Math.min(100, value));
    }
}

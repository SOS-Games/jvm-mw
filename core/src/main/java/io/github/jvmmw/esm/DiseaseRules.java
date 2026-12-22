package io.github.jvmmw.esm;

/**
 * Disease contact transfer pure rules. Ported from
 * mwmechanics/disease.hpp:26-86 @ f4bec41 (diseaseContact): a carrier's
 * disease, blight, and corprus spells may pass to a victim who does not
 * know them yet, gated by the victim's resist-minus-weakness factor
 * and a rollDice(10000) against fDiseaseXferChance * 100 * factor.
 * The caller owns the known-spell checks, the spell adds, and the
 * player-facing message.
 */
public final class DiseaseRules {
    /** Vanilla GMST fDiseaseXferChance, percent (disease.hpp:31-35 @ f4bec41). */
    public static final float DISEASE_XFER_CHANCE = 2.5f;

    private DiseaseRules() {
    }

    /**
     * Resist factor for one carrier spell (disease.hpp:45-62 @ f4bec41):
     * corprus-carrying spells read the corprus magnitudes whatever their
     * type; common diseases and blights read their own pair. Returns -1
     * for spell types that never transfer.
     */
    public static float resistFactor(EsmSpell spell, float resistCommon, float weakCommon,
                                     float resistBlight, float weakBlight,
                                     float resistCorprus, float weakCorprus) {
        if (spell == null) {
            return -1f;
        }
        if (hasCorprusEffect(spell)) {
            return 1f - 0.01f * (resistCorprus - weakCorprus);
        }
        if (spell.type == EsmSpell.TYPE_DISEASE) {
            return 1f - 0.01f * (resistCommon - weakCommon);
        }
        if (spell.type == EsmSpell.TYPE_BLIGHT) {
            return 1f - 0.01f * (resistBlight - weakBlight);
        }
        return -1f;
    }

    /** Whether one carrier spell line carries the corprus effect (spells.cpp:180-190 @ f4bec41). */
    private static boolean hasCorprusEffect(EsmSpell spell) {
        for (EsmEffect line : spell.effects) {
            if (line != null && line.effectId == MagicRules.EFFECT_CORPRUS) {
                return true;
            }
        }
        return false;
    }

    /**
     * One transfer roll (disease.hpp:64-66 @ f4bec41): the threshold is
     * (int)(xferChance * 100 * factor) and rollDice(10000) must fall
     * strictly under it. A negative factor yields a negative threshold,
     * which no roll meets.
     */
    public static boolean contracts(float resistFactor, float xferChance, int roll0to9999) {
        int x = (int) (xferChance * 100 * resistFactor);
        return roll0to9999 < x;
    }
}

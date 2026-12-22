package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Disease contact transfer (mwmechanics/disease.hpp:26-86 @ f4bec41):
 * resist factors by spell type and the rollDice(10000) threshold.
 * Vanilla fDiseaseXferChance is 2.5 (percent), probed from
 * Morrowind.esm.
 */
class DiseaseRulesTest {

    private static EsmSpell disease(int type) {
        EsmSpell spell = new EsmSpell();
        spell.id = "test disease";
        spell.type = type;
        return spell;
    }

    private static EsmSpell corprusSpell() {
        EsmSpell spell = disease(EsmSpell.TYPE_BLIGHT);
        spell.effects.add(new EsmEffect(MagicRules.EFFECT_CORPRUS, -1, -1, 0, 0, 0, 1, 1));
        return spell;
    }

    @Test
    void commonResistFactors() {
        // disease.hpp:51-55: factor = 1 - 0.01 * (resist - weakness).
        assertEquals(1f, DiseaseRules.resistFactor(disease(EsmSpell.TYPE_DISEASE),
            0f, 0f, 0f, 0f, 0f, 0f), 0.0001f);
        assertEquals(0.5f, DiseaseRules.resistFactor(disease(EsmSpell.TYPE_DISEASE),
            50f, 0f, 0f, 0f, 0f, 0f), 0.0001f);
        assertEquals(1.5f, DiseaseRules.resistFactor(disease(EsmSpell.TYPE_DISEASE),
            0f, 50f, 0f, 0f, 0f, 0f), 0.0001f);
        // Blight reads the blight magnitudes only (disease.hpp:56-60).
        assertEquals(0.75f, DiseaseRules.resistFactor(disease(EsmSpell.TYPE_BLIGHT),
            0f, 0f, 25f, 0f, 0f, 0f), 0.0001f);
        assertEquals(1f, DiseaseRules.resistFactor(disease(EsmSpell.TYPE_BLIGHT),
            90f, 0f, 0f, 0f, 0f, 0f), 0.0001f);
        // Corprus spells use the corprus magnitudes whatever the type (44-50).
        assertEquals(0.9f, DiseaseRules.resistFactor(corprusSpell(),
            0f, 0f, 0f, 0f, 10f, 0f), 0.0001f);
    }

    @Test
    void nonDiseaseTypesNeverTransfer() {
        // disease.hpp:61-62: other types fall through.
        assertEquals(-1f, DiseaseRules.resistFactor(disease(EsmSpell.TYPE_SPELL),
            0f, 0f, 0f, 0f, 0f, 0f), 0.0001f);
        assertEquals(-1f, DiseaseRules.resistFactor(disease(EsmSpell.TYPE_ABILITY),
            0f, 0f, 0f, 0f, 0f, 0f), 0.0001f);
        assertEquals(-1f, DiseaseRules.resistFactor(disease(EsmSpell.TYPE_POWER),
            0f, 0f, 0f, 0f, 0f, 0f), 0.0001f);
        assertEquals(-1f, DiseaseRules.resistFactor(disease(EsmSpell.TYPE_CURSE),
            0f, 0f, 0f, 0f, 0f, 0f), 0.0001f);
    }

    @Test
    void transferRollThresholds() {
        // disease.hpp:64-66: x = (int)(2.5 * 100 * factor); rollDice(10000) < x.
        // No resistance: x = 250.
        assertTrue(DiseaseRules.contracts(1f, 2.5f, 249));
        assertFalse(DiseaseRules.contracts(1f, 2.5f, 250));
        // 50 resist: factor 0.5, x = 125.
        assertTrue(DiseaseRules.contracts(0.5f, 2.5f, 124));
        assertFalse(DiseaseRules.contracts(0.5f, 2.5f, 125));
        // 100 resist: factor 0, x = 0, never contracts.
        assertFalse(DiseaseRules.contracts(0f, 2.5f, 0));
        // Negative sentinel factor (-1) never contracts either.
        assertFalse(DiseaseRules.contracts(-1f, 2.5f, 0));
    }

    @Test
    void sunDamageScaleUsesBlockedFloor() {
        // spelleffects.cpp:756-761 @ f4bec41: scale = clamp(max(vis * pct,
        // fMagicSunBlockedMult * pct), 0, 1); vanilla blocked mult 0.5.
        assertEquals(0.4f, MagicRules.sunDamageScale(0.8f, 0.25f), 0.0001f);
        assertEquals(0.8f, MagicRules.sunDamageScale(0.8f, 1f), 0.0001f);
        assertEquals(0f, MagicRules.sunDamageScale(0f, 1f), 0.0001f);
        assertEquals(1f, MagicRules.sunDamageScale(1f, 1f), 0.0001f);
        assertEquals(1f, MagicRules.sunDamageScale(1.2f, 1f), 0.0001f);
    }
}

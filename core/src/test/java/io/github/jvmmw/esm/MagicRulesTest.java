package io.github.jvmmw.esm;

import io.github.jvmmw.actor.EffectInstance;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Cost, cast chance, resistance, magnitude, tick amount, and bolt speed numbers. */
class MagicRulesTest {
    private static EsmMagicEffect mgef(int index, int school, float baseCost, int flags) {
        EsmMagicEffect mgef = new EsmMagicEffect();
        mgef.index = index;
        mgef.id = "E" + index;
        mgef.school = school;
        mgef.baseCost = baseCost;
        mgef.flags = flags;
        return mgef;
    }

    private static EsmMagicEffect[] byIndex(EsmMagicEffect... rows) {
        EsmMagicEffect[] byIndex = new EsmMagicEffect[MagicRules.EFFECT_COUNT];
        for (EsmMagicEffect row : rows) {
            byIndex[row.index] = row;
        }
        return byIndex;
    }

    private static EsmEffect line(int effectId, int range, int area, int duration, int magnMin, int magnMax) {
        return new EsmEffect(effectId, -1, -1, range, area, duration, magnMin, magnMax);
    }

    private static EsmSpell spell(int type, int storedCost, int flags, EsmEffect... lines) {
        EsmSpell spell = new EsmSpell();
        spell.id = "test spell";
        spell.type = type;
        spell.storedCost = storedCost;
        spell.flags = flags;
        spell.effects.addAll(List.of(lines));
        return spell;
    }

    @Test
    void effectCostCases() {
        EsmMagicEffect fire = mgef(14, 2, 3.0f, 0);
        assertEquals(15f, MagicRules.effectCost(line(14, 0, 0, 10, 5, 15), fire), 0.001f);
        assertEquals(15.75f, MagicRules.effectCost(line(14, 0, 10, 10, 5, 15), fire), 0.001f);
        EsmMagicEffect noMagnitude = mgef(14, 2, 3.0f, MagicRules.FLAG_NO_MAGNITUDE);
        assertEquals(1.5f, MagicRules.effectCost(line(14, 0, 0, 10, 5, 15), noMagnitude), 0.001f);
        EsmMagicEffect noDuration = mgef(14, 2, 3.0f, MagicRules.FLAG_NO_DURATION);
        assertEquals(1.5f, MagicRules.effectCost(line(14, 0, 0, 99, 5, 15), noDuration), 0.001f);
        assertEquals(1.5f, MagicRules.effectCost(line(14, 0, 0, 10, 0, 0), fire), 0.001f);
        EsmMagicEffect appliedOnce = mgef(14, 2, 3.0f, MagicRules.FLAG_APPLIED_ONCE);
        assertEquals(0f, MagicRules.effectCost(line(14, 0, 0, 0, 5, 15), appliedOnce), 0.001f);
        assertEquals(0f, MagicRules.effectCost(line(14, 0, 0, 10, 5, 15), null), 0.001f);
    }

    @Test
    void spellAndEnchantCostCases() {
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 2, 3.0f, 0), mgef(75, 5, 5.0f, 0));
        EsmEffect[] lines = {line(14, 2, 0, 10, 5, 15), line(75, 0, 0, 5, 10, 20)};
        assertEquals(41, MagicRules.spellCost(spell(0, 99, EsmSpell.AUTOCALC, lines), byIndex));
        assertEquals(99, MagicRules.spellCost(spell(0, 99, 0, lines), byIndex));
        EsmEnchantment enchantment = new EsmEnchantment();
        enchantment.type = 1;
        enchantment.cost = 20;
        enchantment.flags = EsmEnchantment.AUTOCALC;
        enchantment.effects.addAll(List.of(lines));
        assertEquals(41, MagicRules.enchantCost(enchantment, byIndex));
        enchantment.flags = 0;
        assertEquals(20, MagicRules.enchantCost(enchantment, byIndex));
    }

    @Test
    void castChanceCases() {
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 2, 3.0f, 0), mgef(75, 5, 1.0f, 0));
        // School order: Alteration, Conjuration, Destruction, Illusion, Mysticism, Restoration.
        int[] schools = {0, 0, 50, 0, 0, 10};
        EsmSpell fire = spell(0, 0, EsmSpell.AUTOCALC, line(14, 0, 0, 10, 5, 15));
        assertEquals(15, MagicRules.spellCost(fire, byIndex));
        assertEquals(2, MagicRules.effectiveSchoolIndex(fire, byIndex, schools));
        double chance = MagicRules.castChance(fire, byIndex, schools, 40, 40, 1.0, 0, 0, 100);
        assertEquals(97.0, chance, 1e-6);
        assertTrue(96 < chance);
        assertFalse(97 < chance);
        assertEquals(48.5, MagicRules.castChance(fire, byIndex, schools, 40, 40, 0.5, 0, 0, 100), 1e-6);
        assertEquals(87.0, MagicRules.castChance(fire, byIndex, schools, 40, 40, 1.0, 10, 0, 100), 1e-6);
        assertEquals(0.0, MagicRules.castChance(fire, byIndex, schools, 40, 40, 1.0, 0, 1, 100), 1e-9);
        assertEquals(0.0, MagicRules.castChance(fire, byIndex, schools, 40, 40, 1.0, 0, 0, 14), 1e-9);
        assertEquals(97.0, MagicRules.castChance(fire, byIndex, schools, 40, 40, 1.0, 0, 0, 15), 1e-6);

        EsmSpell twoLine = spell(0, 0, EsmSpell.AUTOCALC,
            line(14, 0, 0, 10, 5, 15), line(75, 0, 0, 1, 1, 1));
        assertEquals(5, MagicRules.effectiveSchoolIndex(twoLine, byIndex, schools));
        assertEquals(15, MagicRules.spellCost(twoLine, byIndex));
        assertEquals(17.0, MagicRules.castChance(twoLine, byIndex, schools, 40, 40, 1.0, 0, 0, 100), 1e-6);

        int[] noSkills = new int[6];
        EsmSpell always = spell(0, 0, EsmSpell.AUTOCALC | EsmSpell.ALWAYS, line(14, 0, 0, 10, 5, 15));
        assertEquals(100.0, MagicRules.castChance(always, byIndex, noSkills, 0, 0, 1.0, 0, 0, 100), 1e-9);
        EsmSpell power = spell(1, 0, EsmSpell.AUTOCALC, line(14, 0, 0, 10, 5, 15));
        assertEquals(100.0, MagicRules.castChance(power, byIndex, noSkills, 0, 0, 1.0, 0, 0, 0), 1e-9);

        assertArrayEquals(new int[]{11, 13, 10, 12, 14, 15}, MagicRules.SCHOOL_SKILL);
        int[] stored = new int[27];
        stored[10] = 50;
        stored[15] = 10;
        int[] built = MagicRules.schoolSkills(stored);
        assertEquals(50, built[2]);
        assertEquals(10, built[5]);
    }

    @Test
    void resistancePercentCases() {
        // Target Willpower 40, Luck 40, fatigue term 1.0; effect 14 (FireDamage).
        assertEquals(10.0 / 22.0, MagicRules.resistancePercent(14, 0, false, 40, 40, 1.0, 100, 10), 1e-9);
        assertEquals(0.0, MagicRules.resistancePercent(14, 0, false, 40, 40, 1.0, 100, 22), 1e-9);
        assertEquals(10.0 / 22.0 + 30, MagicRules.resistancePercent(14, 30, false, 40, 40, 1.0, 100, 10), 1e-9);
        assertEquals(30.0, MagicRules.resistancePercent(14, 30, false, 40, 40, 1.0, 100, 22), 1e-9);
        assertEquals(10.0 / 22.0 - 20, MagicRules.resistancePercent(14, -20, false, 40, 40, 1.0, 100, 10), 1e-9);
        assertEquals(10.0 / 44.0, MagicRules.resistancePercent(14, 0, false, 40, 40, 1.0, 50, 10), 1e-9);
        assertEquals(10.0 / 44.0, MagicRules.resistancePercent(14, 0, false, 40, 40, 1.0, 0, 10), 1e-9);
        assertEquals(100.0, MagicRules.resistancePercent(14, 30, true, 40, 40, 1.0, 100, 50), 1e-9);
        assertEquals(0.0, MagicRules.resistancePercent(75, 0, false, 40, 40, 1.0, 100, 10), 1e-9);
    }

    private static EffectInstance live(int effectId, float lastRolled) {
        EffectInstance instance = new EffectInstance();
        instance.effectId = effectId;
        instance.skill = -1;
        instance.attribute = -1;
        instance.lastRolled = lastRolled;
        return instance;
    }

    @Test
    void resistanceAttrCases() {
        List<EffectInstance> list = new ArrayList<>(List.of(
            live(MagicRules.EFFECT_RESIST_FIRE, 50f),
            live(MagicRules.EFFECT_WEAKNESS_TO_FIRE, 20f)));
        assertEquals(30.0, MagicRules.resistanceAttr(list, 14), 1e-9);
        list.add(live(MagicRules.EFFECT_FIRE_SHIELD, 20f));
        assertEquals(50.0, MagicRules.resistanceAttr(list, 14), 1e-9);
    }

    @Test
    void magnitudeTickAmountAndBoltSpeedCases() {
        EsmEffect fireLine = line(14, 0, 0, 10, 5, 15);
        assertEquals(12, MagicRules.magnitudeFor(fireLine, mgef(14, 2, 3.0f, 0), 7));
        assertEquals(15, MagicRules.magnitudeFor(fireLine, mgef(14, 2, 3.0f, 0), 99));
        assertEquals(1, MagicRules.magnitudeFor(fireLine, mgef(14, 2, 3.0f, MagicRules.FLAG_NO_MAGNITUDE), 7));

        assertEquals(2.5f, MagicRules.tickAmount(10f, 0.25f, 5f, false), 0.0001f);
        assertEquals(5f, MagicRules.tickAmount(10f, 2f, 0.5f, false), 0.0001f);
        assertEquals(10f, MagicRules.tickAmount(10f, 0.25f, 5f, true), 0.0001f);
        assertEquals(0f, MagicRules.tickAmount(10f, 0f, 5f, false), 0.0001f);

        EsmMagicEffect slow = mgef(14, 2, 3.0f, 0);
        slow.speed = 1.0f;
        EsmMagicEffect fast = mgef(15, 2, 3.0f, 0);
        fast.speed = 2.0f;
        EsmMagicEffect[] byIndex = byIndex(slow, fast);
        assertEquals(1.5, MagicRules.averageMgefSpeed(List.of(
            line(14, 2, 0, 1, 1, 1), line(15, 2, 0, 1, 1, 1)), byIndex), 1e-9);
        assertEquals(1.0, MagicRules.averageMgefSpeed(List.of(line(99, 2, 0, 1, 1, 1)), byIndex), 1e-9);
        assertEquals(3000.0, MagicRules.boltSpeed(2000, 1.5), 1e-9);
    }
}

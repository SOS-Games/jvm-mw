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
        // The roll path passes checkMagicka false (spellcasting.cpp:401);
        // the magicka gate lives in the checked uncapped variant.
        assertEquals(97.0, MagicRules.castChance(fire, byIndex, schools, 40, 40, 1.0, 0, 0, 14), 1e-6);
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
        // Fractional closed roll (spellresistance.cpp:57 @ f4bec41): x
        // 44 scaled by 50/100 is 22, roll 10.5 under it, percent 10.5/22.
        assertEquals(10.5 / 22.0, MagicRules.resistancePercent(14, 0, false, 40, 40, 1.0, 100, 10.5), 1e-9);
    }

    @Test
    void resistTablesCoverFullLoadmgefMaps() {
        // loadmgef.cpp:288-347 has 47 resist entries, 365-420 has 44
        // weakness entries (no Paralyze, no disintegrate) @ f4bec41.
        int resist = 0;
        int weakness = 0;
        for (int i = 0; i < MagicRules.EFFECT_COUNT; i++) {
            if (MagicRules.resistEffectFor(i) >= 0) {
                resist++;
            }
            if (MagicRules.weaknessEffectFor(i) >= 0) {
                weakness++;
            }
        }
        assertEquals(47, resist);
        assertEquals(44, weakness);
        assertEquals(MagicRules.EFFECT_RESIST_MAGICKA,
            MagicRules.resistEffectFor(MagicRules.EFFECT_BURDEN));
        assertEquals(MagicRules.EFFECT_RESIST_MAGICKA,
            MagicRules.resistEffectFor(MagicRules.EFFECT_TURN_UNDEAD));
        assertEquals(MagicRules.EFFECT_RESIST_MAGICKA,
            MagicRules.resistEffectFor(MagicRules.EFFECT_DRAIN_HEALTH));
        assertEquals(MagicRules.EFFECT_RESIST_PARALYSIS,
            MagicRules.resistEffectFor(MagicRules.EFFECT_PARALYZE));
        assertEquals(-1, MagicRules.weaknessEffectFor(MagicRules.EFFECT_PARALYZE));
        assertEquals(MagicRules.EFFECT_SANCTUARY,
            MagicRules.resistEffectFor(MagicRules.EFFECT_DISINTEGRATE_WEAPON));
        assertEquals(MagicRules.EFFECT_RESIST_COMMON_DISEASE,
            MagicRules.resistEffectFor(MagicRules.EFFECT_VAMPIRISM));
        assertEquals(MagicRules.EFFECT_WEAKNESS_TO_CORPRUS_DISEASE,
            MagicRules.weaknessEffectFor(MagicRules.EFFECT_CORPRUS));
    }

    @Test
    void nullSpellUncappedReads100() {
        // spellresistance.cpp:50-52 @ f4bec41: no spell keeps castChance 100.
        assertEquals(100.0,
            MagicRules.uncappedCastChance(null, null, null, 0, 0, 1.0, 0, 0, 0, false, true), 1e-9);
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

    // spellutil.cpp:51-84 @ f4bec41: PlayerSpell adds 1 to duration and
    // floors area at 1; GamePotion floors area at 1 and swaps in iAlchemyMod 2.
    // Line (10,5,15) base 3: base work 30, area term 0.05*3=0.15 at area floor 1.
    @Test
    void effectCostMethods() {
        EsmMagicEffect fire = mgef(14, 2, 3.0f, 0);
        EsmEffect line = line(14, 0, 0, 10, 5, 15);
        assertEquals(15f, MagicRules.effectCost(line, fire, MagicRules.COST_GAME_SPELL), 0.001f);
        assertEquals(15f, MagicRules.effectCost(line, fire, MagicRules.COST_GAME_ENCHANTMENT), 0.001f);
        assertEquals(16.575f, MagicRules.effectCost(line, fire, MagicRules.COST_PLAYER_SPELL), 0.001f);
        assertEquals(60.3f, MagicRules.effectCost(line, fire, MagicRules.COST_GAME_POTION), 0.001f);
    }

    // spellutil.cpp:168-183: potion value rounds the GamePotion total,
    // target lines included: 60.3 * 1.5 = 90.45 rounds to 90.
    @Test
    void potionValueRoundsGamePotionTotal() {
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 2, 3.0f, 0));
        assertEquals(90, MagicRules.potionValue(List.of(line(14, 2, 0, 10, 5, 15)), byIndex));
    }

    // spellutil.cpp:104-118: cost - cost/100 * (skill - 10); any result
    // under 1 floors to 1 (cost 3 at skill 80 gives 0.9, which is 1 here,
    // not the truncated 0).
    @Test
    void effectiveEnchantmentCastCostMath() {
        assertEquals(100, MagicRules.effectiveEnchantmentCastCost(100f, 10));
        assertEquals(80, MagicRules.effectiveEnchantmentCastCost(100f, 30));
        assertEquals(105, MagicRules.effectiveEnchantmentCastCost(100f, 5));
        assertEquals(1, MagicRules.effectiveEnchantmentCastCost(10f, 200));
        assertEquals(30, MagicRules.effectiveEnchantmentCastCost(37.5f, 30));
        assertEquals(1, MagicRules.effectiveEnchantmentCastCost(3f, 80));
    }

    // spellutil.cpp:139-166: stored charge when not autocalc; autocalc
    // rounds the total cost first (22.5 rounds to 23), then scales by
    // type: strikes x10 = 230, used x5 = 115, cast-once x1 = 23,
    // constant x10 = 230, unknown types return the rounded charge.
    @Test
    void enchantmentChargeMath() {
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 2, 3.0f, 0));
        EsmEnchantment enchantment = new EsmEnchantment();
        enchantment.cost = 20;
        enchantment.charge = 77;
        assertEquals(77, MagicRules.enchantmentCharge(enchantment, byIndex));
        enchantment.flags = EsmEnchantment.AUTOCALC;
        enchantment.effects.add(line(14, 2, 0, 10, 5, 15));
        enchantment.type = EsmEnchantment.WHEN_STRIKES;
        assertEquals(230, MagicRules.enchantmentCharge(enchantment, byIndex));
        enchantment.type = EsmEnchantment.WHEN_USED;
        assertEquals(115, MagicRules.enchantmentCharge(enchantment, byIndex));
        enchantment.type = EsmEnchantment.CAST_ONCE;
        assertEquals(23, MagicRules.enchantmentCharge(enchantment, byIndex));
        enchantment.type = EsmEnchantment.CONSTANT_EFFECT;
        assertEquals(230, MagicRules.enchantmentCharge(enchantment, byIndex));
        enchantment.type = 9;
        assertEquals(23, MagicRules.enchantmentCharge(enchantment, byIndex));
    }

    // spellcasting.cpp:303-336 @ f4bec41 (charge window): lazy fill,
    // spend ladder, refusal without spending, projectile bypass.
    @Test
    void enchantmentChargeSpendCases() {
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 2, 3.0f, 0));
        EsmEnchantment enchantment = new EsmEnchantment();
        enchantment.cost = 20;
        enchantment.charge = 77;
        enchantment.type = EsmEnchantment.WHEN_USED;
        // Enchant 30: eff = 20 - 0.2*20 = 16. 77 -> 61 -> 45 -> 29 -> 13, then refused.
        ItemInstance inst = new ItemInstance("test item", null);
        inst.enchantCharge = 77f;
        assertEquals(16, MagicRules.effectiveEnchantmentCastCost(enchantment, byIndex, 30));
        assertTrue(MagicRules.spendEnchantmentCharge(inst, enchantment, byIndex, 16, false, false));
        assertEquals(61f, inst.enchantCharge, 1e-6);
        assertTrue(MagicRules.spendEnchantmentCharge(inst, enchantment, byIndex, 16, false, false));
        assertTrue(MagicRules.spendEnchantmentCharge(inst, enchantment, byIndex, 16, false, false));
        assertTrue(MagicRules.spendEnchantmentCharge(inst, enchantment, byIndex, 16, false, false));
        assertEquals(13f, inst.enchantCharge, 1e-6);
        assertFalse(MagicRules.spendEnchantmentCharge(inst, enchantment, byIndex, 16, false, false));
        assertEquals(13f, inst.enchantCharge, 1e-6);
        // Lazy init: untouched -1 fills to max 77 before spending 16.
        ItemInstance fresh = new ItemInstance("test item", null);
        assertTrue(MagicRules.spendEnchantmentCharge(fresh, enchantment, byIndex, 16, false, false));
        assertEquals(61f, fresh.enchantCharge, 1e-6);
        // Floor: cost 3 at Enchant 80 -> 3 - 0.03*70 = 0.9 -> 1.
        enchantment.cost = 3;
        assertEquals(1, MagicRules.effectiveEnchantmentCastCost(enchantment, byIndex, 80));
        enchantment.cost = 20;
        // WhenStrikes projectiles never pay and never initialize.
        enchantment.type = EsmEnchantment.WHEN_STRIKES;
        ItemInstance thrown = new ItemInstance("test item", null);
        thrown.enchantCharge = 0f;
        assertTrue(MagicRules.spendEnchantmentCharge(thrown, enchantment, byIndex, 16, true, false));
        assertEquals(0f, thrown.enchantCharge, 1e-6);
        // The same strikes enchantment off a projectile pays.
        thrown.enchantCharge = 77f;
        assertTrue(MagicRules.spendEnchantmentCharge(thrown, enchantment, byIndex, 16, false, false));
        assertEquals(61f, thrown.enchantCharge, 1e-6);
        // CastOnce never reads charge.
        enchantment.type = EsmEnchantment.CAST_ONCE;
        ItemInstance scroll = new ItemInstance("test item", null);
        assertTrue(MagicRules.spendEnchantmentCharge(scroll, enchantment, byIndex, 16, false, false));
        assertEquals(-1f, scroll.enchantCharge, 1e-6);
    }

    // cellref.cpp:149-156 @ f4bec41 (normalized, max checked first)
    // and recharge.cpp:23-37 @ f4bec41 (timed recharge at 0.05/s).
    @Test
    void enchantmentChargeNormalizedAndRechargeCases() {
        assertEquals(1f, MagicRules.normalizedEnchantCharge(-1f, 100f), 1e-6);
        assertEquals(0.5f, MagicRules.normalizedEnchantCharge(50f, 100f), 1e-6);
        assertEquals(0f, MagicRules.normalizedEnchantCharge(50f, 0f), 1e-6);
        assertEquals(0f, MagicRules.normalizedEnchantCharge(-1f, 0f), 1e-6);
        // 92/115 = 0.8 after the first 23-cost cast from full.
        assertEquals(0.8f, MagicRules.normalizedEnchantCharge(92f, 115f), 1e-6);
        assertEquals(-1f, MagicRules.rechargedCharge(-1f, 115f, 2f), 1e-6);
        assertEquals(115f, MagicRules.rechargedCharge(115f, 115f, 2f), 1e-6);
        assertEquals(10.1f, MagicRules.rechargedCharge(10f, 115f, 2f), 1e-6);
        assertEquals(115f, MagicRules.rechargedCharge(114.99f, 115f, 10f), 1e-6);
    }

    // spellutil.cpp:185-247: x = (100 + 0.2*40 + 0.1*40) * 1.25 = 140.
    // Roll 50: y = 50/min(140,100) * 0.25*140 = 17.5, so duration 17 and
    // magnitude floor((0.05*17.5)/(0.1*2)) = floor(4.375) = 4. Roll 0
    // gives y 0, duration 0, magnitude max(1, 0) = 1. A roll at the mark
    // (140) succeeds; one over fails. Endurance plays no part.
    @Test
    void ingredientRollMath() {
        EsmMagicEffect row = mgef(75, 5, 2.0f, 0);
        MagicRules.IngredientRoll roll = MagicRules.rollIngredientEffect(75, -1, -1, row,
            100, 40, 40, 40, 1.25, 50);
        assertEquals(17, roll.duration);
        assertEquals(4, roll.magnitude);
        MagicRules.IngredientRoll zero = MagicRules.rollIngredientEffect(75, -1, -1, row,
            100, 40, 40, 40, 1.25, 0);
        assertEquals(0, zero.duration);
        assertEquals(1, zero.magnitude);
        assertEquals(12, MagicRules.rollIngredientEffect(75, -1, -1, row,
            100, 40, 40, 40, 1.25, 140).magnitude);
        assertEquals(null, MagicRules.rollIngredientEffect(75, -1, -1, row,
            100, 40, 40, 40, 1.25, 141));
        assertEquals(17, MagicRules.rollIngredientEffect(75, -1, -1, row,
            100, 40, 40, 100, 1.25, 50).duration);
        // No-duration rows keep duration 1 and scale magnitude by the
        // full y: floor(17.5 / 0.2) = 87. No-magnitude rows roll 1.
        EsmMagicEffect noDuration = mgef(75, 5, 2.0f, MagicRules.FLAG_NO_DURATION);
        MagicRules.IngredientRoll instant = MagicRules.rollIngredientEffect(75, -1, -1, noDuration,
            100, 40, 40, 40, 1.25, 50);
        assertEquals(1, instant.duration);
        assertEquals(87, instant.magnitude);
        EsmMagicEffect noMagnitude = mgef(75, 5, 2.0f, MagicRules.FLAG_NO_MAGNITUDE);
        assertEquals(1, MagicRules.rollIngredientEffect(75, -1, -1, noMagnitude,
            100, 40, 40, 40, 1.25, 50).magnitude);
        assertEquals(null, MagicRules.rollIngredientEffect(75, -1, -1, null,
            100, 40, 40, 40, 1.25, 50));
    }

    // spellutil.cpp:362-370: only normal, non-always spells grow the school.
    @Test
    void spellIncreasesSkillCases() {
        assertTrue(MagicRules.spellIncreasesSkill(EsmSpell.TYPE_SPELL, false));
        assertFalse(MagicRules.spellIncreasesSkill(EsmSpell.TYPE_SPELL, true));
        assertFalse(MagicRules.spellIncreasesSkill(EsmSpell.TYPE_POWER, false));
        assertTrue(MagicRules.spellIncreasesSkill(spell(0, 5, 0)));
        assertFalse(MagicRules.spellIncreasesSkill(spell(0, 5, EsmSpell.ALWAYS)));
        assertFalse(MagicRules.spellIncreasesSkill((EsmSpell) null));
    }

    // spelleffects.cpp:348,355: protection succeeds under the magnitude.
    @Test
    void protectionRollCases() {
        assertTrue(MagicRules.protectionSucceeds(49, 50));
        assertFalse(MagicRules.protectionSucceeds(50, 50));
        assertTrue(MagicRules.protectionSucceeds(0, 0.5));
        assertFalse(MagicRules.protectionSucceeds(0, 0));
    }

    // spellutil.cpp:267-303 check order: power, silence, type, magicka, always.
    // Stored-cost spell (cost 50) at schools 40: base 2*40 - 50 + 8 + 4 = 42.
    @Test
    void castChanceCheckOrder() {
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 2, 3.0f, 0));
        int[] schools = {40, 40, 40, 40, 40, 40};
        EsmSpell normal = spell(0, 50, 0, line(14, 0, 0, 10, 5, 15));
        assertEquals(0.0, MagicRules.uncappedCastChance(normal, byIndex, schools, 40, 40, 1.0, 0, 0, 10, true, true), 1e-9);
        assertEquals(42.0, MagicRules.uncappedCastChance(normal, byIndex, schools, 40, 40, 1.0, 0, 0, 10, false, true), 1e-9);
        assertEquals(42.0, MagicRules.uncappedCastChance(normal, byIndex, schools, 40, 40, 1.0, 0, 0, 100, true, true), 1e-9);
        assertEquals(0.0, MagicRules.uncappedCastChance(normal, byIndex, schools, 40, 40, 1.0, 0, 10, 100, false, true), 1e-9);
        EsmSpell power = spell(EsmSpell.TYPE_POWER, 0, 0, line(14, 0, 0, 10, 5, 15));
        assertEquals(100.0, MagicRules.uncappedCastChance(power, byIndex, schools, 40, 40, 1.0, 0, 10, 0, true, true), 1e-9);
        assertEquals(0.0, MagicRules.uncappedCastChance(power, byIndex, schools, 40, 40, 1.0, 0, 0, 100, false, false), 1e-9);
        EsmSpell other = spell(2, 0, 0, line(14, 0, 0, 10, 5, 15));
        assertEquals(100.0, MagicRules.uncappedCastChance(other, byIndex, schools, 40, 40, 1.0, 0, 0, 0, true, true), 1e-9);
        // No spell reads 100 (spellresistance.cpp:50-52 @ f4bec41); cast
        // callers guard null before rolling.
        assertEquals(100.0, MagicRules.uncappedCastChance(null, byIndex, schools, 40, 40, 1.0, 0, 0, 100, true, true), 1e-9);
    }

    private static EffectInstance inst(int effectId, float timeLeft, String sourceId) {
        EffectInstance inst = new EffectInstance();
        inst.effectId = effectId;
        inst.timeLeft = timeLeft;
        inst.durationTotal = timeLeft;
        inst.sourceId = sourceId;
        inst.casterRef = "caster";
        inst.lastRolled = 10;
        return inst;
    }

    private static MagicRules.RateState rateState() {
        MagicRules.RateState s = new MagicRules.RateState();
        s.actorIsNpc = true;
        s.actorHasInventory = true;
        s.enemyPresent = true;
        s.enemyIsNpc = true;
        s.enemyHasInventory = true;
        s.actorEffects = new ArrayList<>();
        s.enemyEffects = new ArrayList<>();
        s.actorSkills = new int[27];
        s.enemySkills = new int[27];
        s.enemyAttributes = new int[8];
        s.actorRef = "caster";
        return s;
    }

    // spellpriority.cpp:117-130 @ f4bec41 (getRangeTypes bitflags).
    @Test
    void rangeTypesCases() {
        assertEquals(0, MagicRules.getRangeTypes(List.of()));
        assertEquals(0x1, MagicRules.getRangeTypes(List.of(line(14, 0, 0, 1, 5, 5))));
        assertEquals(0x10, MagicRules.getRangeTypes(List.of(line(14, 1, 0, 1, 5, 5))));
        assertEquals(0x100, MagicRules.getRangeTypes(List.of(line(14, 2, 0, 1, 5, 5))));
        assertEquals(0x101, MagicRules.getRangeTypes(List.of(
            line(14, 0, 0, 1, 5, 5), line(75, 2, 0, 1, 5, 5))));
        assertTrue(MagicRules.isSummoningEffect(MagicRules.EFFECT_SUMMON_SCAMP));
        assertTrue(MagicRules.isSummoningEffect(MagicRules.EFFECT_SUMMON_CREATURE05));
        assertFalse(MagicRules.isSummoningEffect(MagicRules.EFFECT_FIRE_DAMAGE));
    }

    // spellpriority.cpp:33-69 @ f4bec41: only spell sources count
    // unfiltered, only effects over 3 seconds remain.
    @Test
    void numEffectsToDispelCases() {
        EsmMagicEffect fire = mgef(14, 2, 3f, MagicRules.FLAG_HARMFUL);
        EsmMagicEffect heal = mgef(75, 6, 3f, 0);
        EsmMagicEffect[] table = byIndex(fire, heal);
        List<EffectInstance> effects = List.of(
            inst(14, 10f, "s1"), inst(14, 3f, "s1"), inst(14, 10f, "item1"),
            inst(75, 10f, "s1"), inst(75, 2f, "s1"));
        java.util.function.Function<String, Integer> types = id -> "s1".equals(id) ? EsmSpell.TYPE_SPELL : null;
        assertEquals(1, MagicRules.numEffectsToDispel(effects, table, types, -1, true));
        assertEquals(1, MagicRules.numEffectsToDispel(effects, table, types, -1, false));
        assertEquals(2, MagicRules.numEffectsToDispel(effects, table, types, 14, true));
        // Filtered counts ignore the harmful flag (spellpriority.cpp:33-69).
        assertEquals(2, MagicRules.numEffectsToDispel(effects, table, types, 14, false));
    }

    // spellpriority.cpp:99-112 @ f4bec41: strict between current
    // and modified magicka.
    @Test
    void restoreMagickaPriorityCases() {
        EsmMagicEffect[] table = byIndex(mgef(14, 2, 1f, 0));
        EsmSpell cost40 = spell(EsmSpell.TYPE_SPELL, 40, 0, line(14, 0, 0, 1, 5, 5));
        EsmSpell cost50 = spell(EsmSpell.TYPE_SPELL, 50, 0, line(14, 0, 0, 1, 5, 5));
        EsmSpell cost100 = spell(EsmSpell.TYPE_SPELL, 100, 0, line(14, 0, 0, 1, 5, 5));
        assertEquals(0f, MagicRules.getRestoreMagickaPriority(List.of(cost40), table, 40f, 100f), 0.001f);
        assertEquals(2f, MagicRules.getRestoreMagickaPriority(List.of(cost50), table, 40f, 100f), 0.001f);
        assertEquals(0f, MagicRules.getRestoreMagickaPriority(List.of(cost100), table, 40f, 100f), 0.001f);
    }

    // spellpriority.cpp:404-441 @ f4bec41 RestoreHealth: max 100,
    // current 40, magnitude 10-20 over 2s. toHeal 30, damage 60,
    // no overheal (damage >= toHeal): priority
    // 1.5 * 1.2^8 + 4*30/100 - 0.5 = 7.1497. Cost: 0.5*30 *0.1*2
    // *2s *0.5 mult = 3.0. Self range: 7.1497 * 3 = 21.4492.
    // rateEffects multiplies self effects by 3: 64.3476.
    @Test
    void rateRestoreAndCureCases() {
        EsmMagicEffect restore = mgef(MagicRules.EFFECT_RESTORE_HEALTH, 6, 2f, 0);
        EsmMagicEffect[] table = byIndex(restore);
        MagicRules.RateState s = rateState();
        s.healthModified = 100f;
        s.healthCurrent = 40f;
        EsmEffect heal = line(MagicRules.EFFECT_RESTORE_HEALTH, 0, 0, 2, 10, 20);
        assertEquals(21.4492f, MagicRules.rateEffect(heal, restore, s), 0.02f);
        assertEquals(64.3476f, MagicRules.rateEffects(List.of(heal), table, s, true), 0.06f);
        s.selfParalyzeCount = 2;
        assertEquals(2002f, MagicRules.rateEffect(
            line(MagicRules.EFFECT_CURE_PARALYZATION, 0, 0, 1, 1, 1), restore, s), 0.001f);
        // FortifyAttack always rates zero (fortify set).
        assertEquals(0f, MagicRules.rateEffect(
            line(MagicRules.EFFECT_FORTIFY_ATTACK, 0, 0, 1, 5, 5), restore, s), 0.001f);
    }

    // spellpriority.cpp:442-473 @ f4bec41 Dispel self: two harmful
    // minus one positive leaves diff 1: rating 0.2 times cost
    // (line 1-1 magnitude 1, base cost 2: 0.5*2*0.2*1*0.5 = 0.1).
    @Test
    void rateDispelCases() {
        EsmMagicEffect dispel = mgef(MagicRules.EFFECT_DISPEL, 12, 2f, 0);
        MagicRules.RateState s = rateState();
        s.selfDispelNegative = 2;
        s.selfDispelPositive = 1;
        assertEquals(0.02f, MagicRules.rateEffect(
            line(MagicRules.EFFECT_DISPEL, 0, 0, 1, 1, 1), dispel, s), 0.001f);
        s.selfDispelPositive = 2;
        assertEquals(0f, MagicRules.rateEffect(
            line(MagicRules.EFFECT_DISPEL, 0, 0, 1, 1, 1), dispel, s), 0.001f);
    }

    // Harmful tail (spellpriority.cpp:661-704 @ f4bec41): fire
    // damage versus no resistance: -1 (harmful) * 1 (no resist)
    // * 0.75 cost, flipped by target range: +0.75. Cost:
    // 0.5*(5+5) *0.1*3 *1s *0.5 = 0.75.
    @Test
    void rateHarmfulTailCases() {
        EsmMagicEffect fire = mgef(14, 2, 3f, MagicRules.FLAG_HARMFUL);
        MagicRules.RateState s = rateState();
        assertEquals(0.75f, MagicRules.rateEffect(line(14, 2, 0, 1, 5, 5), fire, s), 0.001f);
        // Target range with no enemy present rates zero.
        s.enemyPresent = false;
        assertEquals(0f, MagicRules.rateEffect(line(14, 2, 0, 1, 5, 5), fire, s), 0.001f);
    }

    // Burden needs mean magnitude over the spare capacity;
    // Feather passes at equality (spellpriority.cpp:319-353 @ f4bec41).
    // Cost for the 5-5 base cost 2 line: 0.5*10*0.2*1*0.5 = 0.5.
    // Burden target: 3 * 0.5 flipped by target range = -1.5.
    @Test
    void rateBurdenFeatherCases() {
        EsmMagicEffect burden = mgef(MagicRules.EFFECT_BURDEN, 1, 2f, 0);
        EsmMagicEffect feather = mgef(MagicRules.EFFECT_FEATHER, 1, 2f, 0);
        MagicRules.RateState s = rateState();
        s.enemyEncumbrance = 100f;
        s.enemyCapacity = 100f;
        assertEquals(-1.5f, MagicRules.rateEffect(
            line(MagicRules.EFFECT_BURDEN, 2, 0, 1, 5, 5), burden, s), 0.001f);
        s.enemyCapacity = 110f;
        assertEquals(0f, MagicRules.rateEffect(
            line(MagicRules.EFFECT_BURDEN, 2, 0, 1, 5, 5), burden, s), 0.001f);
        s.actorCapacity = 100f;
        // Feather at equality: burden 5, mean magnitude 5 passes:
        // 3 * 0.5 cost, self range, no flip.
        s.actorEncumbrance = 105f;
        assertEquals(1.5f, MagicRules.rateEffect(
            line(MagicRules.EFFECT_FEATHER, 0, 0, 1, 5, 5), feather, s), 0.001f);
        // Burden over the mean magnitude rates zero, as does no burden.
        s.actorEncumbrance = 106f;
        assertEquals(0f, MagicRules.rateEffect(
            line(MagicRules.EFFECT_FEATHER, 0, 0, 1, 5, 5), feather, s), 0.001f);
        s.actorEncumbrance = 100f;
        assertEquals(0f, MagicRules.rateEffect(
            line(MagicRules.EFFECT_FEATHER, 0, 0, 1, 5, 5), feather, s), 0.001f);
    }

    // DamageAttribute Luck takes the 0.3 priority
    // (spellpriority.cpp:548-557 @ f4bec41): 0.3 * 0.5 cost,
    // flipped by target range = -0.15.
    @Test
    void rateAttributePriorityCases() {
        EsmMagicEffect drain = mgef(MagicRules.EFFECT_DAMAGE_ATTRIBUTE, 1, 2f, 0);
        MagicRules.RateState s = rateState();
        s.enemyAttributes[7] = 30;
        EsmEffect luckDrain = new EsmEffect(MagicRules.EFFECT_DAMAGE_ATTRIBUTE, -1, 7, 2, 0, 1, 5, 5);
        assertEquals(-0.15f, MagicRules.rateEffect(luckDrain, drain, s), 0.001f);
        s.enemyAttributes[7] = 0;
        assertEquals(0f, MagicRules.rateEffect(luckDrain, drain, s), 0.001f);
    }

    // spellpriority.cpp:141-167 @ f4bec41 (rateSpell gates).
    @Test
    void rateSpellGateCases() {
        EsmMagicEffect heal = mgef(MagicRules.EFFECT_RESTORE_HEALTH, 6, 2f, 0);
        EsmMagicEffect[] table = byIndex(heal);
        MagicRules.RateState s = rateState();
        s.healthModified = 100f;
        s.healthCurrent = 40f;
        EsmSpell cure = spell(EsmSpell.TYPE_SPELL, 0, 0,
            line(MagicRules.EFFECT_RESTORE_HEALTH, 0, 0, 2, 10, 20));
        cure.id = "cure test";
        // Zero success chance rates nothing.
        assertEquals(0f, MagicRules.rateSpell(cure, table, 0.0, s, false), 0.001f);
        // Race powers never rate for NPCs.
        assertEquals(0f, MagicRules.rateSpell(cure, table, 50.0, s, true), 0.001f);
        // Already-active self spell rates nothing.
        EffectInstance active = inst(MagicRules.EFFECT_RESTORE_HEALTH, 5f, "cure test");
        s.actorEffects = new ArrayList<>(List.of(active));
        assertEquals(0f, MagicRules.rateSpell(cure, table, 50.0, s, false), 0.001f);
        // Powers never rate.
        EsmSpell power = spell(EsmSpell.TYPE_POWER, 0, 0,
            line(MagicRules.EFFECT_RESTORE_HEALTH, 0, 0, 2, 10, 20));
        assertEquals(0f, MagicRules.rateSpell(power, table, 50.0, rateState(), false), 0.001f);
    }
}

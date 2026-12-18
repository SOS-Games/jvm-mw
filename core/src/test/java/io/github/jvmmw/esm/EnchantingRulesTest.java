package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Enchanting costs, points, chance, price, counts, and cast-style cycling. */
class EnchantingRulesTest {
    private static EsmMagicEffect mgef(int index, float baseCost) {
        EsmMagicEffect mgef = new EsmMagicEffect();
        mgef.index = index;
        mgef.id = "E" + index;
        mgef.baseCost = baseCost;
        return mgef;
    }

    private static EsmEffect line(int effectId, int range, int duration) {
        return new EsmEffect(effectId, -1, -1, range, 0, duration, 1, 1);
    }

    private static EsmMagicEffect[] byIndex(EsmMagicEffect... rows) {
        EsmMagicEffect[] byIndex = new EsmMagicEffect[MagicRules.EFFECT_COUNT];
        for (EsmMagicEffect row : rows) {
            byIndex[row.index] = row;
        }
        return byIndex;
    }

    // L1 self base10 dur2: ((1+1)*2 + max(1,0)) * 10 * 0.5 * 0.05 = 5 * 0.25 = 1.25.
    // L2 target base10 dur2: +1.25 = 2.5, *1.5 = 3.75 (cumulative).
    private List<EsmEffect> twoLines() {
        return List.of(line(14, 0, 2), line(15, 2, 2));
    }

    @Test
    void effectCostsAccumulateAndPointsFloor() {
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 10f), mgef(15, 10f));
        List<Float> costs = EnchantingRules.effectCosts(twoLines(), byIndex, EsmEnchantment.WHEN_USED);
        assertEquals(2, costs.size());
        assertEquals(1.25f, costs.get(0), 0.0001f);
        assertEquals(3.75f, costs.get(1), 0.0001f);
        // precise: 1.25 + 3.75 = 5.0; display: floor(1.25) + floor(3.75) = 1 + 3 = 4.
        assertEquals(5.0f, EnchantingRules.enchantPoints(twoLines(), byIndex, EsmEnchantment.WHEN_USED, true),
            0.0001f);
        assertEquals(4, EnchantingRules.enchantPointsDisplay(twoLines(), byIndex, EsmEnchantment.WHEN_USED));
        // constant style swaps duration 2 for 100: ((2)*100 + 1) * 10 * 0.025 = 50.25.
        List<Float> constantCosts = EnchantingRules.effectCosts(List.of(line(14, 0, 2)), byIndex,
            EsmEnchantment.CONSTANT_EFFECT);
        assertEquals(50.25f, constantCosts.get(0), 0.001f);
        // base cast cost: constant 0, else displayed points.
        assertEquals(0, EnchantingRules.baseCastCost(twoLines(), byIndex, EsmEnchantment.CONSTANT_EFFECT));
        assertEquals(4, EnchantingRules.baseCastCost(twoLines(), byIndex, EsmEnchantment.WHEN_USED));
    }

    @Test
    void castCostPriceAndCharge() {
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 10f), mgef(15, 10f));
        // effective: base 4 at skill 10 -> 4; at skill 60 -> 4 - (4/100)*50 = 2.
        assertEquals(4, EnchantingRules.effectiveCastCost(twoLines(), byIndex, EsmEnchantment.WHEN_USED, 10));
        assertEquals(2, EnchantingRules.effectiveCastCost(twoLines(), byIndex, EsmEnchantment.WHEN_USED, 60));
        // offer base: (int)(3.75 * fEnchantmentValueMult 1000) = 3750.
        assertEquals(3750, EnchantingRules.enchantPriceOfferBase(twoLines(), byIndex, EsmEnchantment.WHEN_USED));
        assertEquals(37, EnchantingRules.enchantPrice(37, 1, 1f));
        // (int)(2 * 0.125) = 0 -> floored to 1.
        assertEquals(1, EnchantingRules.enchantPrice(37, 2, 0.125f));
        // created charge: gem/count integer division; constant 0.
        assertEquals(33, EnchantingRules.createdCharge(EsmEnchantment.WHEN_USED, 100, 3));
        assertEquals(0, EnchantingRules.createdCharge(EsmEnchantment.CONSTANT_EFFECT, 100, 3));
        // gem charge and max value.
        assertEquals(0, EnchantingRules.gemCharge(false, 50));
        assertEquals(50, EnchantingRules.gemCharge(true, 50));
        assertEquals(0, EnchantingRules.maxEnchantValue(false, 7));
        // (int)(7 * fEnchantmentMult 0.1) = 0.
        assertEquals(0, EnchantingRules.maxEnchantValue(true, 7));
        // iSoulAmountForConstantEffect = 400.
        assertTrue(EnchantingRules.powerfulSoul(400));
        assertFalse(EnchantingRules.powerfulSoul(399));
    }

    @Test
    void chanceAndCreateRoll() {
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 10f), mgef(15, 10f));
        // precise points 5.0: x = (50 - 5*fEnchantmentChanceMult(3)*1*1 + 0.2*50 + 0.1*50) * 1
        // = 50 - 15 + 10 + 5 = 50 -> 50.
        assertEquals(50, EnchantingRules.enchantChance(twoLines(), byIndex, EsmEnchantment.WHEN_USED,
            50f, 50f, 50f, 1f, 1f, 1));
        // create fails when chance <= roll.
        assertTrue(EnchantingRules.createSucceeds(50, 49));
        assertFalse(EnchantingRules.createSucceeds(50, 50));
    }

    @Test
    void itemCountsAndTypeMultiplier() {
        // thrown batch: (int)(100 * 1 / 10) = 10, clamped to owned 3.
        assertEquals(3, EnchantingRules.enchantItemsCount(1f, EnchantingRules.WEAPON_THROWN, true, 10f, 100, 3));
        // melee never batches.
        assertEquals(1, EnchantingRules.enchantItemsCount(1f, EnchantingRules.WEAPON_MELEE, true, 10f, 100, 3));
        // zero points never batches.
        assertEquals(1, EnchantingRules.enchantItemsCount(1f, EnchantingRules.WEAPON_AMMO, true, 0f, 100, 3));
        assertEquals(0.125f, EnchantingRules.typeMultiplier(1f, EnchantingRules.WEAPON_THROWN, true, 10f), 0.0001f);
        assertEquals(1f, EnchantingRules.typeMultiplier(1f, EnchantingRules.WEAPON_MELEE, true, 10f), 0.0001f);
        assertEquals(1f, EnchantingRules.typeMultiplier(0f, EnchantingRules.WEAPON_THROWN, true, 10f), 0.0001f);
    }

    @Test
    void castStyleCycleRespectsItemKind() {
        int armor = EnchantingRules.KIND_ARMOR;
        int weapon = EnchantingRules.KIND_WEAPON;
        int book = EnchantingRules.KIND_BOOK;
        int melee = EnchantingRules.WEAPON_MELEE;
        int ranged = EnchantingRules.WEAPON_RANGED;
        int thrown = EnchantingRules.WEAPON_THROWN;
        // armor: CastOnce -> WhenUsed -> Constant (strong soul) or stays.
        assertEquals(EsmEnchantment.WHEN_USED,
            EnchantingRules.nextCastStyle(EsmEnchantment.CAST_ONCE, armor, melee, false));
        assertEquals(EsmEnchantment.CONSTANT_EFFECT,
            EnchantingRules.nextCastStyle(EsmEnchantment.WHEN_USED, armor, melee, true));
        assertEquals(EsmEnchantment.WHEN_USED,
            EnchantingRules.nextCastStyle(EsmEnchantment.WHEN_USED, armor, melee, false));
        assertEquals(EsmEnchantment.WHEN_USED,
            EnchantingRules.nextCastStyle(EsmEnchantment.CONSTANT_EFFECT, armor, melee, true));
        // melee weapon: CastOnce -> WhenStrikes -> WhenUsed -> Constant (strong).
        assertEquals(EsmEnchantment.WHEN_STRIKES,
            EnchantingRules.nextCastStyle(EsmEnchantment.CAST_ONCE, weapon, melee, false));
        assertEquals(EsmEnchantment.WHEN_USED,
            EnchantingRules.nextCastStyle(EsmEnchantment.WHEN_STRIKES, weapon, melee, false));
        assertEquals(EsmEnchantment.CONSTANT_EFFECT,
            EnchantingRules.nextCastStyle(EsmEnchantment.WHEN_USED, weapon, melee, true));
        // thrown never goes constant, falls back to WhenStrikes.
        assertEquals(EsmEnchantment.WHEN_STRIKES,
            EnchantingRules.nextCastStyle(EsmEnchantment.WHEN_USED, weapon, thrown, true));
        // ranged: CastOnce -> WhenUsed, and WhenUsed stays without a strong soul.
        assertEquals(EsmEnchantment.WHEN_USED,
            EnchantingRules.nextCastStyle(EsmEnchantment.CAST_ONCE, weapon, ranged, false));
        assertEquals(EsmEnchantment.WHEN_USED,
            EnchantingRules.nextCastStyle(EsmEnchantment.WHEN_USED, weapon, ranged, false));
        // book always CastOnce; no item keeps the style.
        assertEquals(EsmEnchantment.CAST_ONCE,
            EnchantingRules.nextCastStyle(EsmEnchantment.WHEN_USED, book, melee, true));
        assertEquals(EsmEnchantment.WHEN_USED,
            EnchantingRules.nextCastStyle(EsmEnchantment.WHEN_USED, EnchantingRules.KIND_NONE, melee, true));
    }

    @Test
    void buyValidationOrderAndNpcGoldGate() {
        // no effects / no name / no gem / no item first.
        assertEquals(EnchantingRules.BuyRefusal.NO_EFFECTS,
            EnchantingRules.validateBuy(0, "", true, true, 9, 4, true, 999, 0));
        assertEquals(EnchantingRules.BuyRefusal.NO_NAME,
            EnchantingRules.validateBuy(1, "", true, true, 9, 4, true, 999, 0));
        assertEquals(EnchantingRules.BuyRefusal.NO_SOUL_GEM,
            EnchantingRules.validateBuy(1, "N", true, true, 9, 4, true, 999, 0));
        assertEquals(EnchantingRules.BuyRefusal.NO_ITEM,
            EnchantingRules.validateBuy(1, "N", false, true, 9, 4, true, 999, 0));
        // points over max refuses before the gold check.
        assertEquals(EnchantingRules.BuyRefusal.POINTS_OVER_MAX,
            EnchantingRules.validateBuy(1, "N", false, false, 5, 4, true, 999, 0));
        assertEquals(EnchantingRules.BuyRefusal.OK,
            EnchantingRules.validateBuy(1, "N", false, false, 4, 4, true, 10, 10));
        // gold gate only in NPC mode.
        assertEquals(EnchantingRules.BuyRefusal.NO_GOLD,
            EnchantingRules.validateBuy(1, "N", false, false, 4, 4, true, 10, 3));
        assertEquals(EnchantingRules.BuyRefusal.OK,
            EnchantingRules.validateBuy(1, "N", false, false, 4, 4, false, 10, 3));
    }
}

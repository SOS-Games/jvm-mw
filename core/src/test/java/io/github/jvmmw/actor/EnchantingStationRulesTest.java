package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EnchantingRules;
import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmEnchantment;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.MagicRules;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Self-enchant station decisions: the OnlyEnchantable eligibility
 * matrix, soul-gem size boundaries, refusal order, and creation
 * sizing delegated to EnchantingRules.
 */
class EnchantingStationRulesTest {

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

    // Same draft as EnchantingRulesTest: precise 5.0, displayed 4.
    private List<EsmEffect> twoLines() {
        return List.of(line(14, 0, 2), line(15, 2, 2));
    }

    @Test
    void eligibilityMatrix() {
        // Armor, clothing, weapons always; books only as scrolls.
        assertTrue(EnchantingStationRules.isItemEligible("ARMO", false, false));
        assertTrue(EnchantingStationRules.isItemEligible("CLOT", false, false));
        assertTrue(EnchantingStationRules.isItemEligible("WEAP", false, false));
        assertTrue(EnchantingStationRules.isItemEligible("BOOK", false, true));
        assertFalse(EnchantingStationRules.isItemEligible("BOOK", false, false));
        // Every other kind is refused, scroll flag or not.
        assertFalse(EnchantingStationRules.isItemEligible("MISC", false, false));
        assertFalse(EnchantingStationRules.isItemEligible("MISC", false, true));
        assertFalse(EnchantingStationRules.isItemEligible("INGR", false, false));
        assertFalse(EnchantingStationRules.isItemEligible("APPA", false, false));
        assertFalse(EnchantingStationRules.isItemEligible("REPA", false, false));
        assertFalse(EnchantingStationRules.isItemEligible("ALCH", false, false));
        assertFalse(EnchantingStationRules.isItemEligible("", false, false));
        assertFalse(EnchantingStationRules.isItemEligible(null, false, false));
        // Already enchanted vetoes every kind, scrolls included.
        assertFalse(EnchantingStationRules.isItemEligible("ARMO", true, false));
        assertFalse(EnchantingStationRules.isItemEligible("WEAP", true, false));
        assertFalse(EnchantingStationRules.isItemEligible("BOOK", true, true));
    }

    @Test
    void kindMapping() {
        assertEquals(EnchantingRules.KIND_ARMOR, EnchantingStationRules.kindOf("ARMO"));
        assertEquals(EnchantingRules.KIND_CLOTHING, EnchantingStationRules.kindOf("CLOT"));
        assertEquals(EnchantingRules.KIND_WEAPON, EnchantingStationRules.kindOf("WEAP"));
        assertEquals(EnchantingRules.KIND_BOOK, EnchantingStationRules.kindOf("BOOK"));
        assertEquals(EnchantingRules.KIND_OTHER, EnchantingStationRules.kindOf("MISC"));
        assertEquals(EnchantingRules.KIND_OTHER, EnchantingStationRules.kindOf(null));
    }

    @Test
    void gemSizeBoundaries() {
        // Absent, empty and negative souls never back a draft.
        assertFalse(EnchantingStationRules.gemAcceptable(false, 100));
        assertFalse(EnchantingStationRules.gemAcceptable(true, 0));
        assertFalse(EnchantingStationRules.gemAcceptable(true, -5));
        // A 1-point soul is acceptable: upstream sets no per-cost
        // minimum, the stored charge is just small.
        assertTrue(EnchantingStationRules.gemAcceptable(true, 1));
        assertTrue(EnchantingStationRules.gemAcceptable(true, 400));
        // Constant-effect bar is exactly iSoulAmountForConstantEffect.
        assertFalse(EnchantingStationRules.constantSoulOk(0));
        assertFalse(EnchantingStationRules.constantSoulOk(399));
        assertTrue(EnchantingStationRules.constantSoulOk(400));
        assertTrue(EnchantingStationRules.constantSoulOk(100000));
    }

    @Test
    void refusalOrderWalksEveryGate() {
        // Fix one gate at a time; each step surfaces the next refusal.
        assertEquals(EnchantingStationRules.Refusal.NO_EFFECTS,
            EnchantingStationRules.validate(0, "", false, 0, false, "MISC", true, false, 99, 40));
        assertEquals(EnchantingStationRules.Refusal.NO_NAME,
            EnchantingStationRules.validate(1, "", false, 0, false, "MISC", true, false, 99, 40));
        assertEquals(EnchantingStationRules.Refusal.NO_NAME,
            EnchantingStationRules.validate(1, null, false, 0, false, "MISC", true, false, 99, 40));
        assertEquals(EnchantingStationRules.Refusal.NO_SOUL_GEM,
            EnchantingStationRules.validate(1, "N", false, 0, false, "MISC", true, false, 99, 40));
        assertEquals(EnchantingStationRules.Refusal.EMPTY_GEM,
            EnchantingStationRules.validate(1, "N", true, 0, false, "MISC", true, false, 99, 40));
        assertEquals(EnchantingStationRules.Refusal.EMPTY_GEM,
            EnchantingStationRules.validate(1, "N", true, -3, false, "MISC", true, false, 99, 40));
        assertEquals(EnchantingStationRules.Refusal.NO_ITEM,
            EnchantingStationRules.validate(1, "N", true, 100, false, "ARMO", false, false, 99, 40));
        assertEquals(EnchantingStationRules.Refusal.ALREADY_ENCHANTED,
            EnchantingStationRules.validate(1, "N", true, 100, true, "ARMO", true, false, 99, 40));
        assertEquals(EnchantingStationRules.Refusal.ITEM_NOT_ENCHANTABLE,
            EnchantingStationRules.validate(1, "N", true, 100, true, "MISC", false, false, 99, 40));
        assertEquals(EnchantingStationRules.Refusal.ITEM_NOT_ENCHANTABLE,
            EnchantingStationRules.validate(1, "N", true, 100, true, "BOOK", false, false, 99, 40));
        // Raw item points 40 -> max (int)(40 * 0.1) = 4.
        assertEquals(EnchantingStationRules.Refusal.POINTS_OVER_MAX,
            EnchantingStationRules.validate(1, "N", true, 100, true, "ARMO", false, false, 5, 40));
        assertEquals(EnchantingStationRules.Refusal.OK,
            EnchantingStationRules.validate(1, "N", true, 100, true, "ARMO", false, false, 4, 40));
    }

    @Test
    void validationBoundaries() {
        // Displayed points equal to the max pass; one over refuses.
        assertEquals(EnchantingStationRules.Refusal.OK,
            EnchantingStationRules.validate(1, "N", true, 100, true, "WEAP", false, false, 4, 40));
        assertEquals(EnchantingStationRules.Refusal.POINTS_OVER_MAX,
            EnchantingStationRules.validate(1, "N", true, 100, true, "WEAP", false, false, 5, 40));
        // Truncation: raw 39 -> max 3, so 4 refuses.
        assertEquals(EnchantingStationRules.Refusal.POINTS_OVER_MAX,
            EnchantingStationRules.validate(1, "N", true, 100, true, "WEAP", false, false, 4, 39));
        // Raw 7 -> max 0: any positive draft refuses.
        assertEquals(EnchantingStationRules.Refusal.POINTS_OVER_MAX,
            EnchantingStationRules.validate(1, "N", true, 100, true, "CLOT", false, false, 1, 7));
        // A scroll book at the cap passes with the smallest soul.
        assertEquals(EnchantingStationRules.Refusal.OK,
            EnchantingStationRules.validate(1, "N", true, 1, true, "BOOK", false, true, 4, 40));
        // An empty gem refuses before the points gate is reached.
        assertEquals(EnchantingStationRules.Refusal.EMPTY_GEM,
            EnchantingStationRules.validate(1, "N", true, 0, true, "ARMO", false, false, 99, 40));
    }

    @Test
    void planSizesSingleItemCreation() {
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 10f), mgef(15, 10f));
        EnchantingStationRules.CreationPlan plan = EnchantingStationRules.plan(twoLines(), byIndex,
            EsmEnchantment.WHEN_USED, 1f, EnchantingRules.WEAPON_MELEE, true, 3,
            true, 100, true, 40, 10);
        assertEquals(1, plan.itemCount());
        // Gem 100 over count 1.
        assertEquals(100, plan.chargePerItem());
        assertEquals(4, plan.baseCastCost());
        // Skill 10 leaves base 4; skill 60 drops it to 2.
        assertEquals(4, plan.effectiveCastCost());
        assertEquals(4, plan.displayedPoints());
        assertEquals(4, plan.maxPoints());
        EnchantingStationRules.CreationPlan skilled = EnchantingStationRules.plan(twoLines(), byIndex,
            EsmEnchantment.WHEN_USED, 1f, EnchantingRules.WEAPON_MELEE, true, 3,
            true, 100, true, 40, 60);
        assertEquals(2, skilled.effectiveCastCost());
    }

    @Test
    void planSplitsGemOverThrownBatch() {
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 10f), mgef(15, 10f));
        // Precise points 5.0: (int)(100 * 1 / 5) = 20, clamped to owned.
        EnchantingStationRules.CreationPlan clamped = EnchantingStationRules.plan(twoLines(), byIndex,
            EsmEnchantment.WHEN_USED, 1f, EnchantingRules.WEAPON_THROWN, true, 3,
            true, 100, true, 40, 10);
        assertEquals(3, clamped.itemCount());
        assertEquals(33, clamped.chargePerItem());
        EnchantingStationRules.CreationPlan ample = EnchantingStationRules.plan(twoLines(), byIndex,
            EsmEnchantment.WHEN_USED, 1f, EnchantingRules.WEAPON_THROWN, true, 25,
            true, 100, true, 40, 10);
        assertEquals(20, ample.itemCount());
        assertEquals(5, ample.chargePerItem());
        // Armor never batches, however many are owned.
        EnchantingStationRules.CreationPlan armor = EnchantingStationRules.plan(twoLines(), byIndex,
            EsmEnchantment.WHEN_USED, 1f, EnchantingRules.WEAPON_OTHER, false, 25,
            true, 100, true, 40, 10);
        assertEquals(1, armor.itemCount());
        assertEquals(100, armor.chargePerItem());
    }

    @Test
    void planConstantEffectCarriesNoCharge() {
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 10f), mgef(15, 10f));
        EnchantingStationRules.CreationPlan plan = EnchantingStationRules.plan(twoLines(), byIndex,
            EsmEnchantment.CONSTANT_EFFECT, 1f, EnchantingRules.WEAPON_MELEE, true, 3,
            true, 400, true, 10000, 10);
        assertEquals(1, plan.itemCount());
        assertEquals(0, plan.chargePerItem());
        assertEquals(0, plan.baseCastCost());
        // Displayed effective cost floors sub-1 results to 1 (spellutil).
        assertEquals(1, plan.effectiveCastCost());
        // Constant durations swap to 100: floors 50 + 150 = 200 displayed.
        assertEquals(200, plan.displayedPoints());
        assertEquals(1000, plan.maxPoints());
    }

    @Test
    void planEmptyGemSizesToZero() {
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 10f), mgef(15, 10f));
        // Refused drafts still size for display: no gem, no charge out.
        EnchantingStationRules.CreationPlan plan = EnchantingStationRules.plan(twoLines(), byIndex,
            EsmEnchantment.WHEN_USED, 1f, EnchantingRules.WEAPON_MELEE, true, 3,
            false, 100, false, 40, 10);
        assertEquals(1, plan.itemCount());
        assertEquals(0, plan.chargePerItem());
        assertEquals(0, plan.maxPoints());
    }
}

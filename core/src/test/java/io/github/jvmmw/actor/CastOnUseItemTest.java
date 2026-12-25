package io.github.jvmmw.actor;

import io.github.jvmmw.esm.ContainerStore;
import io.github.jvmmw.esm.EsmEnchantment;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.ItemUnit;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Player cast-on-use firing over one unit
 * ({@code CastOnUseItem} over {@code EnchantmentChargeRules}):
 * spellcasting.cpp:276-368 @ f4bec41 pays WhenUsed through the
 * charge window, refuses insufficient charge with
 * {@code sMagicInsufficientCharge} and no drain, consumes one
 * CastOnce unit free, and never fires Constant or WhenStrikes
 * types cast-on-use (spellmodel.cpp:126-128 @ f4bec41).
 */
class CastOnUseItemTest {
    private static final EsmMagicEffect[] NO_MGEF = new EsmMagicEffect[0];

    private static EsmEnchantment enchantment(int type, int cost, int charge) {
        EsmEnchantment enchantment = new EsmEnchantment();
        enchantment.type = type;
        enchantment.cost = cost;
        enchantment.charge = charge;
        return enchantment;
    }

    private static ItemUnit unit(String id, int count, float enchantCharge) {
        ItemUnit unit = new ItemUnit(id, null, count);
        unit.setEnchantmentCharge(enchantCharge);
        return unit;
    }

    // spellcasting.cpp:303-336 @ f4bec41: WhenUsed at Enchant 10 pays
    // the stored cost 20 (77 -> 57), trains Enchant use (:338-342),
    // and consumes nothing.
    @Test
    void whenUsedFiresDrainsEffectiveCostAndTrains() {
        EsmEnchantment enchantment = enchantment(EsmEnchantment.WHEN_USED, 20, 77);
        ItemUnit unit = unit("test_wand", 1, 77f);
        CastOnUseItem.Decision decision = CastOnUseItem.decide(unit, enchantment, NO_MGEF, 10, false);
        assertTrue(decision.canFire());
        assertEquals(CastOnUseItem.Refusal.NONE, decision.refusal());
        assertEquals(20, decision.effectiveCastCost());
        assertEquals(20, decision.chargeDrained());
        assertFalse(decision.consumeOne());
        assertTrue(decision.trainsEnchantUse());
        assertEquals("", decision.messageKey());
        // decide is pure: the untouched -1 of a fresh unit stays untouched.
        ItemUnit fresh = unit("test_wand", 1, -1f);
        assertTrue(CastOnUseItem.decide(fresh, enchantment, NO_MGEF, 10, false).canFire());
        assertEquals(-1f, fresh.getEnchantmentCharge(), 1e-6);

        CastOnUseItem.Result result = CastOnUseItem.fire(null, unit, enchantment, NO_MGEF, 10, false);
        assertTrue(result.fired());
        assertFalse(result.consumed());
        assertEquals(77f, result.chargeBeforeRaw(), 1e-6);
        assertEquals(57f, result.chargeAfterRaw(), 1e-6);
        assertEquals(57f, unit.getEnchantmentCharge(), 1e-6);
    }

    // spellutil.cpp:96-106 @ f4bec41: Enchant 60 discounts the cost
    // by half (20 -> 10), so the same firing drains 10.
    @Test
    void enchantingSkillDiscountsEffectiveCost() {
        EsmEnchantment enchantment = enchantment(EsmEnchantment.WHEN_USED, 20, 77);
        ItemUnit unit = unit("test_wand", 1, 77f);
        CastOnUseItem.Decision decision = CastOnUseItem.decide(unit, enchantment, NO_MGEF, 60, false);
        assertEquals(10, decision.effectiveCastCost());
        assertEquals(10, decision.chargeDrained());
        assertTrue(CastOnUseItem.fire(null, unit, enchantment, NO_MGEF, 60, false).fired());
        assertEquals(67f, unit.getEnchantmentCharge(), 1e-6);
    }

    // spellcasting.cpp:313-332 @ f4bec41: charge 5 below cost 20
    // refuses with sMagicInsufficientCharge, no drain, no consume.
    @Test
    void insufficientChargeRefusesWithoutDrain() {
        EsmEnchantment enchantment = enchantment(EsmEnchantment.WHEN_USED, 20, 77);
        ItemUnit unit = unit("test_wand", 1, 5f);
        CastOnUseItem.Decision decision = CastOnUseItem.decide(unit, enchantment, NO_MGEF, 10, false);
        assertFalse(decision.canFire());
        assertEquals(CastOnUseItem.Refusal.INSUFFICIENT_CHARGE, decision.refusal());
        assertEquals("#{sMagicInsufficientCharge}", decision.messageKey());
        assertEquals(0, decision.chargeDrained());

        CastOnUseItem.Result result = CastOnUseItem.fire(null, unit, enchantment, NO_MGEF, 10, false);
        assertFalse(result.fired());
        assertFalse(result.consumed());
        assertEquals(5f, unit.getEnchantmentCharge(), 1e-6);
    }

    // spellcasting.cpp:309-311 @ f4bec41: first paying use lazily
    // fills -1 to the maximum 77 before draining 20.
    @Test
    void untouchedUnitFiresFromLazyFilledMaximum() {
        EsmEnchantment enchantment = enchantment(EsmEnchantment.WHEN_USED, 20, 77);
        ItemUnit unit = new ItemUnit("test_wand", null, 1);
        CastOnUseItem.Result result = CastOnUseItem.fire(null, unit, enchantment, NO_MGEF, 10, false);
        assertTrue(result.fired());
        assertEquals(-1f, result.chargeBeforeRaw(), 1e-6);
        assertEquals(57f, unit.getEnchantmentCharge(), 1e-6);
    }

    // spellcasting.cpp:343-347 @ f4bec41: CastOnce fires free (the
    // charge pool is never read) and removes one unit; godmode
    // fires without consuming.
    @Test
    void castOnceFiresFreeAndConsumesOne() {
        EsmEnchantment enchantment = enchantment(EsmEnchantment.CAST_ONCE, 20, 77);
        ContainerStore store = new ContainerStore(true);
        ItemUnit scroll = store.add(unit("test_scroll", 2, -1f), 2, u -> 77f);
        CastOnUseItem.Decision decision = CastOnUseItem.decide(scroll, enchantment, NO_MGEF, 10, false);
        assertTrue(decision.canFire());
        assertTrue(decision.consumeOne());
        assertEquals(0, decision.chargeDrained());
        assertFalse(decision.trainsEnchantUse());

        CastOnUseItem.Result result = CastOnUseItem.fire(store, scroll, enchantment, NO_MGEF, 10, false);
        assertTrue(result.fired());
        assertTrue(result.consumed());
        assertEquals(1, scroll.getCount());
        assertEquals(-1f, scroll.getEnchantmentCharge(), 1e-6);

        ContainerStore godStore = new ContainerStore(true);
        ItemUnit godScroll = godStore.add(unit("test_scroll", 1, -1f), 1, u -> 77f);
        CastOnUseItem.Result godResult =
            CastOnUseItem.fire(godStore, godScroll, enchantment, NO_MGEF, 10, true);
        assertTrue(godResult.fired());
        assertFalse(godResult.consumed());
        assertEquals(1, godScroll.getCount());
    }

    // spellmodel.cpp:126-128 @ f4bec41: only WhenUsed and CastOnce
    // are cast-on-use; Constant and WhenStrikes refuse untouched.
    @Test
    void constantAndWhenStrikesAreNotCastOnUse() {
        assertTrue(CastOnUseItem.isCastOnUseSelectable(EsmEnchantment.WHEN_USED));
        assertTrue(CastOnUseItem.isCastOnUseSelectable(EsmEnchantment.CAST_ONCE));
        assertFalse(CastOnUseItem.isCastOnUseSelectable(EsmEnchantment.CONSTANT_EFFECT));
        assertFalse(CastOnUseItem.isCastOnUseSelectable(EsmEnchantment.WHEN_STRIKES));

        for (int type : new int[] {EsmEnchantment.CONSTANT_EFFECT, EsmEnchantment.WHEN_STRIKES}) {
            EsmEnchantment enchantment = enchantment(type, 20, 77);
            ItemUnit unit = unit("test_item", 1, 50f);
            CastOnUseItem.Decision decision = CastOnUseItem.decide(unit, enchantment, NO_MGEF, 10, false);
            assertFalse(decision.canFire());
            assertEquals(CastOnUseItem.Refusal.NOT_CAST_ON_USE, decision.refusal());
            assertFalse(decision.consumeOne());
            CastOnUseItem.Result result = CastOnUseItem.fire(null, unit, enchantment, NO_MGEF, 10, false);
            assertFalse(result.fired());
            assertEquals(50f, unit.getEnchantmentCharge(), 1e-6);
        }
    }

    // spellcasting.cpp:293,304 @ f4bec41: godmode fires WhenUsed
    // free even below cost, without touching the raw charge.
    @Test
    void godmodeFiresWhenUsedFreeBelowCost() {
        EsmEnchantment enchantment = enchantment(EsmEnchantment.WHEN_USED, 20, 77);
        ItemUnit unit = unit("test_wand", 1, 5f);
        CastOnUseItem.Result result = CastOnUseItem.fire(null, unit, enchantment, NO_MGEF, 10, true);
        assertTrue(result.fired());
        assertEquals(0, result.decision().chargeDrained());
        assertEquals(5f, unit.getEnchantmentCharge(), 1e-6);
    }

    @Test
    void nullUnitOrEnchantmentRefuses() {
        EsmEnchantment enchantment = enchantment(EsmEnchantment.WHEN_USED, 20, 77);
        assertEquals(CastOnUseItem.Refusal.NO_UNIT,
            CastOnUseItem.decide(null, enchantment, NO_MGEF, 10, false).refusal());
        assertEquals(CastOnUseItem.Refusal.NO_ENCHANTMENT,
            CastOnUseItem.decide(unit("test_wand", 1, 77f), null, NO_MGEF, 10, false).refusal());
        assertFalse(CastOnUseItem.fire(null, null, enchantment, NO_MGEF, 10, false).fired());
        assertFalse(CastOnUseItem.fire(null, unit("test_wand", 1, 77f), null, NO_MGEF, 10, false).fired());
    }
}

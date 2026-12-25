package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EsmEnchantment;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.ItemUnit;
import io.github.jvmmw.esm.RechargeRules;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Enchantment charge drain/refusal/recharge on the per-unit pool
 * ({@code EnchantmentChargeRules} over {@code ItemUnit}):
 * spellcasting.cpp:303-336 @ f4bec41 pays WhenUsed always and
 * WhenStrikes only off projectiles, lazily fills -1, and refuses
 * without a partial drain; CastOnce and Constant never pay;
 * recharge.cpp:60-76 @ f4bec41 adds the rolled gem amount capped
 * at the maximum. The condition pool rides the separate
 * {@code chargeInt} field and must be untouched by every op here.
 */
class EnchantmentChargeRulesTest {
    private static final EsmMagicEffect[] NO_MGEF = new EsmMagicEffect[0];

    private static EsmEnchantment enchantment(int type, int cost, int charge) {
        EsmEnchantment enchantment = new EsmEnchantment();
        enchantment.type = type;
        enchantment.cost = cost;
        enchantment.charge = charge;
        return enchantment;
    }

    private static EsmObject weapon(String id, int weaponType, int health) {
        EsmObject obj = new EsmObject();
        obj.id = id;
        obj.rec = "WEAP";
        obj.weaponType = weaponType;
        obj.weaponHealth = health;
        return obj;
    }

    // spellcasting.cpp:304-313,335 @ f4bec41: WhenUsed drains 16 per
    // firing from 77 (77 -> 61 -> 45 -> 29 -> 13), then refuses with
    // no partial drain.
    @Test
    void castOnUseDrainsCostAndRefusesWithoutPartialDrain() {
        EsmEnchantment enchantment = enchantment(EsmEnchantment.WHEN_USED, 20, 77);
        ItemUnit unit = new ItemUnit("test_item", null, 1);
        unit.setEnchantmentCharge(77f);
        assertEquals(16, EnchantmentChargeRules.drainAmount(enchantment, 16, false));
        for (int i = 0; i < 4; i++) {
            assertTrue(EnchantmentChargeRules.spend(unit, enchantment, NO_MGEF, 16, false));
        }
        assertEquals(13f, unit.getEnchantmentCharge(), 1e-6);
        assertFalse(EnchantmentChargeRules.canFire(unit, enchantment, NO_MGEF, 16, false));
        assertFalse(EnchantmentChargeRules.spend(unit, enchantment, NO_MGEF, 16, false));
        assertEquals(13f, unit.getEnchantmentCharge(), 1e-6);
    }

    // spellcasting.cpp:309-311 @ f4bec41: first paying use fills -1
    // to the maximum (77) before spending 16.
    @Test
    void untouchedChargeLazilyFillsThenDrains() {
        EsmEnchantment enchantment = enchantment(EsmEnchantment.WHEN_USED, 20, 77);
        ItemUnit unit = new ItemUnit("test_item", null, 1);
        assertEquals(-1f, unit.getEnchantmentCharge(), 1e-6);
        assertEquals(77f, unit.resolvedEnchantmentCharge(77f), 1e-6);
        assertTrue(EnchantmentChargeRules.spend(unit, enchantment, NO_MGEF, 16, false));
        assertEquals(61f, unit.getEnchantmentCharge(), 1e-6);
    }

    // spellcasting.cpp:309-313 @ f4bec41: the lazy fill persists even
    // when the filled maximum still cannot pay (10 < 16 refuses).
    @Test
    void refusalAfterLazyFillKeepsFilledMaximum() {
        EsmEnchantment enchantment = enchantment(EsmEnchantment.WHEN_USED, 20, 10);
        ItemUnit unit = new ItemUnit("test_item", null, 1);
        assertFalse(EnchantmentChargeRules.spend(unit, enchantment, NO_MGEF, 16, false));
        assertEquals(10f, unit.getEnchantmentCharge(), 1e-6);
    }

    // spellcasting.cpp:304-305,335 @ f4bec41: melee WhenStrikes drains
    // per hit (32 -> 16 -> 0) and stops at 0; projectiles fire free.
    @Test
    void whenStrikesDrainsPerHitAndStopsAtZero() {
        EsmEnchantment enchantment = enchantment(EsmEnchantment.WHEN_STRIKES, 20, 77);
        ItemUnit unit = new ItemUnit("test_item", null, 1);
        unit.setEnchantmentCharge(32f);
        assertTrue(EnchantmentChargeRules.spend(unit, enchantment, NO_MGEF, 16, false));
        assertEquals(16f, unit.getEnchantmentCharge(), 1e-6);
        assertTrue(EnchantmentChargeRules.spend(unit, enchantment, NO_MGEF, 16, false));
        assertEquals(0f, unit.getEnchantmentCharge(), 1e-6);
        assertFalse(EnchantmentChargeRules.canFire(unit, enchantment, NO_MGEF, 16, false));
        assertFalse(EnchantmentChargeRules.spend(unit, enchantment, NO_MGEF, 16, false));
        assertEquals(0f, unit.getEnchantmentCharge(), 1e-6);

        ItemUnit thrown = new ItemUnit("test_item", null, 1);
        assertEquals(0, EnchantmentChargeRules.drainAmount(enchantment, 16, true));
        assertTrue(EnchantmentChargeRules.spend(thrown, enchantment, NO_MGEF, 16, true));
        assertEquals(-1f, thrown.getEnchantmentCharge(), 1e-6);
    }

    // spellcasting.cpp:304-305 @ f4bec41: CastOnce never reads charge
    // (the item is consumed by the caller, :343-347); Constant never
    // pays while worn.
    @Test
    void castOnceAndConstantIgnoreCharge() {
        EsmEnchantment once = enchantment(EsmEnchantment.CAST_ONCE, 20, 77);
        ItemUnit scroll = new ItemUnit("test_scroll", null, 1);
        assertEquals(0, EnchantmentChargeRules.drainAmount(once, 16, false));
        assertTrue(EnchantmentChargeRules.spend(scroll, once, NO_MGEF, 16, false));
        assertEquals(-1f, scroll.getEnchantmentCharge(), 1e-6);
        scroll.setEnchantmentCharge(0f);
        assertTrue(EnchantmentChargeRules.spend(scroll, once, NO_MGEF, 16, false));
        assertEquals(0f, scroll.getEnchantmentCharge(), 1e-6);

        EsmEnchantment constant = enchantment(EsmEnchantment.CONSTANT_EFFECT, 20, 77);
        ItemUnit ring = new ItemUnit("test_ring", null, 1);
        ring.setEnchantmentCharge(50f);
        assertEquals(0, EnchantmentChargeRules.drainAmount(constant, 16, false));
        assertTrue(EnchantmentChargeRules.spend(ring, constant, NO_MGEF, 16, false));
        assertEquals(50f, ring.getEnchantmentCharge(), 1e-6);
    }

    // spellcasting.cpp:293,304 @ f4bec41: godmode fires free even at
    // insufficient charge, without touching the raw charge.
    @Test
    void godmodeFiresFree() {
        EsmEnchantment enchantment = enchantment(EsmEnchantment.WHEN_USED, 20, 77);
        ItemUnit unit = new ItemUnit("test_item", null, 1);
        unit.setEnchantmentCharge(5f);
        assertTrue(EnchantmentChargeRules.spend(unit, enchantment, NO_MGEF, 16, false, true));
        assertEquals(5f, unit.getEnchantmentCharge(), 1e-6);
    }

    // canFire is a pure read: -1 resolves to the maximum for the test
    // but the sentinel stays untouched; nulls refuse.
    @Test
    void canFireIsPureAndNullSafe() {
        EsmEnchantment enchantment = enchantment(EsmEnchantment.WHEN_USED, 20, 77);
        ItemUnit unit = new ItemUnit("test_item", null, 1);
        assertTrue(EnchantmentChargeRules.canFire(unit, enchantment, NO_MGEF, 16, false));
        assertEquals(-1f, unit.getEnchantmentCharge(), 1e-6);
        unit.setEnchantmentCharge(5f);
        assertFalse(EnchantmentChargeRules.canFire(unit, EsmEnchantment.WHEN_USED, 77f, 16, false));
        assertFalse(EnchantmentChargeRules.canFire(null, enchantment, NO_MGEF, 16, false));
        assertFalse(EnchantmentChargeRules.canFire(unit, null, NO_MGEF, 16, false));
        assertFalse(EnchantmentChargeRules.spend(null, enchantment, NO_MGEF, 16, false));
        assertFalse(EnchantmentChargeRules.spend(unit, null, NO_MGEF, 16, false));
        assertEquals(5f, unit.getEnchantmentCharge(), 1e-6);
    }

    // recharge.cpp:69,75-76 @ f4bec41: restored charge adds to the live
    // charge capped at the maximum; -1 resolves to full first.
    @Test
    void rechargeByAmountAddsAndClampsAtMax() {
        ItemUnit unit = new ItemUnit("test_item", null, 1);
        unit.setEnchantmentCharge(10f);
        assertEquals(35f, EnchantmentChargeRules.rechargeByAmount(unit, 100f, 25f), 1e-6);
        assertEquals(35f, unit.getEnchantmentCharge(), 1e-6);
        assertEquals(100f, EnchantmentChargeRules.rechargeByAmount(unit, 100f, 1000f), 1e-6);
        assertEquals(100f, unit.getEnchantmentCharge(), 1e-6);

        ItemUnit untouched = new ItemUnit("test_item", null, 1);
        assertEquals(100f, EnchantmentChargeRules.rechargeByAmount(untouched, 100f, 10f), 1e-6);
        assertEquals(0f, EnchantmentChargeRules.rechargeByAmount(null, 100f, 10f), 1e-6);
    }

    // recharge.cpp:60-76,82-88 @ f4bec41: x = (50 + 10 + 5) * 1 = 65;
    // roll 32 restores 100 * 32/65 onto 10; a roll at x fails and
    // leaves the charge unchanged; big souls clamp at the maximum.
    @Test
    void rechargeFromGemAppliesRolledAmountOnlyOnSuccess() {
        ItemUnit unit = new ItemUnit("test_item", null, 1);
        unit.setEnchantmentCharge(10f);
        RechargeRules.RechargeAttempt attempt =
            EnchantmentChargeRules.rechargeFromGem(unit, 100f, 100, 50f, 50f, 50f, 1f, 32);
        assertTrue(attempt.success());
        assertEquals(10f + 100f * 32f / 65f, attempt.newCharge(), 1e-4);
        assertEquals(attempt.newCharge(), unit.getEnchantmentCharge(), 1e-4);

        RechargeRules.RechargeAttempt fail =
            EnchantmentChargeRules.rechargeFromGem(unit, 100f, 100, 50f, 50f, 50f, 1f, 65);
        assertFalse(fail.success());
        assertEquals(attempt.newCharge(), unit.getEnchantmentCharge(), 1e-4);

        unit.setEnchantmentCharge(90f);
        RechargeRules.RechargeAttempt capped =
            EnchantmentChargeRules.rechargeFromGem(unit, 100f, 1000, 50f, 50f, 50f, 1f, 64);
        assertTrue(capped.success());
        assertEquals(100f, capped.newCharge(), 1e-6);
        assertEquals(100f, unit.getEnchantmentCharge(), 1e-6);

        assertFalse(EnchantmentChargeRules.rechargeFromGem(null, 100f, 100, 50f, 50f, 50f, 1f, 0).success());
    }

    // The pools are separate fields (cellref.hpp:59-69 @ f4bec41):
    // charge drain/recharge never move condition, and condition wear
    // never moves enchantment charge — including at broken zero.
    @Test
    void chargeOpsLeaveConditionPoolAloneAndViceVersa() {
        EsmObject sword = weapon("test sword", 1, 100);
        ItemUnit unit = new ItemUnit(sword.id, sword, 1);
        unit.setCondition(40);
        unit.setEnchantmentCharge(77f);
        EsmEnchantment enchantment = enchantment(EsmEnchantment.WHEN_STRIKES, 20, 77);
        assertTrue(EnchantmentChargeRules.spend(unit, enchantment, NO_MGEF, 16, false));
        assertEquals(61f, unit.getEnchantmentCharge(), 1e-6);
        assertEquals(40, unit.getCharge());
        assertEquals(40, unit.condition());
        assertFalse(unit.isBroken());

        EnchantmentChargeRules.rechargeByAmount(unit, 77f, 9f);
        assertEquals(70f, unit.getEnchantmentCharge(), 1e-6);
        assertEquals(40, unit.condition());

        // combat.cpp:434-436 @ f4bec41: a 10-damage hit wears 1.
        WearRules.applyWeaponWear(unit, 10.0, true);
        assertEquals(39, unit.condition());
        assertEquals(70f, unit.getEnchantmentCharge(), 1e-6);

        unit.setCondition(0);
        assertTrue(unit.isBroken());
        assertTrue(EnchantmentChargeRules.spend(unit, enchantment, NO_MGEF, 16, false));
        assertEquals(54f, unit.getEnchantmentCharge(), 1e-6);
        assertEquals(0, unit.condition());
        assertTrue(unit.isBroken());
    }
}

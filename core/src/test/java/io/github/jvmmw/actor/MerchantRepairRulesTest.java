package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.ItemUnit;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Merchant repair service model: the upstream price
 * (merchantrepair.cpp:69-83 @ f4bec41) is 0 for items that never
 * list — full condition, no item health, zero maximum — and the
 * floored formula only for damaged items; one click repairs one
 * item to full (:147-170) and refuses, changing nothing, when
 * the price beats the player's gold (:151-153).
 */
class MerchantRepairRulesTest {

    private static EsmObject weapon(String id, int weaponType, int health, int value) {
        EsmObject obj = new EsmObject();
        obj.id = id;
        obj.rec = "WEAP";
        obj.weaponType = weaponType;
        obj.weaponHealth = health;
        obj.value = value;
        return obj;
    }

    private static EsmObject armor(String id, int health, int value) {
        EsmObject obj = new EsmObject();
        obj.id = id;
        obj.rec = "ARMO";
        obj.armorType = EsmObject.ARMO_CUIRASS;
        obj.armorHealth = health;
        obj.value = value;
        return obj;
    }

    private static ItemUnit unit(EsmObject obj, int condition) {
        ItemUnit unit = new ItemUnit(obj.id, obj, 1);
        unit.setCondition(condition);
        return unit;
    }

    @Test
    void fullConditionPricesZeroAndRefuses() {
        EsmObject sword = weapon("test sword", 1, 1000, 100);
        // Explicit full reading and the -1 untouched sentinel both refuse.
        assertEquals(0, MerchantRepairRules.priceFor(sword, 1000));
        assertEquals(0, MerchantRepairRules.priceFor(sword, -1));
        assertEquals(0, MerchantRepairRules.priceFor(1000, 1000, 100));
        assertFalse(MerchantRepairRules.isRepairable(sword, 1000));

        ItemUnit fresh = new ItemUnit(sword.id, sword, 1); // charge -1 reads as full
        assertEquals(0, MerchantRepairRules.priceFor(fresh));
        MerchantRepairRules.Result refused = MerchantRepairRules.repairOne(fresh, 10_000);
        assertFalse(refused.repaired());
        assertEquals(MerchantRepairRules.Refusal.NOT_REPAIRABLE, refused.refusal());
        assertEquals(0, refused.price());
        assertEquals(10_000, refused.goldAfter());
        assertEquals(-1, fresh.getCharge()); // untouched, sentinel included
    }

    @Test
    void priceScalesWithMissingCondition() {
        EsmObject sword = weapon("test sword", 1, 1000, 100);
        // p = 100, r = (int)(1000/100) = 10; price = missing / 10, floored at 1.
        assertEquals(10, MerchantRepairRules.priceFor(sword, 900));
        assertEquals(60, MerchantRepairRules.priceFor(sword, 400));
        assertEquals(60, MerchantRepairRules.priceFor(1000, 400, 100));
        // Tiny damage on a cheap item floors at 1 (damaged items only).
        assertEquals(1, MerchantRepairRules.priceFor(weapon("test dagger", 0, 10, 1), 9));
        // Zero value: p = 1, r = 1000, x = (int)(600/1000) = 0 -> 1.
        assertEquals(1, MerchantRepairRules.priceFor(weapon("test club", 1, 1000, 0), 400));
        // Armor: p = 10000, r = max(1, (int)(100/10000)) = 1, missing 50 -> 50.
        assertEquals(50, MerchantRepairRules.priceFor(armor("test plate", 100, 10_000), 50));
    }

    @Test
    void brokenItemRepairsAtFullMissingPrice() {
        ItemUnit broken = unit(weapon("test sword", 1, 1000, 100), 0);
        assertTrue(broken.isBroken());
        assertTrue(MerchantRepairRules.isRepairable(broken));
        // Missing the whole pool: (int)(1000/10) = 100.
        assertEquals(100, MerchantRepairRules.priceFor(broken));

        MerchantRepairRules.Result done = MerchantRepairRules.repairOne(broken, 100);
        assertTrue(done.repaired());
        assertEquals(MerchantRepairRules.Refusal.NONE, done.refusal());
        assertEquals(100, done.price());
        assertEquals(0, done.goldAfter());
        assertEquals(0, done.conditionBefore());
        assertEquals(1000, done.conditionAfter());
        assertEquals(1000, broken.condition());
        assertEquals(1000, broken.getCharge());
    }

    @Test
    void nonConditionItemsAreExcluded() {
        EsmObject shirt = new EsmObject();
        shirt.id = "test shirt";
        shirt.rec = "CLOT";
        shirt.clothType = EsmObject.CLOT_SHIRT;
        EsmObject misc = new EsmObject();
        misc.id = "test misc";
        misc.rec = "MISC";
        // Ammunition weapons carry no item health (types 0-10 only).
        ItemUnit arrow = unit(weapon("test arrow", 12, 100, 100), 0);
        ItemUnit deadPool = unit(weapon("test sword", 1, 0, 100), 0);
        ItemUnit unresolved = new ItemUnit("test sword", null, 1);

        for (ItemUnit unit : List.of(unit(shirt, 0), unit(misc, 0), arrow, deadPool, unresolved)) {
            assertFalse(MerchantRepairRules.isRepairable(unit));
            assertEquals(0, MerchantRepairRules.priceFor(unit));
            MerchantRepairRules.Result refused = MerchantRepairRules.repairOne(unit, 10_000);
            assertFalse(refused.repaired());
            assertEquals(MerchantRepairRules.Refusal.NOT_REPAIRABLE, refused.refusal());
        }
        assertEquals(0, MerchantRepairRules.priceFor((EsmObject) null, 0));
        assertEquals(0, MerchantRepairRules.priceFor(0, 0, 100));
    }

    @Test
    void repairableUnitsListDamagedConditionCarriersInOrder() {
        ItemUnit full = unit(weapon("test sword", 1, 1000, 100), 1000);
        ItemUnit damaged = unit(weapon("test sword", 1, 1000, 100), 400);
        ItemUnit brokenArmor = unit(armor("test plate", 100, 1000), 0);
        EsmObject shirtObj = new EsmObject();
        shirtObj.id = "test shirt";
        shirtObj.rec = "CLOT";
        shirtObj.clothType = EsmObject.CLOT_SHIRT;
        ItemUnit shirt = unit(shirtObj, 0);

        List<ItemUnit> listed = MerchantRepairRules.repairableUnits(
            java.util.Arrays.asList(full, null, damaged, shirt, brokenArmor, unresolved()));
        assertEquals(2, listed.size());
        assertSame(damaged, listed.get(0));
        assertSame(brokenArmor, listed.get(1));

        List<MerchantRepairRules.Quote> quotes = MerchantRepairRules.quotes(
            List.of(full, damaged, brokenArmor), null);
        assertEquals(2, quotes.size());
        assertEquals(60, quotes.get(0).price());
        assertEquals(400, quotes.get(0).condition());
        assertEquals(1000, quotes.get(0).maxCondition());
        // Armor: p = 1000, r = max(1, (int)(100/1000)) = 1, missing 100 -> 100.
        assertEquals(100, quotes.get(1).price());
    }

    private static ItemUnit unresolved() {
        return new ItemUnit("test sword", null, 1);
    }

    @Test
    void insufficientGoldRefusesWithoutChanges() {
        ItemUnit damaged = unit(weapon("test sword", 1, 1000, 100), 400); // price 60
        MerchantRepairRules.Result refused = MerchantRepairRules.repairOne(damaged, 59);
        assertFalse(refused.repaired());
        assertEquals(MerchantRepairRules.Refusal.INSUFFICIENT_GOLD, refused.refusal());
        assertEquals(60, refused.price());
        assertEquals(59, refused.goldAfter());
        assertEquals(400, refused.conditionBefore());
        assertEquals(400, refused.conditionAfter());
        assertEquals(400, damaged.condition());
        assertEquals(400, damaged.getCharge());

        // Exact gold succeeds and leaves none.
        MerchantRepairRules.Result done = MerchantRepairRules.repairOne(damaged, 60);
        assertTrue(done.repaired());
        assertEquals(0, done.goldAfter());
        assertEquals(1000, damaged.condition());
    }

    @Test
    void barterOfferScalesPriceAndRepairIsPerItem() {
        ItemUnit damaged = unit(weapon("test sword", 1, 1000, 100), 400); // base 60
        ItemUnit sibling = unit(weapon("test axe", 1, 1000, 100), 400);

        assertEquals(120, MerchantRepairRules.offeredPrice(damaged, base -> base * 2));
        assertEquals(0, MerchantRepairRules.offeredPrice(damaged, base -> -5)); // clamped
        assertEquals(60, MerchantRepairRules.offeredPrice(damaged, null));

        MerchantRepairRules.Result refused = MerchantRepairRules.repairOne(damaged, 119, base -> base * 2);
        assertFalse(refused.repaired());
        assertEquals(120, refused.price());

        MerchantRepairRules.Result done = MerchantRepairRules.repairOne(damaged, 120, base -> base * 2);
        assertTrue(done.repaired());
        assertEquals(120, done.price());
        assertEquals(0, done.goldAfter());
        // Per-item only (merchantrepair.cpp:147-170): the sibling is untouched.
        assertEquals(400, sibling.condition());
    }
}

package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.ItemUnit;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Item condition wear {@code (WearRules)} and the per-unit condition
 * model on {@code ItemUnit}: swing wear is max(1,
 * int(fWeaponDamageMult * damage)) with a miss zeroing damage first
 * (combat.cpp:410-444 @ f4bec41), shield wear is the int-cast blocked
 * damage (combat.cpp:150-156 @ f4bec41), and armor wear is the
 * floored armor gap clamped to the record pool
 * (combat/local.lua:178-192 and globalcontroller.lua:27 @ f4bec41).
 */
class WearRulesTest {
    private static EsmObject weapon(String id, int weaponType, int health) {
        EsmObject obj = new EsmObject();
        obj.id = id;
        obj.rec = "WEAP";
        obj.weaponType = weaponType;
        obj.weaponHealth = health;
        return obj;
    }

    private static EsmObject armor(String id, int health) {
        EsmObject obj = new EsmObject();
        obj.id = id;
        obj.rec = "ARMO";
        obj.armorType = EsmObject.ARMO_CUIRASS;
        obj.armorHealth = health;
        return obj;
    }

    private static EsmObject clothes(String id) {
        EsmObject obj = new EsmObject();
        obj.id = id;
        obj.rec = "CLOT";
        obj.clothType = EsmObject.CLOT_SHIRT;
        return obj;
    }

    private static ItemUnit unit(EsmObject obj) {
        return new ItemUnit(obj.id, obj, 1);
    }

    // combat.cpp:434-436 @ f4bec41: wear is max(1, int(0.1 * damage)).
    @Test
    void weaponSwingWearAmounts() {
        ItemUnit sword = unit(weapon("test sword", 1, 100));
        // int(0.1 * 10) = 1
        WearRules.Result hit10 = WearRules.weaponWear(sword, 10.0, true);
        assertEquals(100, hit10.conditionBefore());
        assertEquals(99, hit10.conditionAfter());
        assertEquals(1, hit10.wear());
        assertTrue(hit10.applies());
        assertFalse(hit10.broken());
        // int(0.1 * 37.5) = int(3.75) = 3
        assertEquals(3, WearRules.weaponWear(sword, 37.5, true).wear());
        assertEquals(97, WearRules.weaponWear(sword, 37.5, true).conditionAfter());
        // int(0.1 * 5) = 0, floored to 1 by the std::max arm.
        assertEquals(1, WearRules.weaponWear(sword, 5.0, true).wear());
        // Pure reads never write back: the sentinel stays untouched.
        assertEquals(-1, sword.getCharge());
    }

    // combat.cpp:415-416 and :248 @ f4bec41: a miss zeroes damage,
    // so the floor of 1 is the whole wear.
    @Test
    void weaponMissWearIsOne() {
        ItemUnit sword = unit(weapon("test sword", 1, 100));
        WearRules.Result miss = WearRules.weaponWear(sword, 999.0, false);
        assertEquals(99, miss.conditionAfter());
        assertEquals(1, miss.wear());
        assertTrue(miss.applies());
        assertFalse(miss.broken());
    }

    // combat.cpp:441-442 @ f4bec41: at zero the weapon breaks and
    // the caller unequips it; the condition itself clamps at 0.
    @Test
    void weaponBreaksAtZero() {
        ItemUnit sword = unit(weapon("test sword", 1, 100));
        sword.setCharge(2);
        WearRules.Result result = WearRules.applyWeaponWear(sword, 1000.0, true);
        assertEquals(2, result.conditionBefore());
        assertEquals(0, result.conditionAfter());
        assertEquals(2, result.wear());
        assertTrue(result.broken());
        assertEquals(0, sword.getCharge());
        assertTrue(sword.isBroken());
        assertTrue(WearRules.isBroken(sword));
        assertEquals(0.0, sword.normalizedCondition(), 1e-9);
        // Swinging a broken weapon wears nothing more, stays broken.
        WearRules.Result again = WearRules.applyWeaponWear(sword, 10.0, true);
        assertEquals(0, again.wear());
        assertTrue(again.broken());
        assertFalse(again.applies());
    }

    // combat.cpp:153 @ f4bec41: shieldhealth -= min(shieldhealth,
    // int(damage)). Sub-1 damage truncates to no wear at all.
    @Test
    void shieldBlockWearAmounts() {
        ItemUnit shield = unit(armor("test shield", 100));
        shield.obj.armorType = EsmObject.ARMO_SHIELD;
        WearRules.Result blocked = WearRules.applyShieldWear(shield, 10.9);
        assertEquals(90, blocked.conditionAfter());
        assertEquals(10, blocked.wear());
        assertEquals(90, shield.getCharge());

        ItemUnit fresh = unit(armor("test shield", 100));
        fresh.obj.armorType = EsmObject.ARMO_SHIELD;
        WearRules.Result graze = WearRules.applyShieldWear(fresh, 0.5);
        assertEquals(100, graze.conditionAfter());
        assertEquals(0, graze.wear());
        assertFalse(graze.applies());
        // Undamaged: the raw charge (sentinel included) is untouched.
        assertEquals(-1, fresh.getCharge());

        ItemUnit wornOut = unit(armor("test shield", 100));
        wornOut.obj.armorType = EsmObject.ARMO_SHIELD;
        wornOut.setCharge(5);
        WearRules.Result cap = WearRules.applyShieldWear(wornOut, 100.0);
        assertEquals(0, cap.conditionAfter());
        assertTrue(cap.broken());
    }

    // combat/local.lua:182 @ f4bec41: floor(75.2 - 100) = -25;
    // globalcontroller.lua:27 @ f4bec41: clamp to [0, health].
    @Test
    void armorWearAmountsAndClamps() {
        ItemUnit cuirass = unit(armor("test cuirass", 100));
        WearRules.Result result = WearRules.armorWear(cuirass, 100.0, 75.2);
        assertEquals(100, result.conditionBefore());
        assertEquals(75, result.conditionAfter());
        assertEquals(25, result.wear());
        assertTrue(result.applies());
        assertFalse(result.broken());

        // No reduction, no wear: the piece is unchanged.
        WearRules.Result noGap = WearRules.armorWear(cuirass, 100.0, 100.0);
        assertEquals(0, noGap.wear());
        assertFalse(noGap.applies());

        // Clamped at zero and flagged broken; write-back lands on 0.
        cuirass.setCharge(10);
        WearRules.Result capped = WearRules.applyArmorWear(cuirass, 100.0, 75.2);
        assertEquals(0, capped.conditionAfter());
        assertTrue(capped.broken());
        assertEquals(0, cuirass.getCharge());
        assertTrue(cuirass.isBroken());
    }

    // Items without condition (clothes, ammo, unresolved records)
    // never wear and never break, whatever the event.
    @Test
    void undamagedItemsUnchanged() {
        ItemUnit shirt = unit(clothes("test shirt"));
        assertFalse(shirt.hasCondition());
        WearRules.Result[] results = {
            WearRules.applyWeaponWear(shirt, 50.0, true),
            WearRules.applyShieldWear(shirt, 50.0),
            WearRules.applyArmorWear(shirt, 100.0, 10.0),
        };
        for (WearRules.Result result : results) {
            assertFalse(result.applies());
            assertFalse(result.broken());
            assertEquals(0, result.wear());
        }
        assertEquals(-1, shirt.getCharge());
        assertFalse(shirt.isBroken());

        // Ammunition (weapon types 12-13) carries no condition.
        ItemUnit arrows = unit(weapon("test arrow", 12, 100));
        assertFalse(arrows.hasCondition());
        assertFalse(WearRules.applyWeaponWear(arrows, 50.0, true).applies());
        assertEquals(-1, arrows.getCharge());

        // A null unit computes to a harmless no-op result.
        WearRules.Result none = WearRules.weaponWear(null, 50.0, true);
        assertFalse(none.applies());
        assertFalse(none.broken());
        assertEquals(0, none.conditionAfter());
    }

    // class.cpp:86-92 @ f4bec41: the -1 sentinel reads as the
    // record maximum until real wear materializes the charge.
    @Test
    void sentinelReadsFullThenMaterializes() {
        ItemUnit sword = unit(weapon("test sword", 1, 100));
        assertEquals(100, sword.condition());
        assertEquals(1.0, sword.normalizedCondition(), 1e-9);
        WearRules.applyWeaponWear(sword, 10.0, true);
        assertEquals(99, sword.getCharge());
        assertEquals(99, sword.condition());
        assertEquals(0.99, sword.normalizedCondition(), 1e-9);
        sword.setCharge(50);
        assertEquals(0.5, sword.normalizedCondition(), 1e-9);
    }

    // The event dispatch routes each kind to its own arithmetic.
    @Test
    void eventDispatch() {
        ItemUnit sword = unit(weapon("test sword", 1, 100));
        WearRules.Result swing = WearRules.wear(sword, WearRules.Event.WEAPON_SWING,
            37.5, true, 0.0, 0.0);
        assertEquals(97, swing.conditionAfter());

        ItemUnit shield = unit(armor("test shield", 100));
        WearRules.Result block = WearRules.wear(shield, WearRules.Event.SHIELD_BLOCK,
            10.9, true, 0.0, 0.0);
        assertEquals(90, block.conditionAfter());

        ItemUnit cuirass = unit(armor("test cuirass", 100));
        WearRules.Result hit = WearRules.wear(cuirass, WearRules.Event.ARMOR_HIT,
            0.0, true, 100.0, 75.2);
        assertEquals(75, hit.conditionAfter());

        WearRules.Result noEvent = WearRules.wear(sword, null, 10.0, true, 0.0, 0.0);
        assertFalse(noEvent.applies());
    }

    // ItemUnit condition model gates and clamps (class.cpp:81-104
    // @ f4bec41): weapons 0-10 and armor carry condition, a zero
    // maximum reads normalized 0 and broken, writes clamp.
    @Test
    void conditionModelGatesAndClamps() {
        ItemUnit sword = unit(weapon("test sword", 1, 100));
        assertTrue(sword.hasCondition());
        assertEquals(100, sword.maxCondition());
        sword.setCondition(250);
        assertEquals(100, sword.getCharge());
        sword.setCondition(-5);
        assertEquals(0, sword.getCharge());
        assertTrue(sword.isBroken());

        ItemUnit plate = unit(armor("test plate", 80));
        assertTrue(plate.hasCondition());
        assertEquals(80, plate.maxCondition());

        ItemUnit dead = unit(weapon("test sword", 1, 0));
        assertTrue(dead.hasCondition());
        assertEquals(0, dead.condition());
        assertEquals(0.0, dead.normalizedCondition(), 1e-9);
        assertTrue(dead.isBroken());

        ItemUnit unresolved = new ItemUnit("test sword", null, 1);
        assertFalse(unresolved.hasCondition());
        assertEquals(0, unresolved.maxCondition());
        assertFalse(unresolved.isBroken());
        // Without condition, setCondition keeps plain charge semantics.
        unresolved.setCondition(7);
        assertEquals(7, unresolved.getCharge());
    }
}

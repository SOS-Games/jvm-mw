package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EquipRules;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.ItemUnit;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * NPC victim gear wear ({@code GearWearRules}): the armor amounts
 * ride {@code WearRules} (combat.cpp:150-156, :410-444 @ f4bec41);
 * here the routing is pinned — the unarmed-creature exemption
 * (combat/local.lua:190-193 @ f4bec41, setting default false in
 * common.lua:35), the weighted slot pick with no shield
 * redistribution (common.lua:36 @ f4bec41), and the picked piece
 * taking floor(after - before) clamped to its record pool
 * (combat/local.lua:182 and globalcontroller.lua:27 @ f4bec41).
 */
class GearWearRulesTest {
    private static EsmObject armor(String id, int armorType, int health) {
        EsmObject obj = new EsmObject();
        obj.id = id;
        obj.rec = "ARMO";
        obj.armorType = armorType;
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

    // combat/local.lua:190-193 @ f4bec41: only the unarmed creature
    // (no weapon, no ammo) is exempt from wearing victim armor.
    @Test
    void unarmedCreatureArmorGate() {
        assertFalse(GearWearRules.armorWearApplies(true, false, false));
        // An armed creature (weapon or ammo in the lua attack) wears.
        assertTrue(GearWearRules.armorWearApplies(true, true, false));
        assertTrue(GearWearRules.armorWearApplies(true, false, true));
        assertTrue(GearWearRules.armorWearApplies(true, true, true));
        // Unarmed people (hand-to-hand) wear armor normally.
        assertTrue(GearWearRules.armorWearApplies(false, false, false));
        assertTrue(GearWearRules.armorWearApplies(false, true, false));
    }

    // combat/local.lua:132-164,182 @ f4bec41: roll 0-29 picks the
    // cuirass; it takes floor(75.2 - 100) = -25 condition.
    @Test
    void pickedCuirassWearsTheGap() {
        ItemUnit cuirass = unit(armor("test cuirass", EsmObject.ARMO_CUIRASS, 100));
        Map<Integer, ItemUnit> worn = new HashMap<>();
        worn.put(EquipRules.SLOT_CUIRASS, cuirass);

        GearWearRules.ArmorWearOutcome outcome =
            GearWearRules.applyArmorWear(worn, 10, false, 100.0, 75.2);

        assertEquals(EquipRules.SLOT_CUIRASS, outcome.slot());
        assertSame(cuirass, outcome.unit());
        assertEquals(100, outcome.result().conditionBefore());
        assertEquals(75, outcome.result().conditionAfter());
        assertEquals(25, outcome.result().wear());
        assertTrue(outcome.result().applies());
        assertFalse(outcome.result().broken());
        assertEquals(75, cuirass.getCharge());
    }

    // combat/local.lua:145-165 and common.lua:36 @ f4bec41: with no
    // redistribution, a 90+ roll against a shieldless victim lands
    // on the empty shield slot and wears nothing.
    @Test
    void shieldRollWithoutShieldWearsNothing() {
        ItemUnit cuirass = unit(armor("test cuirass", EsmObject.ARMO_CUIRASS, 100));
        Map<Integer, ItemUnit> worn = new HashMap<>();
        worn.put(EquipRules.SLOT_CUIRASS, cuirass);

        GearWearRules.ArmorWearOutcome outcome =
            GearWearRules.applyArmorWear(worn, 92, false, 100.0, 75.2);

        assertEquals(EquipRules.SLOT_CARRIED_LEFT, outcome.slot());
        assertNull(outcome.unit());
        assertFalse(outcome.result().applies());
        assertEquals(0, outcome.result().wear());
        // The untouched sentinel stays untouched.
        assertEquals(-1, cuirass.getCharge());
    }

    // The shield slot is in the pick table (local.lua:54,136-145
    // @ f4bec41): an unblocked hit rolling 90+ wears the shield
    // piece through the same armor path.
    @Test
    void shieldSlotPieceWearsOnArmorRoll() {
        ItemUnit shield = unit(armor("test shield", EsmObject.ARMO_SHIELD, 100));
        Map<Integer, ItemUnit> worn = new HashMap<>();
        worn.put(EquipRules.SLOT_CARRIED_LEFT, shield);

        GearWearRules.ArmorWearOutcome outcome =
            GearWearRules.applyArmorWear(worn, 95, true, 100.0, 75.2);

        assertEquals(EquipRules.SLOT_CARRIED_LEFT, outcome.slot());
        assertSame(shield, outcome.unit());
        assertEquals(75, shield.getCharge());
        assertEquals(75, outcome.result().conditionAfter());
    }

    // No armor reduction, no wear: the picked piece is unchanged
    // and its raw charge (sentinel included) is untouched.
    @Test
    void noGapNoWear() {
        ItemUnit cuirass = unit(armor("test cuirass", EsmObject.ARMO_CUIRASS, 100));
        Map<Integer, ItemUnit> worn = Map.of(EquipRules.SLOT_CUIRASS, cuirass);

        GearWearRules.ArmorWearOutcome outcome =
            GearWearRules.applyArmorWear(worn, 10, false, 100.0, 100.0);

        assertSame(cuirass, outcome.unit());
        assertFalse(outcome.result().applies());
        assertEquals(0, outcome.result().wear());
        assertEquals(-1, cuirass.getCharge());
    }

    // globalcontroller.lua:27-32 @ f4bec41: the delta clamps at
    // zero and flags the piece broken; the caller unequips it
    // (that side effect stays in the mannequin, as in WearRules).
    @Test
    void pickedPieceBreaksAtZero() {
        ItemUnit cuirass = unit(armor("test cuirass", EsmObject.ARMO_CUIRASS, 100));
        cuirass.setCharge(10);
        Map<Integer, ItemUnit> worn = Map.of(EquipRules.SLOT_CUIRASS, cuirass);

        GearWearRules.ArmorWearOutcome outcome =
            GearWearRules.applyArmorWear(worn, 10, false, 100.0, 75.2);

        assertEquals(0, outcome.result().conditionAfter());
        assertTrue(outcome.result().broken());
        assertEquals(0, cuirass.getCharge());
        assertTrue(cuirass.isBroken());
        assertTrue(WearRules.isBroken(cuirass));
    }

    // Non-armor pieces and absent gear never wear: a shirt in the
    // picked slot, an unarmored victim (empty map, as a creature
    // or bare NPC presents), and a null map all compute to a
    // harmless no-op outcome.
    @Test
    void nonArmorAndAbsentGearUnchanged() {
        ItemUnit shirt = unit(clothes("test shirt"));
        Map<Integer, ItemUnit> worn = Map.of(EquipRules.SLOT_CUIRASS, shirt);

        GearWearRules.ArmorWearOutcome shirtOutcome =
            GearWearRules.applyArmorWear(worn, 10, false, 100.0, 10.0);
        assertNull(shirtOutcome.unit());
        assertFalse(shirtOutcome.result().applies());
        assertEquals(-1, shirt.getCharge());

        GearWearRules.ArmorWearOutcome emptyOutcome =
            GearWearRules.applyArmorWear(Map.of(), 10, false, 100.0, 10.0);
        assertNull(emptyOutcome.unit());
        assertFalse(emptyOutcome.result().applies());

        GearWearRules.ArmorWearOutcome nullOutcome =
            GearWearRules.applyArmorWear(null, 10, false, 100.0, 10.0);
        assertNull(nullOutcome.unit());
        assertFalse(nullOutcome.result().applies());
        assertFalse(nullOutcome.result().broken());
    }

    // class.cpp:86-92 @ f4bec41 via ItemUnit: the -1 sentinel
    // reads as the record maximum, then real wear materializes
    // the charge (floor(97.5 - 100) = -3).
    @Test
    void sentinelReadsFullThenMaterializes() {
        ItemUnit cuirass = unit(armor("test cuirass", EsmObject.ARMO_CUIRASS, 100));
        Map<Integer, ItemUnit> worn = Map.of(EquipRules.SLOT_CUIRASS, cuirass);

        GearWearRules.ArmorWearOutcome outcome =
            GearWearRules.applyArmorWear(worn, 10, false, 100.0, 97.5);

        assertEquals(100, outcome.result().conditionBefore());
        assertEquals(97, outcome.result().conditionAfter());
        assertEquals(97, cuirass.getCharge());
    }
}

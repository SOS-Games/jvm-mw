package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** EquipRules slot mapping, ring order, shield rules, swaps, and prune. */
class EquipRulesTest {
    private static EsmObject armor(String id, int type) {
        EsmObject obj = new EsmObject();
        obj.rec = "ARMO";
        obj.id = id;
        obj.armorType = type;
        return obj;
    }

    private static EsmObject cloth(String id, int type) {
        EsmObject obj = new EsmObject();
        obj.rec = "CLOT";
        obj.id = id;
        obj.clothType = type;
        return obj;
    }

    private static EsmObject weapon(String id, int type) {
        EsmObject obj = new EsmObject();
        obj.rec = "WEAP";
        obj.id = id;
        obj.weaponType = type;
        return obj;
    }

    private static Map<String, Integer> counts(Object... entries) {
        Map<String, Integer> result = new LinkedHashMap<>();
        for (int i = 0; i < entries.length; i += 2) {
            result.put((String) entries[i], (Integer) entries[i + 1]);
        }
        return result;
    }

    @Test
    void slotNamesCoverAllSlots() {
        assertEquals(19, EquipRules.SLOT_NAMES.length);
        assertEquals("Helmet", EquipRules.SLOT_NAMES[EquipRules.SLOT_HELMET]);
        assertEquals("LeftRing", EquipRules.SLOT_NAMES[EquipRules.SLOT_LEFT_RING]);
        assertEquals("RightRing", EquipRules.SLOT_NAMES[EquipRules.SLOT_RIGHT_RING]);
        assertEquals("CarriedRight", EquipRules.SLOT_NAMES[EquipRules.SLOT_CARRIED_RIGHT]);
        assertEquals("CarriedLeft", EquipRules.SLOT_NAMES[EquipRules.SLOT_CARRIED_LEFT]);
        assertEquals("Ammunition", EquipRules.SLOT_NAMES[EquipRules.SLOT_AMMUNITION]);
        assertEquals(18, EquipRules.SLOT_AMMUNITION);
    }

    @Test
    void armorSlotsByType() {
        int[] expected = {0, 1, 3, 4, 2, 7, 5, 6, 17, 5, 6};
        for (int type = 0; type < expected.length; type++) {
            assertEquals(expected[type], EquipRules.slotFor(armor("a", type)), "armor " + type);
        }
        assertEquals(-1, EquipRules.slotFor(armor("a", -1)));
        assertEquals(-1, EquipRules.slotFor(armor("a", 11)));
    }

    @Test
    void clothingSlotsByType() {
        int[] expected = {9, 7, 8, 15, 11, 6, 5, 10, 12, 14};
        for (int type = 0; type < expected.length; type++) {
            assertEquals(expected[type], EquipRules.slotFor(cloth("c", type)), "cloth " + type);
        }
        assertEquals(-1, EquipRules.slotFor(cloth("c", -1)));
        assertEquals(-1, EquipRules.slotFor(cloth("c", 10)));
    }

    @Test
    void weaponSlotsAndKinds() {
        for (int type = 0; type <= 11; type++) {
            assertEquals(EquipRules.SLOT_CARRIED_RIGHT,
                EquipRules.slotFor(weapon("w", type)), "weapon " + type);
        }
        assertEquals(EquipRules.SLOT_AMMUNITION, EquipRules.slotFor(weapon("w", 12)));
        assertEquals(EquipRules.SLOT_AMMUNITION, EquipRules.slotFor(weapon("w", 13)));
        assertEquals(-1, EquipRules.slotFor(weapon("w", -1)));
        assertEquals(-1, EquipRules.slotFor(weapon("w", 14)));

        int[] twoHanded = {2, 4, 5, 6, 8, 9, 10};
        for (int type = 0; type <= 13; type++) {
            boolean want = false;
            for (int t : twoHanded) {
                want |= type == t;
            }
            assertEquals(want, EquipRules.isTwoHanded(type), "two-handed " + type);
            assertEquals(type == 12 || type == 13, EquipRules.isAmmo(type), "ammo " + type);
            assertEquals(type == 11, EquipRules.isThrown(type), "thrown " + type);
        }
    }

    @Test
    void nonEquippableHasNoSlot() {
        EsmObject misc = new EsmObject();
        misc.rec = "MISC";
        misc.id = "junk";
        assertEquals(-1, EquipRules.slotFor(misc));
        assertEquals(-1, EquipRules.slotFor((EsmObject) null));
        assertFalse(EquipRules.canEquip(new HashMap<>(), misc));
        assertFalse(EquipRules.canEquip(new HashMap<>(), null));
    }

    @Test
    void ringOrderLeftThenRightThenRefuse() {
        Map<String, Integer> owned = counts("ring a", 1, "ring b", 1, "ring c", 1);
        Map<Integer, String> worn = new HashMap<>();
        assertTrue(EquipRules.equip(owned, worn, "ring a", cloth("ring a", EsmObject.CLOT_RING)));
        assertEquals("ring a", worn.get(EquipRules.SLOT_LEFT_RING));
        assertTrue(EquipRules.equip(owned, worn, "Ring B", cloth("ring b", EsmObject.CLOT_RING)));
        assertEquals("ring b", worn.get(EquipRules.SLOT_RIGHT_RING));
        assertFalse(EquipRules.equip(owned, worn, "ring c", cloth("ring c", EsmObject.CLOT_RING)));
        assertEquals(2, worn.size());
        assertFalse(EquipRules.canEquip(worn, cloth("ring c", EsmObject.CLOT_RING)));
    }

    @Test
    void shieldUnequipsTwoHandedWorn() {
        Map<String, Integer> owned = counts("claymore", 1, "shield", 1);
        Map<Integer, String> worn = new HashMap<>();
        assertTrue(EquipRules.equip(owned, worn, "claymore", weapon("claymore", 2)));
        assertTrue(EquipRules.equip(owned, worn, "shield", armor("shield", EsmObject.ARMO_SHIELD)));
        assertEquals("shield", worn.get(EquipRules.SLOT_CARRIED_LEFT));
        assertFalse(worn.containsKey(EquipRules.SLOT_CARRIED_RIGHT));
    }

    @Test
    void twoHandedUnequipsShieldWorn() {
        Map<String, Integer> owned = counts("claymore", 1, "shield", 1);
        Map<Integer, String> worn = new HashMap<>();
        assertTrue(EquipRules.equip(owned, worn, "shield", armor("shield", EsmObject.ARMO_SHIELD)));
        assertTrue(EquipRules.equip(owned, worn, "claymore", weapon("claymore", 2)));
        assertEquals("claymore", worn.get(EquipRules.SLOT_CARRIED_RIGHT));
        assertFalse(worn.containsKey(EquipRules.SLOT_CARRIED_LEFT));
    }

    @Test
    void shieldAllowedWithOneHandedWorn() {
        Map<String, Integer> owned = counts("dagger", 1, "shield", 1);
        Map<Integer, String> worn = new HashMap<>();
        assertTrue(EquipRules.equip(owned, worn, "dagger", weapon("dagger", 0)));
        assertTrue(EquipRules.equip(owned, worn, "shield", armor("shield", EsmObject.ARMO_SHIELD)));
        assertEquals("shield", worn.get(EquipRules.SLOT_CARRIED_LEFT));
    }

    @Test
    void shieldRulesOnHandBuiltWornMap() {
        Map<Integer, String> withWeapon = new HashMap<>();
        withWeapon.put(EquipRules.SLOT_CARRIED_RIGHT, "claymore");
        assertTrue(EquipRules.canEquip(withWeapon, armor("shield", EsmObject.ARMO_SHIELD)));
        Map<Integer, String> withShield = new HashMap<>();
        withShield.put(EquipRules.SLOT_CARRIED_LEFT, "shield");
        assertTrue(EquipRules.canEquip(withShield, weapon("claymore", 8)));
        assertTrue(EquipRules.canEquip(withShield, weapon("dagger", 0)));
    }

    @Test
    void thrownAndAmmoEquip() {
        Map<String, Integer> owned = counts("throwing star", 1, "iron arrow", 20, "steel bolt", 5);
        Map<Integer, String> worn = new HashMap<>();
        assertTrue(EquipRules.equip(owned, worn, "throwing star", weapon("throwing star", 11)));
        assertEquals("throwing star", worn.get(EquipRules.SLOT_CARRIED_RIGHT));
        // Ammo is carried, never worn: ranged weapons draw it from inventory.
        assertFalse(EquipRules.equip(owned, worn, "iron arrow", weapon("iron arrow", 12)));
        assertFalse(EquipRules.equip(owned, worn, "steel bolt", weapon("steel bolt", 13)));
        assertFalse(worn.containsKey(EquipRules.SLOT_AMMUNITION));
        assertEquals(counts("throwing star", 1, "iron arrow", 20, "steel bolt", 5), owned);
    }

    @Test
    void swapOnOccupiedSlotKeepsCounts() {
        Map<String, Integer> owned = counts("helm a", 1, "helm b", 1);
        Map<Integer, String> worn = new HashMap<>();
        assertTrue(EquipRules.equip(owned, worn, "helm a", armor("helm a", EsmObject.ARMO_HELMET)));
        assertTrue(EquipRules.canEquip(worn, armor("helm b", EsmObject.ARMO_HELMET)));
        assertTrue(EquipRules.equip(owned, worn, "helm b", armor("helm b", EsmObject.ARMO_HELMET)));
        assertEquals("helm b", worn.get(EquipRules.SLOT_HELMET));
        assertEquals(0, EquipRules.wornCount(worn, "helm a"));
        assertEquals(counts("helm a", 1, "helm b", 1), owned);
    }

    @Test
    void equipBeyondOwnedRefused() {
        Map<String, Integer> owned = counts("sword", 1);
        Map<Integer, String> worn = new HashMap<>();
        assertFalse(EquipRules.equip(owned, worn, "missing", weapon("missing", 0)));
        assertTrue(worn.isEmpty());
        assertTrue(EquipRules.equip(owned, worn, "SWORD", weapon("sword", 0)));
        assertEquals("sword", worn.get(EquipRules.SLOT_CARRIED_RIGHT));
        assertFalse(EquipRules.equip(owned, worn, "sword", weapon("sword", 0)));
        assertEquals(1, worn.size());
        assertFalse(EquipRules.equip(null, worn, "sword", weapon("sword", 1)));
        assertFalse(EquipRules.equip(owned, null, "sword", weapon("sword", 1)));
        assertFalse(EquipRules.equip(owned, worn, "sword", null));
    }

    @Test
    void unequipSlotClears() {
        Map<String, Integer> owned = counts("cuirass", 1);
        Map<Integer, String> worn = new HashMap<>();
        assertTrue(EquipRules.equip(owned, worn, "cuirass", armor("cuirass", EsmObject.ARMO_CUIRASS)));
        assertTrue(EquipRules.unequipSlot(worn, EquipRules.SLOT_CUIRASS));
        assertTrue(worn.isEmpty());
        assertFalse(EquipRules.unequipSlot(worn, EquipRules.SLOT_CUIRASS));
        assertFalse(EquipRules.unequipSlot(null, EquipRules.SLOT_CUIRASS));
    }

    @Test
    void pruneAfterCountLossLowestSlotFirst() {
        Map<String, Integer> owned = counts("ring", 2);
        Map<Integer, String> worn = new HashMap<>();
        EsmObject ring = cloth("ring", EsmObject.CLOT_RING);
        assertTrue(EquipRules.equip(owned, worn, "ring", ring));
        assertTrue(EquipRules.equip(owned, worn, "ring", ring));
        assertEquals(2, EquipRules.wornCount(worn, "RING"));
        owned.put("ring", 1);
        assertEquals(1, EquipRules.prune(owned, worn));
        assertFalse(worn.containsKey(EquipRules.SLOT_LEFT_RING));
        assertTrue(EquipRules.isWorn(worn, EquipRules.SLOT_RIGHT_RING, "ring"));
        owned.remove("ring");
        assertEquals(1, EquipRules.prune(owned, worn));
        assertTrue(worn.isEmpty());
        assertEquals(0, EquipRules.prune(null, worn));
        assertEquals(0, EquipRules.prune(owned, null));
    }

    private static ItemUnit unit(String id, EsmObject obj, int count) {
        return new ItemUnit(id, obj, count);
    }

    @Test
    void unitSlotAndRingFromEntry() {
        ItemUnit helm = unit("helm", armor("helm", EsmObject.ARMO_HELMET), 1);
        assertEquals(EquipRules.SLOT_HELMET, EquipRules.slotFor(helm));
        ItemUnit ring = unit("ring", cloth("ring", EsmObject.CLOT_RING), 1);
        assertTrue(EquipRules.isRing(ring));
        assertFalse(EquipRules.isRing(helm));
        assertEquals(-1, EquipRules.slotFor((ItemUnit) null));
        assertEquals(-1, EquipRules.slotFor(unit("x", null, 1)));
        assertFalse(EquipRules.isRing(unit("x", null, 1)));
    }

    @Test
    void equipUnitSwapReturnsDisplaced() {
        ItemUnit helmA = unit("helm a", armor("helm a", EsmObject.ARMO_HELMET), 1);
        ItemUnit helmB = unit("helm b", armor("helm b", EsmObject.ARMO_HELMET), 1);
        Map<Integer, ItemUnit> worn = new HashMap<>();
        assertEquals(List.of(), EquipRules.equipUnit(worn, helmA));
        assertSame(helmA, worn.get(EquipRules.SLOT_HELMET));
        assertEquals(List.of(helmA), EquipRules.equipUnit(worn, helmB));
        assertSame(helmB, worn.get(EquipRules.SLOT_HELMET));
        assertEquals(EquipRules.SLOT_HELMET, EquipRules.targetSlot(worn, helmA));
        assertSame(helmB, EquipRules.unequipUnitSlot(worn, EquipRules.SLOT_HELMET));
        assertNull(EquipRules.unequipUnitSlot(worn, EquipRules.SLOT_HELMET));
        assertNull(EquipRules.unequipUnitSlot(null, EquipRules.SLOT_HELMET));
    }

    @Test
    void equipUnitRefusesSpentConditionPool() {
        EsmObject helmObj = armor("worn helm", EsmObject.ARMO_HELMET);
        helmObj.armorHealth = 50;
        ItemUnit spent = unit("worn helm", helmObj, 1);
        spent.setCondition(0);
        assertTrue(spent.isBroken());
        Map<Integer, ItemUnit> worn = new HashMap<>();
        assertFalse(EquipRules.canEquipUnit(worn, spent));
        assertNull(EquipRules.equipUnit(worn, spent));
        assertTrue(worn.isEmpty());
        // A fresh copy of the same record equips normally.
        ItemUnit fresh = unit("worn helm", helmObj, 1);
        assertTrue(EquipRules.equipUnit(worn, fresh).isEmpty());
        assertSame(fresh, worn.get(EquipRules.SLOT_HELMET));
    }

    @Test
    void equipUnitRingsLeftRightThenRefuse() {
        ItemUnit ringA = unit("ring a", cloth("ring a", EsmObject.CLOT_RING), 1);
        ItemUnit ringB = unit("ring b", cloth("ring b", EsmObject.CLOT_RING), 1);
        ItemUnit ringC = unit("ring c", cloth("ring c", EsmObject.CLOT_RING), 1);
        Map<Integer, ItemUnit> worn = new HashMap<>();
        assertEquals(EquipRules.SLOT_LEFT_RING, EquipRules.targetSlot(worn, ringA));
        assertTrue(EquipRules.equipUnit(worn, ringA).isEmpty());
        assertSame(ringA, worn.get(EquipRules.SLOT_LEFT_RING));
        assertEquals(EquipRules.SLOT_RIGHT_RING, EquipRules.targetSlot(worn, ringB));
        assertTrue(EquipRules.equipUnit(worn, ringB).isEmpty());
        assertEquals(-1, EquipRules.targetSlot(worn, ringC));
        assertNull(EquipRules.equipUnit(worn, ringC));
        assertEquals(2, worn.size());
        assertFalse(EquipRules.canEquipUnit(worn, ringC));
    }

    @Test
    void equipUnitShieldTwoHandedBothWays() {
        ItemUnit claymore = unit("claymore", weapon("claymore", 2), 1);
        ItemUnit shield = unit("shield", armor("shield", EsmObject.ARMO_SHIELD), 1);
        Map<Integer, ItemUnit> worn = new HashMap<>();
        assertTrue(EquipRules.equipUnit(worn, claymore).isEmpty());
        // Shield displaces the two-handed weapon, read off its entry.
        assertEquals(List.of(claymore), EquipRules.equipUnit(worn, shield));
        assertSame(shield, worn.get(EquipRules.SLOT_CARRIED_LEFT));
        assertFalse(worn.containsKey(EquipRules.SLOT_CARRIED_RIGHT));
        // Two-handed weapon displaces the shield back.
        assertEquals(List.of(shield), EquipRules.equipUnit(worn, claymore));
        assertSame(claymore, worn.get(EquipRules.SLOT_CARRIED_RIGHT));
        assertFalse(worn.containsKey(EquipRules.SLOT_CARRIED_LEFT));

        // Hand-built worn map: no marks exist, the entry record decides.
        ItemUnit dagger = unit("dagger", weapon("dagger", 0), 1);
        Map<Integer, ItemUnit> handBuilt = new HashMap<>();
        handBuilt.put(EquipRules.SLOT_CARRIED_RIGHT, dagger);
        assertTrue(EquipRules.equipUnit(handBuilt, shield).isEmpty());
        assertSame(dagger, handBuilt.get(EquipRules.SLOT_CARRIED_RIGHT));
    }

    @Test
    void equipUnitRefusalsChangeNothing() {
        ItemUnit sword = unit("sword", weapon("sword", 0), 1);
        ItemUnit arrow = unit("iron arrow", weapon("iron arrow", 12), 20);
        Map<Integer, ItemUnit> worn = new HashMap<>();
        assertTrue(EquipRules.equipUnit(worn, sword).isEmpty());
        assertTrue(EquipRules.isUnitWorn(worn, sword));
        assertNull(EquipRules.equipUnit(worn, sword)); // already worn
        assertNull(EquipRules.equipUnit(worn, arrow)); // ammo is carried
        assertNull(EquipRules.equipUnit(null, sword));
        assertNull(EquipRules.equipUnit(worn, null));
        assertEquals(1, worn.size());
        assertFalse(EquipRules.canEquipUnit(worn, arrow));
    }

    @Test
    void selectEquipUnitSkipsWornEmptyAndNegative() {
        ItemUnit wornHelm = unit("helm a", armor("helm a", EsmObject.ARMO_HELMET), 1);
        ItemUnit emptyHelm = unit("helm b", armor("helm b", EsmObject.ARMO_HELMET), 0);
        ItemUnit restockHelm = unit("helm c", armor("helm c", EsmObject.ARMO_HELMET), -1);
        ItemUnit spareHelm = unit("helm d", armor("helm d", EsmObject.ARMO_HELMET), 1);
        Map<Integer, ItemUnit> worn = new HashMap<>();
        worn.put(EquipRules.SLOT_HELMET, wornHelm);
        // wornHelm is already worn, empty/restock carry nothing usable.
        assertSame(spareHelm,
            EquipRules.selectEquipUnit(List.of(wornHelm, emptyHelm, restockHelm, spareHelm), worn));
        assertNull(EquipRules.selectEquipUnit(List.of(wornHelm), worn));
        assertNull(EquipRules.selectEquipUnit(null, worn));
    }

    @Test
    void pruneUnitsByStorePresence() {
        ItemUnit helm = unit("helm", armor("helm", EsmObject.ARMO_HELMET), 1);
        ItemUnit ring = unit("ring", cloth("ring", EsmObject.CLOT_RING), 1);
        Map<Integer, ItemUnit> worn = new HashMap<>();
        worn.put(EquipRules.SLOT_HELMET, helm);
        worn.put(EquipRules.SLOT_LEFT_RING, ring);
        Set<ItemUnit> held = Set.of(ring);
        assertEquals(1, EquipRules.pruneUnits(worn, held::contains));
        assertFalse(worn.containsKey(EquipRules.SLOT_HELMET));
        assertSame(ring, worn.get(EquipRules.SLOT_LEFT_RING));
        assertEquals(0, EquipRules.pruneUnits(worn, held::contains));
        assertEquals(0, EquipRules.pruneUnits(null, held::contains));
        assertEquals(0, EquipRules.pruneUnits(worn, null));
    }

    @Test
    void pruneKeepsWornWithinOwned() {
        Map<String, Integer> owned = counts("helm", 1, "boots", 1);
        Map<Integer, String> worn = new HashMap<>();
        assertTrue(EquipRules.equip(owned, worn, "helm", armor("helm", EsmObject.ARMO_HELMET)));
        assertTrue(EquipRules.equip(owned, worn, "boots", armor("boots", EsmObject.ARMO_BOOTS)));
        assertEquals(0, EquipRules.prune(owned, worn));
        assertEquals(2, worn.size());
    }
}

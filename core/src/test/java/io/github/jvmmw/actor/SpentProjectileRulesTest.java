package io.github.jvmmw.actor;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// combat.cpp:296-302 @ f4bec41: a non-enchanted spent projectile joins
// the non-player victim inventory at the fProjectileThrownStoreChance
// roll, whoever fired it; combat.cpp:244-250: a missed hit roll
// returns before that block.
class SpentProjectileRulesTest {

    @Test
    void storesOneUnitOnConnectedHitUnderChance() {
        assertTrue(SpentProjectileRules.shouldStoreInVictimInventory(false, true, false, true, 0f));
        assertTrue(SpentProjectileRules.shouldStoreInVictimInventory(false, true, false, true, 0.249f));
        assertEquals(1, SpentProjectileRules.unitsToStore(false, true, false, true, 0f));
    }

    @Test
    void storesNothingAtOrAboveChance() {
        assertFalse(SpentProjectileRules.shouldStoreInVictimInventory(false, true, false, true, 0.25f));
        assertFalse(SpentProjectileRules.shouldStoreInVictimInventory(false, true, false, true, 0.99f));
        assertEquals(0, SpentProjectileRules.unitsToStore(false, true, false, true, 0.25f));
    }

    @Test
    void storesNothingForPlayerVictimMissEnchantedOrMissingRecord() {
        // victim is the player (combat.cpp:297)
        assertFalse(SpentProjectileRules.shouldStoreInVictimInventory(true, true, false, true, 0f));
        // hit roll missed (combat.cpp:244-250 early return)
        assertFalse(SpentProjectileRules.shouldStoreInVictimInventory(false, false, false, true, 0f));
        // projectile enchantment applied (combat.cpp:297)
        assertFalse(SpentProjectileRules.shouldStoreInVictimInventory(false, true, true, true, 0f));
        // no projectile record to store
        assertFalse(SpentProjectileRules.shouldStoreInVictimInventory(false, true, false, false, 0f));
        assertEquals(0, SpentProjectileRules.unitsToStore(true, true, false, true, 0f));
        assertEquals(0, SpentProjectileRules.unitsToStore(false, false, false, true, 0f));
        assertEquals(0, SpentProjectileRules.unitsToStore(false, true, true, true, 0f));
        assertEquals(0, SpentProjectileRules.unitsToStore(false, true, false, false, 0f));
    }

    @Test
    void eachHitDecidesIndependentlyWithNoDuplication() {
        // One roll per hit: a storing hit banks exactly one unit, the
        // next non-storing hit banks none (no carry-over duplication).
        int total = SpentProjectileRules.unitsToStore(false, true, false, true, 0.1f)
            + SpentProjectileRules.unitsToStore(false, true, false, true, 0.9f);
        assertEquals(1, total);
    }

    // combat.cpp:258-260 @ f4bec41: for a thrown weapon the projectile
    // record is the weapon record itself; bows store the ammo record.
    @Test
    void storedRecordIdPrefersAmmoThenThrownWeaponLowercased() {
        assertEquals("iron arrow", SpentProjectileRules.storedRecordId("Iron Arrow", "Long Bow"));
        assertEquals("iron dagger", SpentProjectileRules.storedRecordId(null, "IRON DAGGER"));
        assertEquals("iron dagger", SpentProjectileRules.storedRecordId("", "Iron Dagger"));
    }

    @Test
    void storedRecordIdIsNullWithoutAnyRecord() {
        assertNull(SpentProjectileRules.storedRecordId(null, null));
        assertNull(SpentProjectileRules.storedRecordId("", ""));
        assertNull(SpentProjectileRules.storedRecordId(null, ""));
    }
}

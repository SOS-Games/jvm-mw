package io.github.jvmmw.actor;

import io.github.jvmmw.esm.CombatRules;

import java.util.Locale;

/**
 * Pure fate of one spent arrow or bolt after a connected hit.
 * OpenMW combat.cpp:296-302 @ f4bec41 (projectileHit): when the
 * victim is not the player and no projectile enchantment applied,
 * the spent projectile joins the victim inventory at the
 * fProjectileThrownStoreChance roll (combat.cpp:299-302), whoever
 * fired it. A missed hit roll returns before that block
 * (combat.cpp:244-250), and a projectile that meets only world
 * geometry has no valid victim, so nothing is stored there
 * either; the flight record is then deleted with no ground drop
 * (projectilemanager.cpp:569-572,636-641 @ f4bec41). The caller
 * rolls once and stores exactly the units decided here.
 */
public final class SpentProjectileRules {

    private SpentProjectileRules() {
    }

    /**
     * Whether this spent projectile turns up in the victim inventory.
     * {@code damagingHit} is the caller's connected-hit verdict (the
     * Java strike landed and dealt damage); {@code roll0to1} is the
     * single store-chance roll for this hit.
     */
    public static boolean shouldStoreInVictimInventory(boolean victimIsPlayer, boolean damagingHit,
                                                       boolean appliedEnchantment,
                                                       boolean hasProjectileRecord, float roll0to1) {
        return !victimIsPlayer && damagingHit && hasProjectileRecord
            && CombatRules.projectileStoredInInventory(appliedEnchantment, roll0to1);
    }

    /** Units of the spent projectile to store for one hit: one, or none. */
    public static int unitsToStore(boolean victimIsPlayer, boolean damagingHit,
                                   boolean appliedEnchantment, boolean hasProjectileRecord,
                                   float roll0to1) {
        return shouldStoreInVictimInventory(victimIsPlayer, damagingHit, appliedEnchantment,
            hasProjectileRecord, roll0to1) ? 1 : 0;
    }

    /**
     * Record id of the stored unit, lowercased: the ammo record, or
     * for a thrown weapon the weapon record itself (combat.cpp:258-260
     * @ f4bec41: projectile and weapon are the same record). Null when
     * neither record names an id.
     */
    public static String storedRecordId(String ammoId, String thrownWeaponId) {
        String id = ammoId != null && !ammoId.isEmpty() ? ammoId : thrownWeaponId;
        return id == null || id.isEmpty() ? null : id.toLowerCase(Locale.ROOT);
    }
}

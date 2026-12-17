package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.WeakHashMap;

/**
 * Player worn-gear rules over owned counts (lowercase item id to units)
 * and a worn map (slot to lowercase item id). Equipping draws from the
 * owned counts without changing them; equipping into an occupied slot
 * swaps the old item back to carried-only. Rings take the left slot,
 * then the right. A shield refuses while a two-handed weapon is worn,
 * and a two-handed weapon refuses while a shield is worn.
 */
public final class EquipRules {
    public static final int SLOT_HELMET = 0;
    public static final int SLOT_CUIRASS = 1;
    public static final int SLOT_GREAVES = 2;
    public static final int SLOT_LEFT_PAULDRON = 3;
    public static final int SLOT_RIGHT_PAULDRON = 4;
    public static final int SLOT_LEFT_GAUNTLET = 5;
    public static final int SLOT_RIGHT_GAUNTLET = 6;
    public static final int SLOT_BOOTS = 7;
    public static final int SLOT_SHIRT = 8;
    public static final int SLOT_PANTS = 9;
    public static final int SLOT_SKIRT = 10;
    public static final int SLOT_ROBE = 11;
    public static final int SLOT_LEFT_RING = 12;
    public static final int SLOT_RIGHT_RING = 13;
    public static final int SLOT_AMULET = 14;
    public static final int SLOT_BELT = 15;
    public static final int SLOT_CARRIED_RIGHT = 16;
    public static final int SLOT_CARRIED_LEFT = 17;
    public static final int SLOT_AMMUNITION = 18;

    public static final String[] SLOT_NAMES = {
        "Helmet", "Cuirass", "Greaves", "LeftPauldron", "RightPauldron",
        "LeftGauntlet", "RightGauntlet", "Boots", "Shirt", "Pants",
        "Skirt", "Robe", "LeftRing", "RightRing", "Amulet",
        "Belt", "CarriedRight", "CarriedLeft", "Ammunition",
    };

    /** Armor type to slot, in AODT order (shield lands in CarriedLeft). */
    private static final int[] ARMOR_SLOTS = {0, 1, 3, 4, 2, 7, 5, 6, 17, 5, 6};
    /** Clothing type to slot, in CTDT order (ring lands in LeftRing first). */
    private static final int[] CLOTH_SLOTS = {9, 7, 8, 15, 11, 6, 5, 10, 12, 14};

    // The worn map stores ids only, so it cannot say whether the weapon
    // in CarriedRight is one-handed or two-handed. Equipping records the
    // type of each worn weapon keyed by the worn map itself; a shield
    // then refuses only against a known two-handed weapon. A worn map
    // built by hand carries no record and refuses while the slot is
    // occupied, which is the safe side.
    private static final Map<Map<Integer, String>, Map<Integer, WeaponMark>>
        WEAPON_MARKS = Collections.synchronizedMap(new WeakHashMap<>());

    private static final class WeaponMark {
        private final String itemId;
        private final int weaponType;

        private WeaponMark(String itemId, int weaponType) {
            this.itemId = itemId;
            this.weaponType = weaponType;
        }
    }

    private EquipRules() {
    }

    /** Worn slot for an item, or -1 when the item cannot be worn. */
    public static int slotFor(EsmObject obj) {
        if (obj == null || obj.rec == null) {
            return -1;
        }
        switch (obj.rec) {
            case "ARMO" -> {
                int type = obj.armorType;
                return type >= 0 && type < ARMOR_SLOTS.length ? ARMOR_SLOTS[type] : -1;
            }
            case "CLOT" -> {
                int type = obj.clothType;
                return type >= 0 && type < CLOTH_SLOTS.length ? CLOTH_SLOTS[type] : -1;
            }
            case "WEAP" -> {
                int type = obj.weaponType;
                if (type < 0 || type > 13) {
                    return -1;
                }
                return isAmmo(type) ? SLOT_AMMUNITION : SLOT_CARRIED_RIGHT;
            }
            default -> {
                return -1;
            }
        }
    }

    public static boolean isTwoHanded(int weaponType) {
        return switch (weaponType) {
            case 2, 4, 5, 6, 8, 9, 10 -> true;
            default -> false;
        };
    }

    public static boolean isAmmo(int weaponType) {
        return weaponType == 12 || weaponType == 13;
    }

    public static boolean isThrown(int weaponType) {
        return weaponType == 11;
    }

    /**
     * Whether an item may be worn given the current worn set. Occupied
     * slots do not block (equipping swaps), except rings need a free
     * ring slot and the shield and two-handed rules above.
     */
    public static boolean canEquip(Map<Integer, String> worn, EsmObject obj) {
        int slot = slotFor(obj);
        if (slot < 0) {
            return false;
        }
        if ("WEAP".equals(obj.rec) && isAmmo(obj.weaponType)) {
            // Ammo is carried, not worn: ranged weapons draw it from inventory.
            return false;
        }
        if (worn == null || worn.isEmpty()) {
            return true;
        }
        if (isRing(obj)) {
            return !worn.containsKey(SLOT_LEFT_RING) || !worn.containsKey(SLOT_RIGHT_RING);
        }
        // Two-handed weapons and the shield trade places on equip (vanilla
        // behavior): equipping either side puts the other back in inventory.
        // equip() clears the opposite hand, so both sides stay equippable.
        return true;
    }

    /**
     * Wears one owned unit of an item. Rings take LeftRing, then
     * RightRing, then refuse. Other items swap into their slot.
     * Carried totals never change. Returns false, changing nothing,
     * when the item is not owned beyond what is already worn, cannot
     * be worn, or is refused by {@link #canEquip}.
     */
    public static boolean equip(Map<String, Integer> counts, Map<Integer, String> worn,
                                String itemId, EsmObject obj) {
        if (counts == null || worn == null || obj == null) {
            return false;
        }
        String key = normalize(itemId);
        if (key.isEmpty()) {
            key = normalize(obj.id);
        }
        if (key.isEmpty() || slotFor(obj) < 0) {
            return false;
        }
        if (wornCount(worn, key) >= ownedCount(counts, key)) {
            return false;
        }
        if (!canEquip(worn, obj)) {
            return false;
        }
        int slot = isRing(obj) && worn.containsKey(SLOT_LEFT_RING)
            ? SLOT_RIGHT_RING : slotFor(obj);
        if ("WEAP".equals(obj.rec) && isTwoHanded(obj.weaponType)) {
            unequipSlot(worn, SLOT_CARRIED_LEFT);
        } else if (slot == SLOT_CARRIED_LEFT && twoHandedWorn(worn)) {
            unequipSlot(worn, SLOT_CARRIED_RIGHT);
        }
        worn.put(slot, key);
        markWeapon(worn, slot, key, obj);
        return true;
    }

    /** Clears one worn slot. Returns true when an item was worn there. */
    public static boolean unequipSlot(Map<Integer, String> worn, int slot) {
        if (worn == null) {
            return false;
        }
        boolean removed = worn.remove(slot) != null;
        clearMark(worn, slot);
        return removed;
    }

    /** How many worn slots hold this item id (case-insensitive). */
    public static int wornCount(Map<Integer, String> worn, String itemId) {
        if (worn == null || itemId == null) {
            return 0;
        }
        int count = 0;
        for (String held : worn.values()) {
            if (held != null && held.equalsIgnoreCase(itemId)) {
                count++;
            }
        }
        return count;
    }

    /** Whether a slot holds this item id (case-insensitive). */
    public static boolean isWorn(Map<Integer, String> worn, int slot, String itemId) {
        if (worn == null || itemId == null) {
            return false;
        }
        String held = worn.get(slot);
        return held != null && held.equalsIgnoreCase(itemId);
    }

    /**
     * Drops worn units beyond the owned count, lowest slot first.
     * Returns how many worn marks were removed.
     */
    public static int prune(Map<String, Integer> counts, Map<Integer, String> worn) {
        if (counts == null || worn == null || worn.isEmpty()) {
            return 0;
        }
        Map<String, Integer> excess = new HashMap<>();
        for (String held : worn.values()) {
            if (held == null) {
                continue;
            }
            String key = held.toLowerCase(Locale.ROOT);
            excess.putIfAbsent(key, wornCount(worn, key) - ownedCount(counts, key));
        }
        List<Integer> slots = new ArrayList<>(worn.keySet());
        Collections.sort(slots);
        int removed = 0;
        for (int slot : slots) {
            String held = worn.get(slot);
            if (held == null) {
                continue;
            }
            String key = held.toLowerCase(Locale.ROOT);
            Integer left = excess.get(key);
            if (left != null && left > 0) {
                worn.remove(slot);
                clearMark(worn, slot);
                excess.put(key, left - 1);
                removed++;
            }
        }
        return removed;
    }

    private static boolean isRing(EsmObject obj) {
        return "CLOT".equals(obj.rec) && obj.clothType == EsmObject.CLOT_RING;
    }

    private static boolean twoHandedWorn(Map<Integer, String> worn) {
        if (!worn.containsKey(SLOT_CARRIED_LEFT) && !worn.containsKey(SLOT_CARRIED_RIGHT)) {
            return false;
        }
        String held = worn.get(SLOT_CARRIED_RIGHT);
        if (held == null) {
            return false;
        }
        Map<Integer, WeaponMark> marks = WEAPON_MARKS.get(worn);
        WeaponMark mark = marks == null ? null : marks.get(SLOT_CARRIED_RIGHT);
        if (mark != null && mark.itemId.equalsIgnoreCase(held)) {
            return isTwoHanded(mark.weaponType);
        }
        return true;
    }

    private static void markWeapon(Map<Integer, String> worn, int slot, String key, EsmObject obj) {
        if ("WEAP".equals(obj.rec) && !isAmmo(obj.weaponType)) {
            WEAPON_MARKS.computeIfAbsent(worn, m -> new TreeMap<>())
                .put(slot, new WeaponMark(key, obj.weaponType));
        } else {
            clearMark(worn, slot);
        }
    }

    private static void clearMark(Map<Integer, String> worn, int slot) {
        Map<Integer, WeaponMark> marks = WEAPON_MARKS.get(worn);
        if (marks != null) {
            marks.remove(slot);
        }
    }

    private static int ownedCount(Map<String, Integer> counts, String key) {
        int total = 0;
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null
                && entry.getKey().equalsIgnoreCase(key)) {
                total += Math.max(0, entry.getValue());
            }
        }
        return total;
    }

    private static String normalize(String id) {
        return id == null ? "" : id.toLowerCase(Locale.ROOT);
    }
}

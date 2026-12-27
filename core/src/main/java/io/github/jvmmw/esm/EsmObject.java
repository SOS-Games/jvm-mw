/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.List;

/**
 * One placeable object from the ESM (furniture, door, chest, …): id, mesh
 * path, flags. Clothes and armor also list which body parts they cover.
 */
public final class EsmObject {
    public static final int CLOT_PANTS = 0;
    public static final int CLOT_SHOES = 1;
    public static final int CLOT_SHIRT = 2;
    public static final int CLOT_BELT = 3;
    public static final int CLOT_ROBE = 4;
    public static final int CLOT_RGLOVE = 5;
    public static final int CLOT_LGLOVE = 6;
    public static final int CLOT_SKIRT = 7;
    public static final int CLOT_RING = 8;
    public static final int CLOT_AMULET = 9;

    public static final int ARMO_HELMET = 0;
    public static final int ARMO_CUIRASS = 1;
    public static final int ARMO_LPAULDRON = 2;
    public static final int ARMO_RPAULDRON = 3;
    public static final int ARMO_GREAVES = 4;
    public static final int ARMO_BOOTS = 5;
    public static final int ARMO_LGAUNTLET = 6;
    public static final int ARMO_RGAUNTLET = 7;
    public static final int ARMO_SHIELD = 8;
    public static final int ARMO_LBRACER = 9;
    public static final int ARMO_RBRACER = 10;

    public String id = "";
    /** FNAM display name. Empty when the record carries none. */
    public String name = "";
    public String model = "";
    public String rec = "";
    public boolean hasLight;
    public int lightRadius;
    public int lightColor;
    public int lightFlags;
    public int clothType = -1;
    public int armorType = -1;
    public int weaponType = -1;
    public float weight;
    public int value;
    /** Weapon condition pool from WPDT. Stored for later phases; combat does not scale by it yet. */
    public int weaponHealth;
    public float weaponSpeed;
    public float weaponReach;
    public int weaponFlags;
    public int chopMin;
    public int chopMax;
    public int slashMin;
    public int slashMax;
    public int thrustMin;
    public int thrustMax;
    /** Armor condition pool from AODT. Stored for later phases; combat does not scale by it yet. */
    public int armorHealth;
    /** Raw armor rating from AODT, before slot weighting. */
    public int armorRating;
    /** Potion ALDT flags (loadalch.hpp:33-38 @ f4bec41): bit 0 autocalcs the value. */
    public int potionFlags;
    /** Potion effects from ENAM subrecords. Empty for non-potions. */
    public final List<EsmEffect> effects = new ArrayList<>();
    /** Enchantment id from the string ENAM form (weapons, armor, clothes, books). Empty when none. */
    public String enchantId = "";
    /** Enchant capacity from WPDT/AODT/CTDT/BKDT mEnchant (mwclass getEnchantmentPoints). */
    public int enchantPoints;
    /** Ingredient effect ids from IRDT. -1 marks an empty slot. */
    public final int[] ingredientEffects = {-1, -1, -1, -1};
    /** Ingredient skill ids from IRDT. -1 marks an empty slot. */
    public final int[] ingredientSkills = {-1, -1, -1, -1};
    /** Ingredient attribute ids from IRDT. -1 marks an empty slot. */
    public final int[] ingredientAttributes = {-1, -1, -1, -1};
    /** Book text from the BNAM subrecord. Empty for non-books. */
    public String bookText = "";
    public final List<EsmPartRef> parts = new ArrayList<>();
    /** Container contents from NPCO entries. Empty for non-containers. */
    public final List<ContItem> contents = new ArrayList<>();
    /** Icon texture path from ITEX (loadmisc.hpp:43 and siblings @ f4bec41). Empty when none. */
    public String icon = "";
    /** Script id from SCRI. Empty when the record carries none. */
    public String scriptId = "";
    /** APPA apparatus type from AADT (0 mortar/pestle, 1 alembic, 2 calcinator, 3 retort). */
    public int apparatusType;
    /** APPA apparatus quality from AADT. */
    public float apparatusQuality;
    /** REPA repair-tool quality from RIDT; LOCK/PROB quality from LKDT/PBDT (loadrepa.hpp:22-28 @ f4bec41). */
    public float toolQuality;
    /** REPA/LOCK/PROB use count from RIDT/LKDT/PBDT (loadrepa.hpp:22-28 @ f4bec41). */
    public int toolUses;
    /** MISC flags from MCDT; bit 0 is {@link #MISC_KEY} (loadmisc.hpp:27-37 @ f4bec41). */
    public int miscFlags;
    /** BOOK scroll flag from BKDT mIsScroll (loadbook.hpp:29 @ f4bec41). */
    public boolean isScroll;
    /** BOOK skill taught on first read, BKDT mSkillId index (loadbook.hpp:26-30 @ f4bec41); -1 none. */
    public int bookSkillId = -1;
    /** CONT flags from CNDT; bit 0 {@link #CONT_ORGANIC} (loadcont.hpp:46-56 @ f4bec41). */
    public int containerFlags;
    /** CONT maximum carried weight from CNDT mWeight (loadcont.hpp:55 @ f4bec41). */
    public float containerMaxWeight;
    /** LIGH LHDT time (burn duration) in seconds. */
    public int lightUsageTime;
    /** DOOR open sound id from SNAM (loaddoor.cpp:32-34 @ f4bec41). Empty when none. */
    public String doorOpenSound = "";
    /** DOOR close sound id from ANAM (loaddoor.cpp:35-37 @ f4bec41). Empty when none. */
    public String doorCloseSound = "";

    /** MISC flag: record was assigned as a key by its defining content file (loadmisc.hpp:36 @ f4bec41). */
    public static final int MISC_KEY = 0x1;
    /** CONT flag: organic container, objects cannot be placed in it (loadcont.hpp:46 @ f4bec41). */
    public static final int CONT_ORGANIC = 0x1;

    /** Gold pile ids (misc.cpp:37-42 @ f4bec41, via ContainerStore). */
    public static boolean isGoldId(String recordId) {
        return ContainerStore.isGoldId(recordId);
    }

    /** One NPCO entry: an item id and how many. */
    public static final class ContItem {
        public final String item;
        public final int count;

        public ContItem(String item, int count) {
            this.item = item;
            this.count = count;
        }
    }

    public static boolean isTakeable(EsmObject obj) {
        return switch (obj.rec) {
            case "WEAP", "ARMO", "CLOT", "MISC", "INGR", "ALCH", "APPA", "LOCK", "PROB", "REPA" -> true;
            case "LIGH" -> (obj.lightFlags & LIGH_CARRY) != 0;
            default -> false;
        };
    }

    public static boolean isBook(EsmObject obj) {
        return "BOOK".equals(obj.rec);
    }

    /**
     * Door sound chosen at activation (door.cpp:197,213-228 @ f4bec41):
     * teleport doors always use the open sound; animated doors use the
     * open sound when opening and the close sound when closing. Empty
     * means silent (an unset SNAM/ANAM stays silent upstream too).
     */
    public String doorSoundId(boolean teleport, boolean opening) {
        return (teleport || opening) ? doorOpenSound : doorCloseSound;
    }

    /**
     * Animated-door sound start offset (door.cpp:218-226 @ f4bec41):
     * doors rotate 90 degrees per second, so the play starts where the
     * swing already is — {@code doorRot / (PI/2)} opening, clamped
     * {@code 1 - doorRot / (PI/2)} closing.
     */
    public static float doorSoundOffset(boolean opening, float doorRot) {
        float frac = doorRot / (float) (Math.PI * 0.5);
        return opening ? frac : Math.max(1.0f - frac, 0.0f);
    }

    /** Field copy under a new id (generated enchanted variants alike). */
    public EsmObject copy(String newId) {
        EsmObject o = new EsmObject();
        o.id = newId;
        o.name = name;
        o.model = model;
        o.rec = rec;
        o.hasLight = hasLight;
        o.lightRadius = lightRadius;
        o.lightColor = lightColor;
        o.lightFlags = lightFlags;
        o.clothType = clothType;
        o.armorType = armorType;
        o.weaponType = weaponType;
        o.weight = weight;
        o.value = value;
        o.weaponHealth = weaponHealth;
        o.weaponSpeed = weaponSpeed;
        o.weaponReach = weaponReach;
        o.weaponFlags = weaponFlags;
        o.chopMin = chopMin;
        o.chopMax = chopMax;
        o.slashMin = slashMin;
        o.slashMax = slashMax;
        o.thrustMin = thrustMin;
        o.thrustMax = thrustMax;
        o.armorHealth = armorHealth;
        o.armorRating = armorRating;
        o.potionFlags = potionFlags;
        o.effects.addAll(effects);
        o.enchantId = enchantId;
        o.enchantPoints = enchantPoints;
        System.arraycopy(ingredientEffects, 0, o.ingredientEffects, 0, ingredientEffects.length);
        System.arraycopy(ingredientSkills, 0, o.ingredientSkills, 0, ingredientSkills.length);
        System.arraycopy(ingredientAttributes, 0, o.ingredientAttributes, 0, ingredientAttributes.length);
        o.bookText = bookText;
        o.parts.addAll(parts);
        o.contents.addAll(contents);
        o.icon = icon;
        o.scriptId = scriptId;
        o.apparatusType = apparatusType;
        o.apparatusQuality = apparatusQuality;
        o.toolQuality = toolQuality;
        o.toolUses = toolUses;
        o.miscFlags = miscFlags;
        o.isScroll = isScroll;
        o.bookSkillId = bookSkillId;
        o.containerFlags = containerFlags;
        o.containerMaxWeight = containerMaxWeight;
        o.lightUsageTime = lightUsageTime;
        o.doorOpenSound = doorOpenSound;
        o.doorCloseSound = doorCloseSound;
        return o;
    }

    public static final int LIGH_CARRY = 0x002;
    public static final int LIGH_NEGATIVE = 0x004;
    public static final int LIGH_FLICKER = 0x008;
    public static final int LIGH_OFF_DEFAULT = 0x020;
    public static final int LIGH_FLICKER_SLOW = 0x040;
    public static final int LIGH_PULSE = 0x080;
    public static final int LIGH_PULSE_SLOW = 0x100;
    public static final int LIGH_IGNORABLE = 0x001 | 0x002 | 0x010;
}

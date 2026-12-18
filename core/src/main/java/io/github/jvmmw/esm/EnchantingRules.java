package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.List;

/**
 * Enchanting pure rules: effect cost accumulation, enchant
 * points, gem charge, success chance, price, item count, and
 * cast-style cycling. Ported from mwmechanics/enchanting.cpp;
 * every roll and store input arrives as a parameter. Prices are
 * returned before the barter offer; the caller applies
 * BarterRules.buyPrice.
 */
public final class EnchantingRules {
    /** Target item kinds for cast-style cycling (enchanting.cpp:129-168 @ f4bec41). */
    public static final int KIND_NONE = 0;
    public static final int KIND_ARMOR = 1;
    public static final int KIND_CLOTHING = 2;
    public static final int KIND_WEAPON = 3;
    public static final int KIND_BOOK = 4;
    public static final int KIND_OTHER = 5;

    /** Weapon classes for cycling and counts (enchanting.cpp:144-161, 379-399 @ f4bec41). */
    public static final int WEAPON_MELEE = 0;
    public static final int WEAPON_RANGED = 1;
    public static final int WEAPON_AMMO = 2;
    public static final int WEAPON_THROWN = 3;
    public static final int WEAPON_OTHER = 4;

    /** Vanilla GMST fEnchantmentConstantDurationMult (enchanting.cpp:197-209 @ f4bec41). */
    public static final float ENCHANTMENT_CONSTANT_DURATION_MULT = 100f;
    /** Vanilla GMST fEnchantmentChanceMult (enchanting.cpp:361-365 @ f4bec41). */
    public static final float ENCHANTMENT_CHANCE_MULT = 3f;
    /** Vanilla GMST fEnchantmentConstantChanceMult (enchanting.cpp:362-368 @ f4bec41). */
    public static final float ENCHANTMENT_CONSTANT_CHANCE_MULT = 0.5f;
    /** Vanilla GMST fEnchantmentValueMult (enchanting.cpp:296-302 @ f4bec41). */
    public static final float ENCHANTMENT_VALUE_MULT = 1000f;
    /** Vanilla GMST fEnchantmentMult (enchanting.cpp:328-329 @ f4bec41). */
    public static final float ENCHANTMENT_MULT = 0.1f;
    /** Vanilla GMST iSoulAmountForConstantEffect (enchanting.cpp:124-128 @ f4bec41). */
    public static final int SOUL_AMOUNT_FOR_CONSTANT_EFFECT = 400;

    /** Enchanting buy validation outcomes in onBuyButtonClicked order. */
    public enum BuyRefusal {
        NO_EFFECTS, NO_NAME, NO_SOUL_GEM, NO_ITEM, POINTS_OVER_MAX, NO_GOLD, OK
    }

    private EnchantingRules() {
    }

    /**
     * Cumulative per-effect costs. OpenMW enchanting.cpp:188-222
     * @ f4bec41 (getEffectCosts): the running cost carries across
     * lines, floors at 1 per line, and a target-range line
     * multiplies the running total by 1.5. Constant-effect lines
     * use fEnchantmentConstantDurationMult as the duration.
     * A missing effect row costs at base cost 0, as the store
     * lookup would fail in OpenMW; callers pass resolved rows.
     */
    public static List<Float> effectCosts(List<EsmEffect> lines, EsmMagicEffect[] byIndex, int castStyle) {
        List<Float> costs = new ArrayList<>();
        if (lines == null || lines.isEmpty()) {
            return costs;
        }
        float cost = 0f;
        for (EsmEffect line : lines) {
            EsmMagicEffect mgef = MagicRules.mgefAt(byIndex, line.effectId);
            float baseCost = mgef == null ? 0f : mgef.baseCost;
            int magMin = Math.max(1, line.magnMin);
            int magMax = Math.max(1, line.magnMax);
            int area = Math.max(1, line.area);
            float duration = line.duration;
            if (castStyle == EsmEnchantment.CONSTANT_EFFECT) {
                duration = ENCHANTMENT_CONSTANT_DURATION_MULT;
            }
            cost += ((magMin + magMax) * duration + area) * baseCost * (float) MagicRules.EFFECT_COST_MULT * 0.05f;
            cost = Math.max(1f, cost);
            if (line.range == MagicRules.EFFECT_RANGE_TARGET) {
                cost *= 1.5f;
            }
            costs.add(cost);
        }
        return costs;
    }

    /**
     * Total enchant points. OpenMW enchanting.cpp:224-231
     * @ f4bec41 (getEnchantPoints): precise sums the cumulative
     * costs, otherwise each cost floors first.
     */
    public static float enchantPoints(List<EsmEffect> lines, EsmMagicEffect[] byIndex, int castStyle, boolean precise) {
        float total = 0f;
        for (float cost : effectCosts(lines, byIndex, castStyle)) {
            total += precise ? cost : (float) Math.floor(cost);
        }
        return total;
    }

    /** Displayed enchant points (precise = false). */
    public static int enchantPointsDisplay(List<EsmEffect> lines, EsmMagicEffect[] byIndex, int castStyle) {
        return (int) enchantPoints(lines, byIndex, castStyle, false);
    }

    /**
     * Stored base cast cost. OpenMW enchanting.cpp:270-276
     * @ f4bec41 (getBaseCastCost): constant effects cost 0, else
     * the displayed (floored) enchant points.
     */
    public static int baseCastCost(List<EsmEffect> lines, EsmMagicEffect[] byIndex, int castStyle) {
        if (castStyle == EsmEnchantment.CONSTANT_EFFECT) {
            return 0;
        }
        return (int) enchantPoints(lines, byIndex, castStyle, false);
    }

    /**
     * Skill-adjusted cast cost for display. OpenMW
     * enchanting.cpp:278-283 @ f4bec41 (getEffectiveCastCost)
     * over spellutil getEffectiveEnchantmentCastCost; the
     * enchanter skill arrives as a parameter.
     */
    public static int effectiveCastCost(List<EsmEffect> lines, EsmMagicEffect[] byIndex, int castStyle,
                                        int enchantingSkill) {
        return MagicRules.effectiveEnchantmentCastCost(baseCastCost(lines, byIndex, castStyle), enchantingSkill);
    }

    /**
     * Maximum enchant value for an item. OpenMW
     * enchanting.cpp:321-330 @ f4bec41 (getMaxEnchantValue):
     * (int)(item enchant points * fEnchantmentMult), or 0 with
     * no item. The item points come from the caller (Java has no
     * getEnchantmentPoints yet).
     */
    public static int maxEnchantValue(boolean itemPresent, int itemEnchantPoints) {
        if (!itemPresent) {
            return 0;
        }
        return (int) (itemEnchantPoints * ENCHANTMENT_MULT);
    }

    /**
     * Soul charge in the gem. OpenMW enchanting.cpp:307-319
     * @ f4bec41 (getGemCharge): 0 when the gem slot is empty or
     * the gem carries no soul, else the creature soul value.
     */
    public static int gemCharge(boolean gemPresent, int soulValue) {
        if (!gemPresent) {
            return 0;
        }
        return soulValue;
    }

    /** Whether the gem charge clears the constant-effect soul bar (enchanting.cpp:124-128 @ f4bec41). */
    public static boolean powerfulSoul(int gemCharge) {
        return gemCharge >= SOUL_AMOUNT_FOR_CONSTANT_EFFECT;
    }

    /**
     * Type multiplier for thrown/ammo batches. OpenMW
     * enchanting.cpp:393-403 @ f4bec41 (getTypeMultiplier): 0.125
     * only with the projectiles setting enabled, a weapon, and
     * positive points; else 1.
     */
    public static float typeMultiplier(float projectilesMultSetting, int weaponClass, boolean isWeapon,
                                       float enchantPointsPrecise) {
        if (projectilesMultSetting > 0 && isWeapon && enchantPointsPrecise > 0
            && (weaponClass == WEAPON_THROWN || weaponClass == WEAPON_AMMO)) {
            return 0.125f;
        }
        return 1f;
    }

    /**
     * Items enchanted per creation. OpenMW enchanting.cpp:373-391
     * @ f4bec41 (getEnchantItemsCount): thrown/ammo weapons with
     * positive points batch by gem charge over points, clamped
     * to what the player owns; everything else is 1.
     */
    public static int enchantItemsCount(float projectilesMultSetting, int weaponClass, boolean isWeapon,
                                        float enchantPointsPrecise, int gemCharge, int ownedCount) {
        int count = 1;
        if (isWeapon && enchantPointsPrecise > 0
            && (weaponClass == WEAPON_THROWN || weaponClass == WEAPON_AMMO)) {
            count = (int) (gemCharge * projectilesMultSetting / enchantPointsPrecise);
            count = Math.max(1, Math.min(count, ownedCount));
        }
        return count;
    }

    /**
     * Price base fed to the barter offer. OpenMW
     * enchanting.cpp:290-302 @ f4bec41 (getEnchantPrice): the
     * final cumulative cost times fEnchantmentValueMult,
     * truncated. The caller runs it through BarterRules.buyPrice.
     */
    public static int enchantPriceOfferBase(List<EsmEffect> lines, EsmMagicEffect[] byIndex, int castStyle) {
        List<Float> costs = effectCosts(lines, byIndex, castStyle);
        float finalCost = costs.isEmpty() ? 0f : costs.get(costs.size() - 1);
        return (int) (finalCost * ENCHANTMENT_VALUE_MULT);
    }

    /**
     * Enchant price after the barter offer. OpenMW
     * enchanting.cpp:301-304 @ f4bec41: the offered price
     * multiplies by (int)(count * typeMultiplier), floored at 1.
     */
    public static int enchantPrice(int offeredPrice, int count, float typeMultiplier) {
        int price = offeredPrice * (int) (count * typeMultiplier);
        return Math.max(1, price);
    }

    /**
     * Enchantment charge stored on creation. OpenMW
     * enchanting.cpp:95-98 @ f4bec41 (create): 0 for constant
     * effects, else gem charge over item count (integer division).
     */
    public static int createdCharge(int castStyle, int gemCharge, int count) {
        if (castStyle == EsmEnchantment.CONSTANT_EFFECT) {
            return 0;
        }
        return gemCharge / count;
    }

    /**
     * Self-enchant success chance. OpenMW enchanting.cpp:353-371
     * @ f4bec41 (getEnchantChance): (skill - precise points *
     * fEnchantmentChanceMult * typeMultiplier * count + 0.2 *
     * intelligence + 0.1 * luck) * fatigueTerm, times
     * fEnchantmentConstantChanceMult for constant effects,
     * truncated to int. getEnchantPoints() defaults to precise
     * (enchanting.hpp:51 @ f4bec41).
     */
    public static int enchantChance(List<EsmEffect> lines, EsmMagicEffect[] byIndex, int castStyle,
                                    float enchantingSkill, float intelligence, float luck, float fatigueTerm,
                                    float typeMultiplier, int count) {
        float points = enchantPoints(lines, byIndex, castStyle, true);
        float x = (enchantingSkill - points * ENCHANTMENT_CHANCE_MULT * typeMultiplier * count
            + 0.2f * intelligence + 0.1f * luck) * fatigueTerm;
        if (castStyle == EsmEnchantment.CONSTANT_EFFECT) {
            x *= ENCHANTMENT_CONSTANT_CHANCE_MULT;
        }
        return (int) x;
    }

    /**
     * Whether a self-enchant creation roll succeeds. OpenMW
     * enchanting.cpp:83-85 @ f4bec41 (create): fails when the
     * chance is at or under the 0..99 roll.
     */
    public static boolean createSucceeds(int chance, int roll0to99) {
        return !(chance <= roll0to99);
    }

    /**
     * Next cast style after one type-button click. OpenMW
     * enchanting.cpp:119-172 @ f4bec41 (nextCastStyle), branch
     * for branch: armor/clothing, weapon by class, book, then
     * the CastOnce fail case. No item keeps the current style.
     */
    public static int nextCastStyle(int castStyle, int objectKind, int weaponClass, boolean powerfulSoul) {
        if (objectKind == KIND_NONE) {
            return castStyle;
        }
        if (objectKind == KIND_ARMOR || objectKind == KIND_CLOTHING) {
            if (castStyle == EsmEnchantment.WHEN_USED) {
                return powerfulSoul ? EsmEnchantment.CONSTANT_EFFECT : EsmEnchantment.WHEN_USED;
            }
            return EsmEnchantment.WHEN_USED;
        }
        if (objectKind == KIND_WEAPON) {
            switch (castStyle) {
                case EsmEnchantment.WHEN_STRIKES:
                    if (weaponClass == WEAPON_MELEE || weaponClass == WEAPON_RANGED) {
                        return EsmEnchantment.WHEN_USED;
                    }
                    return castStyle;
                case EsmEnchantment.WHEN_USED:
                    if (powerfulSoul && weaponClass != WEAPON_AMMO && weaponClass != WEAPON_THROWN) {
                        return EsmEnchantment.CONSTANT_EFFECT;
                    }
                    if (weaponClass != WEAPON_RANGED) {
                        return EsmEnchantment.WHEN_STRIKES;
                    }
                    return castStyle;
                default:
                    int next = EsmEnchantment.WHEN_USED;
                    if (weaponClass != WEAPON_RANGED) {
                        next = EsmEnchantment.WHEN_STRIKES;
                    }
                    return next;
            }
        }
        if (objectKind == KIND_BOOK) {
            return EsmEnchantment.CAST_ONCE;
        }
        return EsmEnchantment.CAST_ONCE;
    }

    /**
     * Buy/create validation in onBuyButtonClicked order. OpenMW
     * enchantingdialog.cpp:304-345 @ f4bec41: no effects, no
     * name, empty soul slot, empty item slot, displayed points
     * over the item maximum, then price over gold in NPC mode
     * only. The stolen-item confiscation at :347-372 is a world
     * side effect for the integrator, not a rules outcome.
     */
    public static BuyRefusal validateBuy(int effectCount, String name, boolean soulEmpty, boolean itemEmpty,
                                         int displayedPoints, int maxPoints, boolean npcMode, int price,
                                         int playerGold) {
        if (effectCount <= 0) {
            return BuyRefusal.NO_EFFECTS;
        }
        if (name == null || name.isEmpty()) {
            return BuyRefusal.NO_NAME;
        }
        if (soulEmpty) {
            return BuyRefusal.NO_SOUL_GEM;
        }
        if (itemEmpty) {
            return BuyRefusal.NO_ITEM;
        }
        if (displayedPoints > maxPoints) {
            return BuyRefusal.POINTS_OVER_MAX;
        }
        if (npcMode && price > playerGold) {
            return BuyRefusal.NO_GOLD;
        }
        return BuyRefusal.OK;
    }
}

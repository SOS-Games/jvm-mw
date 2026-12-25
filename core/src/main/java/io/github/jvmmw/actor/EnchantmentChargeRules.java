package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EsmEnchantment;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.ItemUnit;
import io.github.jvmmw.esm.MagicRules;
import io.github.jvmmw.esm.RechargeRules;

/**
 * Per-unit enchantment charge drain, refusal, and soul-gem
 * recharge over one {@link ItemUnit}. The charge pool
 * ({@code enchantmentCharge}, -1 untouched reads as full) is
 * separate from the condition pool ({@code chargeInt}); nothing
 * here reads or writes condition, so a worn weapon or armor piece
 * keeps both pools upstream-style (cellref.hpp:59-69 @ f4bec41).
 *
 * <p>The charge window is OpenMW spellcasting.cpp:303-336
 * @ f4bec41 (the item arm of {@code CastSpell::cast}): WhenUsed
 * always pays the effective cast cost, WhenStrikes pays only off
 * projectiles, CastOnce and Constant never pay here. First paying
 * use lazily fills -1 to the enchantment maximum; an insufficient
 * charge refuses with no partial drain. Gem recharge delegates
 * the roll to {@link RechargeRules} (recharge.cpp:39-108
 * @ f4bec41) and writes the result back to this unit only.</p>
 */
public final class EnchantmentChargeRules {

    private EnchantmentChargeRules() {
    }

    /**
     * Whether firing this enchantment type spends charge
     * (spellcasting.cpp:304-305 @ f4bec41): WhenUsed always,
     * WhenStrikes only when not a projectile, CastOnce and
     * Constant never.
     */
    public static boolean paysCharge(int enchantmentType, boolean isProjectile) {
        return enchantmentType == EsmEnchantment.WHEN_USED
            || (enchantmentType == EsmEnchantment.WHEN_STRIKES && !isProjectile);
    }

    /** Charge drained by one firing of this type: the cast cost when it pays, else 0. */
    public static int drainAmount(int enchantmentType, int castCost, boolean isProjectile) {
        return paysCharge(enchantmentType, isProjectile) ? castCost : 0;
    }

    /** {@link #drainAmount(int, int, boolean)} for an enchantment record; null drains 0. */
    public static int drainAmount(EsmEnchantment enchantment, int castCost, boolean isProjectile) {
        return enchantment == null ? 0 : drainAmount(enchantment.type, castCost, isProjectile);
    }

    /** Maximum charge of an enchantment (spellutil.cpp:139-166 @ f4bec41); null reads 0. */
    public static float maxCharge(EsmEnchantment enchantment, EsmMagicEffect[] byIndex) {
        return MagicRules.enchantmentCharge(enchantment, byIndex);
    }

    /** The unit's live charge with -1 resolved to the maximum; a null unit reads 0. */
    public static float resolvedCharge(ItemUnit unit, float maxCharge) {
        return unit == null ? 0f : unit.resolvedEnchantmentCharge(maxCharge);
    }

    /**
     * Pure refusal test (spellcasting.cpp:309-313 @ f4bec41): true
     * when the firing may proceed. Never mutates the unit — the
     * -1 sentinel resolves to the maximum for the comparison
     * only. A null unit or enchantment refuses.
     */
    public static boolean canFire(ItemUnit unit, int enchantmentType, float maxCharge, int castCost,
                                  boolean isProjectile) {
        if (unit == null) {
            return false;
        }
        if (!paysCharge(enchantmentType, isProjectile)) {
            return true;
        }
        return unit.resolvedEnchantmentCharge(maxCharge) >= castCost;
    }

    /** {@link #canFire(ItemUnit, int, float, int, boolean)} for an enchantment record. */
    public static boolean canFire(ItemUnit unit, EsmEnchantment enchantment, EsmMagicEffect[] byIndex,
                                  int castCost, boolean isProjectile) {
        if (enchantment == null) {
            return false;
        }
        return canFire(unit, enchantment.type, maxCharge(enchantment, byIndex), castCost, isProjectile);
    }

    /** {@link #spend(ItemUnit, EsmEnchantment, EsmMagicEffect[], int, boolean, boolean)} with no godmode. */
    public static boolean spend(ItemUnit unit, EsmEnchantment enchantment, EsmMagicEffect[] byIndex,
                                int castCost, boolean isProjectile) {
        return spend(unit, enchantment, byIndex, castCost, isProjectile, false);
    }

    /**
     * The charge window of spellcasting.cpp:303-336 @ f4bec41 on
     * one unit: a null unit or enchantment refuses; godmode and
     * non-paying types fire free without touching the raw charge;
     * a paying firing lazily fills -1 to the maximum, refuses
     * without spending when the charge is below the cost (the
     * lazy fill itself persists, as upstream), and otherwise
     * drains exactly the cost. Returns true when the cast may
     * proceed. Condition is never consulted.
     */
    public static boolean spend(ItemUnit unit, EsmEnchantment enchantment, EsmMagicEffect[] byIndex,
                                int castCost, boolean isProjectile, boolean godmode) {
        if (unit == null || enchantment == null) {
            return false;
        }
        if (godmode || !paysCharge(enchantment.type, isProjectile)) {
            return true;
        }
        if (unit.getEnchantmentCharge() == -1f) {
            unit.setEnchantmentCharge(maxCharge(enchantment, byIndex));
        }
        if (unit.getEnchantmentCharge() < castCost) {
            return false;
        }
        unit.setEnchantmentCharge(unit.getEnchantmentCharge() - castCost);
        return true;
    }

    /**
     * Adds a deterministic amount (a gem's restored charge) to
     * the unit, clamped at the maximum (recharge.cpp:75-76
     * @ f4bec41), with -1 resolved to the maximum first. A
     * negative amount adds nothing. Returns the new raw charge;
     * a null unit reads 0 and changes nothing.
     */
    public static float rechargeByAmount(ItemUnit unit, float maxCharge, float amount) {
        if (unit == null) {
            return 0f;
        }
        float updated = Math.min(unit.resolvedEnchantmentCharge(maxCharge) + Math.max(0f, amount), maxCharge);
        unit.setEnchantmentCharge(updated);
        return updated;
    }

    /**
     * One soul-gem recharge on this unit: rolls through
     * {@link RechargeRules#rechargeFromGem} (recharge.cpp:60-76
     * @ f4bec41) with the -1 sentinel resolved to the maximum,
     * and writes the new charge back only on success. Consuming
     * the gem (either way, recharge.cpp:87-88 @ f4bec41) stays
     * the caller's job. A null unit fails with a 0 charge.
     */
    public static RechargeRules.RechargeAttempt rechargeFromGem(ItemUnit unit, float maxCharge, int soulValue,
                                                                float enchantSkill, float intelligence,
                                                                float luck, float fatigueTerm, int roll0to99) {
        if (unit == null) {
            return new RechargeRules.RechargeAttempt(false, 0f);
        }
        RechargeRules.RechargeAttempt attempt = RechargeRules.rechargeFromGem(
            unit.resolvedEnchantmentCharge(maxCharge), maxCharge, soulValue,
            enchantSkill, intelligence, luck, fatigueTerm, roll0to99);
        if (attempt.success()) {
            unit.setEnchantmentCharge(attempt.newCharge());
        }
        return attempt;
    }
}

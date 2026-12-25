package io.github.jvmmw.actor;

import io.github.jvmmw.esm.ContainerStore;
import io.github.jvmmw.esm.EsmEnchantment;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.ItemUnit;
import io.github.jvmmw.esm.MagicRules;

/**
 * Player cast-on-use firing decision for one enchanted item unit:
 * the pure half of OpenMW spellcasting.cpp:276-368
 * {@code CastSpell::cast(item)} @ f4bec41. Items get no cast roll
 * (the roll lives only in the spell arm, :394-422); a WhenUsed
 * firing pays the Enchant-discounted effective cast cost through
 * {@link EnchantmentChargeRules#spend} and an insufficient charge
 * refuses with the {@code sMagicInsufficientCharge} message, a
 * CastOnce firing consumes one unit, and Constant/WhenStrikes
 * types are not cast-on-use at all (spellmodel.cpp:126-128
 * @ f4bec41 lists only WhenUsed and CastOnce). Delivery (self,
 * touch, target lines) and the Enchant use train stay with the
 * caller; {@link Decision#trainsEnchantUse()} flags the train.
 */
public final class CastOnUseItem {
    /** Refusal message term (spellcasting.cpp:317 @ f4bec41). */
    public static final String INSUFFICIENT_CHARGE_MESSAGE = "#{sMagicInsufficientCharge}";

    /** Why a firing was refused; {@link #NONE} when it may proceed. */
    public enum Refusal {
        NONE, NO_UNIT, NO_ENCHANTMENT, NOT_CAST_ON_USE, INSUFFICIENT_CHARGE
    }

    /**
     * Pre-fire decision with no mutation: {@code chargeDrained} is
     * what {@link #fire} will take (0 under godmode or on refusal),
     * {@code consumeOne} marks the CastOnce removal, and
     * {@code messageKey} carries the upstream message-box term on
     * an insufficient-charge refusal (empty otherwise).
     */
    public record Decision(boolean canFire, Refusal refusal, int enchantType, int effectiveCastCost,
                           int chargeDrained, boolean consumeOne, boolean trainsEnchantUse,
                           String messageKey) {
    }

    /** Outcome of {@link #fire}: raw charge before/after plus the decision taken. */
    public record Result(boolean fired, Decision decision, boolean consumed,
                         float chargeBeforeRaw, float chargeAfterRaw) {
    }

    private CastOnUseItem() {
    }

    /** Whether this enchantment type may be selected and fired cast-on-use (spellmodel.cpp:126-128 @ f4bec41). */
    public static boolean isCastOnUseSelectable(int enchantType) {
        return enchantType == EsmEnchantment.WHEN_USED || enchantType == EsmEnchantment.CAST_ONCE;
    }

    /**
     * Cast cost shown for an enchanted item: the same
     * {@link MagicRules#effectiveEnchantmentCastCost} the firing
     * charge pays (spellcasting.cpp:307 @ f4bec41), which is also
     * what upstream prices the spell-list row with
     * (mwgui/spellmodel.cpp:155 @ f4bec41,
     * {@code getEffectiveEnchantmentCastCost(*enchant, mActor)}).
     * One delegation keeps display and charge identical for stored
     * and autocalc enchantments at every Enchant skill; the
     * creation-time {@code EnchantingRules.effectiveCastCost} over
     * enchant points is not the item's cost and must not price the
     * row. Null enchantment prices 0, as the provider's missing
     * enchantment row does.
     */
    public static int displayCost(EsmEnchantment enchantment, EsmMagicEffect[] byIndex,
                                  int enchantingSkill) {
        if (enchantment == null) {
            return 0;
        }
        return MagicRules.effectiveEnchantmentCastCost(enchantment, byIndex, enchantingSkill);
    }

    /**
     * Pure fire/refuse decision for one unit. The cost is the
     * skill-discounted effective cast cost
     * (spellutil.cpp:108-116 @ f4bec41 over
     * {@link MagicRules#effectiveEnchantmentCastCost}, reached via
     * {@link #displayCost} so display and charge stay one rule); the charge
     * test delegates to {@link EnchantmentChargeRules#canFire}
     * (projectile = false: a held-item cast is never a projectile),
     * so an untouched -1 reads as the maximum without writing it.
     */
    public static Decision decide(ItemUnit unit, EsmEnchantment enchantment, EsmMagicEffect[] byIndex,
                                  int enchantingSkill, boolean godmode) {
        if (unit == null) {
            return new Decision(false, Refusal.NO_UNIT, -1, 0, 0, false, false, "");
        }
        if (enchantment == null) {
            return new Decision(false, Refusal.NO_ENCHANTMENT, -1, 0, 0, false, false, "");
        }
        int cost = displayCost(enchantment, byIndex, enchantingSkill);
        boolean trains = enchantment.type == EsmEnchantment.WHEN_USED;
        if (!isCastOnUseSelectable(enchantment.type)) {
            return new Decision(false, Refusal.NOT_CAST_ON_USE, enchantment.type, cost, 0, false, trains, "");
        }
        boolean canFire = godmode
            || EnchantmentChargeRules.canFire(unit, enchantment, byIndex, cost, false);
        if (!canFire) {
            return new Decision(false, Refusal.INSUFFICIENT_CHARGE, enchantment.type, cost, 0,
                false, trains, INSUFFICIENT_CHARGE_MESSAGE);
        }
        int drained = godmode ? 0 : EnchantmentChargeRules.drainAmount(enchantment, cost, false);
        boolean consumeOne = enchantment.type == EsmEnchantment.CAST_ONCE && !godmode;
        return new Decision(true, Refusal.NONE, enchantment.type, cost, drained, consumeOne, trains, "");
    }

    /**
     * Fires one cast-on-use charge window on {@code unit}: spends
     * through {@link EnchantmentChargeRules#spend} (the upstream
     * lazy -1 fill persists even on refusal,
     * spellcasting.cpp:309-313 @ f4bec41), then removes one unit
     * from {@code store} for a CastOnce firing outside godmode
     * (:343-347 @ f4bec41). A null store leaves the CastOnce
     * consumption to the caller ({@code consumed} stays false).
     * Lines never land here; the caller delivers them only when
     * {@code fired} is true.
     */
    public static Result fire(ContainerStore store, ItemUnit unit, EsmEnchantment enchantment,
                              EsmMagicEffect[] byIndex, int enchantingSkill, boolean godmode) {
        Decision decision = decide(unit, enchantment, byIndex, enchantingSkill, godmode);
        if (unit == null) {
            return new Result(false, decision, false, 0f, 0f);
        }
        float before = unit.getEnchantmentCharge();
        if (!decision.canFire()) {
            if (decision.refusal() == Refusal.INSUFFICIENT_CHARGE) {
                // Run the window so the upstream lazy fill persists.
                EnchantmentChargeRules.spend(unit, enchantment, byIndex,
                    decision.effectiveCastCost(), false, godmode);
            }
            return new Result(false, decision, false, before, unit.getEnchantmentCharge());
        }
        boolean paid = EnchantmentChargeRules.spend(unit, enchantment, byIndex,
            decision.effectiveCastCost(), false, godmode);
        if (!paid) {
            Decision refused = new Decision(false, Refusal.INSUFFICIENT_CHARGE, enchantment.type,
                decision.effectiveCastCost(), 0, false, decision.trainsEnchantUse(),
                INSUFFICIENT_CHARGE_MESSAGE);
            return new Result(false, refused, false, before, unit.getEnchantmentCharge());
        }
        boolean consumed = false;
        if (decision.consumeOne() && store != null) {
            store.remove(unit, 1);
            consumed = true;
        }
        return new Result(true, decision, consumed, before, unit.getEnchantmentCharge());
    }
}

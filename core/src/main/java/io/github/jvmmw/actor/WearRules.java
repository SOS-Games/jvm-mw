package io.github.jvmmw.actor;

import io.github.jvmmw.esm.CombatRules;
import io.github.jvmmw.esm.ItemUnit;

/**
 * Item condition wear for one event on one physical unit: a weapon
 * swing (landed or missed), a shield block, or a landed hit absorbed
 * by a random armor piece. The {@code wear*} methods are pure
 * value-in/value-out over an {@link ItemUnit}; the {@code apply*}
 * methods also write the new condition back. The caller keeps the
 * unequip-at-zero side effect (combat.cpp:155-156, :441-442
 * @ f4bec41; globalcontroller.lua:29-32 @ f4bec41).
 *
 * <p>The amounts ride {@link CombatRules}: swing wear is at least 1
 * and fWeaponDamageMult of the post-adjust damage, shield wear is
 * the int-cast damage, and armor wear is the floored armor gap.
 * This class adds the per-unit bookkeeping around them: the -1
 * untouched sentinel reads as full, armor writes clamp to the
 * record pool, items without condition never change, and no event
 * scales wear by skill — skill enters only through the damage the
 * event already carries.</p>
 */
public final class WearRules {
    /** The combat event that wears an item. */
    public enum Event {
        /** A melee or ranged swing, landed or missed. */
        WEAPON_SWING,
        /** A melee swing stopped by the worn shield. */
        SHIELD_BLOCK,
        /** A landed hit the picked random armor piece absorbed. */
        ARMOR_HIT
    }

    /**
     * One wear computation. {@code applies} is true only when
     * condition actually fell, so an undamaged item keeps its raw
     * charge (the -1 sentinel included) untouched. {@code broken}
     * is true when the item carries condition and ends at zero.
     */
    public record Result(int conditionBefore, int conditionAfter, int wear,
                         boolean broken, boolean applies) {
    }

    private WearRules() {
    }

    /**
     * Dispatch on the event kind. {@code damage} is the post-adjust
     * swing damage for WEAPON_SWING and the blocked damage for
     * SHIELD_BLOCK; {@code damageBeforeArmor}/{@code damageAfterArmor}
     * are the pre/post armor health damage for ARMOR_HIT. Unused
     * inputs per event are ignored.
     */
    public static Result wear(ItemUnit unit, Event event, double damage, boolean hit,
                              double damageBeforeArmor, double damageAfterArmor) {
        if (event == null) {
            return unchanged(unit);
        }
        return switch (event) {
            case WEAPON_SWING -> weaponWear(unit, damage, hit);
            case SHIELD_BLOCK -> shieldWear(unit, damage);
            case ARMOR_HIT -> armorWear(unit, damageBeforeArmor, damageAfterArmor);
        };
    }

    /**
     * OpenMW combat.cpp:410-444 @ f4bec41 (reduceWeaponCondition):
     * a miss zeroes the damage first, so every swing wears at
     * least 1; a hit wears fWeaponDamageMult of the post-adjust
     * damage, truncated, capped at the current condition.
     */
    public static Result weaponWear(ItemUnit unit, double damageAfterAdjust, boolean hit) {
        if (unit == null || !unit.hasCondition()) {
            return unchanged(unit);
        }
        int after = CombatRules.reducedWeaponCondition(unit.condition(), damageAfterAdjust, hit);
        return worn(unit, after);
    }

    /**
     * OpenMW combat.cpp:150-156 @ f4bec41 (blockMeleeAttack): a
     * blocked shield loses int(damage) condition, capped at its
     * current condition.
     */
    public static Result shieldWear(ItemUnit unit, double damage) {
        if (unit == null || !unit.hasCondition()) {
            return unchanged(unit);
        }
        int after = CombatRules.shieldWornCondition(unit.condition(), Math.max(0.0, damage));
        return worn(unit, after);
    }

    /**
     * OpenMW combat/local.lua:178-192 @ f4bec41 (applyArmor) with
     * globalcontroller.lua:27 @ f4bec41 (onModifyItemCondition):
     * the picked piece takes floor(after - before) condition,
     * clamped to [0, record maximum]. A non-negative delta (the hit
     * was not reduced) leaves the piece unchanged.
     */
    public static Result armorWear(ItemUnit unit, double damageBeforeArmor, double damageAfterArmor) {
        if (unit == null || !unit.hasCondition()) {
            return unchanged(unit);
        }
        int delta = CombatRules.armorWearDelta(damageBeforeArmor, damageAfterArmor);
        if (delta >= 0) {
            return unchanged(unit);
        }
        int after = Math.max(0, Math.min(unit.maxCondition(), unit.condition() + delta));
        return worn(unit, after);
    }

    /** {@link #weaponWear} with the write-back; returns the same result. */
    public static Result applyWeaponWear(ItemUnit unit, double damageAfterAdjust, boolean hit) {
        Result result = weaponWear(unit, damageAfterAdjust, hit);
        if (result.applies()) {
            unit.setCondition(result.conditionAfter());
        }
        return result;
    }

    /** {@link #shieldWear} with the write-back; returns the same result. */
    public static Result applyShieldWear(ItemUnit unit, double damage) {
        Result result = shieldWear(unit, damage);
        if (result.applies()) {
            unit.setCondition(result.conditionAfter());
        }
        return result;
    }

    /** {@link #armorWear} with the write-back; returns the same result. */
    public static Result applyArmorWear(ItemUnit unit, double damageBeforeArmor, double damageAfterArmor) {
        Result result = armorWear(unit, damageBeforeArmor, damageAfterArmor);
        if (result.applies()) {
            unit.setCondition(result.conditionAfter());
        }
        return result;
    }

    /** Whether this exact unit is broken (see {@link ItemUnit#isBroken()}). */
    public static boolean isBroken(ItemUnit unit) {
        return unit != null && unit.isBroken();
    }

    private static Result worn(ItemUnit unit, int after) {
        int before = unit.condition();
        int wear = before - after;
        return new Result(before, after, wear, after == 0, wear > 0);
    }

    private static Result unchanged(ItemUnit unit) {
        int current = unit == null ? 0 : unit.condition();
        return new Result(current, current, 0, unit != null && unit.isBroken(), false);
    }
}

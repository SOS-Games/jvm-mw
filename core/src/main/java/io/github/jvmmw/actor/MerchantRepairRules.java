package io.github.jvmmw.actor;

import io.github.jvmmw.esm.CombatRules;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.ItemUnit;
import io.github.jvmmw.esm.RepairRules;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;

/**
 * Merchant repair service model: which carried items show in the
 * repair list, what each one costs, and the per-item repair
 * itself. Upstream is mwgui/merchantrepair.cpp @ f4bec41:
 * weapons and armor with item health only (:57-67), priced per
 * missing condition point before the barter offer (:69-83), one
 * item per click restoring it to full (:147-170) — there is no
 * repair-all button and no skill or fatigue roll (that roll is
 * the separate self-repair path). A click whose price beats the
 * player's gold returns without touching anything (:151-153).
 *
 * <p>Prices here are 0 for items upstream never lists (full
 * condition, no item health, or a zero maximum); the floored-at-1
 * upstream price applies only to listed, damaged items. Gold
 * movement itself stays with the caller: {@link #repairOne}
 * reports the price and the gold left after it, and only writes
 * the restored condition on success.</p>
 */
public final class MerchantRepairRules {

    /** Why a repair did not happen; {@code NONE} on success. */
    public enum Refusal {
        NONE,
        /** Full, broken-pool, or no-condition item (or no unit). */
        NOT_REPAIRABLE,
        /** The offered price beats the player's gold. */
        INSUFFICIENT_GOLD
    }

    /** One listed item with its offered price, before any click. */
    public record Quote(ItemUnit unit, int condition, int maxCondition, int price) {
    }

    /**
     * Outcome of {@link #repairOne}. {@code price} is the offered
     * price (0 when not repairable); {@code goldAfter} is the
     * caller's gold minus the price on success, unchanged on
     * refusal. Condition fields bracket the attempt so a refusal
     * can be checked to have changed nothing.
     */
    public record Result(boolean repaired, int price, int goldAfter, Refusal refusal,
                         int conditionBefore, int conditionAfter) {
    }

    private MerchantRepairRules() {
    }

    /**
     * Whether one unit lists for merchant repair: it carries
     * condition, its record maximum is above zero, and the
     * current condition is below that maximum
     * (merchantrepair.cpp:62-67 @ f4bec41).
     */
    public static boolean isRepairable(ItemUnit unit) {
        return unit != null && unit.hasCondition()
            && unit.maxCondition() > 0 && unit.condition() < unit.maxCondition();
    }

    /**
     * The same test for a record plus an explicit current
     * condition reading. A negative reading is the -1 untouched
     * sentinel and reads as full (class.cpp:86-92 @ f4bec41), so
     * it never lists.
     */
    public static boolean isRepairable(EsmObject obj, int condition) {
        int max = CombatRules.maxItemHealth(obj);
        return CombatRules.hasItemHealth(obj) && max > 0 && condition >= 0 && condition < max;
    }

    /**
     * Base merchant price of one record at one condition,
     * before the barter offer: 0 when the item does not list,
     * otherwise the upstream formula (merchantrepair.cpp:69-83
     * @ f4bec41, via {@link RepairRules#merchantPrice}).
     */
    public static int priceFor(EsmObject obj, int condition) {
        if (!isRepairable(obj, condition)) {
            return 0;
        }
        return RepairRules.merchantPrice(CombatRules.maxItemHealth(obj), condition, obj.value);
    }

    /** {@link #priceFor(EsmObject, int)} over raw health numbers. */
    public static int priceFor(int maxHealth, int condition, int baseValue) {
        if (maxHealth <= 0 || condition < 0 || condition >= maxHealth) {
            return 0;
        }
        return RepairRules.merchantPrice(maxHealth, condition, baseValue);
    }

    /** Base price of one carried unit; 0 when it does not list. */
    public static int priceFor(ItemUnit unit) {
        return unit == null ? 0 : priceFor(unit.obj, unit.condition());
    }

    /**
     * Price after the barter offer (merchantrepair.cpp:83
     * @ f4bec41 passes the base price through the offer). A null
     * offer is the identity; the result clamps at 0, and a
     * non-listed item stays 0 without consulting the offer.
     */
    public static int offeredPrice(ItemUnit unit, IntUnaryOperator barterOffer) {
        int base = priceFor(unit);
        if (base <= 0 || barterOffer == null) {
            return base;
        }
        return Math.max(0, barterOffer.applyAsInt(base));
    }

    /**
     * The repairable units in one inventory, in the order given:
     * condition-carrying, damaged units only (a broken unit at 0
     * still lists). Null entries are skipped.
     */
    public static List<ItemUnit> repairableUnits(Iterable<? extends ItemUnit> inventory) {
        List<ItemUnit> listed = new ArrayList<>();
        if (inventory != null) {
            for (ItemUnit unit : inventory) {
                if (isRepairable(unit)) {
                    listed.add(unit);
                }
            }
        }
        return listed;
    }

    /** Offered price per listed unit, in inventory order. */
    public static List<Quote> quotes(Iterable<? extends ItemUnit> inventory, IntUnaryOperator barterOffer) {
        List<Quote> quotes = new ArrayList<>();
        for (ItemUnit unit : repairableUnits(inventory)) {
            quotes.add(new Quote(unit, unit.condition(), unit.maxCondition(), offeredPrice(unit, barterOffer)));
        }
        return quotes;
    }

    /** {@link #repairOne(ItemUnit, int, IntUnaryOperator)} with no barter offer. */
    public static Result repairOne(ItemUnit unit, int playerGold) {
        return repairOne(unit, playerGold, null);
    }

    /**
     * Repair one unit to full condition (merchantrepair.cpp:157
     * @ f4bec41) at the offered price, or refuse without changing
     * the unit: not repairable, or price above the player's gold
     * (:151-153). No partial repair — upstream restores the
     * record maximum in one click. Restacking the store entry
     * and moving the gold are the caller's steps (:159-167).
     */
    public static Result repairOne(ItemUnit unit, int playerGold, IntUnaryOperator barterOffer) {
        int before = unit == null ? 0 : unit.condition();
        if (!isRepairable(unit)) {
            return new Result(false, 0, playerGold, Refusal.NOT_REPAIRABLE, before, before);
        }
        int price = offeredPrice(unit, barterOffer);
        if (price > playerGold) {
            return new Result(false, price, playerGold, Refusal.INSUFFICIENT_GOLD, before, before);
        }
        unit.setCondition(unit.maxCondition());
        return new Result(true, price, playerGold - price, Refusal.NONE, before, unit.condition());
    }
}

package io.github.jvmmw.actor;

import io.github.jvmmw.esm.ContainerStore;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.ItemUnit;

import java.util.Locale;

/**
 * Condition gate and per-use wear for the player's own tools:
 * lockpicks (LOCK), probes (PROB) and repair hammers (REPA). Pure
 * value-in/value-out over an {@link ItemUnit}, beside {@link WearRules}
 * (weapon/armor wear) and {@link SecurityRules} (the pick/probe rolls);
 * the caller applies the spent-tool removal, sounds and messages.
 *
 * <p>Upstream models tool condition as item health: the -1 untouched
 * sentinel resolves to the record use count (class.cpp:86-92
 * @ f4bec41, {@code getItemHealth}), the maximum is the record's
 * {@code mUses} (lockpick.cpp:161-166, probe.cpp:159-164,
 * repair.cpp:93-98 @ f4bec41), and one attempt spends exactly one
 * use on every outcome — pick/probe always decrement
 * (security.cpp:74, :125 @ f4bec41) and repair subtracts
 * {@code min(uses, 1)} (repair.cpp:31-33 @ f4bec41), which is the
 * same step for the only reachable case, {@code uses > 0}. Java's
 * {@code ItemUnit.hasCondition()} covers weapons/armor only
 * (CombatRules.hasItemHealth), so this class resolves tool uses
 * from the charge and {@code toolUses} directly and writes wear
 * back through {@code setCondition}: plain charge semantics today,
 * clamped to the record pool if tools ever join that gate.</p>
 *
 * <p>Refusals are silent upstream, so {@code message} stays null:
 * a zero-use pick/probe returns before any message or sound is
 * set (security.cpp:37-39, :85-87 @ f4bec41) and the repair window
 * returns when the tool count is zero (mwgui/repair.cpp:149-150
 * @ f4bec41).</p>
 */
public final class ToolConditionRules {

    /** Which tool family a record belongs to. */
    public enum Kind {LOCKPICK, PROBE, REPAIR}

    /** Why a tool cannot be used; {@code NONE} when it can. */
    public enum Refusal {NONE, MISSING_TOOL, BROKEN_TOOL}

    /**
     * Use decision for one tool unit. {@code uses} is the resolved
     * remaining uses (0 when missing); {@code message} is null on
     * every refusal, matching the silent upstream early returns.
     * {@code spent} on {@link Wear} is the caller's signal to
     * remove the tool from its store (security.cpp:75-76, :126-127;
     * repair.cpp:85-89 @ f4bec41).
     */
    public record Decision(boolean usable, Refusal refusal, int uses, int maxUses, String message) {
    }

    /**
     * One use of wear. {@code applies} is true only when a usable
     * tool actually spent its use, so a refused attempt leaves the
     * raw charge (the -1 sentinel included) untouched.
     */
    public record Wear(int usesBefore, int usesAfter, int wear, boolean spent, boolean applies) {
    }

    private ToolConditionRules() {
    }

    /** Tool family of a record, or null for non-tools and null. */
    public static Kind kindOf(EsmObject obj) {
        if (obj == null) {
            return null;
        }
        return switch (obj.rec) {
            case "LOCK" -> Kind.LOCKPICK;
            case "PROB" -> Kind.PROBE;
            case "REPA" -> Kind.REPAIR;
            default -> null;
        };
    }

    /** Tool family of a unit's record, or null when unresolved. */
    public static Kind kindOf(ItemUnit unit) {
        return unit == null ? null : kindOf(unit.obj);
    }

    /** Whether the record is a lockpick, probe or repair tool. */
    public static boolean isTool(EsmObject obj) {
        return kindOf(obj) != null;
    }

    /**
     * Record maximum uses ({@code getItemMaxHealth}: lockpick.cpp:161-166,
     * probe.cpp:159-164, repair.cpp:93-98 @ f4bec41); 0 for non-tools.
     */
    public static int maxUses(EsmObject obj) {
        return isTool(obj) ? obj.toolUses : 0;
    }

    /**
     * Resolved remaining uses ({@code getItemHealth}, class.cpp:86-92
     * @ f4bec41): the -1 sentinel reads as the record maximum. A null
     * unit or unresolved record reads 0; {@link #decide} separates
     * that missing case from a genuinely spent tool.
     */
    public static int uses(ItemUnit unit) {
        if (unit == null || unit.obj == null) {
            return 0;
        }
        return unit.getCharge() == -1 ? unit.obj.toolUses : unit.getCharge();
    }

    /**
     * Whether this tool unit can be used now. Missing means no unit,
     * no resolved record, a non-tool record, or a non-positive count
     * (the repair window's count gate, mwgui/repair.cpp:149-150
     * @ f4bec41); broken means resolved uses at or below zero
     * (security.cpp:38, :86 @ f4bec41). The below-zero arm is a
     * Java-side guard: upstream only tests {@code == 0}, and a
     * negative charge cannot arise through the wear paths here.
     */
    public static Decision decide(ItemUnit unit) {
        if (unit == null || unit.obj == null || !isTool(unit.obj) || unit.getCount(false) <= 0) {
            return new Decision(false, Refusal.MISSING_TOOL, 0, unit == null ? 0 : maxUses(unit.obj), null);
        }
        int max = maxUses(unit.obj);
        int remaining = uses(unit);
        if (remaining <= 0) {
            return new Decision(false, Refusal.BROKEN_TOOL, remaining, max, null);
        }
        return new Decision(true, Refusal.NONE, remaining, max, null);
    }

    /** Whether {@link #decide} allows this unit. */
    public static boolean canUse(ItemUnit unit) {
        return decide(unit).usable();
    }

    /**
     * Wear for one use, without writing back. A usable tool spends
     * exactly one use (security.cpp:74, :125; repair.cpp:31-33
     * @ f4bec41); a refused tool spends nothing.
     */
    public static Wear wear(ItemUnit unit) {
        Decision decision = decide(unit);
        if (!decision.usable()) {
            return new Wear(decision.uses(), decision.uses(), 0, false, false);
        }
        int after = decision.uses() - 1;
        return new Wear(decision.uses(), after, 1, after == 0, true);
    }

    /** {@link #wear} with the write-back through {@code setCondition}. */
    public static Wear applyWear(ItemUnit unit) {
        Wear result = wear(unit);
        if (result.applies()) {
            unit.setCondition(result.usesAfter());
        }
        return result;
    }

    /**
     * First usable unit of a record in store order, or null when
     * the store or id is null/empty, the record is absent, or
     * every matching unit is missing or broken per {@link #decide}.
     * Upstream hands the clicked unit itself to the repair window
     * (mwgui/repair.cpp:123-134 @ f4bec41) behind the type-only
     * repair-tool filter (mwgui/sortfilteritemmodel.cpp:277-278
     * @ f4bec41); Java's picker returns only the record id over
     * aggregated stacks, so first-match search
     * (containerstore.cpp:952-1028 @ f4bec41) can land on a broken
     * unit ahead of a usable one. A spent upstream tool is removed
     * at once (mwmechanics/repair.cpp:85-89 @ f4bec41) and the next
     * same-id unit readied is the first in store order
     * (mwmechanics/repair.cpp:100-111 @ f4bec41); Java retains
     * broken entries, so first means first usable here.
     */
    public static ItemUnit firstUsableUnit(ContainerStore store, String recordId) {
        if (store == null || recordId == null || recordId.isEmpty()) {
            return null;
        }
        String wanted = recordId.toLowerCase(Locale.ROOT);
        for (ItemUnit entry : store.entries()) {
            if (wanted.equals(entry.recordId) && canUse(entry)) {
                return entry;
            }
        }
        return null;
    }

    /** Whether any unit of the record can be used now. */
    public static boolean hasUsable(ContainerStore store, String recordId) {
        return firstUsableUnit(store, recordId) != null;
    }

    /** Whether any unit of the record can be used now. */
    public static boolean hasUsable(ContainerStore store, EsmObject obj) {
        return obj != null && hasUsable(store, obj.id);
    }

    /**
     * Resolved uses of the {@link #firstUsableUnit}: the -1
     * sentinel reads as the record maximum (class.cpp:86-92
     * @ f4bec41) via {@link #uses}; 0 when no usable unit exists.
     * This is the count to hand the repair screen for a chosen
     * record id (its {@code setTool} seam).
     */
    public static int resolvedUses(ContainerStore store, String recordId) {
        ItemUnit unit = firstUsableUnit(store, recordId);
        return unit == null ? 0 : uses(unit);
    }
}

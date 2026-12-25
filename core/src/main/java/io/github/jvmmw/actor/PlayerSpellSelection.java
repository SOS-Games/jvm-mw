package io.github.jvmmw.actor;

import io.github.jvmmw.esm.ContainerStore;
import io.github.jvmmw.esm.ItemUnit;

import java.util.Collection;
import java.util.Locale;
import java.util.function.Predicate;

/**
 * The player's single spell-or-item selection over {@link Spells}
 * plus the inventory store's selected enchant item. OpenMW keeps
 * exactly one armed source: selecting a spell clears the enchant
 * item and selecting an item clears the spell
 * (windowmanagerimp.cpp:1549-1569 @ f4bec41, spellwindow.cpp:
 * 221-230 @ f4bec41), and the cast dispatch fires the spell when
 * one is armed, else the enchant item (worldimp.cpp:2946-2964
 * @ f4bec41). The store entry is the selection identity upstream
 * (spellmodel.cpp:141 @ f4bec41); equipping before selecting
 * (spellwindow.cpp:137-144 @ f4bec41) and all delivery stay with
 * the caller.
 */
public final class PlayerSpellSelection {
    /** What a row or cycle landing armed: an item, a spell, or nothing new. */
    public record AppliedSelection(boolean changed, boolean item, String id) {
    }

    private PlayerSpellSelection() {
    }

    /** Arms a spell and clears the enchant item (spellwindow.cpp:221-230 @ f4bec41). */
    public static void selectSpell(Spells spells, ContainerStore store, String spellId) {
        if (store != null) {
            store.setSelectedEnchantItem(null);
        }
        if (spells != null) {
            spells.setSelectedSpell(spellId);
        }
    }

    /**
     * Arms one store entry and clears the spell
     * (windowmanagerimp.cpp:1560-1563 @ f4bec41). A null unit
     * clears only the item half.
     */
    public static void selectItem(Spells spells, ContainerStore store, ItemUnit unit) {
        if (store != null) {
            store.setSelectedEnchantItem(unit);
        }
        if (unit != null && spells != null) {
            spells.setSelectedSpell("");
        }
    }

    /** The armed entry, or null when its count is spent or it left the store. */
    public static ItemUnit selectedUnit(ContainerStore store) {
        if (store == null) {
            return null;
        }
        ItemUnit unit = store.getSelectedEnchantItem();
        if (unit == null || unit.getCount() == 0 || !store.entries().contains(unit)) {
            return null;
        }
        return unit;
    }

    /** Record id of the armed entry for the spell-list provider, "" when none. */
    public static String selectedItemId(ContainerStore store) {
        ItemUnit unit = selectedUnit(store);
        return unit == null ? "" : unit.recordId;
    }

    /**
     * Resolves the entry to fire for one record id: the armed
     * entry when it matches, else a worn match, else the store's
     * first live entry. Null or empty ids resolve to null.
     */
    public static ItemUnit resolveUnit(ContainerStore store, Collection<ItemUnit> wornUnits, String itemId) {
        if (itemId == null || itemId.isEmpty()) {
            return null;
        }
        ItemUnit selected = selectedUnit(store);
        if (selected != null && selected.recordId.equalsIgnoreCase(itemId)) {
            return selected;
        }
        if (wornUnits != null) {
            for (ItemUnit worn : wornUnits) {
                if (worn != null && worn.getCount() != 0 && worn.recordId.equalsIgnoreCase(itemId)) {
                    return worn;
                }
            }
        }
        return store == null ? null : store.search(itemId.toLowerCase(Locale.ROOT));
    }

    /**
     * Arms one built row (click or cycle landing,
     * spellwindow.cpp:189-203, 295-302 @ f4bec41). An item row
     * whose entry cannot be resolved changes nothing, so the
     * caller can equip first and select after
     * (spellwindow.cpp:137-144 @ f4bec41).
     */
    public static AppliedSelection applyRow(Spells spells, ContainerStore store, SpellListModel.Row row) {
        if (row == null) {
            return new AppliedSelection(false, false, "");
        }
        if (row.type() == SpellListModel.TYPE_ENCHANTED_ITEM) {
            ItemUnit unit = resolveUnit(store, null, row.id());
            if (unit == null) {
                return new AppliedSelection(false, true, row.id());
            }
            boolean changed = selectedUnit(store) != unit
                || (spells != null && !spells.getSelectedSpell().isEmpty());
            selectItem(spells, store, unit);
            return new AppliedSelection(changed, true, row.id());
        }
        boolean changed = spells == null || !row.id().equalsIgnoreCase(spells.getSelectedSpell())
            || selectedUnit(store) != null;
        selectSpell(spells, store, row.id());
        return new AppliedSelection(changed, false, row.id());
    }

    /**
     * One cycle step over a freshly built model: the model's
     * next index (spellwindow.cpp:246-291 @ f4bec41 stacking
     * skip included) armed through {@link #applyRow}. The caller
     * supplies the stack test against the current row, as
     * {@link SpellListModel#nextIndex} documents.
     */
    public static AppliedSelection applyNext(Spells spells, ContainerStore store, SpellListModel model,
                                             boolean next, Predicate<SpellListModel.Row> stacksWithCurrent) {
        if (model == null || model.getItemCount() == 0) {
            return new AppliedSelection(false, false, "");
        }
        int index = model.nextIndex(next, stacksWithCurrent);
        if (index < 0 || index >= model.getItemCount()) {
            return new AppliedSelection(false, false, "");
        }
        return applyRow(spells, store, model.getItem(index));
    }
}

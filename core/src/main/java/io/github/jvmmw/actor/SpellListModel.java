package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmEnchantment;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.EsmSpell;
import io.github.jvmmw.esm.MagicRules;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

/**
 * Spell list rows: powers, spells, and WhenUsed/CastOnce
 * enchanted items, filtered and sorted. Ported from
 * mwgui/spellmodel.cpp (SpellModel) plus the cycle step from
 * mwgui/spellwindow.cpp:246-303 @ f4bec41. Inputs are plain
 * snapshots: spell records with their success chance, item
 * stacks with resolved cast cost and charge, and the selected
 * ids. Walking itself (attacking, paralyzed, and friends) stays
 * with the caller, as in SpellWindow::cycle.
 */
public final class SpellListModel {
    /** Row types in sort order (spellmodel.hpp:12-17 @ f4bec41). */
    public static final int TYPE_POWER = 0;
    public static final int TYPE_SPELL = 1;
    public static final int TYPE_ENCHANTED_ITEM = 2;

    /** One known-spell snapshot row. */
    public record SpellInput(EsmSpell spell, int successChance) {
    }

    /**
     * One enchanted-item stack snapshot. hasEquipmentSlots and
     * canEquipIntoEmptySlot mirror the two halves of the
     * spellmodel.cpp:151-153 @ f4bec41 skip test; rawCharge -1
     * reads as maxCharge (spellmodel.cpp:158-160 @ f4bec41).
     */
    public record ItemInput(String itemId, String name, int count, int enchantType, int effectiveCastCost,
                            float rawCharge, int maxCharge, boolean equipped, boolean hasEquipmentSlots,
                            boolean canEquipIntoEmptySlot, List<EsmEffect> effects) {
    }

    /** One built list row. */
    public record Row(int type, String name, String costColumn, String id, int count, boolean selected,
                      boolean active) {
    }

    private final List<Row> rows;

    // OpenMW spellmodel.cpp:22-27 @ f4bec41 (sortSpells: type,
    // then case-insensitive name); the sort itself is stable
    // (spellmodel.cpp:169 @ f4bec41).
    private static int compareRows(Row a, Row b) {
        if (a.type() != b.type()) {
            return Integer.compare(a.type(), b.type());
        }
        return a.name().compareToIgnoreCase(b.name());
    }

    private SpellListModel(List<Row> rows) {
        this.rows = rows;
    }

    /**
     * Builds the filtered, sorted row list. OpenMW
     * spellmodel.cpp:71-170 @ f4bec41 (update): powers and
     * spells carry cost/chance (powers no column), enchanted
     * items carry cost/charge with CastOnce fixed at 100/100
     * inactive. skillNames and attributeNames (either may be
     * null) feed the effect-name filter; indexes outside the
     * maps read as no name.
     */
    public static SpellListModel build(List<SpellInput> spells, List<ItemInput> items, String filter,
                                       String selectedSpellId, String selectedItemId,
                                       EsmMagicEffect[] byIndex, String[] skillNames, String[] attributeNames) {
        String filterLower = filter == null ? "" : filter.toLowerCase(Locale.ROOT);
        List<Row> built = new ArrayList<>();

        if (spells != null) {
            for (SpellInput input : spells) {
                EsmSpell spell = input == null ? null : input.spell();
                if (spell == null) {
                    continue;
                }
                if (spell.type != EsmSpell.TYPE_POWER && spell.type != EsmSpell.TYPE_SPELL) {
                    continue;
                }
                if (!matchesFilter(spell.name, spell.effects, filterLower, byIndex, skillNames, attributeNames)) {
                    continue;
                }
                int type = spell.type == EsmSpell.TYPE_SPELL ? TYPE_SPELL : TYPE_POWER;
                String costColumn = "";
                if (spell.type == EsmSpell.TYPE_SPELL) {
                    int cost = MagicRules.spellCost(spell, byIndex);
                    costColumn = cost + "/" + input.successChance();
                }
                boolean selected = selectedSpellId != null && spell.id != null
                    && spell.id.equalsIgnoreCase(selectedSpellId);
                built.add(new Row(type, spell.name == null ? "" : spell.name, costColumn,
                    spell.id == null ? "" : spell.id, 1, selected, true));
            }
        }

        boolean itemSelectedClaimed = false;
        if (items != null) {
            for (ItemInput item : items) {
                if (item == null) {
                    continue;
                }
                if (item.enchantType() != EsmEnchantment.WHEN_USED
                    && item.enchantType() != EsmEnchantment.CAST_ONCE) {
                    continue;
                }
                String name = item.name() == null ? "" : item.name();
                if (!matchesFilter(name, item.effects(), filterLower, byIndex, skillNames, attributeNames)) {
                    continue;
                }
                String costColumn;
                boolean active;
                if (item.enchantType() == EsmEnchantment.CAST_ONCE) {
                    costColumn = "100/100";
                    active = false;
                } else {
                    if (item.hasEquipmentSlots() && item.canEquipIntoEmptySlot()) {
                        continue;
                    }
                    int currentCharge = item.rawCharge() == -1f ? item.maxCharge() : (int) item.rawCharge();
                    costColumn = item.effectiveCastCost() + "/" + currentCharge;
                    active = item.equipped();
                }
                boolean selected = !itemSelectedClaimed && selectedItemId != null && item.itemId() != null
                    && item.itemId().equalsIgnoreCase(selectedItemId);
                if (selected) {
                    itemSelectedClaimed = true;
                }
                built.add(new Row(TYPE_ENCHANTED_ITEM, name, costColumn,
                    item.itemId() == null ? "" : item.itemId(), item.count(), selected, active));
            }
        }

        Collections.sort(built, SpellListModel::compareRows);
        return new SpellListModel(built);
    }

    /**
     * Name-or-effect filter test. OpenMW spellmodel.cpp:87-90,
     * 132-133 @ f4bec41 (update) with matchingEffectExists at
     * :45-69 @ f4bec41: the lowered name contains the lowered
     * filter, or any effect's full string does. Java builds the
     * full string from the effect name plus its skill or
     * attribute name (getMagicEffectString has no Java port yet).
     */
    private static boolean matchesFilter(String name, List<EsmEffect> effects, String filterLower,
                                         EsmMagicEffect[] byIndex, String[] skillNames, String[] attributeNames) {
        String loweredName = name == null ? "" : name.toLowerCase(Locale.ROOT);
        if (loweredName.contains(filterLower)) {
            return true;
        }
        if (effects == null) {
            return false;
        }
        for (EsmEffect line : effects) {
            EsmMagicEffect mgef = MagicRules.mgefAt(byIndex, line.effectId);
            if (mgef == null) {
                continue;
            }
            String full = io.github.jvmmw.esm.SpellMakingRules.displayName(mgef);
            String skillName = nameAt(skillNames, line.skill);
            if (skillName != null) {
                full += " " + skillName;
            }
            String attributeName = nameAt(attributeNames, line.attribute);
            if (attributeName != null) {
                full += " " + attributeName;
            }
            if (full.toLowerCase(Locale.ROOT).contains(filterLower)) {
                return true;
            }
        }
        return false;
    }

    private static String nameAt(String[] names, int index) {
        return names != null && index >= 0 && index < names.length ? names[index] : null;
    }

    /** All rows in list order (spellmodel.cpp:172-175 @ f4bec41 getItemCount source). */
    public List<Row> rows() {
        return Collections.unmodifiableList(rows);
    }

    // OpenMW spellmodel.cpp:172-175 @ f4bec41 (getItemCount).
    public int getItemCount() {
        return rows.size();
    }

    // OpenMW spellmodel.cpp:191-196 @ f4bec41 (getItem: bounds-checked).
    public Row getItem(int index) {
        if (index < 0 || index >= rows.size()) {
            throw new IllegalArgumentException("invalid spell index supplied");
        }
        return rows.get(index);
    }

    // OpenMW spellmodel.cpp:177-189 @ f4bec41 (getSelectedIndex:
    // first selected row, or -1).
    public int getSelectedIndex() {
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).selected()) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Cycle step. OpenMW spellwindow.cpp:246-303 @ f4bec41
     * (SpellWindow::cycle) selection core: with a current
     * selection, step in the direction (wrapping) until the move
     * is allowed to land — always lands when leaving a non-item
     * row; leaving an enchanted item lands on the first row that
     * is not a stacking enchanted item. stacksWithCurrent tests
     * the candidate against the current row (the caller supplies
     * the container-stack test). With no selection the step
     * lands on index 0; an empty list yields -1. The attacking /
     * paralyzed / knocked-down / dead / hit-recovery guards at
     * :250-255 stay with the caller.
     */
    public int nextIndex(boolean next, Predicate<Row> stacksWithCurrent) {
        int itemCount = rows.size();
        if (itemCount == 0) {
            return -1;
        }
        int currentIndex = getSelectedIndex();
        if (currentIndex < 0) {
            return 0;
        }
        Row current = rows.get(currentIndex);
        int nextIndex = currentIndex;
        for (int i = 0; i < itemCount; i++) {
            nextIndex += next ? 1 : -1;
            nextIndex = (nextIndex + itemCount) % itemCount;
            if (current.type() != TYPE_ENCHANTED_ITEM) {
                break;
            }
            Row candidate = rows.get(nextIndex);
            if (candidate.type() != TYPE_ENCHANTED_ITEM
                || stacksWithCurrent == null || !stacksWithCurrent.test(candidate)) {
                break;
            }
        }
        return nextIndex;
    }
}

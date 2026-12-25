package io.github.jvmmw.actor;

import io.github.jvmmw.esm.ContainerStore;
import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmEnchantment;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.EsmSpell;
import io.github.jvmmw.esm.ItemUnit;
import io.github.jvmmw.esm.MagicRules;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Single spell-or-item selection ({@code PlayerSpellSelection}
 * over {@code Spells} plus the store's selected enchant item):
 * windowmanagerimp.cpp:1549-1569 @ f4bec41 arms exactly one
 * source, spellwindow.cpp:221-230 @ f4bec41 selecting a spell
 * clears the item, and worldimp.cpp:2946-2964 @ f4bec41 fires
 * the spell else the item. Spell-list rows and spell entries
 * stay as {@code SpellListModelTest} pins them.
 */
class PlayerSpellSelectionTest {
    private static EsmObject enchantedObject(String id, String enchantId) {
        EsmObject obj = new EsmObject();
        obj.id = id;
        obj.enchantId = enchantId;
        return obj;
    }

    private static ItemUnit addUnit(ContainerStore store, String id, String enchantId, float charge) {
        ItemUnit unit = new ItemUnit(id, enchantedObject(id, enchantId), 1);
        unit.setEnchantmentCharge(charge);
        return store.add(unit, 1, u -> 77f);
    }

    private static EsmMagicEffect[] table() {
        EsmMagicEffect mgef = new EsmMagicEffect();
        mgef.index = 14;
        mgef.id = "Fire Damage";
        mgef.baseCost = 3f;
        EsmMagicEffect[] byIndex = new EsmMagicEffect[MagicRules.EFFECT_COUNT];
        byIndex[mgef.index] = mgef;
        return byIndex;
    }

    private static SpellListModel.Row itemRow(String id, String name) {
        return new SpellListModel.Row(SpellListModel.TYPE_ENCHANTED_ITEM, name, "5/30", id, 1, false, true);
    }

    private static SpellListModel.Row spellRow(String id, String name) {
        return new SpellListModel.Row(SpellListModel.TYPE_SPELL, name, "15/80", id, 1, false, true);
    }

    // windowmanagerimp.cpp:1549-1569 @ f4bec41: arming either side
    // clears the other; the known-spell list itself is untouched.
    @Test
    void selectingSpellClearsItemAndViceVersa() {
        Spells spells = new Spells(List.of("heal", "fireball"));
        ContainerStore store = new ContainerStore(true);
        ItemUnit ring = addUnit(store, "ring_1", "ench_ring", 30f);

        PlayerSpellSelection.selectItem(spells, store, ring);
        assertEquals("", spells.getSelectedSpell());
        assertSame(ring, PlayerSpellSelection.selectedUnit(store));
        assertEquals("ring_1", PlayerSpellSelection.selectedItemId(store));
        assertEquals(List.of("heal", "fireball"), spells.getSpells());

        PlayerSpellSelection.selectSpell(spells, store, "heal");
        assertEquals("heal", spells.getSelectedSpell());
        assertNull(PlayerSpellSelection.selectedUnit(store));
        assertEquals("", PlayerSpellSelection.selectedItemId(store));
        assertEquals(2, spells.size());

        PlayerSpellSelection.selectItem(spells, store, ring);
        assertEquals("", spells.getSelectedSpell());
        assertEquals("ring_1", PlayerSpellSelection.selectedItemId(store));
    }

    // containerstore.cpp:591-594 @ f4bec41 (via ContainerStore.remove):
    // emptying the armed entry clears the item selection.
    @Test
    void consumingLastArmedUnitClearsSelection() {
        Spells spells = new Spells();
        ContainerStore store = new ContainerStore(true);
        ItemUnit scroll = addUnit(store, "scroll_1", "ench_scroll", -1f);
        PlayerSpellSelection.selectItem(spells, store, scroll);
        assertEquals("scroll_1", PlayerSpellSelection.selectedItemId(store));

        store.remove(scroll, 1);
        assertNull(PlayerSpellSelection.selectedUnit(store));
        assertEquals("", PlayerSpellSelection.selectedItemId(store));
    }

    // Resolution order: armed entry, then worn, then first live
    // entry. Distinct partial charges keep the two same-record
    // entries from stacking (ContainerStore.stacks).
    @Test
    void resolveUnitPrefersSelectedThenWornThenSearch() {
        ContainerStore store = new ContainerStore(true);
        ItemUnit first = addUnit(store, "ring_1", "ench_ring", 10f);
        ItemUnit second = addUnit(store, "ring_1", "ench_ring", 20f);
        assertEquals(2, store.liveEntries().size());

        // No armed or worn match: the first live entry wins.
        assertSame(first, PlayerSpellSelection.resolveUnit(store, List.of(), "ring_1"));
        // No armed entry: the worn match beats the first search hit.
        assertSame(second, PlayerSpellSelection.resolveUnit(store, List.of(second), "ring_1"));
        // Armed entry beats worn.
        store.setSelectedEnchantItem(first);
        assertSame(first, PlayerSpellSelection.resolveUnit(store, List.of(second), "ring_1"));
        assertNull(PlayerSpellSelection.resolveUnit(store, List.of(second), ""));
        assertNull(PlayerSpellSelection.resolveUnit(store, List.of(second), "missing_1"));
        assertNull(PlayerSpellSelection.resolveUnit(null, null, "ring_1"));
    }

    // spellwindow.cpp:189-203 @ f4bec41: a row arms its side and
    // disarms the other; an unresolvable item row changes nothing.
    @Test
    void applyRowArmsClickedSideOnly() {
        Spells spells = new Spells(List.of("heal"));
        ContainerStore store = new ContainerStore(true);
        ItemUnit ring = addUnit(store, "ring_1", "ench_ring", 30f);

        PlayerSpellSelection.AppliedSelection spellApplied =
            PlayerSpellSelection.applyRow(spells, store, spellRow("heal", "Heal"));
        assertTrue(spellApplied.changed());
        assertFalse(spellApplied.item());
        assertEquals("heal", spells.getSelectedSpell());

        PlayerSpellSelection.AppliedSelection itemApplied =
            PlayerSpellSelection.applyRow(spells, store, itemRow("ring_1", "Ring"));
        assertTrue(itemApplied.changed());
        assertTrue(itemApplied.item());
        assertEquals("", spells.getSelectedSpell());
        assertSame(ring, PlayerSpellSelection.selectedUnit(store));

        // Re-applying the armed row reports no change.
        assertFalse(PlayerSpellSelection.applyRow(spells, store, itemRow("ring_1", "Ring")).changed());

        PlayerSpellSelection.AppliedSelection missing =
            PlayerSpellSelection.applyRow(spells, store, itemRow("missing_1", "Missing"));
        assertFalse(missing.changed());
        assertTrue(missing.item());
        assertSame(ring, PlayerSpellSelection.selectedUnit(store));
    }

    // spellwindow.cpp:246-303 @ f4bec41: cycle steps over the built
    // model and arms the landing row, wrapping at the ends.
    @Test
    void applyNextCyclesSpellThenItemAndWraps() {
        EsmSpell spell = new EsmSpell();
        spell.id = "aaa";
        spell.name = "Aaa Spell";
        spell.type = EsmSpell.TYPE_SPELL;
        spell.flags = EsmSpell.AUTOCALC;
        spell.effects.add(new EsmEffect(14, -1, -1, 0, 0, 10, 5, 15));
        SpellListModel.SpellInput spellInput = new SpellListModel.SpellInput(spell, 80);
        SpellListModel.ItemInput ringInput = new SpellListModel.ItemInput("ring_1", "Ring", 1,
            EsmEnchantment.WHEN_USED, 5, 30f, 40, true, false, false, List.of());

        Spells spells = new Spells(List.of("aaa"));
        ContainerStore store = new ContainerStore(true);
        ItemUnit ring = addUnit(store, "ring_1", "ench_ring", 30f);

        spells.setSelectedSpell("aaa");
        SpellListModel model = SpellListModel.build(List.of(spellInput), List.of(ringInput), "",
            spells.getSelectedSpell(), PlayerSpellSelection.selectedItemId(store), table(), null, null);
        PlayerSpellSelection.AppliedSelection next =
            PlayerSpellSelection.applyNext(spells, store, model, true, null);
        assertTrue(next.changed());
        assertTrue(next.item());
        assertEquals("", spells.getSelectedSpell());
        assertSame(ring, PlayerSpellSelection.selectedUnit(store));

        SpellListModel wrapped = SpellListModel.build(List.of(spellInput), List.of(ringInput), "",
            spells.getSelectedSpell(), PlayerSpellSelection.selectedItemId(store), table(), null, null);
        PlayerSpellSelection.AppliedSelection back =
            PlayerSpellSelection.applyNext(spells, store, wrapped, true, null);
        assertTrue(back.changed());
        assertFalse(back.item());
        assertEquals("aaa", spells.getSelectedSpell());
        assertNull(PlayerSpellSelection.selectedUnit(store));

        // Empty model steps nowhere and touches nothing.
        PlayerSpellSelection.AppliedSelection none = PlayerSpellSelection.applyNext(spells, store,
            SpellListModel.build(List.of(), List.of(), "", null, null, table(), null, null), true, null);
        assertFalse(none.changed());
        assertEquals("aaa", spells.getSelectedSpell());
    }

    @Test
    void nullSelectionInputsAreSafe() {
        assertNull(PlayerSpellSelection.selectedUnit(null));
        assertEquals("", PlayerSpellSelection.selectedItemId(null));
        assertFalse(PlayerSpellSelection.applyRow(null, null, null).changed());
        assertFalse(PlayerSpellSelection.applyNext(null, null, null, true, null).changed());
        PlayerSpellSelection.selectSpell(null, null, null);
        PlayerSpellSelection.selectItem(null, null, null);
    }
}

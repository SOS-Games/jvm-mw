package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmEnchantment;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.EsmSpell;
import io.github.jvmmw.esm.MagicRules;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Row building, type/name sort, filters, and the cycle step. */
class SpellListModelTest {
    private static EsmMagicEffect mgef(int index, float baseCost, String name) {
        EsmMagicEffect mgef = new EsmMagicEffect();
        mgef.index = index;
        mgef.id = name;
        mgef.baseCost = baseCost;
        return mgef;
    }

    private static EsmEffect line(int effectId) {
        // magn 5/15, dur 10, base cost 3 -> game spell cost 15 (MagicRulesTest).
        return new EsmEffect(effectId, -1, -1, 0, 0, 10, 5, 15);
    }

    private static EsmSpell spell(String id, String name, int type, int effectId) {
        EsmSpell spell = new EsmSpell();
        spell.id = id;
        spell.name = name;
        spell.type = type;
        spell.flags = EsmSpell.AUTOCALC;
        if (effectId >= 0) {
            spell.effects.add(line(effectId));
        }
        return spell;
    }

    private static EsmMagicEffect[] byIndex(EsmMagicEffect... rows) {
        EsmMagicEffect[] byIndex = new EsmMagicEffect[MagicRules.EFFECT_COUNT];
        for (EsmMagicEffect row : rows) {
            byIndex[row.index] = row;
        }
        return byIndex;
    }

    private static SpellListModel.SpellInput spellInput(EsmSpell spell, int chance) {
        return new SpellListModel.SpellInput(spell, chance);
    }

    private static SpellListModel.ItemInput item(String id, String name, int count, int enchantType,
                                                 int castCost, float rawCharge, int maxCharge, boolean equipped,
                                                 boolean hasSlots, boolean canEquip) {
        return new SpellListModel.ItemInput(id, name, count, enchantType, castCost, rawCharge, maxCharge,
            equipped, hasSlots, canEquip, List.of(line(14)));
    }

    private EsmMagicEffect[] table() {
        return byIndex(mgef(14, 3f, "Fire Damage"));
    }

    @Test
    void rowsSortByTypeThenNameWithCostColumns() {
        List<SpellListModel.SpellInput> spells = List.of(
            spellInput(spell("fireball", "Fireball", EsmSpell.TYPE_SPELL, 14), 80),
            spellInput(spell("racial", "Racial Power", EsmSpell.TYPE_POWER, -1), 100),
            spellInput(spell("sneezing", "Sneezing", EsmSpell.TYPE_DISEASE, 14), 50));
        List<SpellListModel.ItemInput> items = List.of(
            item("ring_1", "Ring", 2, EsmEnchantment.WHEN_USED, 5, 30f, 40, true, false, false),
            item("scroll_1", "Scroll", 1, EsmEnchantment.CAST_ONCE, 0, -1f, 0, false, false, false));
        SpellListModel model = SpellListModel.build(spells, items, "", null, null, table(), null, null);
        // disease excluded; order: power, spell, items by name (Ring before Scroll).
        assertEquals(4, model.getItemCount());
        assertEquals(SpellListModel.TYPE_POWER, model.getItem(0).type());
        assertEquals(SpellListModel.TYPE_SPELL, model.getItem(1).type());
        assertEquals("15/80", model.getItem(1).costColumn());
        assertEquals("", model.getItem(0).costColumn());
        assertEquals(SpellListModel.TYPE_ENCHANTED_ITEM, model.getItem(2).type());
        assertEquals("5/30", model.getItem(2).costColumn());
        assertEquals(2, model.getItem(2).count());
        assertTrue(model.getItem(2).active());
        // CastOnce row is fixed 100/100 and inactive.
        assertEquals("100/100", model.getItem(3).costColumn());
        assertFalse(model.getItem(3).active());
    }

    @Test
    void unequippableWhenUsedSkippedAndFullChargeReads() {
        List<SpellListModel.ItemInput> items = List.of(
            // equippable into an empty slot: skipped by the spellmodel rule.
            item("ring_skip", "Skipped Ring", 1, EsmEnchantment.WHEN_USED, 5, 30f, 40, false, true, true),
            // raw -1 reads as the maximum charge.
            item("amulet_1", "Amulet", 1, EsmEnchantment.WHEN_USED, 7, -1f, 44, false, false, false),
            // constant-effect rows are not listed at all.
            item("robe_1", "Robe", 1, EsmEnchantment.CONSTANT_EFFECT, 0, -1f, 0, true, true, false));
        SpellListModel model = SpellListModel.build(List.of(), items, "", null, null, table(), null, null);
        assertEquals(1, model.getItemCount());
        assertEquals("7/44", model.getItem(0).costColumn());
        assertFalse(model.getItem(0).active());
    }

    @Test
    void filterMatchesNamesAndEffectNames() {
        List<SpellListModel.SpellInput> spells = List.of(
            spellInput(spell("bolt", "Bolt", EsmSpell.TYPE_SPELL, 14), 60),
            spellInput(spell("heal", "Heal", EsmSpell.TYPE_SPELL, -1), 90));
        // name filter is case-insensitive on both sides.
        SpellListModel byName = SpellListModel.build(spells, List.of(), "HEAL", null, null, table(), null, null);
        assertEquals(1, byName.getItemCount());
        assertEquals("heal", byName.getItem(0).id());
        // effect-name filter: "damage" matches only via Fire Damage.
        SpellListModel byEffect = SpellListModel.build(spells, List.of(), "damage", null, null, table(), null, null);
        assertEquals(1, byEffect.getItemCount());
        assertEquals("bolt", byEffect.getItem(0).id());
        // no match: zero rows, selected index -1.
        SpellListModel none = SpellListModel.build(spells, List.of(), "zzz", null, null, table(), null, null);
        assertEquals(0, none.getItemCount());
        assertEquals(-1, none.getSelectedIndex());
    }

    @Test
    void selectionAndBoundsChecks() {
        List<SpellListModel.SpellInput> spells = List.of(
            spellInput(spell("fireball", "Fireball", EsmSpell.TYPE_SPELL, 14), 80),
            spellInput(spell("heal", "Heal", EsmSpell.TYPE_SPELL, -1), 90));
        SpellListModel model = SpellListModel.build(spells, List.of(), "", "heal", null, table(), null, null);
        // sorted by name: Fireball (0), Heal (1, selected).
        assertEquals(1, model.getSelectedIndex());
        assertTrue(model.getItem(1).selected());
        assertEquals(-1, SpellListModel.build(spells, List.of(), "", null, null, table(), null, null)
            .getSelectedIndex());
        assertThrows(IllegalArgumentException.class, () -> model.getItem(2));
        assertThrows(IllegalArgumentException.class, () -> model.getItem(-1));
    }

    @Test
    void cycleStepsWrapAndSkipStackingEnchantedItems() {
        List<SpellListModel.SpellInput> spells = List.of(
            spellInput(spell("aaa", "Aaa Spell", EsmSpell.TYPE_SPELL, 14), 80));
        List<SpellListModel.ItemInput> items = List.of(
            item("ring_1", "Ring", 1, EsmEnchantment.WHEN_USED, 5, 30f, 40, true, false, false),
            item("ring_1", "Ring", 1, EsmEnchantment.WHEN_USED, 5, 30f, 40, false, false, false),
            item("wand_1", "Wand", 1, EsmEnchantment.WHEN_USED, 9, 20f, 40, false, false, false));
        java.util.function.Predicate<SpellListModel.Row> stacksWithRing =
            row -> row.id().equals("ring_1");
        // rows: Aaa Spell (0), Ring (1, selected item), Ring (2), Wand (3).
        SpellListModel model = SpellListModel.build(spells, items, "", null, "ring_1", table(), null, null);
        assertEquals(1, model.getSelectedIndex());
        // forward: Ring(2) stacks with the current ring, skip to Wand(3).
        assertEquals(3, model.nextIndex(true, stacksWithRing));
        // backward: the spell row is not an enchanted item, lands immediately.
        assertEquals(0, model.nextIndex(false, stacksWithRing));
        // from a spell row the step always lands, wrapping at the ends.
        SpellListModel spellSelected = SpellListModel.build(spells, items, "", "aaa", null, table(), null, null);
        assertEquals(1, spellSelected.nextIndex(true, stacksWithRing));
        assertEquals(3, spellSelected.nextIndex(false, stacksWithRing));
        // no selection steps to index 0; empty list steps nowhere.
        SpellListModel noSelection = SpellListModel.build(spells, items, "", null, null, table(), null, null);
        assertEquals(0, noSelection.nextIndex(true, stacksWithRing));
        assertEquals(-1, SpellListModel.build(List.of(), List.of(), "", null, null, table(), null, null)
            .nextIndex(true, stacksWithRing));
    }
}

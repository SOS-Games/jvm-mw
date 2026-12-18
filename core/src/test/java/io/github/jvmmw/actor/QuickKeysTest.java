package io.github.jvmmw.actor;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** QuickKeys slots, validate replacement, unassign, activation descriptors. */
class QuickKeysTest {
    private static final class Inventory implements QuickKeys.InventoryProvider {
        final Map<String, Integer> counts = new HashMap<>();
        final Map<String, String> replacements = new HashMap<>();

        @Override
        public int countOf(String id) {
            return counts.getOrDefault(id, 0);
        }

        @Override
        public String findReplacementId(String id) {
            return replacements.get(id);
        }
    }

    private static final class Context implements QuickKeys.ActivationContext {
        boolean attacking;
        boolean knockedDown;
        boolean hitRecovery;
        boolean paralyzed;
        boolean dead;
        final Set<String> held = new HashSet<>();
        final Set<String> equipped = new HashSet<>();
        final Set<String> spells = new HashSet<>();
        final Set<String> equippable = new HashSet<>();

        @Override
        public boolean attackingOrCasting() {
            return attacking;
        }

        @Override
        public boolean knockedDown() {
            return knockedDown;
        }

        @Override
        public boolean hitRecovery() {
            return hitRecovery;
        }

        @Override
        public boolean paralyzed() {
            return paralyzed;
        }

        @Override
        public boolean dead() {
            return dead;
        }

        @Override
        public boolean containsItem(String heldId) {
            return held.contains(heldId);
        }

        @Override
        public boolean isEquipped(String id) {
            return equipped.contains(id);
        }

        @Override
        public boolean hasSpell(String spellId) {
            return spells.contains(spellId);
        }

        @Override
        public boolean canEquip(String id) {
            return equippable.contains(id);
        }
    }

    // quickkeysmenu.cpp:53-60, 140-171 @ f4bec41: fresh slots are
    // unassigned except key 10 (slot 9), which is hand-to-hand.
    @Test
    void freshSlots() {
        QuickKeys keys = new QuickKeys();
        assertEquals(QuickKeys.Type.UNASSIGNED, keys.typeAt(0));
        assertEquals(QuickKeys.Type.UNASSIGNED, keys.typeAt(8));
        assertEquals(QuickKeys.Type.HAND_TO_HAND, keys.typeAt(9));
        assertEquals(10, QuickKeys.keyNumber(9));
        assertEquals(1, QuickKeys.keyNumber(0));
    }

    // quickkeysmenu.cpp:81-108 @ f4bec41 (validate): a held item
    // stays; at count 0 the held pointer swaps to the replacement
    // while the recorded id stays. Magic slots never validate.
    @Test
    void validateKeepsAndSwaps() {
        QuickKeys keys = new QuickKeys();
        Inventory inventory = new Inventory();
        keys.assignItem(0, "iron_sword", "Iron Sword");
        inventory.counts.put("iron_sword", 1);
        keys.validate(0, inventory);
        assertEquals("iron_sword", keys.heldIdAt(0));
        inventory.counts.put("iron_sword", 0);
        inventory.replacements.put("iron_sword", "steel_sword");
        keys.validate(0, inventory);
        assertEquals("steel_sword", keys.heldIdAt(0));
        assertEquals("iron_sword", keys.idAt(0));

        keys.assignMagic(1, "fireball", "Fireball");
        keys.validate(1, inventory);
        assertEquals(QuickKeys.Type.MAGIC, keys.typeAt(1));
        assertEquals("fireball", keys.idAt(1));
        assertEquals("", keys.heldIdAt(1));
    }

    // quickkeysmenu.cpp:140-171 @ f4bec41 (unassign): key 10 returns
    // to hand-to-hand (id/name kept there, per the C++ arms); other
    // keys clear to unassigned.
    @Test
    void unassignSlots() {
        QuickKeys keys = new QuickKeys();
        keys.assignItem(0, "iron_sword", "Iron Sword");
        keys.unassign(0);
        assertEquals(QuickKeys.Type.UNASSIGNED, keys.typeAt(0));
        assertEquals("", keys.idAt(0));
        assertEquals("", keys.nameAt(0));
        keys.assignItem(9, "iron_sword", "Iron Sword");
        keys.unassign(9);
        assertEquals(QuickKeys.Type.HAND_TO_HAND, keys.typeAt(9));
        assertEquals("iron_sword", keys.idAt(9));
    }

    // quickkeysmenu.cpp:357-466 @ f4bec41 (activateQuickKey decisions).
    @Test
    void activationDescriptors() {
        QuickKeys keys = new QuickKeys();
        Inventory inventory = new Inventory();
        Context context = new Context();
        // Empty slot: no action.
        assertEquals(QuickKeys.ActionKind.NONE, keys.activate(0, inventory, context).kind());

        keys.assignItem(0, "iron_sword", "Iron Sword");
        inventory.counts.put("iron_sword", 1);
        context.held.add("iron_sword");
        QuickKeys.Action use = keys.activate(0, inventory, context);
        assertEquals(QuickKeys.ActionKind.USE_ITEM, use.kind());
        assertEquals("iron_sword", use.id());

        context.held.clear();
        inventory.counts.clear();
        assertEquals(QuickKeys.ActionKind.ITEM_NOT_IN_INVENTORY,
            keys.activate(0, inventory, context).kind());

        keys.assignMagicItem(2, "scroll_fire", "Scroll of Fireball");
        inventory.counts.put("scroll_fire", 1);
        context.held.add("scroll_fire");
        assertEquals(QuickKeys.ActionKind.SELECT_ENCHANT_ITEM,
            keys.activate(2, inventory, context).kind());

        keys.assignMagic(1, "fireball", "Fireball");
        assertEquals(QuickKeys.ActionKind.SPELL_NOT_KNOWN,
            keys.activate(1, inventory, context).kind());
        context.spells.add("fireball");
        QuickKeys.Action cast = keys.activate(1, inventory, context);
        assertEquals(QuickKeys.ActionKind.CAST_SPELL, cast.kind());
        assertEquals("fireball", cast.id());

        assertEquals(QuickKeys.ActionKind.HAND_TO_HAND,
            keys.activate(9, inventory, context).kind());
    }

    // quickkeysmenu.cpp:369-388 @ f4bec41: attacking delays and parks
    // the key; paralyzed/dead blocks outright, checked first.
    @Test
    void activationDelayAndBlock() {
        QuickKeys keys = new QuickKeys();
        Inventory inventory = new Inventory();
        Context context = new Context();
        keys.assignItem(0, "iron_sword", "Iron Sword");
        inventory.counts.put("iron_sword", 1);
        context.held.add("iron_sword");
        context.attacking = true;
        assertEquals(QuickKeys.ActionKind.DELAYED, keys.activate(0, inventory, context).kind());
        assertEquals(0, keys.activatedSlot());
        context.attacking = false;
        assertEquals(QuickKeys.ActionKind.USE_ITEM, keys.updateActivated(inventory, context).kind());
        assertEquals(-1, keys.activatedSlot());

        context.attacking = true;
        context.dead = true;
        assertEquals(QuickKeys.ActionKind.BLOCKED, keys.activate(0, inventory, context).kind());
        context.attacking = false;
        context.paralyzed = true;
        context.dead = false;
        assertEquals(QuickKeys.ActionKind.BLOCKED, keys.activate(0, inventory, context).kind());
    }

    // quickkeysmenu.cpp:69-79 @ f4bec41 (clear) and the saved-form
    // snapshot (quickkeys.hpp:25-35 @ f4bec41).
    @Test
    void clearAndSnapshot() {
        QuickKeys keys = new QuickKeys();
        keys.assignItem(0, "iron_sword", "Iron Sword");
        keys.assignMagic(1, "fireball", "Fireball");
        assertEquals(new QuickKeys.SlotSnapshot(QuickKeys.Type.ITEM, "iron_sword"),
            keys.snapshot().get(0));
        assertEquals(new QuickKeys.SlotSnapshot(QuickKeys.Type.MAGIC, "fireball"),
            keys.snapshot().get(1));
        assertEquals(new QuickKeys.SlotSnapshot(QuickKeys.Type.HAND_TO_HAND, ""),
            keys.snapshot().get(9));
        keys.clear();
        assertEquals(QuickKeys.Type.UNASSIGNED, keys.typeAt(0));
        assertEquals(QuickKeys.Type.HAND_TO_HAND, keys.typeAt(9));
        assertEquals(-1, keys.activatedSlot());
    }
}

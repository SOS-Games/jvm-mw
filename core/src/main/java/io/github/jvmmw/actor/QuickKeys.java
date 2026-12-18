package io.github.jvmmw.actor;

import java.util.ArrayList;
import java.util.List;

/**
 * Ten-slot quickkey model (quickkeysmenu.cpp @ f4bec41). Slots are
 * 0-based here; slot 9 is key 10, the hand-to-hand slot. Activation
 * defers to {@link ActivationContext} inputs and returns an
 * {@link Action} descriptor instead of touching inventory or spells.
 * Save write/read (quickkeysmenu.cpp:575-687) is deferred: the
 * integrator serializes {@link #snapshot()} (type + id per slot).
 */
public final class QuickKeys {
    /** quickkeysmenu.cpp:40, 53-60 @ f4bec41 (10 keys, indices 1..10). */
    public static final int SLOT_COUNT = 10;

    /** ESM quickkey types with saved values (quickkeys.hpp:16-23 @ f4bec41). */
    public enum Type {
        ITEM(0),
        MAGIC(1),
        MAGIC_ITEM(2),
        UNASSIGNED(3),
        HAND_TO_HAND(4);

        public final int savedValue;

        Type(int savedValue) {
            this.savedValue = savedValue;
        }
    }

    /** Activation outcomes (quickkeysmenu.cpp:357-466 @ f4bec41). */
    public enum ActionKind {
        NONE,
        DELAYED,
        BLOCKED,
        USE_ITEM,
        SELECT_ENCHANT_ITEM,
        CAST_SPELL,
        HAND_TO_HAND,
        ITEM_NOT_IN_INVENTORY,
        SPELL_NOT_KNOWN
    }

    /** What activation resolved to; id/name carry the slot payload. */
    public record Action(ActionKind kind, String id, String name) {
    }

    /** Saved-form slot (quickkeys.hpp:25-29 @ f4bec41): type and id only. */
    public record SlotSnapshot(Type type, String id) {
    }

    /** Inventory answers activation and validation need. */
    public interface InventoryProvider {
        /** Held count of a record id, 0 when absent. */
        int countOf(String id);

        /** Compatible replacement record id, or null when none exists. */
        String findReplacementId(String id);
    }

    /** Player-state answers activation needs (quickkeysmenu.cpp:371-374 @ f4bec41). */
    public interface ActivationContext {
        boolean attackingOrCasting();

        boolean knockedDown();

        boolean hitRecovery();

        boolean paralyzed();

        boolean dead();

        /** True when the held stack is still in the inventory. */
        boolean containsItem(String heldId);

        boolean isEquipped(String id);

        boolean hasSpell(String spellId);

        /** True when the item has equip slots (quickkeysmenu.cpp:423 @ f4bec41). */
        boolean canEquip(String id);
    }

    private static final class Slot {
        Type type = Type.UNASSIGNED;
        String id = "";
        String heldId = "";
        String name = "";
    }

    private final Slot[] slots = new Slot[SLOT_COUNT];
    private int activatedSlot = -1;

    // quickkeysmenu.cpp:53-60 @ f4bec41: every slot starts unassigned,
    // which makes key 10 hand-to-hand.
    public QuickKeys() {
        for (int i = 0; i < SLOT_COUNT; i++) {
            slots[i] = new Slot();
            unassign(i);
        }
    }

    public Type typeAt(int slot) {
        return slotAt(slot).type;
    }

    public String idAt(int slot) {
        return slotAt(slot).id;
    }

    /** The held stack the button points at (quickkeysmenu.cpp:94 @ f4bec41). */
    public String heldIdAt(int slot) {
        return slotAt(slot).heldId;
    }

    public String nameAt(int slot) {
        return slotAt(slot).name;
    }

    /** 1-based key number of a slot (quickkeysmenu.cpp:55 @ f4bec41). */
    public static int keyNumber(int slot) {
        return slot + 1;
    }

    // quickkeysmenu.cpp:140-171 @ f4bec41 (unassign, model half):
    // key 10 becomes HandToHand and keeps id/name there; every other
    // key becomes Unassigned and clears them. The held stack clears
    // for both (setItem(empty) at :143).
    public void unassign(int slot) {
        Slot key = slotAt(slot);
        key.heldId = "";
        if (keyNumber(slot) == 10) {
            key.type = Type.HAND_TO_HAND;
        } else {
            key.type = Type.UNASSIGNED;
            key.id = "";
            key.name = "";
        }
    }

    // quickkeysmenu.cpp:69-79 @ f4bec41 (clear).
    public void clear() {
        activatedSlot = -1;
        for (int i = 0; i < SLOT_COUNT; i++) {
            unassign(i);
        }
    }

    // quickkeysmenu.cpp:247-264 @ f4bec41 (assignItem, model half).
    public void assignItem(int slot, String itemId, String itemName) {
        Slot key = slotAt(slot);
        key.type = Type.ITEM;
        key.id = nullToEmpty(itemId);
        key.heldId = key.id;
        key.name = nullToEmpty(itemName);
    }

    // quickkeysmenu.cpp:277-303 @ f4bec41 (onAssignMagicItem, model half).
    public void assignMagicItem(int slot, String itemId, String itemName) {
        Slot key = slotAt(slot);
        key.type = Type.MAGIC_ITEM;
        key.id = nullToEmpty(itemId);
        key.heldId = key.id;
        key.name = nullToEmpty(itemName);
    }

    // quickkeysmenu.cpp:305-341 @ f4bec41 (onAssignMagic, model half).
    public void assignMagic(int slot, String spellId, String spellName) {
        Slot key = slotAt(slot);
        key.type = Type.MAGIC;
        key.id = nullToEmpty(spellId);
        key.heldId = "";
        key.name = nullToEmpty(spellName);
    }

    // quickkeysmenu.cpp:81-108 @ f4bec41 (validate): unassigned,
    // hand-to-hand, and magic slots always pass. Item slots whose
    // held stack is gone or empty swap in a compatible replacement
    // for the held pointer only; the recorded id does not change.
    public void validate(int slot, InventoryProvider inventory) {
        Slot key = slotAt(slot);
        switch (key.type) {
            case UNASSIGNED:
            case HAND_TO_HAND:
            case MAGIC:
                break;
            case ITEM:
            case MAGIC_ITEM:
                if (inventory != null && (key.heldId.isEmpty() || inventory.countOf(key.heldId) < 1)) {
                    String replacement = inventory.findReplacementId(key.id);
                    if (replacement != null) {
                        key.heldId = replacement;
                    }
                }
                break;
        }
    }

    // quickkeysmenu.cpp:110-126 @ f4bec41 (onOpen): validate all slots.
    public void validateAll(InventoryProvider inventory) {
        for (int i = 0; i < SLOT_COUNT; i++) {
            validate(i, inventory);
        }
    }

    // quickkeysmenu.cpp:357-466 @ f4bec41 (activateQuickKey, decision
    // half). Slot is 0-based; OpenMW takes the 1-based key number.
    // Order is literal: paralyzed/dead blocks before the delay check
    // is honored, and a delay parks the slot for
    // updateActivatedQuickKey. Equip-and-recheck for MagicItem
    // (quickkeysmenu.cpp:423-430) stays with the integrator: the
    // descriptor only reports the held id to select.
    public Action activate(int slot, InventoryProvider inventory, ActivationContext context) {
        Slot key = slotAt(slot);
        validate(slot, inventory);
        if (context == null) {
            return new Action(ActionKind.NONE, key.id, key.name);
        }
        boolean delayNeeded = context.attackingOrCasting() || context.knockedDown() || context.hitRecovery();
        boolean returnNeeded = context.paralyzed() || context.dead();
        if (returnNeeded) {
            return new Action(ActionKind.BLOCKED, key.id, key.name);
        } else if (delayNeeded) {
            activatedSlot = slot;
            return new Action(ActionKind.DELAYED, key.id, key.name);
        } else {
            activatedSlot = -1;
        }
        switch (key.type) {
            case ITEM:
            case MAGIC_ITEM:
                if (!context.containsItem(key.heldId)) {
                    return new Action(ActionKind.ITEM_NOT_IN_INVENTORY, key.id, key.name);
                }
                if (key.type == Type.ITEM) {
                    return new Action(ActionKind.USE_ITEM, key.heldId, key.name);
                }
                return new Action(ActionKind.SELECT_ENCHANT_ITEM, key.heldId, key.name);
            case MAGIC:
                if (!context.hasSpell(key.id)) {
                    return new Action(ActionKind.SPELL_NOT_KNOWN, key.id, key.name);
                }
                return new Action(ActionKind.CAST_SPELL, key.id, key.name);
            case HAND_TO_HAND:
                return new Action(ActionKind.HAND_TO_HAND, key.id, key.name);
            default:
                return new Action(ActionKind.NONE, key.id, key.name);
        }
    }

    // quickkeysmenu.cpp:348-355 @ f4bec41 (updateActivatedQuickKey):
    // rerun a parked activation, or NONE when nothing is parked.
    public Action updateActivated(InventoryProvider inventory, ActivationContext context) {
        if (activatedSlot < 0) {
            return new Action(ActionKind.NONE, "", "");
        }
        return activate(activatedSlot, inventory, context);
    }

    /** Parked slot for a delayed activation, or -1 (mActivated). */
    public int activatedSlot() {
        return activatedSlot;
    }

    /** Saved-form slots for the integrator serializer (quickkeys.hpp:25-35 @ f4bec41). */
    public List<SlotSnapshot> snapshot() {
        List<SlotSnapshot> result = new ArrayList<>(SLOT_COUNT);
        for (Slot slot : slots) {
            result.add(new SlotSnapshot(slot.type, slot.id));
        }
        return result;
    }

    private Slot slotAt(int slot) {
        if (slot < 0 || slot >= SLOT_COUNT) {
            throw new IndexOutOfBoundsException("quickkey slot " + slot);
        }
        return slots[slot];
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}

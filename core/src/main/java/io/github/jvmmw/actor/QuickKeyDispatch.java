package io.github.jvmmw.actor;

import com.badlogic.gdx.Input;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Digit-key dispatch over the {@link QuickKeys} model: pressed key,
 * slot, ordered intent. Nothing here mutates inventory, spells, or
 * screens; the caller executes the {@link Step}s. Upstream binds
 * 1..9, 0 to slots 1..10 (bindingsmanager.cpp:277-286 @ f4bec41),
 * routes them through {@code ActionManager.quickKey}
 * (actionmanager.cpp:88-117, 237-251 @ f4bec41) into
 * {@code activateQuickKey} (quickkeysmenu.cpp:357-466 @ f4bec41).
 * The magic-item equip-then-select order and its recheck
 * (quickkeysmenu.cpp:420-437 @ f4bec41) are emitted as steps; the
 * caller equips, then rechecks through {@link #afterEquip}. The
 * delay/block posture (quickkeysmenu.cpp:369-388 @ f4bec41) stays
 * with {@link QuickKeys#activate} and is not an input here. Slot
 * validate/replacement (quickkeysmenu.cpp:81-108 @ f4bec41) likewise
 * stays with the model: item slots resolve by held id, falling back
 * to the recorded id.
 */
public final class QuickKeyDispatch {

    /** Resolved intent kind; NO_OP carries a {@link Reason}. */
    public enum Kind {
        CAST_SPELL,
        SELECT_ENCHANT_ITEM,
        USE_ITEM,
        HAND_TO_HAND,
        NO_OP
    }

    /** Why a press resolved to {@link Kind#NO_OP} (NONE on success). */
    public enum Reason {
        NONE,
        /** Not a digit key (or slot out of range). */
        NOT_A_QUICKKEY,
        /** Slot has no assignment (quickkeysmenu.cpp:463-465 @ f4bec41). */
        UNASSIGNED,
        /** Magic slot whose spell is no longer known (quickkeysmenu.cpp:447-451 @ f4bec41). */
        SPELL_NOT_KNOWN,
        /** Item slot whose held stack left the inventory (quickkeysmenu.cpp:401-406 @ f4bec41). */
        ITEM_NOT_CARRIED,
        /** Equip would refuse a broken unit ({@code EquipRules.canEquipUnit}). */
        ITEM_BROKEN,
        /**
         * Item slot bound to an already-equipped equippable: upstream
         * skips the use call entirely (quickkeysmenu.cpp:410-418
         * @ f4bec41), so nothing equips, consumes, or applies.
         */
        ALREADY_EQUIPPED,
        /** Equip attempt left the item unworn (quickkeysmenu.cpp:427-430 @ f4bec41). */
        EQUIP_FAILED
    }

    /** One ordered delivery step for the caller to execute. */
    public enum Step {
        EQUIP_ITEM,
        SELECT_ENCHANT_ITEM,
        SELECT_SPELL,
        USE_ITEM,
        CLEAR_RIGHT_HAND
    }

    /**
     * Carried posture for one record id. {@code equippable} mirrors
     * non-empty equipment slots (quickkeysmenu.cpp:423 @ f4bec41;
     * jvm-mw {@code EquipRules.slotFor} &gt;= 0). {@code broken}
     * mirrors the spent-condition refusal in
     * {@code EquipRules.canEquipUnit} (EquipRules.java:309-311) and
     * {@code JvmMwApp.playerItemBroken} (JvmMwApp.java:11665-11668).
     */
    public record Carried(int count, boolean worn, boolean equippable, boolean broken) {
        public static final Carried ABSENT = new Carried(0, false, false, false);

        public boolean present() {
            return count > 0;
        }
    }

    /**
     * Dispatch outcome. {@code id} is the spell id for CAST_SPELL,
     * the held record id for item kinds, and the offending id (or
     * "") for NO_OP. {@code name} is the slot display name (the
     * {@code sQuickMenu5} message payload upstream). {@code needsEquip}
     * is true only when an equip step precedes delivery.
     */
    public record Resolution(Kind kind, Reason reason, int slot, String id, String name,
                             boolean needsEquip, List<Step> steps) {
        public boolean isNoOp() {
            return kind == Kind.NO_OP;
        }
    }

    private QuickKeyDispatch() {
    }

    /**
     * LibGDX digit keycode to 0-based slot, or -1. NUM_1..NUM_9 are
     * contiguous in libGDX (the convention at
     * LuaLiveAdapters.java:2521-2525); NUM_0 is slot 9, matching
     * SDL_SCANCODE_1..9, 0 (bindingsmanager.cpp:277-286 @ f4bec41).
     */
    public static int slotForKeyCode(int keyCode) {
        if (keyCode >= Input.Keys.NUM_1 && keyCode <= Input.Keys.NUM_9) {
            return keyCode - Input.Keys.NUM_1;
        }
        if (keyCode == Input.Keys.NUM_0) {
            return QuickKeys.SLOT_COUNT - 1;
        }
        return -1;
    }

    /**
     * SDL scancode to 0-based slot, or -1: 30..38 are 1..9 and 39 is
     * 0 (bindingsmanager.cpp:277-286 @ f4bec41; InputBindings.java:
     * 249-252). For callers holding scancodes instead of libGDX
     * keycodes; convert with the LuaLiveAdapters convention above or
     * use {@link #slotForKeyCode}.
     */
    public static int slotForSdlScancode(int scancode) {
        if (scancode >= 30 && scancode <= 38) {
            return scancode - 30;
        }
        if (scancode == 39) {
            return QuickKeys.SLOT_COUNT - 1;
        }
        return -1;
    }

    /** Resolve a pressed libGDX keycode against the assignments and player state. */
    public static Resolution resolve(int keyCode, QuickKeys keys, Set<String> knownSpells,
                                     Map<String, Carried> carriedByRecord) {
        int slot = slotForKeyCode(keyCode);
        if (slot < 0) {
            return noOp(Reason.NOT_A_QUICKKEY, -1, "", "");
        }
        return resolveSlot(slot, keys, knownSpells, carriedByRecord);
    }

    /**
     * Resolve one 0-based slot (quickkeysmenu.cpp:357-466 @ f4bec41,
     * decision half). Null keys, spell sets, and carried maps read
     * as empty. Ids compare case-insensitively, as records do
     * elsewhere in jvm-mw.
     */
    public static Resolution resolveSlot(int slot, QuickKeys keys, Set<String> knownSpells,
                                         Map<String, Carried> carriedByRecord) {
        if (slot < 0 || slot >= QuickKeys.SLOT_COUNT) {
            return noOp(Reason.NOT_A_QUICKKEY, slot, "", "");
        }
        if (keys == null) {
            return noOp(Reason.UNASSIGNED, slot, "", "");
        }
        String name = empty(keys.nameAt(slot));
        switch (keys.typeAt(slot)) {
            case MAGIC: {
                String spellId = empty(keys.idAt(slot));
                if (!containsIgnoreCase(knownSpells, spellId)) {
                    return noOp(Reason.SPELL_NOT_KNOWN, slot, spellId, name);
                }
                return new Resolution(Kind.CAST_SPELL, Reason.NONE, slot, spellId, name,
                    false, List.of(Step.SELECT_SPELL));
            }
            case ITEM:
            case MAGIC_ITEM: {
                String heldId = empty(keys.heldIdAt(slot));
                if (heldId.isEmpty()) {
                    heldId = empty(keys.idAt(slot));
                }
                Carried carried = carriedFor(carriedByRecord, heldId);
                if (!carried.present()) {
                    return noOp(Reason.ITEM_NOT_CARRIED, slot, heldId, name);
                }
                // quickkeysmenu.cpp:408-418 @ f4bec41 (Item arm): an
                // already-equipped item never reaches useItem at all;
                // only the right-hand draw-state check follows. The
                // MagicItem arm instead selects when worn (:423).
                if (keys.typeAt(slot) == QuickKeys.Type.ITEM
                        && carried.equippable() && carried.worn()) {
                    return noOp(Reason.ALREADY_EQUIPPED, slot, heldId, name);
                }
                boolean needsEquip = carried.equippable() && !carried.worn();
                // Broken refuses on the equip path only, mirroring
                // canEquipUnit: a worn broken item reaches select
                // upstream (quickkeysmenu.cpp:423 is already-equipped,
                // so the equip arm is skipped entirely).
                if (needsEquip && carried.broken()) {
                    return noOp(Reason.ITEM_BROKEN, slot, heldId, name);
                }
                if (keys.typeAt(slot) == QuickKeys.Type.MAGIC_ITEM) {
                    return new Resolution(Kind.SELECT_ENCHANT_ITEM, Reason.NONE, slot, heldId, name,
                        needsEquip,
                        needsEquip
                            ? List.of(Step.EQUIP_ITEM, Step.SELECT_ENCHANT_ITEM)
                            : List.of(Step.SELECT_ENCHANT_ITEM));
                }
                return new Resolution(Kind.USE_ITEM, Reason.NONE, slot, heldId, name,
                    needsEquip,
                    needsEquip
                        ? List.of(Step.EQUIP_ITEM, Step.USE_ITEM)
                        : List.of(Step.USE_ITEM));
            }
            case HAND_TO_HAND:
                // quickkeysmenu.cpp:458-462 @ f4bec41: unequip right hand.
                return new Resolution(Kind.HAND_TO_HAND, Reason.NONE, slot, empty(keys.idAt(slot)), name,
                    false, List.of(Step.CLEAR_RIGHT_HAND));
            default:
                return noOp(Reason.UNASSIGNED, slot, "", name);
        }
    }

    /**
     * Recheck phase for equip-carrying intents (quickkeysmenu.cpp:
     * 423-430 @ f4bec41 for magic items): after the caller runs
     * EQUIP_ITEM, an unworn item refuses silently and delivers
     * nothing. Success drops the equip step and clears
     * {@code needsEquip}. Intents without an equip step pass
     * through unchanged.
     *
     * <p>For USE_ITEM the landed equip consumes the whole step
     * list: upstream runs a single action per use
     * (inventorywindow.cpp:655-668 @ f4bec41 executes one
     * {@code Class::use} action, and for weapons that action is
     * the equip itself, weapon.cpp:309-311 @ f4bec41), so a landed
     * equip leaves no consume step behind. A refused equip
     * likewise consumes nothing: the caller must not run the use
     * step on {@link Reason#EQUIP_FAILED}.</p>
     */
    public static Resolution afterEquip(Resolution intent, boolean equippedNow) {
        if (intent == null) {
            return noOp(Reason.EQUIP_FAILED, -1, "", "");
        }
        boolean equippableKind = intent.kind() == Kind.SELECT_ENCHANT_ITEM
            || intent.kind() == Kind.USE_ITEM;
        if (!equippableKind || !intent.needsEquip()) {
            return intent;
        }
        if (!equippedNow) {
            return noOp(Reason.EQUIP_FAILED, intent.slot(), intent.id(), intent.name());
        }
        List<Step> steps;
        if (intent.kind() == Kind.USE_ITEM) {
            steps = List.of();
        } else {
            steps = intent.steps() == null
                ? List.of()
                : intent.steps().stream().filter(step -> step != Step.EQUIP_ITEM).toList();
        }
        return new Resolution(intent.kind(), intent.reason(), intent.slot(), intent.id(), intent.name(),
            false, steps);
    }

    private static Resolution noOp(Reason reason, int slot, String id, String name) {
        return new Resolution(Kind.NO_OP, reason, slot, empty(id), empty(name), false, List.of());
    }

    private static Carried carriedFor(Map<String, Carried> carriedByRecord, String recordId) {
        if (carriedByRecord == null || recordId == null || recordId.isEmpty()) {
            return Carried.ABSENT;
        }
        Carried exact = carriedByRecord.get(recordId);
        if (exact != null) {
            return exact;
        }
        for (Map.Entry<String, Carried> entry : carriedByRecord.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(recordId)
                    && entry.getValue() != null) {
                return entry.getValue();
            }
        }
        return Carried.ABSENT;
    }

    private static boolean containsIgnoreCase(Set<String> ids, String id) {
        if (ids == null || id == null || id.isEmpty()) {
            return false;
        }
        for (String candidate : ids) {
            if (candidate != null && candidate.equalsIgnoreCase(id)) {
                return true;
            }
        }
        return false;
    }

    private static String empty(String value) {
        return value == null ? "" : value;
    }
}

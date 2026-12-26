package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EquipRules;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.ItemUnit;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Paper-doll drop resolution over the inventory avatar preview:
 * a drop point (normalized over the avatar box) plus a dragged item
 * decide which equipment slot it lands on, or why it refuses.
 *
 * <p>Upstream has no 2D slot rects. Dropping a dragged item anywhere
 * on the avatar preview activates/equips it
 * (inventorywindow.cpp:694-708 @ f4bec41, the {@code useItem} branch),
 * and clicking the preview picks the worn item under the pointer via
 * a 3D raycast into an animation slot
 * (inventorywindow.cpp:731-749 {@code getAvatarSelectedItem};
 * characterpreview.cpp:462-494 {@code getSlotSelected}, -1 on a miss,
 * both @ f4bec41). The Java preview is a flat texture, so the
 * normalized {@link SlotRect}s here are its analogue: point to slot,
 * -1 on a miss. The slot model itself stays {@link EquipRules}':
 * armor/clothing tables, rings left-then-right, shield and
 * two-handed swaps, ammunition carried-not-worn. Accept/refuse
 * delegates to {@code EquipRules.canEquipUnit} so the doll can never
 * accept what equipping would refuse.</p>
 *
 * <p>Coordinates are fractions of the avatar box, origin bottom-left
 * (LibGDX), x right, y up. Rects are disjoint; {@link #slotAt} is
 * first-hit. Ammunition has no rect: it is never worn
 * ({@code EquipRules.java:145-148}).</p>
 */
public final class PaperDollRules {
    /** One normalized drop target over the avatar box (y from the bottom). */
    public record SlotRect(int slot, float x, float y, float w, float h) {
        public boolean contains(float fx, float fy) {
            return fx >= x && fx < x + w && fy >= y && fy < y + h;
        }

        public float centerX() {
            return x + w * 0.5f;
        }

        public float centerY() {
            return y + h * 0.5f;
        }
    }

    public enum Kind {
        /** Wear it in {@code targetSlot} (swapping any occupant back). */
        EQUIP,
        /** It is already worn in the hit slot: take it off there. */
        UNEQUIP,
        /** Refused; {@code refuse} says why, nothing changes. */
        REFUSE,
        /** In the box but on no slot rect (upstream: -1 miss). */
        NO_SLOT
    }

    public enum Refuse {
        NONE,
        /** No worn slot exists for this item kind (or no item). */
        NOT_EQUIPPABLE,
        /** Ammunition is carried, not worn. */
        AMMUNITION,
        /** This item's slot is a different rect than the one hit. */
        WRONG_SLOT,
        /** Both ring slots are taken. */
        RINGS_FULL,
        /** The exact entry is already worn in another slot. */
        ALREADY_WORN,
        /** Spent condition pool; broken gear refuses (mirrors the unit equip rule). */
        BROKEN
    }

    /**
     * One resolution. {@code slot} is the rect hit (-1 on NO_SLOT);
     * {@code targetSlot} is where an EQUIP would wear (-1 unless
     * accepted); {@code swap} marks an occupied non-ring target whose
     * occupant returns to carried; {@code displacedHandSlot} is the
     * opposite hand {@code EquipRules.equipUnit} would clear
     * (shield against a two-handed weapon and back), -1 when none.
     */
    public record Decision(Kind kind, int slot, int targetSlot, boolean swap,
                           int displacedHandSlot, Refuse refuse) {
        public boolean accepted() {
            return kind == Kind.EQUIP || kind == Kind.UNEQUIP;
        }

        private static Decision noSlot() {
            return new Decision(Kind.NO_SLOT, -1, -1, false, -1, Refuse.NONE);
        }

        private static Decision refused(int slot, Refuse refuse) {
            return new Decision(Kind.REFUSE, slot, -1, false, -1, refuse);
        }
    }

    // Body layout over the avatar box: center column head/torso/legs,
    // side columns shoulders/hands/garments, rings at the feet
    // corners, carried hands inner-mid. Edge-adjacent rects never
    // overlap; gaps are NO_SLOT misses.
    public static final List<SlotRect> SLOT_RECTS = List.of(
        new SlotRect(EquipRules.SLOT_HELMET,        0.40f, 0.83f, 0.20f, 0.14f),
        new SlotRect(EquipRules.SLOT_AMULET,        0.45f, 0.75f, 0.10f, 0.07f),
        new SlotRect(EquipRules.SLOT_LEFT_PAULDRON, 0.08f, 0.72f, 0.20f, 0.12f),
        new SlotRect(EquipRules.SLOT_RIGHT_PAULDRON,0.72f, 0.72f, 0.20f, 0.12f),
        new SlotRect(EquipRules.SLOT_CUIRASS,       0.38f, 0.60f, 0.24f, 0.14f),
        new SlotRect(EquipRules.SLOT_LEFT_GAUNTLET, 0.08f, 0.56f, 0.20f, 0.12f),
        new SlotRect(EquipRules.SLOT_RIGHT_GAUNTLET,0.72f, 0.56f, 0.20f, 0.12f),
        new SlotRect(EquipRules.SLOT_BELT,          0.42f, 0.52f, 0.16f, 0.07f),
        new SlotRect(EquipRules.SLOT_SHIRT,         0.08f, 0.40f, 0.20f, 0.11f),
        new SlotRect(EquipRules.SLOT_ROBE,          0.72f, 0.40f, 0.20f, 0.11f),
        new SlotRect(EquipRules.SLOT_CARRIED_RIGHT, 0.30f, 0.42f, 0.07f, 0.14f),
        new SlotRect(EquipRules.SLOT_CARRIED_LEFT,  0.63f, 0.42f, 0.07f, 0.14f),
        new SlotRect(EquipRules.SLOT_GREAVES,       0.38f, 0.34f, 0.24f, 0.13f),
        new SlotRect(EquipRules.SLOT_PANTS,         0.08f, 0.24f, 0.20f, 0.11f),
        new SlotRect(EquipRules.SLOT_SKIRT,         0.72f, 0.24f, 0.20f, 0.11f),
        new SlotRect(EquipRules.SLOT_BOOTS,         0.36f, 0.10f, 0.28f, 0.12f),
        new SlotRect(EquipRules.SLOT_LEFT_RING,     0.08f, 0.08f, 0.20f, 0.10f),
        new SlotRect(EquipRules.SLOT_RIGHT_RING,    0.72f, 0.08f, 0.20f, 0.10f)
    );

    private PaperDollRules() {
    }

    /** The rect for a slot, or null (ammunition and unknown slots). */
    public static SlotRect rectFor(int slot) {
        for (SlotRect rect : SLOT_RECTS) {
            if (rect.slot() == slot) {
                return rect;
            }
        }
        return null;
    }

    /** Slot under a normalized point, or -1 on a miss (NaN misses). */
    public static int slotAt(float fx, float fy) {
        for (SlotRect rect : SLOT_RECTS) {
            if (rect.contains(fx, fy)) {
                return rect.slot();
            }
        }
        return -1;
    }

    /**
     * Whether an item kind may land on a rect at all, ignoring
     * occupancy. Rings accept either ring rect (the EquipRules ring
     * group); everything else must hit its own slot. Ammunition,
     * unworn kinds, and rect-less slots never accept.
     */
    public static boolean acceptsSlot(EsmObject obj, int slot) {
        if (obj == null || rectFor(slot) == null) {
            return false;
        }
        int own = EquipRules.slotFor(obj);
        if (own < 0 || own == EquipRules.SLOT_AMMUNITION) {
            return false;
        }
        if (EquipRules.isRing(new ItemUnit(obj.id, obj, 1))) {
            return slot == EquipRules.SLOT_LEFT_RING || slot == EquipRules.SLOT_RIGHT_RING;
        }
        return own == slot;
    }

    /** Rects an item kind may land on (empty when it can never wear). */
    public static List<Integer> acceptableSlots(EsmObject obj) {
        if (obj == null || EquipRules.slotFor(obj) < 0
                || EquipRules.slotFor(obj) == EquipRules.SLOT_AMMUNITION) {
            return List.of();
        }
        if (EquipRules.isRing(new ItemUnit(obj.id, obj, 1))) {
            return List.of(EquipRules.SLOT_LEFT_RING, EquipRules.SLOT_RIGHT_RING);
        }
        return List.of(EquipRules.slotFor(obj));
    }

    /**
     * Authoritative resolution for an exact entry against the worn
     * set. Dropping a worn entry on the rect that holds it (either
     * ring rect for a worn ring) is the unequip-to-inventory case;
     * the caller clears that slot and the unit stays carried.
     */
    public static Decision resolve(float fx, float fy, ItemUnit unit, Map<Integer, ItemUnit> worn) {
        int slot = slotAt(fx, fy);
        if (slot < 0) {
            return Decision.noSlot();
        }
        if (unit == null || unit.obj == null || EquipRules.slotFor(unit) < 0) {
            return Decision.refused(slot, Refuse.NOT_EQUIPPABLE);
        }
        if ("WEAP".equals(unit.obj.rec) && EquipRules.isAmmo(unit.obj.weaponType)) {
            return Decision.refused(slot, Refuse.AMMUNITION);
        }
        int wornSlot = wornSlotOf(worn, unit);
        if (wornSlot >= 0) {
            if (sameSlotGroup(wornSlot, slot, unit)) {
                return new Decision(Kind.UNEQUIP, slot, wornSlot, false, -1, Refuse.NONE);
            }
            return Decision.refused(slot, Refuse.ALREADY_WORN);
        }
        if (!acceptsSlot(unit.obj, slot)) {
            return Decision.refused(slot, Refuse.WRONG_SLOT);
        }
        if (unit.isBroken() && unit.maxCondition() > 0) {
            return Decision.refused(slot, Refuse.BROKEN);
        }
        if (!EquipRules.canEquipUnit(worn, unit)) {
            // canEquipUnit already refused ammo/broken/worn above; the
            // remaining refusal is a full ring pair.
            return Decision.refused(slot, Refuse.RINGS_FULL);
        }
        int target = ringTarget(worn == null ? Map.of() : worn, unit, slot);
        if (target < 0) {
            return Decision.refused(slot, Refuse.RINGS_FULL);
        }
        boolean swap = worn != null && worn.containsKey(target);
        return new Decision(Kind.EQUIP, slot, target, swap,
            displacedHandSlot(unit, target, worn), Refuse.NONE);
    }

    /**
     * UI-path resolution: record plus occupied slots only, no exact
     * entries. Broken and already-worn checks need the entry, so the
     * integrator re-resolves with {@link #resolve} before mutating;
     * the displaced-hand flag is occupancy-based (an occupied right
     * hand reads as possibly two-handed, the safe side mirrored from
     * the hand-built worn-map rule).
     */
    public static Decision resolve(float fx, float fy, EsmObject obj, Set<Integer> occupiedSlots) {
        int slot = slotAt(fx, fy);
        if (slot < 0) {
            return Decision.noSlot();
        }
        if (obj == null || EquipRules.slotFor(obj) < 0) {
            return Decision.refused(slot, Refuse.NOT_EQUIPPABLE);
        }
        if ("WEAP".equals(obj.rec) && EquipRules.isAmmo(obj.weaponType)) {
            return Decision.refused(slot, Refuse.AMMUNITION);
        }
        if (!acceptsSlot(obj, slot)) {
            return Decision.refused(slot, Refuse.WRONG_SLOT);
        }
        Set<Integer> occupied = occupiedSlots == null ? Set.of() : occupiedSlots;
        int target = ringTarget(occupied, obj, slot);
        if (target < 0) {
            return Decision.refused(slot, Refuse.RINGS_FULL);
        }
        boolean swap = occupied.contains(target);
        int displaced = -1;
        if (target == EquipRules.SLOT_CARRIED_LEFT && occupied.contains(EquipRules.SLOT_CARRIED_RIGHT)) {
            displaced = EquipRules.SLOT_CARRIED_RIGHT;
        } else if ("WEAP".equals(obj.rec) && EquipRules.isTwoHanded(obj.weaponType)
                && occupied.contains(EquipRules.SLOT_CARRIED_LEFT)) {
            displaced = EquipRules.SLOT_CARRIED_LEFT;
        }
        return new Decision(Kind.EQUIP, slot, target, swap, displaced, Refuse.NONE);
    }

    private static boolean sameSlotGroup(int wornSlot, int slot, ItemUnit unit) {
        if (EquipRules.isRing(unit)) {
            return (wornSlot == EquipRules.SLOT_LEFT_RING || wornSlot == EquipRules.SLOT_RIGHT_RING)
                && (slot == EquipRules.SLOT_LEFT_RING || slot == EquipRules.SLOT_RIGHT_RING);
        }
        return wornSlot == slot;
    }

    private static int wornSlotOf(Map<Integer, ItemUnit> worn, ItemUnit unit) {
        if (worn == null || unit == null) {
            return -1;
        }
        for (Map.Entry<Integer, ItemUnit> entry : worn.entrySet()) {
            if (entry.getValue() == unit) {
                return entry.getKey();
            }
        }
        return -1;
    }

    /** Dropped ring rect when free, the other ring rect when free, else -1. */
    private static int ringTarget(Map<Integer, ItemUnit> worn, ItemUnit unit, int slot) {
        if (!EquipRules.isRing(unit)) {
            return slot;
        }
        if (!worn.containsKey(slot)) {
            return slot;
        }
        int other = slot == EquipRules.SLOT_LEFT_RING
            ? EquipRules.SLOT_RIGHT_RING : EquipRules.SLOT_LEFT_RING;
        return worn.containsKey(other) ? -1 : other;
    }

    private static int ringTarget(Set<Integer> occupied, EsmObject obj, int slot) {
        if (!EquipRules.isRing(new ItemUnit(obj.id, obj, 1))) {
            return slot;
        }
        if (!occupied.contains(slot)) {
            return slot;
        }
        int other = slot == EquipRules.SLOT_LEFT_RING
            ? EquipRules.SLOT_RIGHT_RING : EquipRules.SLOT_LEFT_RING;
        return occupied.contains(other) ? -1 : other;
    }

    // Mirrors the opposite-hand clearing in EquipRules.equipUnit:
    // a two-handed weapon clears CarriedLeft; a shield (the only
    // CarriedLeft wearer here) clears a two-handed CarriedRight.
    private static int displacedHandSlot(ItemUnit unit, int target, Map<Integer, ItemUnit> worn) {
        if (worn == null) {
            return -1;
        }
        if ("WEAP".equals(unit.obj.rec) && EquipRules.isTwoHanded(unit.obj.weaponType)) {
            return worn.containsKey(EquipRules.SLOT_CARRIED_LEFT)
                ? EquipRules.SLOT_CARRIED_LEFT : -1;
        }
        if (target == EquipRules.SLOT_CARRIED_LEFT) {
            ItemUnit held = worn.get(EquipRules.SLOT_CARRIED_RIGHT);
            if (held != null && (held.obj == null || EquipRules.isTwoHanded(held.obj.weaponType))) {
                return EquipRules.SLOT_CARRIED_RIGHT;
            }
        }
        return -1;
    }
}

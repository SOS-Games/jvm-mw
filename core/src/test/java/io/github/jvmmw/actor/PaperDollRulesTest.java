package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EquipRules;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.ItemUnit;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Paper-doll rect coverage, slot picking, and drop resolution:
 * accept, swap, wrong-slot and kind refusals, ring-group targets,
 * worn-entry unequip, broken refusal, and hand displacement.
 */
class PaperDollRulesTest {
    private static EsmObject armor(String id, int type) {
        EsmObject obj = new EsmObject();
        obj.rec = "ARMO";
        obj.id = id;
        obj.armorType = type;
        return obj;
    }

    private static EsmObject cloth(String id, int type) {
        EsmObject obj = new EsmObject();
        obj.rec = "CLOT";
        obj.id = id;
        obj.clothType = type;
        return obj;
    }

    private static EsmObject weapon(String id, int type) {
        EsmObject obj = new EsmObject();
        obj.rec = "WEAP";
        obj.id = id;
        obj.weaponType = type;
        return obj;
    }

    private static EsmObject misc(String id) {
        EsmObject obj = new EsmObject();
        obj.rec = "MISC";
        obj.id = id;
        return obj;
    }

    private static ItemUnit unit(EsmObject obj) {
        return new ItemUnit(obj.id, obj, 1);
    }

    private static float centerX(int slot) {
        return PaperDollRules.rectFor(slot).centerX();
    }

    private static float centerY(int slot) {
        return PaperDollRules.rectFor(slot).centerY();
    }

    private static PaperDollRules.Decision dropOn(int slot, ItemUnit unit, Map<Integer, ItemUnit> worn) {
        return PaperDollRules.resolve(centerX(slot), centerY(slot), unit, worn);
    }

    @Test
    void rectsCoverEveryWornSlotOnce() {
        assertEquals(18, PaperDollRules.SLOT_RECTS.size());
        Set<Integer> slots = new HashSet<>();
        for (PaperDollRules.SlotRect rect : PaperDollRules.SLOT_RECTS) {
            assertTrue(slots.add(rect.slot()), "duplicate rect for slot " + rect.slot());
        }
        for (int slot = 0; slot < EquipRules.SLOT_NAMES.length; slot++) {
            if (slot == EquipRules.SLOT_AMMUNITION) {
                assertNull(PaperDollRules.rectFor(slot), "ammunition has no rect");
            } else {
                assertTrue(slots.contains(slot), "missing rect for slot " + slot);
            }
        }
        assertNull(PaperDollRules.rectFor(-1));
        assertNull(PaperDollRules.rectFor(99));
    }

    @Test
    void rectsStayInsideAndNeverOverlap() {
        for (PaperDollRules.SlotRect rect : PaperDollRules.SLOT_RECTS) {
            assertTrue(rect.x() >= 0f && rect.y() >= 0f, "negative origin slot " + rect.slot());
            assertTrue(rect.x() + rect.w() <= 1.0001f, "right overflow slot " + rect.slot());
            assertTrue(rect.y() + rect.h() <= 1.0001f, "top overflow slot " + rect.slot());
            assertTrue(rect.w() > 0f && rect.h() > 0f, "empty rect slot " + rect.slot());
        }
        List<PaperDollRules.SlotRect> rects = PaperDollRules.SLOT_RECTS;
        for (int i = 0; i < rects.size(); i++) {
            for (int j = i + 1; j < rects.size(); j++) {
                PaperDollRules.SlotRect a = rects.get(i);
                PaperDollRules.SlotRect b = rects.get(j);
                boolean overlap = a.x() < b.x() + b.w() && b.x() < a.x() + a.w()
                    && a.y() < b.y() + b.h() && b.y() < a.y() + a.h();
                assertFalse(overlap, "rects overlap: " + a.slot() + " / " + b.slot());
            }
        }
    }

    @Test
    void slotAtCentersGapsAndOutside() {
        for (PaperDollRules.SlotRect rect : PaperDollRules.SLOT_RECTS) {
            assertEquals(rect.slot(), PaperDollRules.slotAt(rect.centerX(), rect.centerY()));
        }
        // Gap between belt (bottom 0.52) and greaves (top 0.47) center column.
        assertEquals(-1, PaperDollRules.slotAt(0.5f, 0.5f));
        assertEquals(-1, PaperDollRules.slotAt(0.01f, 0.99f));
        assertEquals(-1, PaperDollRules.slotAt(-0.1f, 0.5f));
        assertEquals(-1, PaperDollRules.slotAt(1.5f, 0.5f));
        assertEquals(-1, PaperDollRules.slotAt(Float.NaN, 0.5f));
    }

    @Test
    void equipFreeSlotAndOccupiedSwap() {
        ItemUnit helm = unit(armor("helm_a", 0));

        PaperDollRules.Decision free = dropOn(EquipRules.SLOT_HELMET, helm, new HashMap<>());
        assertEquals(PaperDollRules.Kind.EQUIP, free.kind());
        assertEquals(EquipRules.SLOT_HELMET, free.slot());
        assertEquals(EquipRules.SLOT_HELMET, free.targetSlot());
        assertFalse(free.swap());
        assertEquals(-1, free.displacedHandSlot());
        assertEquals(PaperDollRules.Refuse.NONE, free.refuse());
        assertTrue(free.accepted());

        Map<Integer, ItemUnit> worn = new HashMap<>();
        worn.put(EquipRules.SLOT_HELMET, unit(armor("helm_b", 0)));
        PaperDollRules.Decision swap = dropOn(EquipRules.SLOT_HELMET, helm, worn);
        assertEquals(PaperDollRules.Kind.EQUIP, swap.kind());
        assertEquals(EquipRules.SLOT_HELMET, swap.targetSlot());
        assertTrue(swap.swap(), "occupied slot equips as a swap");
    }

    @Test
    void wrongSlotAndKindRefusals() {
        ItemUnit helm = unit(armor("helm_a", 0));
        PaperDollRules.Decision wrong = dropOn(EquipRules.SLOT_CUIRASS, helm, new HashMap<>());
        assertEquals(PaperDollRules.Kind.REFUSE, wrong.kind());
        assertEquals(PaperDollRules.Refuse.WRONG_SLOT, wrong.refuse());
        assertEquals(EquipRules.SLOT_CUIRASS, wrong.slot());
        assertEquals(-1, wrong.targetSlot());
        assertFalse(wrong.accepted());

        PaperDollRules.Decision junk = dropOn(EquipRules.SLOT_HELMET, unit(misc("junk")), new HashMap<>());
        assertEquals(PaperDollRules.Kind.REFUSE, junk.kind());
        assertEquals(PaperDollRules.Refuse.NOT_EQUIPPABLE, junk.refuse());

        PaperDollRules.Decision nothing = dropOn(EquipRules.SLOT_HELMET, null, new HashMap<>());
        assertEquals(PaperDollRules.Refuse.NOT_EQUIPPABLE, nothing.refuse());

        PaperDollRules.Decision ammo = dropOn(EquipRules.SLOT_CARRIED_RIGHT,
            unit(weapon("arrows", 12)), new HashMap<>());
        assertEquals(PaperDollRules.Kind.REFUSE, ammo.kind());
        assertEquals(PaperDollRules.Refuse.AMMUNITION, ammo.refuse());
    }

    @Test
    void ringDropsHonorRectThenFallBack() {
        ItemUnit ring = unit(cloth("ring_a", EsmObject.CLOT_RING));

        PaperDollRules.Decision rightFree = dropOn(EquipRules.SLOT_RIGHT_RING, ring, new HashMap<>());
        assertEquals(PaperDollRules.Kind.EQUIP, rightFree.kind());
        assertEquals(EquipRules.SLOT_RIGHT_RING, rightFree.targetSlot());

        Map<Integer, ItemUnit> leftTaken = new HashMap<>();
        leftTaken.put(EquipRules.SLOT_LEFT_RING, unit(cloth("ring_b", EsmObject.CLOT_RING)));
        PaperDollRules.Decision fellBack = dropOn(EquipRules.SLOT_LEFT_RING, ring, leftTaken);
        assertEquals(PaperDollRules.Kind.EQUIP, fellBack.kind());
        assertEquals(EquipRules.SLOT_RIGHT_RING, fellBack.targetSlot());
        assertFalse(fellBack.swap());

        Map<Integer, ItemUnit> bothTaken = new HashMap<>(leftTaken);
        bothTaken.put(EquipRules.SLOT_RIGHT_RING, unit(cloth("ring_c", EsmObject.CLOT_RING)));
        PaperDollRules.Decision full = dropOn(EquipRules.SLOT_RIGHT_RING, ring, bothTaken);
        assertEquals(PaperDollRules.Kind.REFUSE, full.kind());
        assertEquals(PaperDollRules.Refuse.RINGS_FULL, full.refuse());

        PaperDollRules.Decision wrong = dropOn(EquipRules.SLOT_AMULET, ring, new HashMap<>());
        assertEquals(PaperDollRules.Refuse.WRONG_SLOT, wrong.refuse());
    }

    @Test
    void wornEntryDropsUnequipElsewhereRefuses() {
        ItemUnit helm = unit(armor("helm_a", 0));
        Map<Integer, ItemUnit> worn = new HashMap<>();
        worn.put(EquipRules.SLOT_HELMET, helm);

        PaperDollRules.Decision off = dropOn(EquipRules.SLOT_HELMET, helm, worn);
        assertEquals(PaperDollRules.Kind.UNEQUIP, off.kind());
        assertEquals(EquipRules.SLOT_HELMET, off.targetSlot());
        assertTrue(off.accepted());

        PaperDollRules.Decision elsewhere = dropOn(EquipRules.SLOT_CUIRASS, helm, worn);
        assertEquals(PaperDollRules.Kind.REFUSE, elsewhere.kind());
        assertEquals(PaperDollRules.Refuse.ALREADY_WORN, elsewhere.refuse());

        ItemUnit ring = unit(cloth("ring_a", EsmObject.CLOT_RING));
        Map<Integer, ItemUnit> ringWorn = new HashMap<>();
        ringWorn.put(EquipRules.SLOT_LEFT_RING, ring);
        PaperDollRules.Decision ringOff = dropOn(EquipRules.SLOT_RIGHT_RING, ring, ringWorn);
        assertEquals(PaperDollRules.Kind.UNEQUIP, ringOff.kind());
        assertEquals(EquipRules.SLOT_LEFT_RING, ringOff.targetSlot());
    }

    @Test
    void brokenEntryRefuses() {
        EsmObject helmObj = armor("helm_a", 0);
        helmObj.armorHealth = 100;
        ItemUnit broken = unit(helmObj);
        broken.setCondition(0);
        assertTrue(broken.isBroken());

        PaperDollRules.Decision decision = dropOn(EquipRules.SLOT_HELMET, broken, new HashMap<>());
        assertEquals(PaperDollRules.Kind.REFUSE, decision.kind());
        assertEquals(PaperDollRules.Refuse.BROKEN, decision.refuse());
    }

    @Test
    void shieldAndTwoHandedDisplaceOppositeHand() {
        Map<Integer, ItemUnit> claymoreWorn = new HashMap<>();
        claymoreWorn.put(EquipRules.SLOT_CARRIED_RIGHT, unit(weapon("claymore", 2)));
        PaperDollRules.Decision shield = dropOn(EquipRules.SLOT_CARRIED_LEFT,
            unit(armor("shield_a", EsmObject.ARMO_SHIELD)), claymoreWorn);
        assertEquals(PaperDollRules.Kind.EQUIP, shield.kind());
        assertEquals(EquipRules.SLOT_CARRIED_LEFT, shield.targetSlot());
        assertEquals(EquipRules.SLOT_CARRIED_RIGHT, shield.displacedHandSlot());

        Map<Integer, ItemUnit> shieldWorn = new HashMap<>();
        shieldWorn.put(EquipRules.SLOT_CARRIED_LEFT, unit(armor("shield_a", EsmObject.ARMO_SHIELD)));
        PaperDollRules.Decision claymore = dropOn(EquipRules.SLOT_CARRIED_RIGHT,
            unit(weapon("claymore", 2)), shieldWorn);
        assertEquals(PaperDollRules.Kind.EQUIP, claymore.kind());
        assertEquals(EquipRules.SLOT_CARRIED_LEFT, claymore.displacedHandSlot());

        PaperDollRules.Decision sword = dropOn(EquipRules.SLOT_CARRIED_RIGHT,
            unit(weapon("sword", 0)), shieldWorn);
        assertEquals(PaperDollRules.Kind.EQUIP, sword.kind());
        assertEquals(-1, sword.displacedHandSlot(), "one-handed sword displaces nothing");
    }

    @Test
    void noSlotPointMisses() {
        PaperDollRules.Decision decision = PaperDollRules.resolve(
            0.5f, 0.5f, unit(armor("helm_a", 0)), new HashMap<>());
        assertEquals(PaperDollRules.Kind.NO_SLOT, decision.kind());
        assertEquals(-1, decision.slot());
        assertFalse(decision.accepted());
    }

    @Test
    void objectOverloadResolution() {
        EsmObject helm = armor("helm_a", 0);
        PaperDollRules.Decision swap = PaperDollRules.resolve(
            centerX(EquipRules.SLOT_HELMET), centerY(EquipRules.SLOT_HELMET),
            helm, Set.of(EquipRules.SLOT_HELMET));
        assertEquals(PaperDollRules.Kind.EQUIP, swap.kind());
        assertTrue(swap.swap());

        PaperDollRules.Decision wrong = PaperDollRules.resolve(
            centerX(EquipRules.SLOT_BOOTS), centerY(EquipRules.SLOT_BOOTS),
            helm, Set.of());
        assertEquals(PaperDollRules.Refuse.WRONG_SLOT, wrong.refuse());

        PaperDollRules.Decision junk = PaperDollRules.resolve(
            centerX(EquipRules.SLOT_HELMET), centerY(EquipRules.SLOT_HELMET),
            misc("junk"), Set.of());
        assertEquals(PaperDollRules.Refuse.NOT_EQUIPPABLE, junk.refuse());

        PaperDollRules.Decision ammo = PaperDollRules.resolve(
            centerX(EquipRules.SLOT_CARRIED_RIGHT), centerY(EquipRules.SLOT_CARRIED_RIGHT),
            weapon("arrows", 12), Set.of());
        assertEquals(PaperDollRules.Refuse.AMMUNITION, ammo.refuse());

        EsmObject ring = cloth("ring_a", EsmObject.CLOT_RING);
        PaperDollRules.Decision full = PaperDollRules.resolve(
            centerX(EquipRules.SLOT_LEFT_RING), centerY(EquipRules.SLOT_LEFT_RING),
            ring, Set.of(EquipRules.SLOT_LEFT_RING, EquipRules.SLOT_RIGHT_RING));
        assertEquals(PaperDollRules.Refuse.RINGS_FULL, full.refuse());

        PaperDollRules.Decision fellBack = PaperDollRules.resolve(
            centerX(EquipRules.SLOT_LEFT_RING), centerY(EquipRules.SLOT_LEFT_RING),
            ring, Set.of(EquipRules.SLOT_LEFT_RING));
        assertEquals(PaperDollRules.Kind.EQUIP, fellBack.kind());
        assertEquals(EquipRules.SLOT_RIGHT_RING, fellBack.targetSlot());
    }

    @Test
    void acceptableSlotsAndAcceptsByKind() {
        assertEquals(List.of(EquipRules.SLOT_LEFT_RING, EquipRules.SLOT_RIGHT_RING),
            PaperDollRules.acceptableSlots(cloth("ring_a", EsmObject.CLOT_RING)));
        assertEquals(List.of(EquipRules.SLOT_HELMET),
            PaperDollRules.acceptableSlots(armor("helm_a", 0)));
        assertEquals(List.of(), PaperDollRules.acceptableSlots(weapon("arrows", 12)));
        assertEquals(List.of(), PaperDollRules.acceptableSlots(misc("junk")));
        assertEquals(List.of(), PaperDollRules.acceptableSlots(null));

        EsmObject leftPauldron = armor("pauldron_l", 2);
        assertTrue(PaperDollRules.acceptsSlot(leftPauldron, EquipRules.SLOT_LEFT_PAULDRON));
        assertFalse(PaperDollRules.acceptsSlot(leftPauldron, EquipRules.SLOT_RIGHT_PAULDRON));
        assertFalse(PaperDollRules.acceptsSlot(leftPauldron, EquipRules.SLOT_AMMUNITION));
        assertFalse(PaperDollRules.acceptsSlot(null, EquipRules.SLOT_HELMET));
        assertFalse(PaperDollRules.acceptsSlot(weapon("arrows", 12), EquipRules.SLOT_CARRIED_RIGHT));
    }
}

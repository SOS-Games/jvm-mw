package io.github.jvmmw.actor;

import com.badlogic.gdx.Input;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Digit-key mapping, spell/item resolution, equip intent and recheck. */
class QuickKeyDispatchTest {

    // bindingsmanager.cpp:277-286 @ f4bec41: 1..9,0 by default;
    // LuaLiveAdapters.java:2521-2525 for the libGDX side.
    @Test
    void keyMapping() {
        assertEquals(0, QuickKeyDispatch.slotForKeyCode(Input.Keys.NUM_1));
        assertEquals(8, QuickKeyDispatch.slotForKeyCode(Input.Keys.NUM_9));
        assertEquals(9, QuickKeyDispatch.slotForKeyCode(Input.Keys.NUM_0));
        assertEquals(-1, QuickKeyDispatch.slotForKeyCode(Input.Keys.F1));
        assertEquals(-1, QuickKeyDispatch.slotForKeyCode(Input.Keys.A));
        assertEquals(0, QuickKeyDispatch.slotForSdlScancode(30));
        assertEquals(8, QuickKeyDispatch.slotForSdlScancode(38));
        assertEquals(9, QuickKeyDispatch.slotForSdlScancode(39));
        assertEquals(-1, QuickKeyDispatch.slotForSdlScancode(29));
    }

    // quickkeysmenu.cpp:439-457 @ f4bec41 (Magic arm): a known spell
    // casts; an unknown one refuses by name.
    @Test
    void assignedSpell() {
        QuickKeys keys = new QuickKeys();
        keys.assignMagic(0, "fireball", "Fireball");
        QuickKeyDispatch.Resolution cast = QuickKeyDispatch.resolve(
            Input.Keys.NUM_1, keys, Set.of("fireball"), Map.of());
        assertEquals(QuickKeyDispatch.Kind.CAST_SPELL, cast.kind());
        assertEquals(QuickKeyDispatch.Reason.NONE, cast.reason());
        assertEquals(0, cast.slot());
        assertEquals("fireball", cast.id());
        assertEquals(List.of(QuickKeyDispatch.Step.SELECT_SPELL), cast.steps());
        assertFalse(cast.needsEquip());

        QuickKeyDispatch.Resolution unknown = QuickKeyDispatch.resolve(
            Input.Keys.NUM_1, keys, Set.of("heal"), Map.of());
        assertEquals(QuickKeyDispatch.Kind.NO_OP, unknown.kind());
        assertEquals(QuickKeyDispatch.Reason.SPELL_NOT_KNOWN, unknown.reason());
        assertEquals("fireball", unknown.id());
        assertEquals("Fireball", unknown.name());
        assertTrue(unknown.steps().isEmpty());
    }

    // quickkeysmenu.cpp:420-437 @ f4bec41 (MagicItem arm): carried
    // and unworn emits equip-then-select; worn selects directly.
    @Test
    void assignedMagicItemCarried() {
        QuickKeys keys = new QuickKeys();
        keys.assignMagicItem(2, "scroll_fire", "Scroll of Fireball");

        Map<String, QuickKeyDispatch.Carried> carried = new HashMap<>();
        carried.put("scroll_fire", new QuickKeyDispatch.Carried(1, false, true, false));
        QuickKeyDispatch.Resolution intent = QuickKeyDispatch.resolve(
            Input.Keys.NUM_3, keys, Set.of(), carried);
        assertEquals(QuickKeyDispatch.Kind.SELECT_ENCHANT_ITEM, intent.kind());
        assertEquals("scroll_fire", intent.id());
        assertTrue(intent.needsEquip());
        assertEquals(List.of(QuickKeyDispatch.Step.EQUIP_ITEM, QuickKeyDispatch.Step.SELECT_ENCHANT_ITEM),
            intent.steps());

        carried.put("scroll_fire", new QuickKeyDispatch.Carried(1, true, true, false));
        QuickKeyDispatch.Resolution worn = QuickKeyDispatch.resolve(
            Input.Keys.NUM_3, keys, Set.of(), carried);
        assertEquals(QuickKeyDispatch.Kind.SELECT_ENCHANT_ITEM, worn.kind());
        assertFalse(worn.needsEquip());
        assertEquals(List.of(QuickKeyDispatch.Step.SELECT_ENCHANT_ITEM), worn.steps());

        // Non-equippable magic items (scrolls) select without equipping.
        carried.put("scroll_fire", new QuickKeyDispatch.Carried(2, false, false, false));
        QuickKeyDispatch.Resolution scroll = QuickKeyDispatch.resolve(
            Input.Keys.NUM_3, keys, Set.of(), carried);
        assertFalse(scroll.needsEquip());
        assertEquals(List.of(QuickKeyDispatch.Step.SELECT_ENCHANT_ITEM), scroll.steps());
    }

    // quickkeysmenu.cpp:423-430 @ f4bec41: the recheck refuses when
    // the equip did not land, and drops the equip step on success.
    @Test
    void equipRecheck() {
        QuickKeyDispatch.Resolution intent = new QuickKeyDispatch.Resolution(
            QuickKeyDispatch.Kind.SELECT_ENCHANT_ITEM, QuickKeyDispatch.Reason.NONE, 2,
            "scroll_fire", "Scroll of Fireball", true,
            List.of(QuickKeyDispatch.Step.EQUIP_ITEM, QuickKeyDispatch.Step.SELECT_ENCHANT_ITEM));

        QuickKeyDispatch.Resolution refused = QuickKeyDispatch.afterEquip(intent, false);
        assertEquals(QuickKeyDispatch.Kind.NO_OP, refused.kind());
        assertEquals(QuickKeyDispatch.Reason.EQUIP_FAILED, refused.reason());
        assertEquals("scroll_fire", refused.id());
        assertTrue(refused.steps().isEmpty());

        QuickKeyDispatch.Resolution landed = QuickKeyDispatch.afterEquip(intent, true);
        assertEquals(QuickKeyDispatch.Kind.SELECT_ENCHANT_ITEM, landed.kind());
        assertFalse(landed.needsEquip());
        assertEquals(List.of(QuickKeyDispatch.Step.SELECT_ENCHANT_ITEM), landed.steps());

        // Intents without an equip step pass through unchanged.
        QuickKeyDispatch.Resolution cast = new QuickKeyDispatch.Resolution(
            QuickKeyDispatch.Kind.CAST_SPELL, QuickKeyDispatch.Reason.NONE, 0,
            "fireball", "Fireball", false, List.of(QuickKeyDispatch.Step.SELECT_SPELL));
        assertEquals(cast, QuickKeyDispatch.afterEquip(cast, false));
    }

    // inventorywindow.cpp:655-668 @ f4bec41 runs one Class::use
    // action per use, and weapon.cpp:309-311 @ f4bec41 makes that
    // action the equip itself. So a USE_ITEM equip that lands
    // leaves no consume step, and one that refuses consumes
    // nothing: the caller gates the use step on this recheck.
    @Test
    void useItemEquipRecheck() {
        QuickKeyDispatch.Resolution sword = new QuickKeyDispatch.Resolution(
            QuickKeyDispatch.Kind.USE_ITEM, QuickKeyDispatch.Reason.NONE, 3,
            "iron_sword", "Iron Sword", true,
            List.of(QuickKeyDispatch.Step.EQUIP_ITEM, QuickKeyDispatch.Step.USE_ITEM));

        QuickKeyDispatch.Resolution refused = QuickKeyDispatch.afterEquip(sword, false);
        assertEquals(QuickKeyDispatch.Kind.NO_OP, refused.kind());
        assertEquals(QuickKeyDispatch.Reason.EQUIP_FAILED, refused.reason());
        assertEquals("iron_sword", refused.id());
        assertTrue(refused.steps().isEmpty());

        QuickKeyDispatch.Resolution landed = QuickKeyDispatch.afterEquip(sword, true);
        assertEquals(QuickKeyDispatch.Kind.USE_ITEM, landed.kind());
        assertFalse(landed.needsEquip());
        assertTrue(landed.steps().isEmpty());

        // A no-equip use (potion) passes through untouched either way.
        QuickKeyDispatch.Resolution potion = new QuickKeyDispatch.Resolution(
            QuickKeyDispatch.Kind.USE_ITEM, QuickKeyDispatch.Reason.NONE, 1,
            "potion_heal", "Potion of Healing", false,
            List.of(QuickKeyDispatch.Step.USE_ITEM));
        assertEquals(potion, QuickKeyDispatch.afterEquip(potion, false));
    }

    // quickkeysmenu.cpp:408-418 @ f4bec41 (Item arm): carried items
    // use; equippable ones carry the equip flag ahead of the use.
    @Test
    void assignedItemCarried() {
        QuickKeys keys = new QuickKeys();
        keys.assignItem(1, "potion_heal", "Potion of Healing");
        QuickKeyDispatch.Resolution potion = QuickKeyDispatch.resolve(
            Input.Keys.NUM_2, keys, Set.of(),
            Map.of("potion_heal", new QuickKeyDispatch.Carried(3, false, false, false)));
        assertEquals(QuickKeyDispatch.Kind.USE_ITEM, potion.kind());
        assertEquals("potion_heal", potion.id());
        assertFalse(potion.needsEquip());
        assertEquals(List.of(QuickKeyDispatch.Step.USE_ITEM), potion.steps());

        keys.assignItem(3, "iron_sword", "Iron Sword");
        QuickKeyDispatch.Resolution sword = QuickKeyDispatch.resolve(
            Input.Keys.NUM_4, keys, Set.of(),
            Map.of("iron_sword", new QuickKeyDispatch.Carried(1, false, true, false)));
        assertEquals(QuickKeyDispatch.Kind.USE_ITEM, sword.kind());
        assertTrue(sword.needsEquip());
        assertEquals(List.of(QuickKeyDispatch.Step.EQUIP_ITEM, QuickKeyDispatch.Step.USE_ITEM),
            sword.steps());
    }

    // quickkeysmenu.cpp:408-418 @ f4bec41 (Item arm): a carried
    // equippable that is already equipped never reaches useItem, so
    // the press is a silent no-op (no equip, no consume) even when
    // the worn unit is broken. A non-equippable bound item (potion)
    // still uses on press; the worn flag never applies to it.
    @Test
    void assignedItemWornEquippable() {
        QuickKeys keys = new QuickKeys();
        keys.assignItem(3, "iron_sword", "Iron Sword");
        keys.assignItem(1, "potion_heal", "Potion of Healing");

        QuickKeyDispatch.Resolution worn = QuickKeyDispatch.resolve(
            Input.Keys.NUM_4, keys, Set.of(),
            Map.of("iron_sword", new QuickKeyDispatch.Carried(1, true, true, false)));
        assertEquals(QuickKeyDispatch.Kind.NO_OP, worn.kind());
        assertEquals(QuickKeyDispatch.Reason.ALREADY_EQUIPPED, worn.reason());
        assertEquals("iron_sword", worn.id());
        assertFalse(worn.needsEquip());
        assertTrue(worn.steps().isEmpty());

        QuickKeyDispatch.Resolution wornBroken = QuickKeyDispatch.resolve(
            Input.Keys.NUM_4, keys, Set.of(),
            Map.of("iron_sword", new QuickKeyDispatch.Carried(1, true, true, true)));
        assertEquals(QuickKeyDispatch.Kind.NO_OP, wornBroken.kind());
        assertEquals(QuickKeyDispatch.Reason.ALREADY_EQUIPPED, wornBroken.reason());

        QuickKeyDispatch.Resolution potion = QuickKeyDispatch.resolve(
            Input.Keys.NUM_2, keys, Set.of(),
            Map.of("potion_heal", new QuickKeyDispatch.Carried(3, true, false, false)));
        assertEquals(QuickKeyDispatch.Kind.USE_ITEM, potion.kind());
        assertEquals(List.of(QuickKeyDispatch.Step.USE_ITEM), potion.steps());
    }

    // quickkeysmenu.cpp:401-406 @ f4bec41: a held stack that left
    // the inventory refuses for both item slot types.
    @Test
    void itemNotCarried() {
        QuickKeys keys = new QuickKeys();
        keys.assignMagicItem(0, "scroll_fire", "Scroll of Fireball");
        keys.assignItem(1, "potion_heal", "Potion of Healing");

        QuickKeyDispatch.Resolution magic = QuickKeyDispatch.resolve(
            Input.Keys.NUM_1, keys, Set.of(), Map.of());
        assertEquals(QuickKeyDispatch.Kind.NO_OP, magic.kind());
        assertEquals(QuickKeyDispatch.Reason.ITEM_NOT_CARRIED, magic.reason());
        assertEquals("scroll_fire", magic.id());

        QuickKeyDispatch.Resolution item = QuickKeyDispatch.resolve(
            Input.Keys.NUM_2, keys, Set.of(),
            Map.of("potion_heal", new QuickKeyDispatch.Carried(0, false, false, false)));
        assertEquals(QuickKeyDispatch.Reason.ITEM_NOT_CARRIED, item.reason());
    }

    // quickkeysmenu.cpp:357-466 @ f4bec41: fresh slots are unassigned
    // but key 10 (NUM_0) is hand-to-hand; non-digit keys are no-ops.
    @Test
    void unassignedKey() {
        QuickKeys keys = new QuickKeys();
        QuickKeyDispatch.Resolution empty = QuickKeyDispatch.resolve(
            Input.Keys.NUM_5, keys, Set.of(), Map.of());
        assertEquals(QuickKeyDispatch.Kind.NO_OP, empty.kind());
        assertEquals(QuickKeyDispatch.Reason.UNASSIGNED, empty.reason());
        assertEquals(4, empty.slot());

        QuickKeyDispatch.Resolution hand = QuickKeyDispatch.resolve(
            Input.Keys.NUM_0, keys, Set.of(), Map.of());
        assertEquals(QuickKeyDispatch.Kind.HAND_TO_HAND, hand.kind());
        assertEquals(9, hand.slot());
        assertEquals(List.of(QuickKeyDispatch.Step.CLEAR_RIGHT_HAND), hand.steps());

        QuickKeyDispatch.Resolution notKey = QuickKeyDispatch.resolve(
            Input.Keys.F2, keys, Set.of(), Map.of());
        assertEquals(QuickKeyDispatch.Kind.NO_OP, notKey.kind());
        assertEquals(QuickKeyDispatch.Reason.NOT_A_QUICKKEY, notKey.reason());
    }

    // EquipRules.java:309-311 / JvmMwApp.java:11665-11668: broken
    // gear refuses to equip, so the equip path refuses outright;
    // an already-worn broken item still reaches select upstream
    // (quickkeysmenu.cpp:423 @ f4bec41 skips the equip arm).
    @Test
    void brokenItem() {
        QuickKeys keys = new QuickKeys();
        keys.assignMagicItem(0, "glass_staff", "Glass Staff");
        QuickKeyDispatch.Resolution broken = QuickKeyDispatch.resolve(
            Input.Keys.NUM_1, keys, Set.of(),
            Map.of("glass_staff", new QuickKeyDispatch.Carried(1, false, true, true)));
        assertEquals(QuickKeyDispatch.Kind.NO_OP, broken.kind());
        assertEquals(QuickKeyDispatch.Reason.ITEM_BROKEN, broken.reason());
        assertEquals("glass_staff", broken.id());
        assertTrue(broken.steps().isEmpty());

        QuickKeyDispatch.Resolution wornBroken = QuickKeyDispatch.resolve(
            Input.Keys.NUM_1, keys, Set.of(),
            Map.of("glass_staff", new QuickKeyDispatch.Carried(1, true, true, true)));
        assertEquals(QuickKeyDispatch.Kind.SELECT_ENCHANT_ITEM, wornBroken.kind());
        assertFalse(wornBroken.needsEquip());
        assertEquals(List.of(QuickKeyDispatch.Step.SELECT_ENCHANT_ITEM), wornBroken.steps());
    }
}

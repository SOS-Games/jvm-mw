package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Service bitfield fallback, bit tests, and the inventory use dispatch. */
class ServiceTriggersTest {
    private static EsmObject obj(String rec, String id) {
        EsmObject obj = new EsmObject();
        obj.rec = rec;
        obj.id = id;
        return obj;
    }

    @Test
    void servicesForUsesAutocalcClassFallback() {
        // npc.cpp:1173-1182 @ f4bec41: Autocalc flag -> CLDT services,
        // else AIDT services. Spells 0x800 | Training 0x4000 = 0x4800
        // = 2048 + 16384 = 18432.
        EsmNpc npc = new EsmNpc();
        npc.services = 0x4800;
        EsmClass cls = new EsmClass();
        cls.services = 0x20000; // Repair bit alone = 131072
        assertEquals(18432, ServiceTriggers.servicesFor(npc, cls));
        npc.autocalc = true;
        assertEquals(131072, ServiceTriggers.servicesFor(npc, cls));
        // Missing class under autocalc reads 0 (Java leniency).
        assertEquals(0, ServiceTriggers.servicesFor(npc, null));
        assertEquals(0, ServiceTriggers.servicesFor(null, cls));
    }

    @Test
    void serviceBitsAndPredicates() {
        // loadnpc.hpp:38-60 @ f4bec41. AllItems sum:
        // 0x1+0x2+0x4+0x8+0x10+0x20+0x40+0x80+0x100+0x200+0x400 = 0x7FF,
        // plus Potions 0x2000 -> 0x27FF = 10239.
        assertEquals(10239, ServiceTriggers.SERVICE_ALL_ITEMS);
        assertEquals(2048, ServiceTriggers.SERVICE_SPELLS); // 0x800
        assertEquals(32768, ServiceTriggers.SERVICE_SPELLMAKING); // 0x8000
        int services = ServiceTriggers.SERVICE_ALL_ITEMS | ServiceTriggers.SERVICE_SPELLS;
        // 0x27FF | 0x800 = 0x2FFF = 12287.
        assertEquals(12287, services);
        assertTrue(ServiceTriggers.hasService(services, ServiceTriggers.SERVICE_SPELLS));
        assertTrue(ServiceTriggers.hasService(services, ServiceTriggers.SERVICE_WEAPON));
        assertFalse(ServiceTriggers.hasService(services, ServiceTriggers.SERVICE_TRAINING));
        assertTrue(ServiceTriggers.canTravel(true));
        assertFalse(ServiceTriggers.canTravel(false));
    }

    @Test
    void classifyEquipDrinkReadKinds() {
        // weapon/armor/clothing/lockpick/probe use -> ActionEquip, no
        // combat guard (weapon.cpp:309, armor.cpp:400, clothing.cpp:231,
        // lockpick.cpp:128, probe.cpp:127 @ f4bec41).
        assertEquals(ServiceTriggers.UseKind.EQUIP,
            ServiceTriggers.classifyUse(obj("WEAP", "iron_longsword"), false, false, true, false).kind());
        assertEquals(ServiceTriggers.UseKind.EQUIP,
            ServiceTriggers.classifyUse(obj("LOCK", "lockpick_01"), false, false, false, false).kind());
        assertEquals(ServiceTriggers.UseKind.EQUIP,
            ServiceTriggers.classifyUse(obj("PROB", "probe_01"), false, false, false, false).kind());
        // potion.cpp:123-132 ActionApply, no combat guard.
        assertEquals(ServiceTriggers.UseKind.DRINK,
            ServiceTriggers.classifyUse(obj("ALCH", "potion_tinz"), false, false, true, false).kind());
        // book.cpp:155-158 ActionRead when calm; messageKey stays null.
        ServiceTriggers.UseDecision read =
            ServiceTriggers.classifyUse(obj("BOOK", "book_skill_01"), false, false, false, false);
        assertEquals(ServiceTriggers.UseKind.READ, read.kind());
        assertNull(read.messageKey());
    }

    @Test
    void classifyBookCombatRefusalHasNoForceBypass() {
        // actionread.cpp:31-38 @ f4bec41: in combat -> sInventoryMessage4.
        // ActionRead carries no force member, so force=true still refuses.
        ServiceTriggers.UseDecision calm =
            ServiceTriggers.classifyUse(obj("BOOK", "book_skill_01"), false, false, false, true);
        assertEquals(ServiceTriggers.UseKind.READ, calm.kind());
        ServiceTriggers.UseDecision forced =
            ServiceTriggers.classifyUse(obj("BOOK", "book_skill_01"), false, false, true, true);
        assertEquals(ServiceTriggers.UseKind.COMBAT_REFUSAL, forced.kind());
        assertEquals("sInventoryMessage4", forced.messageKey());
    }

    @Test
    void classifyIngredientSlotZero() {
        // ingredient.cpp:72-81 @ f4bec41: effect slot 0 empty -> NullAction.
        // EsmObject marks empty slots -1; effect id 5 in slot 0 eats.
        EsmObject empty = obj("INGR", "ingred_null");
        assertEquals(ServiceTriggers.UseKind.NOOP,
            ServiceTriggers.classifyUse(empty, false, false, false, false).kind());
        EsmObject filled = obj("INGR", "ingred_bread_01");
        filled.ingredientEffects[0] = 5;
        assertEquals(ServiceTriggers.UseKind.EAT,
            ServiceTriggers.classifyUse(filled, false, false, true, false).kind());
    }

    @Test
    void classifyApparatusAndRepairCombatGuards() {
        // actionalchemy.cpp:21-25 (sInventoryMessage3) and
        // actionrepair.cpp:20-24 (sInventoryMessage2) @ f4bec41:
        // combat refuses unless force (drag/script use) is set.
        EsmObject apparatus = obj("APPA", "apparatus_mortar_01");
        ServiceTriggers.UseDecision blocked = ServiceTriggers.classifyUse(
            apparatus, false, false, true, false);
        assertEquals(ServiceTriggers.UseKind.COMBAT_REFUSAL, blocked.kind());
        assertEquals("sInventoryMessage3", blocked.messageKey());
        assertEquals(ServiceTriggers.UseKind.OPEN_ALCHEMY, ServiceTriggers.classifyUse(
            apparatus, false, false, true, true).kind());
        assertEquals(ServiceTriggers.UseKind.OPEN_ALCHEMY, ServiceTriggers.classifyUse(
            apparatus, false, false, false, false).kind());

        EsmObject hammer = obj("REPA", "repair_prong_01");
        ServiceTriggers.UseDecision repairBlocked = ServiceTriggers.classifyUse(
            hammer, false, false, true, false);
        assertEquals(ServiceTriggers.UseKind.COMBAT_REFUSAL, repairBlocked.kind());
        assertEquals("sInventoryMessage2", repairBlocked.messageKey());
        assertEquals(ServiceTriggers.UseKind.OPEN_REPAIR, ServiceTriggers.classifyUse(
            hammer, false, false, true, true).kind());
        assertEquals(ServiceTriggers.UseKind.OPEN_REPAIR, ServiceTriggers.classifyUse(
            hammer, false, false, false, false).kind());
    }

    @Test
    void classifySoulGemGuardOrder() {
        // actionsoulgem.cpp:21-49 @ f4bec41 in order: combat
        // (sInventoryMessage5, no force member), empty soul
        // (sNotifyMessage32), creature search miss (warn, NOOP),
        // else the soul-gem dialog. misc.cpp:233-239: non-gem MISC
        // is NullAction.
        EsmObject gem = obj("MISC", "misc_soulgem_petty_01");
        assertEquals(ServiceTriggers.UseKind.NOOP, ServiceTriggers.classifyUse(
            obj("MISC", "gold_001"), true, true, false, false).kind());

        ServiceTriggers.UseDecision combat = ServiceTriggers.classifyUse(
            gem, true, true, true, true);
        assertEquals(ServiceTriggers.UseKind.COMBAT_REFUSAL, combat.kind());
        assertEquals("sInventoryMessage5", combat.messageKey());

        ServiceTriggers.UseDecision empty = ServiceTriggers.classifyUse(
            gem, false, false, false, false);
        assertEquals(ServiceTriggers.UseKind.EMPTY_GEM_MESSAGE, empty.kind());
        assertEquals("sNotifyMessage32", empty.messageKey());

        assertEquals(ServiceTriggers.UseKind.NOOP, ServiceTriggers.classifyUse(
            gem, true, false, false, false).kind());
        assertEquals(ServiceTriggers.UseKind.SOULGEM_PROMPT, ServiceTriggers.classifyUse(
            gem, true, true, false, false).kind());
        // Prefix is case-insensitive (RefId): Azura's Star routes here too.
        assertEquals(ServiceTriggers.UseKind.SOULGEM_PROMPT, ServiceTriggers.classifyUse(
            obj("MISC", "Misc_SoulGem_Azura"), true, true, false, false).kind());
    }

    @Test
    void classifyUnknownAndNullAreNoop() {
        assertEquals(ServiceTriggers.UseKind.NOOP, ServiceTriggers.classifyUse(
            obj("CONT", "chest"), false, false, false, false).kind());
        assertEquals(ServiceTriggers.UseKind.NOOP, ServiceTriggers.classifyUse(
            null, false, false, false, false).kind());
        EsmObject noRec = new EsmObject();
        assertEquals(ServiceTriggers.UseKind.NOOP, ServiceTriggers.classifyUse(
            noRec, false, false, false, false).kind());
    }
}

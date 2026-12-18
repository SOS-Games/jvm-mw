package io.github.jvmmw.esm;

/**
 * Pure spell-service trigger decisions: NPC service bits with the
 * autocalc class fallback, and the inventory use dispatch
 * (mwclass use plus Action guards) as data. Live inputs Java cannot
 * supply yet (player-in-combat, transport lists, creature lookup)
 * arrive as parameters.
 */
public final class ServiceTriggers {
    // NPC service bits. OpenMW components/esm3/loadnpc.hpp:35-61 @ f4bec41
    public static final int SERVICE_WEAPON = 0x00001;
    public static final int SERVICE_ARMOR = 0x00002;
    public static final int SERVICE_CLOTHING = 0x00004;
    public static final int SERVICE_BOOKS = 0x00008;
    public static final int SERVICE_INGREDIENTS = 0x00010;
    public static final int SERVICE_PICKS = 0x00020;
    public static final int SERVICE_PROBES = 0x00040;
    public static final int SERVICE_LIGHTS = 0x00080;
    public static final int SERVICE_APPARATUS = 0x00100;
    public static final int SERVICE_REPAIR_ITEM = 0x00200;
    public static final int SERVICE_MISC = 0x00400;
    public static final int SERVICE_POTIONS = 0x02000;
    /** All merchant item kinds: bits above ORed (0x7FF | 0x2000 = 0x27FF). */
    // OpenMW components/esm3/loadnpc.hpp:51-52 @ f4bec41
    public static final int SERVICE_ALL_ITEMS = 0x27FF;
    public static final int SERVICE_SPELLS = 0x00800;
    public static final int SERVICE_MAGIC_ITEMS = 0x01000;
    public static final int SERVICE_TRAINING = 0x04000;
    public static final int SERVICE_SPELLMAKING = 0x08000;
    public static final int SERVICE_ENCHANTING = 0x10000;
    public static final int SERVICE_REPAIR = 0x20000;

    // Combat / empty-gem message GMST names (keys only; values are
    // resolved by the integrator message path, Phase 1 GMST store).
    // OpenMW mwworld/actionrepair.cpp:22 @ f4bec41 (GMST sInventoryMessage2)
    public static final String MSG_REPAIR_COMBAT = "sInventoryMessage2";
    // OpenMW mwworld/actionalchemy.cpp:23 @ f4bec41 (GMST sInventoryMessage3)
    public static final String MSG_ALCHEMY_COMBAT = "sInventoryMessage3";
    // OpenMW mwworld/actionread.cpp:36 @ f4bec41 (GMST sInventoryMessage4)
    public static final String MSG_READ_COMBAT = "sInventoryMessage4";
    // OpenMW mwworld/actionsoulgem.cpp:28 @ f4bec41 (GMST sInventoryMessage5)
    public static final String MSG_SOULGEM_COMBAT = "sInventoryMessage5";
    // OpenMW mwworld/actionsoulgem.cpp:37 @ f4bec41 (GMST sNotifyMessage32)
    public static final String MSG_EMPTY_SOULGEM = "sNotifyMessage32";

    /** Inventory use outcomes, in mwclass use() dispatch terms. */
    public enum UseKind {
        READ, EQUIP, DRINK, EAT, OPEN_ALCHEMY, OPEN_REPAIR,
        SOULGEM_PROMPT, EMPTY_GEM_MESSAGE, COMBAT_REFUSAL, NOOP
    }

    /**
     * One classifyUse outcome. {@code messageKey} carries the GMST
     * name for COMBAT_REFUSAL and EMPTY_GEM_MESSAGE, else null.
     */
    public record UseDecision(UseKind kind, String messageKey) {
    }

    private ServiceTriggers() {
    }

    /**
     * Service bitfield for one NPC: class services when the record
     * autocalculates, else the record AIDT services. A missing class
     * under autocalc reads 0 (OpenMW find() throws; Java leniency).
     */
    // OpenMW mwclass/npc.cpp:1173-1182 @ f4bec41 (Npc::getServices)
    // OpenMW components/esm3/loadnpc.hpp:63-69 @ f4bec41 (Autocalc flag bit 0x10)
    public static int servicesFor(EsmNpc npc, EsmClass npcClass) {
        if (npc == null) {
            return 0;
        }
        if (!npc.autocalc) {
            return npc.services;
        }
        return npcClass == null ? 0 : npcClass.services;
    }

    /** True when {@code services} carries {@code bit}. */
    // OpenMW mwgui/dialogue.cpp:585-620 @ f4bec41 (service bit tests in updateTopicsPane)
    public static boolean hasService(int services, int bit) {
        return (services & bit) != 0;
    }

    /**
     * Travel is offered exactly when the actor has transport
     * destinations. The transport lists themselves are Phase 1 parse
     * work; callers pass non-emptiness in.
     */
    // OpenMW mwgui/dialogue.cpp:588-590 @ f4bec41 (getTransport() non-empty)
    public static boolean canTravel(boolean transportNonEmpty) {
        return transportNonEmpty;
    }

    /**
     * Inventory use dispatch for one record, guard order mirroring
     * each Action's executeImp. Preconditions: the caller is using
     * the item from the player inventory as the player (OpenMW's
     * actor != player early returns are the caller's contract).
     * {@code force} (drag-to-avatar / script use) bypasses only the
     * alchemy and repair combat guards; soul-gem and book-read
     * guards have no force member in OpenMW.
     */
    // OpenMW mwgui/inventorywindow.cpp:655 @ f4bec41 (use(ptr, force) dispatch)
    public static UseDecision classifyUse(EsmObject obj, boolean soulPresent,
                                          boolean creatureFound, boolean inCombat, boolean force) {
        if (obj == null || obj.rec == null) {
            return new UseDecision(UseKind.NOOP, null);
        }
        switch (obj.rec) {
            // OpenMW mwclass/book.cpp:155-158 @ f4bec41 (ActionRead);
            // combat guard mwworld/actionread.cpp:31-38 (book is in the
            // player store on this path; no force bypass; GMST
            // sInventoryMessage4). Spec section 5.1 omits this guard;
            // the OpenMW source governs.
            case "BOOK" -> {
                if (inCombat) {
                    return new UseDecision(UseKind.COMBAT_REFUSAL, MSG_READ_COMBAT);
                }
                return new UseDecision(UseKind.READ, null);
            }
            // OpenMW mwclass/weapon.cpp:309-316, mwclass/armor.cpp:400-407,
            // mwclass/clothing.cpp:231-238, mwclass/lockpick.cpp:128-135,
            // mwclass/probe.cpp:127-134 @ f4bec41 (ActionEquip, no combat guard)
            case "WEAP", "ARMO", "CLOT", "LOCK", "PROB" -> {
                return new UseDecision(UseKind.EQUIP, null);
            }
            // OpenMW mwclass/potion.cpp:123-132 @ f4bec41 (ActionApply, no combat guard)
            case "ALCH" -> {
                return new UseDecision(UseKind.DRINK, null);
            }
            // OpenMW mwclass/ingredient.cpp:72-81 @ f4bec41: empty effect
            // slot 0 is NullAction, else ActionEat (no combat guard).
            // Java marks an empty slot -1 (EsmObject.ingredientEffects).
            case "INGR" -> {
                boolean slotEmpty = obj.ingredientEffects == null
                    || obj.ingredientEffects.length == 0
                    || obj.ingredientEffects[0] < 0;
                return new UseDecision(slotEmpty ? UseKind.NOOP : UseKind.EAT, null);
            }
            // OpenMW mwclass/apparatus.cpp:111-114 @ f4bec41 (ActionAlchemy
            // with force); guard mwworld/actionalchemy.cpp:16-28
            // (GMST sInventoryMessage3).
            case "APPA" -> {
                if (inCombat && !force) {
                    return new UseDecision(UseKind.COMBAT_REFUSAL, MSG_ALCHEMY_COMBAT);
                }
                return new UseDecision(UseKind.OPEN_ALCHEMY, null);
            }
            // OpenMW mwclass/repair.cpp:136-139 @ f4bec41 (ActionRepair
            // with force); guard mwworld/actionrepair.cpp:15-27
            // (GMST sInventoryMessage2).
            case "REPA" -> {
                if (inCombat && !force) {
                    return new UseDecision(UseKind.COMBAT_REFUSAL, MSG_REPAIR_COMBAT);
                }
                return new UseDecision(UseKind.OPEN_REPAIR, null);
            }
            // OpenMW mwclass/misc.cpp:233-239,260-263 @ f4bec41: soul gems
            // route to ActionSoulgem, other MISC is NullAction. Guard
            // order mwworld/actionsoulgem.cpp:21-49: combat (no force
            // member; GMST sInventoryMessage5), empty soul (GMST
            // sNotifyMessage32), creature search miss (warn, no-op),
            // else the soul-gem dialog.
            case "MISC" -> {
                if (!SoulGemUse.isSoulGemId(obj.id)) {
                    return new UseDecision(UseKind.NOOP, null);
                }
                if (inCombat) {
                    return new UseDecision(UseKind.COMBAT_REFUSAL, MSG_SOULGEM_COMBAT);
                }
                if (!soulPresent) {
                    return new UseDecision(UseKind.EMPTY_GEM_MESSAGE, MSG_EMPTY_SOULGEM);
                }
                if (!creatureFound) {
                    return new UseDecision(UseKind.NOOP, null);
                }
                return new UseDecision(UseKind.SOULGEM_PROMPT, null);
            }
            default -> {
                return new UseDecision(UseKind.NOOP, null);
            }
        }
    }
}

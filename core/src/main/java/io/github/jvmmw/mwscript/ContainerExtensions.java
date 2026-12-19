/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Container/inventory opcodes (apps/openmw/mwscript/containerextensions.cpp:511-530
 * @ f4bec41) and their compiler keywords (components/compiler/extensions0.cpp:103-117
 * @ f4bec41). Opcode ids are components/compiler/opcodes.hpp:94-112 @ f4bec41.
 *
 * <p>ESM-store, container-store and window-manager services with no Java source yet sit
 * behind {@link Callbacks} (default no-op/zero); wiring replaces that one install call.
 * Inventory slot numbers are apps/openmw/mwworld/inventorystore.hpp:33-53 @ f4bec41 and
 * armor skill indexes follow the extensions0.cpp:380-383 skills order.
 */
public final class ContainerExtensions {

    // OpenMW components/compiler/opcodes.hpp:96-111 @ f4bec41
    public static final int OPCODE_ADD_ITEM = 0x2000076;
    public static final int OPCODE_ADD_ITEM_EXPLICIT = 0x2000077;
    public static final int OPCODE_GET_ITEM_COUNT = 0x2000078;
    public static final int OPCODE_GET_ITEM_COUNT_EXPLICIT = 0x2000079;
    public static final int OPCODE_REMOVE_ITEM = 0x200007a;
    public static final int OPCODE_REMOVE_ITEM_EXPLICIT = 0x200007b;
    public static final int OPCODE_EQUIP = 0x20001b3;
    public static final int OPCODE_EQUIP_EXPLICIT = 0x20001b4;
    public static final int OPCODE_GET_ARMOR_TYPE = 0x20001d1;
    public static final int OPCODE_GET_ARMOR_TYPE_EXPLICIT = 0x20001d2;
    public static final int OPCODE_HAS_ITEM_EQUIPPED = 0x20001d5;
    public static final int OPCODE_HAS_ITEM_EQUIPPED_EXPLICIT = 0x20001d6;
    public static final int OPCODE_HAS_SOUL_GEM = 0x20001de;
    public static final int OPCODE_HAS_SOUL_GEM_EXPLICIT = 0x20001df;
    public static final int OPCODE_GET_WEAPON_TYPE = 0x20001e0;
    public static final int OPCODE_GET_WEAPON_TYPE_EXPLICIT = 0x20001e1;

    // OpenMW apps/openmw/mwworld/containerstore.cpp:159 @ f4bec41 (sGoldId).
    public static final String GOLD_ID = "gold_001";

    // OpenMW apps/openmw/mwworld/inventorystore.hpp:33-53 @ f4bec41
    public static final int SLOT_HELMET = 0;
    public static final int SLOT_CUIRASS = 1;
    public static final int SLOT_GREAVES = 2;
    public static final int SLOT_LEFT_PAULDRON = 3;
    public static final int SLOT_RIGHT_PAULDRON = 4;
    public static final int SLOT_LEFT_GAUNTLET = 5;
    public static final int SLOT_RIGHT_GAUNTLET = 6;
    public static final int SLOT_BOOTS = 7;
    public static final int SLOT_CARRIED_RIGHT = 16;
    public static final int SLOT_CARRIED_LEFT = 17;

    /** ESM-store/container services (no Java source yet). Ids are RefId strings. */
    public interface Callbacks {
        default boolean itemExists(String item) {
            return false;
        }

        default boolean isPlayer(String id) {
            return false;
        }

        default boolean isActor(String id) {
            return false;
        }

        default boolean isContainer(String id) {
            return false;
        }

        // containerextensions.cpp:117: item record is an ItemLevList.
        default boolean isLevelledListItem(String item) {
            return false;
        }

        // containerextensions.cpp:41: Class::getScript(item).empty()
        default boolean hasScript(String item) {
            return false;
        }

        // containerextensions.cpp:59: ItemLevList::Each flag.
        default boolean levelledEach(String item) {
            return false;
        }

        // containerextensions.cpp:68: MWMechanics::getLevelledItem(list, false, prng); "" when empty.
        default String pickLevelledItem(String item) {
            return "";
        }

        // containerextensions.cpp:123,133,244,251: store/inventory guards and base-record writes.
        default int getRefCount(String id) {
            return 0;
        }

        default void modifyBaseInventory(String id, String item, int count) {
        }

        default boolean containerUnresolved(String id) {
            return false;
        }

        default boolean containerResolved(String id) {
            return false;
        }

        default List<String> getAllInstances(String id) {
            return List.of(id);
        }

        default void refreshBaseRecord(String instanceId) {
        }

        // containerextensions.cpp:43,49: ContainerStore::add(item, count, true, resolve).
        default void storeAdd(String holderId, String item, int count) {
        }

        // containerextensions.cpp:147-153: unresolved-container fan-out adds.
        default void storeAddResolvedFlag(String holderId, String item, int count, boolean resolved) {
            storeAdd(holderId, item, count);
        }

        // containerextensions.cpp:266: unresolved containers only.
        default void storeRemoveUnresolved(String holderId, String item, int count) {
        }

        // containerextensions.cpp:283: ContainerStore::remove returns the removed count.
        default int storeRemove(String holderId, String item, int count) {
            return 0;
        }

        default int getItemCount(String id, String item) {
            return 0;
        }

        default String getItemName(String item) {
            return item;
        }

        // containerextensions.cpp:170-181,292-302: sNotifyMessage60/61/62/63 message boxes (player only, dialogue mode).
        default void notifyItemAdded(String itemName, int count) {
        }

        default void notifyItemRemoved(String itemName, int numRemoved) {
        }

        // containerextensions.cpp:323-350: Equip search, implicit add, and use.
        default String findEquippable(String holderId, String item) {
            return null;
        }

        default void addOneToInventory(String holderId, String item) {
        }

        default void logWarning(String message) {
        }

        default void useItemAsPlayer(String itemId) {
        }

        default void useItemOn(String holderId, String itemId) {
        }

        // containerextensions.cpp:405-422: equipment skill index at the slot, -1 for empty/non-armor.
        default int getEquipmentSkillAtSlot(String id, int slot) {
            return -1;
        }

        default boolean hasItemEquipped(String id, String item) {
            return false;
        }

        // containerextensions.cpp:462-471: misc items whose soul equals the argument, summed by count.
        default int countSoulGem(String id, String creatureId) {
            return 0;
        }

        // containerextensions.cpp:484-507: CarriedRight slot code: weapon type, -2 lockpick, -3 probe, else -1.
        default int getWeaponTypeCode(String id) {
            return -1;
        }
    }

    /** One compiler keyword row (components/compiler/extensions.hpp:42-57 @ f4bec41). */
    public static final class Keyword {
        public final String name;
        public final boolean function;
        public final char returnType;
        public final String args;
        public final int code;
        public final int codeExplicit;

        public Keyword(String name, boolean function, char returnType, String args, int code, int codeExplicit) {
            this.name = name;
            this.function = function;
            this.returnType = returnType;
            this.args = args;
            this.code = code;
            this.codeExplicit = codeExplicit;
        }
    }

    private ContainerExtensions() {
    }

    // OpenMW apps/openmw/mwscript/containerextensions.cpp:39-51 @ f4bec41
    private static void addToStore(String holderId, String item, int count, Callbacks callbacks) {
        if (!callbacks.hasScript(item)) {
            callbacks.storeAdd(holderId, item, count);
        } else {
            for (int i = 0; i < count; i++) {
                callbacks.storeAdd(holderId, item, 1);
            }
        }
    }

    private static void addToStore(String holderId, String item, int count, boolean resolve, Callbacks callbacks) {
        if (!callbacks.hasScript(item)) {
            callbacks.storeAddResolvedFlag(holderId, item, count, resolve);
        } else {
            for (int i = 0; i < count; i++) {
                callbacks.storeAddResolvedFlag(holderId, item, 1, resolve);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/containerextensions.cpp:53-77 @ f4bec41
    private static void addRandomToStore(String holderId, String item, int count, boolean topLevel,
                                         Callbacks callbacks) {
        if (callbacks.isLevelledListItem(item)) {
            if (topLevel && count > 1 && callbacks.levelledEach(item)) {
                for (int i = 0; i < count; i++) {
                    addRandomToStore(holderId, item, 1, true, callbacks);
                }
            } else {
                String picked = callbacks.pickLevelledItem(item);
                if (picked == null || picked.isEmpty()) {
                    return;
                }
                addRandomToStore(holderId, picked, count, false, callbacks);
            }
        } else {
            addToStore(holderId, item, count, callbacks);
        }
    }

    // OpenMW apps/openmw/mwscript/containerextensions.cpp:84-184 @ f4bec41
    public static final class OpAddItem implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpAddItem(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            String item = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            int count = runtime.get(0).intValue;
            runtime.pop();
            if (!callbacks.itemExists(item)) {
                runtime.getContext().report("Failed to add item '" + item + "': unknown ID");
                return;
            }
            if (count < 0) {
                count = count & 0xFFFF;
            }
            if (count == 0) {
                return;
            }
            item = gold(item);
            boolean isLevelledList = callbacks.isLevelledListItem(item);
            if (!explicit && callbacks.isActor(ptr) && callbacks.getRefCount(ptr) > 1) {
                callbacks.modifyBaseInventory(ptr, item, count);
                return;
            }
            if (callbacks.isContainer(ptr) && callbacks.containerUnresolved(ptr)) {
                callbacks.modifyBaseInventory(ptr, item, count);
                for (String container : callbacks.getAllInstances(ptr)) {
                    callbacks.refreshBaseRecord(container);
                    if (callbacks.containerResolved(container)) {
                        if (isLevelledList) {
                            addRandomToStore(container, item, count, true, callbacks);
                        } else {
                            addToStore(container, item, count, true, callbacks);
                        }
                    }
                }
                return;
            }
            if (isLevelledList) {
                addRandomToStore(ptr, item, count, true, callbacks);
            } else {
                addToStore(ptr, item, count, callbacks);
            }
            if (callbacks.isPlayer(ptr)) {
                callbacks.notifyItemAdded(callbacks.getItemName(item), count);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/containerextensions.cpp:186-210 @ f4bec41
    public static final class OpGetItemCount implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetItemCount(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            String item = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            if (ptr == null || ptr.isEmpty() || (!callbacks.isContainer(ptr) && !callbacks.isActor(ptr))) {
                runtime.push(0);
                return;
            }
            item = gold(item);
            runtime.push(callbacks.getItemCount(ptr, item));
        }
    }

    // OpenMW apps/openmw/mwscript/containerextensions.cpp:212-305 @ f4bec41
    public static final class OpRemoveItem implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpRemoveItem(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            String item = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            int count = runtime.get(0).intValue;
            runtime.pop();
            if (!callbacks.itemExists(item)) {
                runtime.getContext().report("Failed to remove item '" + item + "': unknown ID");
                return;
            }
            if (count < 0) {
                count = count & 0xFFFF;
            }
            if (count == 0) {
                return;
            }
            item = gold(item);
            if (!explicit && callbacks.isActor(ptr) && callbacks.getRefCount(ptr) > 1) {
                callbacks.modifyBaseInventory(ptr, item, -count);
                return;
            } else if (callbacks.isContainer(ptr) && callbacks.containerUnresolved(ptr)) {
                callbacks.modifyBaseInventory(ptr, item, -count);
                for (String container : callbacks.getAllInstances(ptr)) {
                    callbacks.refreshBaseRecord(container);
                    if (!callbacks.containerResolved(container)) {
                        callbacks.storeRemoveUnresolved(container, item, count);
                    }
                }
                return;
            }
            String itemName = callbacks.getItemName(item);
            int numRemoved = callbacks.storeRemove(ptr, item, count);
            if (numRemoved > 0 && callbacks.isPlayer(ptr)) {
                callbacks.notifyItemRemoved(itemName, numRemoved);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/containerextensions.cpp:307-352 @ f4bec41
    public static final class OpEquip implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpEquip(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            String item = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            String found = callbacks.findEquippable(ptr, item);
            if (found == null) {
                callbacks.addOneToInventory(ptr, item);
                found = item;
                callbacks.logWarning("Implicitly adding one " + item + " to the inventory store of " + ptr
                    + " to fulfill the requirements of Equip instruction");
            }
            if (callbacks.isPlayer(ptr)) {
                callbacks.useItemAsPlayer(found);
            } else {
                callbacks.useItemOn(ptr, found);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/containerextensions.cpp:354-424 @ f4bec41
    public static final class OpGetArmorType implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetArmorType(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            int location = runtime.get(0).intValue;
            runtime.pop();
            int slot;
            switch (location) {
                case 0:
                    slot = SLOT_HELMET;
                    break;
                case 1:
                    slot = SLOT_CUIRASS;
                    break;
                case 2:
                    slot = SLOT_LEFT_PAULDRON;
                    break;
                case 3:
                    slot = SLOT_RIGHT_PAULDRON;
                    break;
                case 4:
                    slot = SLOT_GREAVES;
                    break;
                case 5:
                    slot = SLOT_BOOTS;
                    break;
                case 6:
                    slot = SLOT_LEFT_GAUNTLET;
                    break;
                case 7:
                    slot = SLOT_RIGHT_GAUNTLET;
                    break;
                case 8:
                    slot = SLOT_CARRIED_LEFT;
                    break;
                case 9:
                    slot = SLOT_LEFT_GAUNTLET;
                    break;
                case 10:
                    slot = SLOT_RIGHT_GAUNTLET;
                    break;
                default:
                    throw new RuntimeException("armor index out of range");
            }
            int skill = callbacks.getEquipmentSkillAtSlot(ptr, slot);
            // extensions0.cpp:380-383 skill order: mediumarmor=2, heavyarmor=3, lightarmor=21.
            if (skill == 3) {
                runtime.push(2);
            } else if (skill == 2) {
                runtime.push(1);
            } else if (skill == 21) {
                runtime.push(0);
            } else {
                runtime.push(-1);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/containerextensions.cpp:426-449 @ f4bec41
    public static final class OpHasItemEquipped implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpHasItemEquipped(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            String item = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            runtime.push(callbacks.hasItemEquipped(ptr, item) ? 1 : 0);
        }
    }

    // OpenMW apps/openmw/mwscript/containerextensions.cpp:451-473 @ f4bec41
    public static final class OpHasSoulGem implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpHasSoulGem(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            String name = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            runtime.push(callbacks.countSoulGem(ptr, name));
        }
    }

    // OpenMW apps/openmw/mwscript/containerextensions.cpp:475-509 @ f4bec41
    public static final class OpGetWeaponType implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetWeaponType(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            runtime.push(callbacks.getWeaponTypeCode(ptr));
        }
    }

    // OpenMW apps/openmw/mwscript/containerextensions.cpp:511-530 @ f4bec41
    public static void installOpcodes(Map<Integer, MwOpcode.Opcode0> segment5,
                                      Map<Integer, MwOpcode.Opcode1> segment3, Callbacks callbacks) {
        put5(segment5, OPCODE_ADD_ITEM, new OpAddItem(false, callbacks));
        put5(segment5, OPCODE_ADD_ITEM_EXPLICIT, new OpAddItem(true, callbacks));
        put5(segment5, OPCODE_GET_ITEM_COUNT, new OpGetItemCount(false, callbacks));
        put5(segment5, OPCODE_GET_ITEM_COUNT_EXPLICIT, new OpGetItemCount(true, callbacks));
        put5(segment5, OPCODE_REMOVE_ITEM, new OpRemoveItem(false, callbacks));
        put5(segment5, OPCODE_REMOVE_ITEM_EXPLICIT, new OpRemoveItem(true, callbacks));
        put5(segment5, OPCODE_EQUIP, new OpEquip(false, callbacks));
        put5(segment5, OPCODE_EQUIP_EXPLICIT, new OpEquip(true, callbacks));
        put5(segment5, OPCODE_GET_ARMOR_TYPE, new OpGetArmorType(false, callbacks));
        put5(segment5, OPCODE_GET_ARMOR_TYPE_EXPLICIT, new OpGetArmorType(true, callbacks));
        put5(segment5, OPCODE_HAS_ITEM_EQUIPPED, new OpHasItemEquipped(false, callbacks));
        put5(segment5, OPCODE_HAS_ITEM_EQUIPPED_EXPLICIT, new OpHasItemEquipped(true, callbacks));
        put5(segment5, OPCODE_HAS_SOUL_GEM, new OpHasSoulGem(false, callbacks));
        put5(segment5, OPCODE_HAS_SOUL_GEM_EXPLICIT, new OpHasSoulGem(true, callbacks));
        put5(segment5, OPCODE_GET_WEAPON_TYPE, new OpGetWeaponType(false, callbacks));
        put5(segment5, OPCODE_GET_WEAPON_TYPE_EXPLICIT, new OpGetWeaponType(true, callbacks));
    }

    public static void installOpcodes(Map<Integer, MwOpcode.Opcode0> segment5,
                                      Map<Integer, MwOpcode.Opcode1> segment3) {
        installOpcodes(segment5, segment3, new Callbacks() {
        });
    }

    // OpenMW components/compiler/extensions0.cpp:103-117 @ f4bec41
    public static List<Keyword> keywords() {
        List<Keyword> keywords = new ArrayList<>();
        keywords.add(new Keyword("additem", false, '\0', "clX", OPCODE_ADD_ITEM, OPCODE_ADD_ITEM_EXPLICIT));
        keywords.add(new Keyword("getitemcount", true, 'l', "cX",
            OPCODE_GET_ITEM_COUNT, OPCODE_GET_ITEM_COUNT_EXPLICIT));
        keywords.add(new Keyword("removeitem", false, '\0', "clX", OPCODE_REMOVE_ITEM, OPCODE_REMOVE_ITEM_EXPLICIT));
        keywords.add(new Keyword("equip", false, '\0', "cX", OPCODE_EQUIP, OPCODE_EQUIP_EXPLICIT));
        keywords.add(new Keyword("getarmortype", true, 'l', "l",
            OPCODE_GET_ARMOR_TYPE, OPCODE_GET_ARMOR_TYPE_EXPLICIT));
        keywords.add(new Keyword("hasitemequipped", true, 'l', "c",
            OPCODE_HAS_ITEM_EQUIPPED, OPCODE_HAS_ITEM_EQUIPPED_EXPLICIT));
        keywords.add(new Keyword("hassoulgem", true, 'l', "c", OPCODE_HAS_SOUL_GEM, OPCODE_HAS_SOUL_GEM_EXPLICIT));
        keywords.add(new Keyword("getweapontype", true, 'l', "",
            OPCODE_GET_WEAPON_TYPE, OPCODE_GET_WEAPON_TYPE_EXPLICIT));
        return keywords;
    }

    // OpenMW apps/openmw/mwscript/containerextensions.cpp:111-112,203-204,239-240 @ f4bec41
    private static String gold(String item) {
        if (item.equalsIgnoreCase("gold_005") || item.equalsIgnoreCase("gold_010")
            || item.equalsIgnoreCase("gold_025") || item.equalsIgnoreCase("gold_100")) {
            return GOLD_ID;
        }
        return item;
    }

    /** Target resolution (apps/openmw/mwscript/ref.cpp:10-26 @ f4bec41); see AnimationExtensions. */
    private static String target(MwRuntime runtime, boolean explicit) {
        if (explicit) {
            String id = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            return id;
        }
        return runtime.getContext().getTarget();
    }

    private static void put5(Map<Integer, MwOpcode.Opcode0> segment, int code, MwOpcode.Opcode0 opcode) {
        if (segment.containsKey(code)) {
            throw new RuntimeException("duplicate opcode 5:" + code);
        }
        segment.put(code, opcode);
    }

    private static void put3(Map<Integer, MwOpcode.Opcode1> segment, int code, MwOpcode.Opcode1 opcode) {
        if (segment.containsKey(code)) {
            throw new RuntimeException("duplicate opcode 3:" + code);
        }
        segment.put(code, opcode);
    }
}

package io.github.jvmmw.mwscript;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Container keywords/ids from extensions0.cpp:103-117 and opcodes.hpp:94-112 @ f4bec41. */
class MwContainerExtensionsTest {

    private static final class FakeContainer implements ContainerExtensions.Callbacks {
        final Map<String, Integer> counts = new HashMap<>();
        String addedItem;
        int addedCount;
        int armorSkill = 3;
        int lastSlot = -99;

        @Override public boolean itemExists(String item) { return true; }
        @Override public boolean isActor(String id) { return true; }
        @Override public void storeAdd(String holderId, String item, int count) {
            addedItem = item;
            addedCount = count;
        }
        @Override public int getItemCount(String id, String item) {
            return counts.getOrDefault(item, 0);
        }
        @Override public int getEquipmentSkillAtSlot(String id, int slot) {
            lastSlot = slot;
            return armorSkill;
        }
    }

    private static ContainerExtensions.Keyword keyword(String name) {
        for (ContainerExtensions.Keyword keyword : ContainerExtensions.keywords()) {
            if (keyword.name.equals(name)) {
                return keyword;
            }
        }
        throw new AssertionError("missing keyword " + name);
    }

    @Test
    void keywordTablesMatchOpenMW() {
        assertEquals("clX", keyword("additem").args);
        assertEquals(0x2000076, keyword("additem").code);
        assertEquals(0x2000077, keyword("additem").codeExplicit);
        assertTrue(keyword("getitemcount").function);
        assertEquals('l', keyword("getitemcount").returnType);
        assertEquals("cX", keyword("getitemcount").args);
        assertEquals(0x20001e0, keyword("getweapontype").code);
        assertEquals(8, ContainerExtensions.keywords().size());
    }

    @Test
    void installCountsMatchOpenMW() {
        Map<Integer, MwOpcode.Opcode0> segment5 = new HashMap<>();
        Map<Integer, MwOpcode.Opcode1> segment3 = new HashMap<>();
        ContainerExtensions.installOpcodes(segment5, segment3);
        assertEquals(16, segment5.size());
        assertEquals(0, segment3.size());
    }

    @Test
    void addItemMapsGoldAndMasksNegativeCount() {
        // containerextensions.cpp:104-112: count -1 becomes (uint16_t)-1 = 65535; gold_005 -> gold_001.
        FakeContainer fake = new FakeContainer();
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(
            new ExtensionOpcodeTestSupport.FakeContext(), "gold_005");
        runtime.push(-1);
        runtime.push(0);
        new ContainerExtensions.OpAddItem(false, fake).execute(runtime);
        assertEquals("gold_001", fake.addedItem);
        assertEquals(65535, fake.addedCount);
        assertEquals(0, runtime.getStackSize());
    }

    @Test
    void getItemCountMapsGold() {
        // containerextensions.cpp:203-208: gold_025 counts as sGoldId (gold_001).
        FakeContainer fake = new FakeContainer();
        fake.counts.put("gold_001", 42);
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(
            new ExtensionOpcodeTestSupport.FakeContext(), "gold_025");
        runtime.push(0);
        new ContainerExtensions.OpGetItemCount(false, fake).execute(runtime);
        assertEquals(42, runtime.get(0).intValue);
    }

    @Test
    void getArmorTypeMapsLocationToSlotAndSkill() {
        // containerextensions.cpp:380-386: location 2 -> Slot_LeftPauldron (inventorystore.hpp:36 = 3);
        // :415-416: HeavyArmor skill -> push 2.
        FakeContainer fake = new FakeContainer();
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(new ExtensionOpcodeTestSupport.FakeContext());
        runtime.push(2);
        new ContainerExtensions.OpGetArmorType(false, fake).execute(runtime);
        assertEquals(3, fake.lastSlot);
        assertEquals(2, runtime.get(0).intValue);
    }
}

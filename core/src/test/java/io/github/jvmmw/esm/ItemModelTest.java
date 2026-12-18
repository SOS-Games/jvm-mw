package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import io.github.jvmmw.esm.ItemModel.ItemStack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** ItemStack value, operator== port, ContainerStore::stacks, stacking keys. */
class ItemModelTest {
    private static ItemStack stack(String id, int count) {
        return new ItemStack(id, null, count, false, false);
    }

    @Test
    void ctorFlagsFromEnchantAndBound() {
        // ItemStack(base, creator, count): enchanted flag from a non-empty
        // enchantment, bound flag from isBoundItem (itemmodel.cpp:19-23).
        ItemStack plain = stack("iron sword", 2);
        assertEquals(ItemStack.Type.Normal, plain.type);
        assertEquals(0, plain.flags);
        assertFalse(plain.isEnchanted());
        assertFalse(plain.isBound());
        assertEquals("iron sword", plain.recordId);
        assertEquals(2, plain.count);

        ItemStack magic = new ItemStack("Iron Sword", null, 1, true, true);
        assertEquals("iron sword", magic.recordId); // RefId case normalization
        assertTrue(magic.isEnchanted());
        assertTrue(magic.isBound());
        assertEquals(ItemStack.FLAG_ENCHANTED | ItemStack.FLAG_BOUND, magic.flags);
    }

    @Test
    void ctorFromRecordReadsEnchantId() {
        EsmObject obj = new EsmObject();
        obj.rec = "WEAP";
        obj.id = "Jeweled Sword";
        obj.enchantId = "ench_sword";
        ItemStack fromObj = new ItemStack(obj, null, 1, false);
        assertEquals("jeweled sword", fromObj.recordId);
        assertTrue(fromObj.isEnchanted());
        assertTrue(fromObj.hasEnchantment);

        obj.enchantId = "";
        ItemStack mundane = new ItemStack(obj, null, 3, false);
        assertFalse(mundane.isEnchanted());
        assertEquals(3, mundane.count);
    }

    @Test
    void emptySentinel() {
        // ItemStack() (itemmodel.cpp:26-32): Normal type, no flags, count 0.
        ItemStack empty = new ItemStack();
        assertEquals(ItemStack.Type.Normal, empty.type);
        assertEquals(0, empty.flags);
        assertEquals(0, empty.count);
        assertEquals("", empty.recordId);
    }

    @Test
    void equalityChecksTypeFirst() {
        // operator== returns false on type mismatch before any base check
        // (itemmodel.cpp:36-37), even for the same physical unit.
        Object unit = new Object();
        ItemStack barter = stack("sword", 1);
        barter.ref = unit;
        barter.type = ItemStack.Type.Barter;
        ItemStack normal = stack("sword", 1);
        normal.ref = unit;
        assertFalse(ItemModel.stacksEqual(barter, normal));
        normal.type = ItemStack.Type.Barter;
        assertTrue(ItemModel.stacksEqual(barter, normal));
    }

    @Test
    void sameRefEqualsRegardlessOfCount() {
        // mBase == mBase short-circuit (itemmodel.cpp:39-40).
        Object unit = new Object();
        ItemStack a = stack("sword", 1);
        a.ref = unit;
        ItemStack b = stack("sword", 9);
        b.ref = unit;
        assertTrue(ItemModel.stacksEqual(a, b));
        // ...but stacks() itself never stacks a unit onto itself
        // (containerstore.cpp:388: ptr1 != ptr2).
        assertFalse(ItemModel.stacks(a, b));
    }

    @Test
    void plainStacksMergeByRecordId() {
        // Distinct units, same record, no enchant/soul/script/health:
        // every stacks() clause passes (containerstore.cpp:388-400).
        ItemStack a = stack("potion", 1);
        a.ref = new Object();
        ItemStack b = stack("potion", 4);
        b.ref = new Object();
        assertTrue(ItemModel.stacks(a, b));
        assertTrue(ItemModel.stacksEqual(a, b));
        assertFalse(ItemModel.stacks(a, stack("scroll", 1)));
    }

    @Test
    void enchantedStacksNeedFullChargeBothSides() {
        // stacks(): charge -1 reads as max; either side below max refuses
        // (containerstore.cpp:380-385). Max charge here is 100.
        ItemStack full = new ItemStack("sword", null, 1, true, false);
        full.ref = new Object();
        full.maxEnchantCharge = 100f;
        full.enchantCharge = -1f; // untouched sentinel reads as 100
        ItemStack alsoFull = new ItemStack("sword", null, 1, true, false);
        alsoFull.ref = new Object();
        alsoFull.maxEnchantCharge = 100f;
        alsoFull.enchantCharge = 100f;
        assertTrue(ItemModel.stacks(full, alsoFull));

        ItemStack spent = new ItemStack("sword", null, 1, true, false);
        spent.ref = new Object();
        spent.maxEnchantCharge = 100f;
        spent.enchantCharge = 50f;
        assertFalse(ItemModel.stacks(full, spent));
        assertFalse(ItemModel.stacks(spent, spent));
    }

    @Test
    void soulScriptUsageAndHealthGateStacking() {
        ItemStack a = stack("soul gem", 1);
        a.ref = new Object();
        ItemStack b = stack("soul gem", 1);
        b.ref = new Object();
        b.soulId = "golden saint";
        assertFalse(ItemModel.stacks(a, b)); // soul mismatch (line 389)
        a.soulId = "Golden Saint";
        assertTrue(ItemModel.stacks(a, b)); // RefId equality ignores case

        a.remainingUsageTime = 12.5f;
        assertFalse(ItemModel.stacks(a, b)); // usage mismatch (line 391)
        b.remainingUsageTime = 12.5f;
        assertTrue(ItemModel.stacks(a, b));

        b.hasScript = true;
        assertFalse(ItemModel.stacks(a, b)); // scripts never stack (394-395)
        b.hasScript = false;

        a.hasItemHealth = true;
        a.itemHealth = 40;
        a.maxItemHealth = 100;
        b.hasItemHealth = true;
        b.itemHealth = 100;
        b.maxItemHealth = 100;
        assertFalse(ItemModel.stacks(a, b)); // left partly used up (398-400)
        a.itemHealth = 100;
        assertTrue(ItemModel.stacks(a, b));
    }

    @Test
    void stackingKeyMirrorsStacksPartition() {
        ItemStack a = stack("potion", 1);
        a.ref = new Object();
        ItemStack b = stack("potion", 7);
        b.ref = new Object();
        // Different counts, same stacking identity: one key.
        assertEquals(ItemModel.stackingKey(a), ItemModel.stackingKey(b));
        assertTrue(ItemModel.stackingKey(a).startsWith("potion|"));

        b.soulId = "rat";
        assertNotEquals(ItemModel.stackingKey(a), ItemModel.stackingKey(b));

        // Partially charged enchanted units never stack in OpenMW, so
        // each keys uniquely even with identical charge values.
        ItemStack e1 = new ItemStack("sword", null, 1, true, false);
        e1.ref = new Object();
        e1.maxEnchantCharge = 100f;
        e1.enchantCharge = 50f;
        ItemStack e2 = new ItemStack("sword", null, 1, true, false);
        e2.ref = new Object();
        e2.maxEnchantCharge = 100f;
        e2.enchantCharge = 50f;
        assertNotEquals(ItemModel.stackingKey(e1), ItemModel.stackingKey(e2));
        e1.enchantCharge = 100f;
        e2.enchantCharge = -1f; // reads as full 100
        assertEquals(ItemModel.stackingKey(e1), ItemModel.stackingKey(e2));
    }

    private static EsmObject swordRecord() {
        EsmObject obj = new EsmObject();
        obj.rec = "WEAP";
        obj.id = "Jeweled Sword";
        obj.weaponType = 0;
        obj.weaponHealth = 100;
        obj.enchantId = "ench_sword";
        obj.scriptId = "scripted_sword";
        return obj;
    }

    @Test
    void fromUnitFillsPerUnitFieldsAndType() {
        ItemUnit unit = new ItemUnit("jeweled sword", swordRecord(), 3);
        unit.setCharge(40);
        unit.setEnchantmentCharge(25f);
        unit.setSoul("Golden Saint");
        Object creator = new Object();
        ItemStack stack = ItemModel.fromUnit(unit, creator, ItemStack.Type.Equipped, 100f);
        assertEquals("jeweled sword", stack.recordId);
        assertSame(unit, stack.ref);
        assertSame(creator, stack.creator);
        assertSame(unit.obj, stack.obj);
        assertEquals(ItemStack.Type.Equipped, stack.type);
        assertEquals(3, stack.count);
        assertTrue(stack.hasEnchantment);
        assertTrue(stack.isEnchanted());
        assertFalse(stack.isBound());
        assertEquals(25f, stack.enchantCharge, 0.0001f);
        assertEquals(100f, stack.maxEnchantCharge, 0.0001f);
        assertEquals("golden saint", stack.soulId);
        assertTrue(stack.hasScript);
        assertTrue(stack.hasItemHealth);
        assertEquals(40, stack.itemHealth);
        assertEquals(100, stack.maxItemHealth);
        assertEquals(-1f, stack.remainingUsageTime, 0.0001f);
    }

    @Test
    void fromUnitUntouchedSentinelsReadFull() {
        ItemUnit unit = new ItemUnit("jeweled sword", swordRecord(), 1);
        ItemStack stack = ItemModel.fromUnit(unit, ItemStack.Type.Normal, 100f);
        assertEquals(-1, unit.getCharge());
        assertEquals(100, stack.itemHealth); // -1 reads as max (class.cpp:86-92)
        assertEquals(-1f, stack.enchantCharge, 0.0001f); // sentinel preserved
        assertNull(stack.creator);
    }

    @Test
    void fromUnitUnresolvedRecordKeepsUnitRecordId() {
        ItemUnit unit = new ItemUnit("Mystery Widget", null, -2);
        ItemStack stack = ItemModel.fromUnit(unit, ItemStack.Type.Normal, 0f);
        assertEquals("mystery widget", stack.recordId);
        assertEquals(-2, stack.count); // signed count preserved
        assertFalse(stack.hasItemHealth);
        assertEquals(0, stack.maxItemHealth);
        assertEquals(0, stack.itemHealth);
    }

    @Test
    void fromUnitNullsGiveSentinelAndNormal() {
        ItemStack empty = ItemModel.fromUnit(null, ItemStack.Type.Equipped, 10f);
        assertEquals("", empty.recordId);
        assertEquals(0, empty.count);
        assertEquals(ItemStack.Type.Normal, empty.type);

        ItemUnit unit = new ItemUnit("potion", null, 1);
        assertEquals(ItemStack.Type.Normal,
            ItemModel.fromUnit(unit, (ItemStack.Type) null, 0f).type);
    }

    @Test
    void fromUnitLightUsageTime() {
        EsmObject light = new EsmObject();
        light.rec = "LIGH";
        light.id = "torch";
        light.lightUsageTime = 360;
        ItemUnit fresh = new ItemUnit("torch", light, 1);
        assertEquals(360f, ItemModel.fromUnit(fresh, ItemStack.Type.Normal, 0f).remainingUsageTime, 0.0001f);
        ItemUnit burning = new ItemUnit("torch", light, 1);
        burning.setChargeFloat(12.5f);
        burning.setCharge(5);
        assertEquals(12.5f, ItemModel.fromUnit(burning, ItemStack.Type.Normal, 0f).remainingUsageTime, 0.0001f);
    }

    @Test
    void fromUnitStacksSeparateByConditionSoulAndIdentity() {
        EsmObject record = swordRecord();
        record.scriptId = "";
        ItemUnit worn = new ItemUnit("jeweled sword", record, 1);
        worn.setCharge(40);
        ItemUnit pristine = new ItemUnit("jeweled sword", record, 1);
        ItemStack wornStack = ItemModel.fromUnit(worn, ItemStack.Type.Normal, 100f);
        ItemStack pristineStack = ItemModel.fromUnit(pristine, ItemStack.Type.Normal, 100f);
        assertFalse(ItemModel.stacks(wornStack, pristineStack)); // partly used up
        assertNotEquals(ItemModel.stackingKey(wornStack), ItemModel.stackingKey(pristineStack));

        // Two projections of the same entry are the same physical unit.
        ItemStack again = ItemModel.fromUnit(worn, ItemStack.Type.Normal, 100f);
        assertTrue(ItemModel.sameBase(wornStack, again));
        assertTrue(ItemModel.stacksEqual(wornStack, again));

        ItemUnit filled = new ItemUnit("jeweled sword", record, 1);
        filled.setSoul("golden saint");
        assertFalse(ItemModel.stacks(pristineStack,
            ItemModel.fromUnit(filled, ItemStack.Type.Normal, 100f)));
    }

    @Test
    void copyCtorIsIndependent() {
        ItemStack a = stack("sword", 3);
        a.flags = ItemStack.FLAG_ENCHANTED;
        ItemStack copy = new ItemStack(a);
        copy.count = 1;
        copy.flags = 0;
        assertEquals(3, a.count);
        assertEquals(ItemStack.FLAG_ENCHANTED, a.flags);
    }
}

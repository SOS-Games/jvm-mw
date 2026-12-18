package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** ItemUnit sentinels, remainder folding, signed counts, copy, and refnum generation. */
class ItemUnitTest {
    @Test
    void sentinelReads() {
        ItemUnit unit = new ItemUnit("iron_sword", null, 1);
        // Untouched charges carry the -1 sentinel and read as full.
        assertEquals(-1, unit.getCharge());
        assertEquals(-1f, unit.getEnchantmentCharge(), 0.0001f);
        assertEquals(-2, unit.getFactionRank());
        assertEquals(1, unit.getCount(false));
        // Normalized charge (cellref.cpp:146-161): max 0 -> 0; -1 sentinel -> 1; else charge/max.
        assertEquals(0f, unit.getNormalizedEnchantmentCharge(0f), 0.0001f);
        assertEquals(1f, unit.getNormalizedEnchantmentCharge(100f), 0.0001f);
        unit.setEnchantmentCharge(25f);
        // 25 / 100 = 0.25.
        assertEquals(0.25f, unit.getNormalizedEnchantmentCharge(100f), 0.0001f);
        assertTrue(unit.hasChanged());
    }

    @Test
    void remainderApplications() {
        ItemUnit unit = new ItemUnit("iron_sword", null, 1);
        unit.setCharge(5);
        unit.setChargeIntRemainder(-0.25f);
        // -0.25 - 1.0 = -1.25: whole part -1 folds (5 - 1 = 4), fraction -0.25 remains.
        unit.applyChargeRemainderToBeSubtracted(1.0f);
        assertEquals(4, unit.getCharge());
        assertEquals(-0.25f, unit.getChargeIntRemainder(), 0.0001f);

        // -0.25 - 0.5 = -0.75, still above -1: nothing folds.
        unit.applyChargeRemainderToBeSubtracted(0.5f);
        assertEquals(4, unit.getCharge());
        assertEquals(-0.75f, unit.getChargeIntRemainder(), 0.0001f);

        // The argument is absorbed by absolute value: -0.75 - 0.25 = -1.0 folds to 4 - 1 = 3, remainder -0.0.
        unit.applyChargeRemainderToBeSubtracted(-0.25f);
        assertEquals(3, unit.getCharge());
        assertEquals(0f, unit.getChargeIntRemainder(), 0.0001f);
    }

    @Test
    void remainderClampsAtZero() {
        ItemUnit unit = new ItemUnit("iron_sword", null, 1);
        unit.setCharge(1);
        unit.setChargeIntRemainder(-0.5f);
        // -0.5 - 2.5 = -3.0: whole part -3 folds (1 - 3 = -2), then the charge clamps to 0.
        unit.applyChargeRemainderToBeSubtracted(2.5f);
        assertEquals(0, unit.getCharge());
        assertEquals(0f, unit.getChargeIntRemainder(), 0.0001f);
    }

    @Test
    void signedCounts() {
        ItemUnit unit = new ItemUnit("gold_001", null, -3);
        // getCount() is absolute by default; the signed form keeps the restock sign.
        assertEquals(3, unit.getCount());
        assertEquals(-3, unit.getCount(false));
        assertEquals(3, unit.getAbsCount());
        assertFalse(unit.isDeleted());
        unit.setCount(0);
        assertTrue(unit.isDeleted());
        assertTrue(unit.hasChanged());
        // Setting the current value again changes nothing (already 0).
        ItemUnit fresh = new ItemUnit("gold_001", null, 2);
        fresh.setCount(2);
        assertFalse(fresh.hasChanged());
    }

    @Test
    void copyIsIndependent() {
        ItemUnit unit = new ItemUnit(7L, "iron_sword", null, 3);
        unit.setCharge(41);
        unit.setSoul("scamp");
        unit.setRefNum(new ItemRefNum(4, 1));
        ItemUnit copy = unit.copy();
        assertNotSame(unit, copy);
        // A copy takes a fresh (unassigned) unitId and an unset refnum.
        assertEquals(0L, copy.unitId);
        assertFalse(copy.getRefNum().isSet());
        assertEquals(41, copy.getCharge());
        assertEquals("scamp", copy.getSoul());

        copy.setCharge(9);
        copy.setSoul("");
        copy.setCount(1);
        // Mutating the copy leaves the source untouched.
        assertEquals(41, unit.getCharge());
        assertEquals("scamp", unit.getSoul());
        assertEquals(3, unit.getCount(false));
        assertEquals(new ItemRefNum(4, 1), unit.getRefNum());
    }

    @Test
    void changedFlagFollowsCellRefSetters() {
        ItemUnit unit = new ItemUnit("iron_sword", null, 1);
        // setEnchantmentCharge with the current value flags nothing.
        unit.setEnchantmentCharge(-1f);
        assertFalse(unit.hasChanged());
        unit.setEnchantmentCharge(10f);
        assertTrue(unit.hasChanged());
    }

    @Test
    void ownerSetterKeepsChangedFlagLiteral() {
        // cellref.cpp:264-275 sets no mChanged in setOwner (unlike setSoul).
        ItemUnit unit = new ItemUnit("iron_sword", null, 1);
        unit.setOwner("npc1");
        assertEquals("npc1", unit.getOwner());
        assertFalse(unit.hasChanged());
        unit.setSoul("scamp");
        assertTrue(unit.hasChanged());
    }

    @Test
    void globalVariableReset() {
        ItemUnit unit = new ItemUnit("bed", null, 1);
        unit.resetGlobalVariable();
        assertFalse(unit.hasChanged());
        unit.globalVariable = "rentvar";
        unit.resetGlobalVariable();
        assertEquals("", unit.getGlobalVariable());
        assertTrue(unit.hasChanged());
    }

    @Test
    void generatedRefNums() {
        ItemRefNum.Generator generator = new ItemRefNum.Generator();
        ItemUnit first = new ItemUnit("a", null, 1);
        ItemUnit second = new ItemUnit("b", null, 1);
        // Fresh counter (index 0, content file -1): assignments count 1, 2, ...
        assertEquals(new ItemRefNum(1, -1), first.getOrAssignRefNum(generator));
        assertEquals(new ItemRefNum(2, -1), second.getOrAssignRefNum(generator));
        // A set refnum returns as-is and does not advance the counter.
        ItemUnit preset = new ItemUnit("c", null, 1);
        preset.setRefNum(new ItemRefNum(3, 0));
        assertEquals(new ItemRefNum(3, 0), preset.getOrAssignRefNum(generator));
        ItemUnit third = new ItemUnit("d", null, 1);
        assertEquals(new ItemRefNum(3, -1), third.getOrAssignRefNum(generator));
        assertFalse(first.getRefNum().hasContentFile());
        assertTrue(preset.getRefNum().hasContentFile());
    }

    @Test
    void generatedRefNumOverflow() {
        // Index at unsigned max increments to 0, so the content file drops by one: (0, -2).
        ItemRefNum.Generator generator = new ItemRefNum.Generator(new ItemRefNum(-1, -1));
        ItemUnit unit = new ItemUnit("a", null, 1);
        assertEquals(new ItemRefNum(0, -2), unit.getOrAssignRefNum(generator));
    }
}

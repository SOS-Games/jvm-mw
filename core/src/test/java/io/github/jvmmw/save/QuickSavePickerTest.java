package io.github.jvmmw.save;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * QuickSavePicker hand-computed cases from
 * {@code quicksavemanager.cpp:11-38} @ f4bec41.
 */
class QuickSavePickerTest {
    private record Fake(String description, long timestampMillis) implements QuickSavePicker.SlotRef {
    }

    // Below cap creates new: max=2, visited(matching)=1.
    // shouldCreateNewSlot: 1 < 2 true -> getNext null.
    @Test
    void belowCapCreatesNewSlot() {
        QuickSavePicker picker = new QuickSavePicker("Quicksave", 2);
        picker.visitSave(new Fake("Quicksave", 100L));
        assertEquals(1, picker.slotsVisited());
        assertTrue(picker.shouldCreateNewSlot());
        assertNull(picker.getNextQuickSaveSlot());
    }

    // No visits at all: 0 < 1 true -> create new (null).
    @Test
    void noVisitsCreatesNewSlot() {
        QuickSavePicker picker = new QuickSavePicker("Autosave", 1);
        assertTrue(picker.shouldCreateNewSlot());
        assertNull(picker.getNextQuickSaveSlot());
    }

    // At cap recycles oldest: max=1.
    // Visit A(t=200): oldest null -> A. Visit B(t=100): 100 <= 200
    // true -> oldest B. Visited 2; 2 < 1 false -> return B.
    @Test
    void atCapRecyclesOldest() {
        QuickSavePicker picker = new QuickSavePicker("Quicksave", 1);
        Fake a = new Fake("Quicksave", 200L);
        Fake b = new Fake("Quicksave", 100L);
        picker.visitSave(a);
        picker.visitSave(b);
        assertEquals(2, picker.slotsVisited());
        assertSame(b, picker.getNextQuickSaveSlot());
    }

    // Newer later visit does not displace oldest: max=1.
    // Visit A(t=100) -> oldest A. Visit B(t=200): 200 <= 100 false
    // -> oldest stays A. Visited 2 -> return A.
    @Test
    void newerVisitKeepsOldest() {
        QuickSavePicker picker = new QuickSavePicker("Quicksave", 1);
        Fake a = new Fake("Quicksave", 100L);
        picker.visitSave(a);
        picker.visitSave(new Fake("Quicksave", 200L));
        assertSame(a, picker.getNextQuickSaveSlot());
    }

    // Tie goes to the later visit via <=: max=1.
    // Visit A(t=100) -> oldest A. Visit B(t=100): 100 <= 100 true
    // -> oldest B. Return B.
    @Test
    void tieGoesToLaterVisit() {
        QuickSavePicker picker = new QuickSavePicker("Quicksave", 1);
        Fake a = new Fake("Quicksave", 100L);
        Fake b = new Fake("Quicksave", 100L);
        picker.visitSave(a);
        picker.visitSave(b);
        assertSame(b, picker.getNextQuickSaveSlot());
    }

    // Non-matching descriptions ignored entirely (exact == at
    // quicksavemanager.cpp:13): X(t=1, "Other") never counts even
    // though oldest; A(t=100, "Quicksave") alone visited.
    // max=1: visited 1; 1 < 1 false -> return A.
    @Test
    void nonMatchingDescriptionsIgnored() {
        QuickSavePicker picker = new QuickSavePicker("Quicksave", 1);
        picker.visitSave(new Fake("Other", 1L));
        Fake a = new Fake("Quicksave", 100L);
        picker.visitSave(a);
        assertEquals(1, picker.slotsVisited());
        assertSame(a, picker.getNextQuickSaveSlot());
        // Case differs -> no match (std::string == is exact).
        QuickSavePicker cased = new QuickSavePicker("Quicksave", 1);
        cased.visitSave(new Fake("quicksave", 1L));
        assertEquals(0, cased.slotsVisited());
        assertNull(cased.getNextQuickSaveSlot());
    }

    // Cap 3 with 3 matching recycles oldest of the three:
    // visits t=300, t=100, t=200. Oldest race: 300 -> 100 (100<=300)
    // -> 200 (200<=100 false) stays t=100. Visited 3; 3<3 false.
    @Test
    void capThreeRecyclesOldestOfThree() {
        QuickSavePicker picker = new QuickSavePicker("Autosave", 3);
        Fake t300 = new Fake("Autosave", 300L);
        Fake t100 = new Fake("Autosave", 100L);
        picker.visitSave(t300);
        picker.visitSave(t100);
        picker.visitSave(new Fake("Autosave", 200L));
        assertEquals(3, picker.slotsVisited());
        assertSame(t100, picker.getNextQuickSaveSlot());
    }

    // Upstream maxSaves is unsigned; negative Java input rejected.
    // Zero cap: 0 < 0 false even with no visits -> oldest (null)
    // returned, i.e. null either way; shouldCreateNewSlot is false.
    @Test
    void negativeMaxRejectedZeroCapNeverCreates() {
        assertThrows(IllegalArgumentException.class, () -> new QuickSavePicker("X", -1));
        QuickSavePicker zero = new QuickSavePicker("X", 0);
        assertEquals(false, zero.shouldCreateNewSlot());
        assertNull(zero.getNextQuickSaveSlot());
    }
}

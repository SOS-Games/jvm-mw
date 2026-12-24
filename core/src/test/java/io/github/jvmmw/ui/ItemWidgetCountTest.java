package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.CountDialog;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Count badge strings: getCountString thresholds for both font-size
 * branches (itemwidget.cpp:20-50 @ f4bec41), plus the canonical
 * CountDialog clamp (countdialog.cpp:62, plan Section 2.1).
 */
class ItemWidgetCountTest {
    @Test
    void singlePrintsNothingInBothBranches() {
        assertEquals("", ItemWidget.countString(1, false));
        assertEquals("", ItemWidget.countString(1, true));
    }

    @Test
    void smallTextPlainBelowTenThousand() {
        assertEquals("2", ItemWidget.countString(2, false));
        assertEquals("999", ItemWidget.countString(999, false));
        assertEquals("9999", ItemWidget.countString(9999, false));
    }

    @Test
    void smallTextKicksToKAbbreviation() {
        assertEquals("10k", ItemWidget.countString(10000, false));
        assertEquals("999k", ItemWidget.countString(999999, false));
    }

    @Test
    void smallTextMillionsAndBillions() {
        assertEquals("1m", ItemWidget.countString(1000000, false));
        assertEquals("999m", ItemWidget.countString(999999999, false));
        assertEquals("1b", ItemWidget.countString(1000000000, false));
        assertEquals("2b", ItemWidget.countString(2147483647, false));
    }

    @Test
    void largeTextPlainBelowThousand() {
        assertEquals("2", ItemWidget.countString(2, true));
        assertEquals("999", ItemWidget.countString(999, true));
    }

    @Test
    void largeTextKicksEarlierAndCapsAt9k() {
        assertEquals("1k", ItemWidget.countString(1000, true));
        assertEquals("99k", ItemWidget.countString(99999, true));
        assertEquals(">9k", ItemWidget.countString(100000, true));
        assertEquals(">9k", ItemWidget.countString(999999, true));
    }

    @Test
    void largeTextMillionsCapAndBillions() {
        assertEquals("1m", ItemWidget.countString(1000000, true));
        assertEquals("99m", ItemWidget.countString(99999999, true));
        assertEquals(">9m", ItemWidget.countString(100000000, true));
        assertEquals(">9m", ItemWidget.countString(999999999, true));
        assertEquals("1b", ItemWidget.countString(1000000000, true));
    }

    @Test
    void clampCountBounds() {
        assertEquals(1, CountDialog.clampCount(0, 10));
        assertEquals(1, CountDialog.clampCount(-5, 10));
        assertEquals(5, CountDialog.clampCount(5, 10));
        assertEquals(10, CountDialog.clampCount(11, 10));
        assertEquals(1, CountDialog.clampCount(7, 0));
    }

    @Test
    void framePathStateMatrix() {
        assertEquals("", ItemWidget.framePath(false, ItemWidget.ItemState.None));
        assertEquals("textures\\menu_icon_magic.dds",
            ItemWidget.framePath(true, ItemWidget.ItemState.None));
        assertEquals("textures\\menu_icon_equip.dds",
            ItemWidget.framePath(false, ItemWidget.ItemState.Equip));
        assertEquals("textures\\menu_icon_magic_barter.dds",
            ItemWidget.framePath(true, ItemWidget.ItemState.Barter));
        assertEquals("textures\\menu_icon.dds",
            ItemWidget.framePath(false, ItemWidget.ItemState.Magic));
    }
}

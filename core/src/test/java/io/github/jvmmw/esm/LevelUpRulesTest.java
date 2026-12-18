package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Level-up coins, preview caps, apply clamps, and the image vote. */
class LevelUpRulesTest {
    // levelupdialog.cpp:221 @ f4bec41: min(3, attributes below 100).
    @Test
    void coinCounts() {
        assertEquals(0, LevelUpRules.coinCount(new int[] {}));
        assertEquals(0, LevelUpRules.coinCount(new int[] {100, 100, 100, 100, 100, 100, 100, 100}));
        assertEquals(1, LevelUpRules.coinCount(new int[] {99, 100, 100, 100, 100, 100, 100, 100}));
        assertEquals(2, LevelUpRules.coinCount(new int[] {50, 60, 100, 100, 100, 100, 100, 100}));
        assertEquals(3, LevelUpRules.coinCount(new int[] {10, 20, 30, 40, 50, 60, 70, 80}));
        assertEquals(0, LevelUpRules.coinCount(null));
    }

    // levelupdialog.cpp:267-282 @ f4bec41 (onAttributeClicked).
    @Test
    void coinToggleAndReplaceOldest() {
        LevelUpRules.Coins coins = new LevelUpRules.Coins(LevelUpRules.coinCount(
            new int[] {10, 20, 30, 40, 50, 60, 70, 80}));
        assertEquals(3, coins.coinCount());
        assertFalse(coins.isComplete());
        coins.toggle(0);
        coins.toggle(1);
        coins.toggle(2);
        assertEquals(List.of(0, 1, 2), coins.spent());
        assertTrue(coins.isComplete());
        // Toggling a spent attribute frees its coin.
        coins.toggle(1);
        assertEquals(List.of(0, 2), coins.spent());
        coins.toggle(3);
        assertEquals(List.of(0, 2, 3), coins.spent());
        // A fourth distinct pick replaces the last entry in place.
        coins.toggle(4);
        assertEquals(List.of(0, 2, 4), coins.spent());
        coins.toggle(0);
        assertEquals(List.of(2, 4), coins.spent());
    }

    // levelupdialog.cpp:199-218 @ f4bec41: base 100 disables; the
    // caption multiplier caps at 100 - base and hides at 1 or less.
    @Test
    void previewCaps() {
        assertTrue(LevelUpRules.isEnabled(99));
        assertFalse(LevelUpRules.isEnabled(100));
        assertEquals(1, LevelUpRules.cappedMultiplier(99, 5));
        assertEquals(5, LevelUpRules.cappedMultiplier(90, 5));
        assertEquals("", LevelUpRules.multiplierCaption(99, 5));
        assertEquals("x5", LevelUpRules.multiplierCaption(90, 5));
        assertEquals("x2", LevelUpRules.multiplierCaption(90, 2));
        assertEquals("", LevelUpRules.multiplierCaption(100, 5));
        // levelupdialog.cpp:114-121: (int) base, + raw multiplier when
        // spent, cap 100. 98 + 5 = 103 -> 100.
        assertEquals(98, LevelUpRules.previewValue(98.7f, 5, false));
        assertEquals(100, LevelUpRules.previewValue(98.7f, 5, true));
        assertEquals(55, LevelUpRules.previewValue(50f, 5, true));
        assertEquals(100, LevelUpRules.previewValue(100f, 5, true));
    }

    // levelupdialog.cpp:251-259 @ f4bec41: gains clamp at 100.
    @Test
    void applyClamps() {
        int[] result = LevelUpRules.appliedBases(new int[] {98, 50, 40}, new int[] {5, 3, 2},
            List.of(0, 1));
        assertArrayEquals(new int[] {100, 53, 40}, result);
        assertNull(LevelUpRules.appliedBases(new int[] {50}, new int[] {5}, List.of(3)));
        assertNull(LevelUpRules.appliedBases(null, new int[] {5}, List.of(0)));
    }

    // levelupdialog.cpp:284-382 @ f4bec41. Fractions truncate:
    // (8,1,1) -> combat 8 > 7 -> warrior, no later switch fires.
    @Test
    void imageVote() {
        assertEquals("acrobat", LevelUpRules.levelupClassImage(0, 0, 0));
        assertEquals("warrior", LevelUpRules.levelupClassImage(8, 1, 1));
        assertEquals("mage", LevelUpRules.levelupClassImage(1, 8, 1));
        assertEquals("thief", LevelUpRules.levelupClassImage(1, 1, 8));
        assertEquals("warrior", LevelUpRules.levelupClassImage(7, 2, 1));
        assertEquals("crusader", LevelUpRules.levelupClassImage(6, 1, 3));
        assertEquals("barbarian", LevelUpRules.levelupClassImage(6, 3, 1));
        assertEquals("scout", LevelUpRules.levelupClassImage(5, 2, 3));
        assertEquals("rogue", LevelUpRules.levelupClassImage(4, 2, 4));
        // Stealth 5 overwrites rogue with pilgrim (magic raw is 1).
        assertEquals("pilgrim", LevelUpRules.levelupClassImage(4, 1, 5));
        // Sequential switches overwrite: rogue first, then stealth 3
        // with magic fraction 3 sets bard (levelupdialog.cpp:373-376).
        assertEquals("bard", LevelUpRules.levelupClassImage(4, 3, 3));
        // Magic switch overwrites the combat switch result.
        assertEquals("witchhunter", LevelUpRules.levelupClassImage(5, 5, 0));
        assertEquals("pilgrim", LevelUpRules.levelupClassImage(0, 5, 5));
        assertEquals("sorcerer", LevelUpRules.levelupClassImage(2, 6, 2));
        assertEquals("battlemage", LevelUpRules.levelupClassImage(1, 6, 3));
        assertEquals("spellsword", LevelUpRules.levelupClassImage(3, 4, 3));
    }

    // levelupdialog.cpp:338, 362, 368 @ f4bec41 compare RAW counts
    // against 3 where neighbouring arms compare fractions.
    @Test
    void imageVoteRawCountQuirks() {
        // (3,12,5)/20: fractions 1/6/2. Magic 6 checks combat raw
        // 3 (not fraction 1) -> healer, not battlemage.
        assertEquals("healer", LevelUpRules.levelupClassImage(3, 12, 5));
        // (37,3,60)/100: fractions 3/0/6. Stealth 6 checks magic raw
        // 3 (fraction is 0) -> assassin, not acrobat.
        assertEquals("assassin", LevelUpRules.levelupClassImage(37, 3, 60));
        // (7,3,10)/20: fractions 3/1/5. Stealth 5 checks magic raw
        // 3 (fraction is 1) -> monk, not pilgrim.
        assertEquals("monk", LevelUpRules.levelupClassImage(7, 3, 10));
    }
}

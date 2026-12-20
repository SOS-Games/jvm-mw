package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Miscellaneous::getValue gold and soul-gem rules (misc.cpp:75-107 @ f4bec41). */
class MiscValueTest {
    @Test
    void goldStackIsOne() {
        // misc.cpp:80-81: gold with count != 1 -> value 1 (base 25 discarded).
        assertEquals(1, MiscValue.getValue(25, true, 5, "", null, false, "gold_025"));
        assertEquals(1, MiscValue.getValue(1, true, 100, "", null, false, "gold_001"));
    }

    @Test
    void goldSingleUnchanged() {
        // misc.cpp:80: count == 1 keeps the base record value.
        assertEquals(25, MiscValue.getValue(25, true, 1, "", null, false, "gold_025"));
    }

    @Test
    void nonGoldCountIgnored() {
        // misc.cpp:80: the count rule is gold-only.
        assertEquals(50, MiscValue.getValue(50, false, 5, "", null, false, "misc_item"));
    }

    @Test
    void filledGemMultiplies() {
        // misc.cpp:102: value *= soul -> 200 * 100 = 20000.
        assertEquals(20000, MiscValue.getValue(200, false, 1, "scrib", 100, false, "misc_soulgem"));
    }

    @Test
    void soulIdButCreatureNotFoundUnchanged() {
        // misc.cpp:85-88: creature search fails -> no soul branch.
        assertEquals(200, MiscValue.getValue(200, false, 1, "scrib", null, false, "misc_soulgem"));
        assertEquals(200, MiscValue.getValue(200, false, 1, "scrib", null, true, "misc_soulgem"));
    }

    @Test
    void emptySoulUnchanged() {
        // misc.cpp:83: empty soul id skips the branch even with a creature soul supplied.
        assertEquals(200, MiscValue.getValue(200, false, 1, "", 100, false, "misc_soulgem"));
        assertEquals(200, MiscValue.getValue(200, false, 1, null, 100, false, "misc_soulgem"));
    }

    @Test
    void rebalanceReplaces() {
        // misc.cpp:93,99: 0.0001 * 100^3 + 2 * 100 = 100 + 200 = 300; base discarded.
        assertEquals(300, MiscValue.getValue(200, false, 1, "scrib", 100, true, "misc_soulgem"));
    }

    @Test
    void rebalanceAzuraAdds() {
        // misc.cpp:93,96-97: Azura adds the unfilled value: 500 + 300 = 800.
        assertEquals(800, MiscValue.getValue(500, false, 1, "scrib", 100, true, "Misc_SoulGem_Azura"));
        // RefId equality is case-insensitive (SoulGemUse.isAzuraStarId).
        assertEquals(800, MiscValue.getValue(500, false, 1, "scrib", 100, true, "misc_soulgem_azura"));
    }

    @Test
    void rebalanceTruncates() {
        // misc.cpp:93,99: 0.0001 * 10^3 + 2 * 10 = 0.1 + 20 = 20.1 -> (int) 20.
        assertEquals(20, MiscValue.getValue(999, false, 1, "rat", 10, true, "misc_soulgem"));
    }

    @Test
    void goldThenSoulBranchOrder() {
        // misc.cpp:80-81 runs before :83-104: gold stack sets 1, then 1 * 100 = 100.
        assertEquals(100, MiscValue.getValue(25, true, 5, "scrib", 100, false, "gold_025"));
    }

    @Test
    void zeroSoulGem() {
        // misc.cpp:102: a soul value of 0 zeroes the product: 200 * 0 = 0.
        assertEquals(0, MiscValue.getValue(200, false, 1, "rat", 0, false, "misc_soulgem"));
    }
}

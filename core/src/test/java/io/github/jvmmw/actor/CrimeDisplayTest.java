package io.github.jvmmw.actor;

import io.github.jvmmw.ui.StatsSheetModel;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Bounty display feeds (statssheet.cpp @ f4bec41): dump token hides
 * at zero; the sheet renders its existing "Bounty n" line.
 */
class CrimeDisplayTest {

    @Test
    void bountyLineRows() {
        assertEquals("", CrimeRules.bountyLine(0));
        assertEquals("bounty=250", CrimeRules.bountyLine(250));
        assertEquals("bounty=-5", CrimeRules.bountyLine(-5));
    }

    @Test
    void sheetRendersBountyLine() {
        StatsSheetModel.Input input = new StatsSheetModel.Input();
        input.bounty = 250;
        assertTrue(StatsSheetModel.build(input).contains("Bounty 250"));
    }
}

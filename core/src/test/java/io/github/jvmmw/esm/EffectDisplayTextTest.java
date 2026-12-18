package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Every MDT branch, singular/plural units, TimesInt formatting, duration suffixes. */
class EffectDisplayTextTest {
    @Test
    void magnitudeBranches() {
        // None is always empty.
        assertEquals("", EffectDisplayText.formatMagnitude(42f, EffectDisplayText.MDT_NONE));
        // TimesInt: space + value/10 with one decimal, int-truncated first (25 -> 2.5, 9 -> 0.9).
        assertEquals(" 2.5", EffectDisplayText.formatMagnitude(25f, EffectDisplayText.MDT_TIMES_INT));
        assertEquals(" 0.9", EffectDisplayText.formatMagnitude(9f, EffectDisplayText.MDT_TIMES_INT));
        // Points/Level/Feet: ": N " with trailing space; Percentage has none.
        assertEquals(": 5 ", EffectDisplayText.formatMagnitude(5f, EffectDisplayText.MDT_POINTS));
        assertEquals(": 1 ", EffectDisplayText.formatMagnitude(1f, EffectDisplayText.MDT_LEVEL));
        assertEquals(": 30 ", EffectDisplayText.formatMagnitude(30f, EffectDisplayText.MDT_FEET));
        assertEquals(": 50", EffectDisplayText.formatMagnitude(50f, EffectDisplayText.MDT_PERCENTAGE));
        // fractional magnitudes truncate toward zero before printing.
        assertEquals(": 5 ", EffectDisplayText.formatMagnitude(5.9f, EffectDisplayText.MDT_POINTS));
    }

    @Test
    void unitKeysAndResolvedText() {
        assertEquals("sLevel", EffectDisplayText.unitKey(EffectDisplayText.MDT_LEVEL, 1));
        assertEquals("sLevels", EffectDisplayText.unitKey(EffectDisplayText.MDT_LEVEL, 2));
        assertEquals("sPoint", EffectDisplayText.unitKey(EffectDisplayText.MDT_POINTS, 1));
        assertEquals("sPoints", EffectDisplayText.unitKey(EffectDisplayText.MDT_POINTS, 2));
        assertEquals("sFeet", EffectDisplayText.unitKey(EffectDisplayText.MDT_FEET, 30));
        assertEquals("sPercent", EffectDisplayText.unitKey(EffectDisplayText.MDT_PERCENTAGE, 50));
        assertEquals("sXTimesINT", EffectDisplayText.unitKey(EffectDisplayText.MDT_TIMES_INT, 25));
        assertNull(EffectDisplayText.unitKey(EffectDisplayText.MDT_NONE, 5));
        Map<String, String> units = Map.of("sPoint", "pt", "sPoints", "pts");
        assertEquals(": 1 pt", EffectDisplayText.magnitudeText(1f, EffectDisplayText.MDT_POINTS, units::get));
        assertEquals(": 5 pts", EffectDisplayText.magnitudeText(5f, EffectDisplayText.MDT_POINTS, units::get));
        assertEquals("", EffectDisplayText.magnitudeText(5f, EffectDisplayText.MDT_NONE, units::get));
    }

    @Test
    void durationSuffixDecomposition() {
        // sub-second reads 0 seconds.
        assertEquals(" for: 0 seconds", EffectDisplayText.durationString(0.5f, " for"));
        // 90s: 1 minute, 30 seconds.
        assertEquals(" for: 1 minutes 30 seconds", EffectDisplayText.durationString(90f, " for"));
        // exactly one hour: minutes and seconds are zero, omitted.
        assertEquals(" for: 1 hours", EffectDisplayText.durationString(3600f, " for"));
        // 3661s: 1 hour 1 minute 1 second (seconds ride along under the two-unit cap).
        assertEquals(" for: 1 hours 1 minutes 1 seconds", EffectDisplayText.durationString(3661f, " for"));
        // 90000s = 1 day + 1 hour; two units reached, smaller units stop.
        assertEquals(" for: 1 days 1 hours", EffectDisplayText.durationString(90000f, " for"));
        // 60s: one minute.
        assertEquals(" for: 1 minutes", EffectDisplayText.durationString(60f, " for"));
    }
}

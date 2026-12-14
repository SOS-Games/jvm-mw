package io.github.jvmmw.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Window fitting bounds for the pixel-matched (unscaled) stage. */
class UiScaleTest {
    @Test
    void windowFitsStage() {
        // Regression: the debug window at its real preferred size.
        float[] fit = UiScale.fitWindow(468, 442, 800, 600);
        assertInside(fit, 800, 600);
        assertEquals(468f, fit[0], 0.001f);
        assertEquals(442f, fit[1], 0.001f);
    }

    @Test
    void oversizedPreferencesClampInside() {
        float[] fit = UiScale.fitWindow(2000, 2000, 800, 600);
        assertInside(fit, 800, 600);
        assertEquals(UiScale.MAX_WINDOW_W, fit[0], 0.001f);
        assertEquals(576f, fit[1], 0.001f);
    }

    @Test
    void tinyStageStillFits() {
        float[] fit = UiScale.fitWindow(468, 442, 320, 240);
        assertInside(fit, 320, 240);
        assertEquals(296f, fit[0], 0.001f);
        assertEquals(216f, fit[1], 0.001f);
    }

    private static void assertInside(float[] fit, float stageW, float stageH) {
        float w = fit[0], h = fit[1], x = fit[2], y = fit[3];
        assertTrue(w >= 0 && h >= 0, "negative size");
        assertTrue(x >= 0 && y >= 0, "negative position x=" + x + " y=" + y);
        assertTrue(x + w <= stageW + 0.001f, "right edge " + (x + w) + " > " + stageW);
        assertTrue(y + h <= stageH + 0.001f, "top edge " + (y + h) + " > " + stageH);
    }
}

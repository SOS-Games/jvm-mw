package io.github.jvmmw.ui;

/**
 * Window fitting for the pixel-matched stage (no UI scaling: elements
 * render at native size at every resolution). Pure math so layout bounds
 * can be unit-tested without a window.
 */
public final class UiScale {
    public static final float MARGIN = 12f;
    public static final float MAX_WINDOW_W = 480f;

    private UiScale() {
    }

    /**
     * Fit a window of preferred size inside the stage with margins.
     * Returns {width, height, x, y} guaranteed inside the stage whenever
     * the stage is at least margin-sized; the window hugs the top-left.
     */
    public static float[] fitWindow(float prefW, float prefH, float stageW, float stageH) {
        float maxW = Math.max(0f, Math.min(MAX_WINDOW_W, stageW - 2f * MARGIN));
        float maxH = Math.max(0f, stageH - 2f * MARGIN);
        float w = Math.min(prefW, maxW);
        float h = Math.min(prefH, maxH);
        float x = Math.min(MARGIN, Math.max(0f, stageW - w));
        float y = Math.min(stageH - h - MARGIN, Math.max(0f, stageH - h));
        return new float[] {w, h, x, y};
    }
}

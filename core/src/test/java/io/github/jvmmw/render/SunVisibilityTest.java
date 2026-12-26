package io.github.jvmmw.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Sun occlusion queries fail open without GL (skyutil.cpp:136-158
 * @ f4bec41 pair of sample counts, plumbed through
 * {@link SunVisibility}): unsupported means ratio 1, no query opens,
 * and nothing throws, so the sunglare behaves unoccluded. The quad
 * corner builder the queries measure is pure and checked directly.
 */
class SunVisibilityTest {

    private static float[] unitCorners() {
        float[] corners = new float[12];
        SunVisibility.quadCorners(0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f, 1f, corners);
        return corners;
    }

    @Test
    void withoutGlEverythingFailsOpen() {
        SunVisibility vis = new SunVisibility();
        assertFalse(vis.supported());
        assertEquals(1f, vis.pollRatio(), 1e-6f);
        assertFalse(vis.beginFrame(unitCorners()));
        assertFalse(vis.beginTotalFrame());
        // End calls with nothing open are silent no-ops.
        vis.endFrameVisible();
        vis.endTotalFrame();
        vis.advanceFrame();
        vis.advanceFrame(1f / 60f);
        vis.advanceFrame(Float.NaN);
        assertEquals(1f, vis.pollRatio(), 1e-6f);
        assertFalse(vis.frameCorners(new float[12]));
    }

    @Test
    void initAndDisposeWithoutGlDoNotThrow() {
        SunVisibility vis = new SunVisibility();
        vis.init();
        assertFalse(vis.supported());
        assertEquals(1f, vis.pollRatio(), 1e-6f);
        vis.dispose();
        vis.dispose();
        assertFalse(vis.supported());
        assertEquals(1f, vis.pollRatio(), 1e-6f);
    }

    @Test
    void malformedCornersOpenNoQuery() {
        SunVisibility vis = new SunVisibility();
        assertFalse(vis.beginFrame(null));
        assertFalse(vis.beginFrame(new float[11]));
        assertFalse(vis.beginFrame(new float[0]));
    }

    @Test
    void quadCornersFollowUploadOrder() {
        float[] corners = unitCorners();
        float[][] expected = {
            {-1f, -1f, 0f},
            {-1f, 1f, 0f},
            {1f, 1f, 0f},
            {1f, -1f, 0f}
        };
        for (int i = 0; i < 4; i++) {
            assertEquals(expected[i][0], corners[i * 3], 1e-6f);
            assertEquals(expected[i][1], corners[i * 3 + 1], 1e-6f);
            assertEquals(expected[i][2], corners[i * 3 + 2], 1e-6f);
        }
        // Centre offsets every corner; right/up axes need not be unit.
        float[] moved = new float[12];
        SunVisibility.quadCorners(10f, 20f, 30f, 2f, 0f, 0f, 0f, 0f, 4f, 1f, moved);
        assertEquals(8f, moved[0], 1e-6f);
        assertEquals(20f, moved[1], 1e-6f);
        assertEquals(26f, moved[2], 1e-6f);
        assertTrue(moved[3] == moved[0] && moved[5] == 34f);
    }

    @Test
    void quadCornersTolerateShortBuffer() {
        SunVisibility.quadCorners(0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f, 1f, null);
        SunVisibility.quadCorners(0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f, 1f, new float[3]);
    }
}

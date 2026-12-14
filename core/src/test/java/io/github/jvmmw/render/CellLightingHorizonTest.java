package io.github.jvmmw.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Horizon sight-line test against a synthetic 1024-spaced height grid. No GL. */
class CellLightingHorizonTest {
    /** Grid over tes x 0..32768, y 0..8192. Sample column ix=16 is a ridge. */
    private CellLighting grid(float ridgeHeight) {
        CellLighting lighting = new CellLighting();
        lighting.horizonOriginX = 0f;
        lighting.horizonOriginY = 0f;
        lighting.horizonWidthPts = 33;
        lighting.horizonHeightPts = 9;
        lighting.horizonHeights = new float[33 * 9];
        for (int iy = 0; iy < 9; iy++) {
            lighting.horizonHeights[iy * 33 + 16] = ridgeHeight;
        }
        return lighting;
    }

    @Test
    void ridgeBlocksAFarTargetBehindIt() {
        CellLighting lighting = grid(3000f);
        // GL z is flipped tes y: tesY 4000 -> z -4000. Eye and target at height 500.
        assertTrue(lighting.horizonBlocked(1000f, 500f, -4000f, 30000f, 500f, -4000f, 128f));
        // Hysteresis release margin still blocks while the ridge towers over the line.
        assertTrue(lighting.horizonBlocked(1000f, 500f, -4000f, 30000f, 500f, -4000f, -192f));
    }

    @Test
    void grazingRidgeNeedsTheReleaseMargin() {
        // Ridge 600 vs sight line 500: clear at the block margin, blocked at release.
        CellLighting lighting = grid(600f);
        assertFalse(lighting.horizonBlocked(1000f, 500f, -4000f, 30000f, 500f, -4000f, 128f));
        assertTrue(lighting.horizonBlocked(1000f, 500f, -4000f, 30000f, 500f, -4000f, -192f));
    }

    @Test
    void nearTargetsNeverBlock() {
        CellLighting lighting = grid(3000f);
        assertFalse(lighting.horizonBlocked(1000f, 500f, -4000f, 12000f, 500f, -4000f, 128f));
    }

    @Test
    void lookingDownAcrossARidgeClears() {
        CellLighting lighting = grid(3000f);
        assertFalse(lighting.horizonBlocked(1000f, 8000f, -4000f, 30000f, 500f, -4000f, 128f));
    }

    @Test
    void lookupInterpolatesAndMissesOutside() {
        CellLighting lighting = grid(3000f);
        // tesX 17000 sits 600/1024 past the ridge column, falling toward zero.
        assertEquals(1195.3f, lighting.horizonAt(17000f, 1000f), 1f);
        assertEquals(0f, lighting.horizonAt(1000f, 1000f), 0.01f);
        assertEquals(Float.NEGATIVE_INFINITY, lighting.horizonAt(-5000f, 1000f));
        assertEquals(Float.NEGATIVE_INFINITY, lighting.horizonAt(1000f, 90000f));
    }

    @Test
    void noGridNeverBlocks() {
        CellLighting lighting = new CellLighting();
        assertFalse(lighting.horizonBlocked(0f, 0f, 0f, 50000f, 0f, 0f, 128f));
    }
}

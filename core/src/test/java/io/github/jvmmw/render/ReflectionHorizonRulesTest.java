package io.github.jvmmw.render;

import io.github.jvmmw.debug.DebugVars;
import io.github.sosgames.engine.console.Json;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Horizon culling inside the water reflection (fps-improvement
 * lever 5). Synthetic ridge grid as in CellLightingHorizonTest; no
 * GL. The mirrored-box predicate must agree with the real-eye /
 * real-box decision (mirror invariance), and the gate defaults off
 * so the reflection walk is unchanged until enabled.
 */
class ReflectionHorizonRulesTest {
    // Real far box: x 29000..31000, y 0..500, z -5000..-3000.
    private static final float MIN_X = 29000f, MAX_X = 31000f;
    private static final float MIN_Y = 0f, MAX_Y = 500f;
    private static final float MIN_Z = -5000f, MAX_Z = -3000f;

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

    private boolean mirroredBlocked(CellLighting lighting, float eyeX, float eyeY, float eyeZ,
            float waterHeight, float margin) {
        float minY = ReflectionHorizonRules.mirrorY(MAX_Y, waterHeight);
        float maxY = ReflectionHorizonRules.mirrorY(MIN_Y, waterHeight);
        return ReflectionHorizonRules.mirroredBoxBlocked(lighting, eyeX, eyeY, eyeZ,
            MIN_X, minY, MIN_Z, MAX_X, maxY, MAX_Z, waterHeight, margin);
    }

    @Test
    void mirrorYIsAnInvolution() {
        assertEquals(-502f, ReflectionHorizonRules.mirrorY(500f, WaterMesh.HEIGHT), 1e-6f);
        assertEquals(500f,
            ReflectionHorizonRules.mirrorY(ReflectionHorizonRules.mirrorY(500f, -1f), -1f), 1e-6f);
        assertEquals(384f, ReflectionHorizonRules.BLOCK_MARGIN, 1e-6f);
    }

    @Test
    void ridgeHiddenBoxCullsInMirrorExactlyAsInMainView() {
        CellLighting lighting = grid(3000f);
        // Eye and box top at y 500; the 3000 ridge blocks every top point.
        assertTrue(ReflectionHorizonRules.allTopPointsBlocked(lighting, 1000f, 500f, -4000f,
            MIN_X, MIN_Y, MIN_Z, MAX_X, MAX_Y, MAX_Z, ReflectionHorizonRules.BLOCK_MARGIN));
        assertTrue(mirroredBlocked(lighting, 1000f, 500f, -4000f,
            WaterMesh.HEIGHT, ReflectionHorizonRules.BLOCK_MARGIN));
        // Any water plane height gives the same decision.
        assertTrue(mirroredBlocked(lighting, 1000f, 500f, -4000f, 250f,
            ReflectionHorizonRules.BLOCK_MARGIN));
    }

    @Test
    void lookingDownAcrossRidgeStaysVisibleInMirror() {
        CellLighting lighting = grid(3000f);
        // Real eye high over the ridge: sight lines clear it.
        assertFalse(ReflectionHorizonRules.allTopPointsBlocked(lighting, 1000f, 8000f, -4000f,
            MIN_X, MIN_Y, MIN_Z, MAX_X, MAX_Y, MAX_Z, ReflectionHorizonRules.BLOCK_MARGIN));
        assertFalse(mirroredBlocked(lighting, 1000f, 8000f, -4000f,
            WaterMesh.HEIGHT, ReflectionHorizonRules.BLOCK_MARGIN));
        // The naive mirrored test (mirrored eye to mirrored box top
        // against real heights) would wrongly cull here; that is why
        // the predicate un-mirrors instead.
        float mirroredEyeY = ReflectionHorizonRules.mirrorY(8000f, WaterMesh.HEIGHT);
        float mirroredTopY = ReflectionHorizonRules.mirrorY(MIN_Y, WaterMesh.HEIGHT);
        assertTrue(lighting.horizonBlocked(1000f, mirroredEyeY, -4000f,
            MIN_X, mirroredTopY, -4000f, ReflectionHorizonRules.BLOCK_MARGIN));
    }

    @Test
    void grazingRidgeRespectsBlockAndReleaseMargins() {
        CellLighting lighting = grid(600f);
        // Ridge 600 vs sight line 500: clear at the block margin,
        // blocked at the release margin, in the mirrored form too.
        assertFalse(mirroredBlocked(lighting, 1000f, 500f, -4000f,
            WaterMesh.HEIGHT, ReflectionHorizonRules.BLOCK_MARGIN));
        assertTrue(mirroredBlocked(lighting, 1000f, 500f, -4000f,
            WaterMesh.HEIGHT, -384f));
    }

    @Test
    void nearBoxAndMissingGridNeverBlockInMirror() {
        CellLighting lighting = grid(3000f);
        // Near target (under 12288 along the ray) never blocks.
        float nearMinY = ReflectionHorizonRules.mirrorY(MAX_Y, WaterMesh.HEIGHT);
        float nearMaxY = ReflectionHorizonRules.mirrorY(MIN_Y, WaterMesh.HEIGHT);
        assertFalse(ReflectionHorizonRules.mirroredBoxBlocked(lighting, 1000f, 500f, -4000f,
            11000f, nearMinY, MIN_Z, 12000f, nearMaxY, MAX_Z,
            WaterMesh.HEIGHT, ReflectionHorizonRules.BLOCK_MARGIN));
        // No grid: fail open.
        assertFalse(mirroredBlocked(new CellLighting(), 1000f, 500f, -4000f,
            WaterMesh.HEIGHT, ReflectionHorizonRules.BLOCK_MARGIN));
        assertFalse(ReflectionHorizonRules.mirroredBoxBlocked(null, 1000f, 500f, -4000f,
            MIN_X, MIN_Y, MIN_Z, MAX_X, MAX_Y, MAX_Z,
            WaterMesh.HEIGHT, ReflectionHorizonRules.BLOCK_MARGIN));
    }

    @Test
    void gateDefaultsOffListsAndRoundTrips() {
        assertFalse(DebugVars.reflectionHorizon);
        Json.Obj root = (Json.Obj) Json.parse(
            io.github.jvmmw.debug.EngineConsole.run("debug.vars"));
        assertTrue(root.bool("ok"), root.toString());
        StringBuilder names = new StringBuilder();
        Json.Arr vars = root.obj("data").arr("vars");
        for (int i = 0; i < vars.size(); i++) {
            names.append(((Json.Obj) vars.get(i)).str("name")).append('\n');
        }
        assertTrue(names.toString().contains("reflectionHorizon"));

        StringBuilder dump = new StringBuilder();
        DebugVars.appendDump(dump);
        assertTrue(dump.toString().contains(" reflectionHorizon=0"), dump.toString());

        io.github.sosgames.engine.core.DebugVars shared =
            io.github.sosgames.engine.core.DebugVars.shared();
        boolean before = DebugVars.reflectionHorizon;
        try {
            shared.set("reflectionHorizon", "1");
            assertTrue(DebugVars.reflectionHorizon);
            shared.set("reflectionHorizon", "junk");
            assertFalse(DebugVars.reflectionHorizon);
        } finally {
            shared.set("reflectionHorizon", before ? "1" : "0");
        }
        assertEquals(before, DebugVars.reflectionHorizon);
    }
}

package io.github.jvmmw.render;

import io.github.sosgames.engine.threed.DirectionalShadowMap;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Redraw skip decisions (Slice F): the water mirror runs only with a
 * visible surface in the frustum above water, and a shadow caster is
 * kept unless its draw provably writes no depth. The light-space box
 * test is pinned against the engine shadow-map test it mirrors, over
 * hand cases and seeded boxes under several sun directions.
 */
class RedrawCullTest {

    @Test
    void reflectionRunsOnlyWithVisibleWaterInFrustumAboveSurface() {
        // Water visible on screen: reflect.
        assertTrue(RedrawCull.shouldRenderReflection(true, true, false, true));
        // No water in the scene, or the plane misses the frustum: skip.
        assertFalse(RedrawCull.shouldRenderReflection(false, true, false, true));
        assertFalse(RedrawCull.shouldRenderReflection(true, false, false, true));
        // Underwater the shader samples refraction, not the mirror.
        assertFalse(RedrawCull.shouldRenderReflection(true, true, true, true));
        // Surface known hidden on screen: the mirror texture is never sampled.
        assertFalse(RedrawCull.shouldRenderReflection(true, true, false, false));
        // Empty inputs are safe and skip rather than throw.
        assertFalse(RedrawCull.shouldRenderReflection(false, false, false, false));
        assertFalse(RedrawCull.shouldRenderReflection(false, false, true, false));
    }

    @Test
    void casterKeptUnlessProvablyDepthless() {
        // Valid box inside the shadow volume, with triangles: cast.
        assertTrue(RedrawCull.casterKept(true, true, 36));
        // Valid box outside the shadow volume: clipped whole, culled.
        assertFalse(RedrawCull.casterKept(true, false, 36));
        // No usable box keeps the old always-draw path when triangles exist.
        assertTrue(RedrawCull.casterKept(false, false, 36));
        assertTrue(RedrawCull.casterKept(false, true, 36));
        // No indices submits no triangles, whatever the box says.
        assertFalse(RedrawCull.casterKept(true, true, 0));
        assertFalse(RedrawCull.casterKept(false, false, 0));
        assertFalse(RedrawCull.casterKept(true, true, -3));
        // Empty inputs are safe.
        assertFalse(RedrawCull.casterKept(false, false, 0));
    }

    /** Identity view shifted so light depth is z-500; half 10, near 100, far 1000. */
    private static float[] shiftedView() {
        float[] view = new float[16];
        view[0] = 1f;
        view[5] = 1f;
        view[10] = 1f;
        view[15] = 1f;
        view[14] = -500f;
        return view;
    }

    @Test
    void worldBoxInShadowViewHandCases() {
        float[] view = shiftedView();
        // Box straddling the origin: light x/y in [-5,5], depth [-505,-495]. Inside.
        assertTrue(RedrawCull.worldBoxInShadowView(view, -5, -5, -5, 5, 5, 5, 10f, 100f, 1000f));
        // Box past the right edge (loX 20 > half 10): outside.
        assertFalse(RedrawCull.worldBoxInShadowView(view, 20, -5, -5, 30, 5, 5, 10f, 100f, 1000f));
        // Box below the bottom edge (hiY -20 < -half): outside.
        assertFalse(RedrawCull.worldBoxInShadowView(view, -5, -30, -5, 5, -20, 5, 10f, 100f, 1000f));
        // Box on the near side of the light eye: depth [500,600], loZ 500 > -near. Outside.
        assertFalse(RedrawCull.worldBoxInShadowView(view, -5, -5, 1000, 5, 5, 1100, 10f, 100f, 1000f));
        // Box past the far depth: depth [-2500,-2400], hiZ -2400 < -far. Outside.
        assertFalse(RedrawCull.worldBoxInShadowView(view, -5, -5, -2000, 5, 5, -1900, 10f, 100f, 1000f));
        // Depth inside the range keeps the box even far along z.
        assertTrue(RedrawCull.worldBoxInShadowView(view, -5, -5, 200, 5, 5, 300, 10f, 100f, 1000f));
        // A missing or short view fails open (keeps the caster).
        assertTrue(RedrawCull.worldBoxInShadowView(null, 20, -5, -5, 30, 5, 5, 10f, 100f, 1000f));
        assertTrue(RedrawCull.worldBoxInShadowView(new float[15], 20, -5, -5, 30, 5, 5, 10f, 100f, 1000f));
    }

    @Test
    void worldBoxInShadowViewAgreesWithEngineShadowMap() {
        DirectionalShadowMap map = new DirectionalShadowMap(2048, 9000f, 100f, 21000f);
        float[][] suns = {
            {0.3f, 0.8f, -0.5f},
            {0f, 1f, 0f},
            {0f, -1f, 0f},
            {1f, 0.2f, 0.1f},
            {-0.7f, -0.2f, 0.4f},
        };
        Random rnd = new Random(12345L);
        int checked = 0;
        for (float[] sun : suns) {
            map.compute(sun[0], sun[1], sun[2], 1234f, 567f, -89f, 2500f);
            float[] view = map.viewMatrix();
            for (int i = 0; i < 500; i++) {
                float cx = 1234f + (rnd.nextFloat() - 0.5f) * 9000f;
                float cy = 567f + (rnd.nextFloat() - 0.5f) * 9000f;
                float cz = -89f + (rnd.nextFloat() - 0.5f) * 9000f;
                float hx = rnd.nextFloat() * 3000f;
                float hy = rnd.nextFloat() * 3000f;
                float hz = rnd.nextFloat() * 3000f;
                float minX = cx - hx;
                float maxX = cx + hx;
                // Every tenth box is inverted on x; both tests read the same
                // eight corners, so they must still agree.
                if (i % 10 == 0) {
                    float swap = minX;
                    minX = maxX;
                    maxX = swap;
                }
                boolean expected = map.intersectsBox(minX, cy - hy, cz - hz, maxX, cy + hy, cz + hz);
                boolean actual = RedrawCull.worldBoxInShadowView(view,
                    minX, cy - hy, cz - hz, maxX, cy + hy, cz + hz,
                    map.halfSize(), map.near(), map.far());
                assertEquals(expected, actual,
                    "sun=" + java.util.Arrays.toString(sun) + " box#" + i);
                checked++;
            }
        }
        assertEquals(2500, checked);
    }
}

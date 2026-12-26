package io.github.jvmmw.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Reflection-collection gate rows (GrassReflectionRules). Mesh shapes
 * mirror the builders: instanced carriers and merged groundcover are
 * both farChunk + groundcover + opaque pass 0 (CellSceneBuilder
 * tryInstancedGroundcover / emitFarGroup); terrain is pass 1.
 */
class GrassReflectionRulesTest {

    @Test
    void detailClampAndTiers() {
        assertEquals(2, GrassReflectionRules.DEFAULT_REFLECTION_DETAIL);
        assertEquals(5, GrassReflectionRules.GROUNDCOVER_REFLECTION_DETAIL);
        assertEquals(5, GrassReflectionRules.MAX_REFLECTION_DETAIL);
        assertEquals(0, GrassReflectionRules.clampReflectionDetail(-3));
        assertEquals(0, GrassReflectionRules.clampReflectionDetail(0));
        assertEquals(2, GrassReflectionRules.clampReflectionDetail(2));
        assertEquals(5, GrassReflectionRules.clampReflectionDetail(5));
        assertEquals(5, GrassReflectionRules.clampReflectionDetail(9));
    }

    @Test
    void groundcoverCarrierSkipsBelowDetail5CollectsAt5() {
        // Instanced carrier and merged groundcover share these flags.
        for (int detail : new int[] {0, 1, 2, 3, 4}) {
            assertTrue(GrassReflectionRules.shouldSkipInReflection(true, true, 0, detail),
                "detail " + detail);
        }
        assertFalse(GrassReflectionRules.shouldSkipInReflection(true, true, 0, 5));
        assertFalse(GrassReflectionRules.shouldSkipInReflection(true, true, 0, 9));
        // Non-far groundcover is masked the same upstream (node mask).
        assertTrue(GrassReflectionRules.shouldSkipInReflection(false, true, 0, 2));
        assertFalse(GrassReflectionRules.shouldSkipInReflection(false, true, 0, 5));
    }

    @Test
    void staticFarChunkSkipsAtEveryDetail() {
        for (int detail : new int[] {0, 2, 5, 9}) {
            assertTrue(GrassReflectionRules.shouldSkipInReflection(true, false, 0, detail),
                "detail " + detail);
        }
    }

    @Test
    void alphaBucketSkipsEvenForGroundcoverAtMaxDetail() {
        // Pass gate first: an alpha-blended groundcover-shaped mesh
        // never collects, at any detail.
        assertTrue(GrassReflectionRules.shouldSkipInReflection(true, true, 2, 5));
        assertTrue(GrassReflectionRules.shouldSkipInReflection(false, false, 2, 5));
        assertTrue(GrassReflectionRules.shouldSkipInReflection(false, false, 2, 0));
    }

    @Test
    void terrainAndPlainOpaqueAlwaysCollect() {
        assertFalse(GrassReflectionRules.shouldSkipInReflection(false, false, 1, 0));
        assertFalse(GrassReflectionRules.shouldSkipInReflection(false, false, 1, 2));
        assertFalse(GrassReflectionRules.shouldSkipInReflection(false, false, 0, 0));
        assertFalse(GrassReflectionRules.shouldSkipInReflection(false, false, 0, 5));
    }

    @Test
    void defaultDetailReproducesTodaysCollectWalk() {
        // At the upstream default (2) the predicate must match the
        // current ForwardRenderer gates: skip alpha (2) and every
        // far chunk, collect everything else.
        int detail = GrassReflectionRules.DEFAULT_REFLECTION_DETAIL;
        assertTrue(GrassReflectionRules.shouldSkipInReflection(true, true, 0, detail));
        assertTrue(GrassReflectionRules.shouldSkipInReflection(true, false, 0, detail));
        assertTrue(GrassReflectionRules.shouldSkipInReflection(false, false, 2, detail));
        assertFalse(GrassReflectionRules.shouldSkipInReflection(false, false, 1, detail));
        assertFalse(GrassReflectionRules.shouldSkipInReflection(false, false, 0, detail));
    }
}

package io.github.jvmmw.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Geometry-name matching for skinned body parts: combined skins name geoms by bone, single parts by file. */
class NifSceneBuilderFilterTest {
    @Test
    void boneNamedGeometriesMatch() {
        assertTrue(NifSceneBuilder.filterMatches("Tri Chest", "Chest"));
        assertTrue(NifSceneBuilder.filterMatches("Tri Left Hand 0", "Left Hand"));
        assertTrue(NifSceneBuilder.filterMatches("Right Upper Leg", "Right Upper Leg"));
        assertTrue(NifSceneBuilder.filterMatches("chest", "Chest"));
    }

    @Test
    void fileNamedGeometriesDoNotMatch() {
        assertFalse(NifSceneBuilder.filterMatches("B_N_Imperial_M_Neck", "Neck"));
        assertFalse(NifSceneBuilder.filterMatches("Tri B_N_Imperial_M_Head_01", "Head"));
        assertFalse(NifSceneBuilder.filterMatches("B_N_Imperial_M_Upper Leg", "Right Upper Leg"));
    }
}

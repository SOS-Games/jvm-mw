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
    void abbreviatedBoneNamesMatchPartFilters() {
        // Mod meshes name geoms by abbreviated bone; the fallback
        // matches skin bone names against the part filter.
        assertTrue(NifSceneBuilder.boneNameMatchesFilter("Bip01 R UpperArm", "Right Upper Arm"));
        assertTrue(NifSceneBuilder.boneNameMatchesFilter("Bip01 L Forearm", "Left Forearm"));
        assertTrue(NifSceneBuilder.boneNameMatchesFilter("Bip01 R Thigh", "Right Upper Leg"));
        assertTrue(NifSceneBuilder.boneNameMatchesFilter("Bip01 Neck", "Neck"));
        assertTrue(NifSceneBuilder.boneNameMatchesFilter("Bip01 L Hand", "Left Hand"));
        assertFalse(NifSceneBuilder.boneNameMatchesFilter("Bip01 R UpperArm", "Left Upper Arm"));
        assertFalse(NifSceneBuilder.boneNameMatchesFilter("Bip01 L Hand", "Left Forearm"));
        assertFalse(NifSceneBuilder.boneNameMatchesFilter(null, "Neck"));
    }

    @Test
    void fileNamedGeometriesDoNotMatch() {
        assertFalse(NifSceneBuilder.filterMatches("B_N_Imperial_M_Neck", "Neck"));
        assertFalse(NifSceneBuilder.filterMatches("Tri B_N_Imperial_M_Head_01", "Head"));
        assertFalse(NifSceneBuilder.filterMatches("B_N_Imperial_M_Upper Leg", "Right Upper Leg"));
    }
}

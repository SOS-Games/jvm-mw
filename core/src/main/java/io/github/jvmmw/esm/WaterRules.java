/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.esm;

/**
 * Water medium queries. OpenMW worldimp.cpp:2095-2134 @ f4bec41
 * (isUnderwater, isSwimming, isWading, isSubmerged): a body point at
 * feet plus a ratio of twice the rendering half extents z sits below
 * the cell water level. All coordinates are TES (z up); the
 * Java-side GL y-up eye feeds only rendering and fog.
 */
public final class WaterRules {

    /** GMST fSwimHeightScale (Morrowind.esm). */
    public static final float SWIM_HEIGHT_SCALE = 0.9f;

    /** Wading test ratio (worldimp.cpp:2107 @ f4bec41, hardcoded 0.25). */
    public static final float WADING_RATIO = 0.25f;

    private WaterRules() {
    }

    /** OpenMW worldimp.cpp:2124-2134 @ f4bec41: no water, no submersion. */
    public static boolean isUnderwater(float waterLevel, boolean hasWater, float z) {
        return hasWater && z < waterLevel;
    }

    /** OpenMW worldimp.cpp:2111-2122 @ f4bec41: the ratio point against the cell level. */
    public static boolean isUnderwaterAt(float feetZ, float halfZ, float heightRatio,
                                         float waterLevel, boolean hasWater) {
        return isUnderwater(waterLevel, hasWater, feetZ + heightRatio * 2f * halfZ);
    }

    /** OpenMW worldimp.cpp:2100-2103 @ f4bec41: ratio fSwimHeightScale. */
    public static boolean isSwimming(float feetZ, float halfZ, float waterLevel, boolean hasWater) {
        return isUnderwaterAt(feetZ, halfZ, SWIM_HEIGHT_SCALE, waterLevel, hasWater);
    }

    /** OpenMW worldimp.cpp:2105-2109 @ f4bec41: ratio 0.25 (knee deep). */
    public static boolean isWading(float feetZ, float halfZ, float waterLevel, boolean hasWater) {
        return isUnderwaterAt(feetZ, halfZ, WADING_RATIO, waterLevel, hasWater);
    }

    /**
     * Shore-exit boost condition (batch next24 slice 3). DIFFERS:
     * upstream has no boost (generic stepper only,
     * mwphysics/stepper.cpp:31-184 @ f4bec41); this reproduces its
     * effect inside the CharacterMotor ledge pre-check band
     * (stepUp + groundOffset + 4) for a surface swimmer only. The
     * upper bound refuses cliff faces above the waterline.
     */
    public static boolean shouldWaterExitBoost(float feetY, float halfZ, float waterLevel,
            boolean hasWater, float destFloorY, float moveX, float moveZ,
            float stepUp, float groundOffset) {
        return hasWater && Float.isFinite(destFloorY)
            && isSwimming(feetY, halfZ, waterLevel, hasWater)
            && (moveX != 0f || moveZ != 0f)
            && destFloorY > feetY + stepUp + groundOffset + 4f
            && destFloorY <= waterLevel + stepUp;
    }

    /** OpenMW worldimp.cpp:2095-2098 @ f4bec41: ratio 1/fSwimHeightScale (the head). */
    public static boolean isSubmerged(float feetZ, float halfZ, float waterLevel, boolean hasWater) {
        return isUnderwaterAt(feetZ, halfZ, 1.0f / SWIM_HEIGHT_SCALE, waterLevel, hasWater);
    }
}

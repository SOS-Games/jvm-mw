/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.esm;

/**
 * Swim physics helpers (batch next24 slice 1). OpenMW
 * physicssystem.cpp:889-895 @ f4bec41 (swim level), worldimp.cpp:
 * 2100-2103 via {@link WaterRules#isSwimming} (feet-level test),
 * movementsolver.cpp:157-165,205-214 @ f4bec41 (float-up, surface
 * clamp, pitch vertical). All coordinates are TES (z up).
 */
public final class SwimRules {

    /** Float-up speed for inert bodies below the swim level (movementsolver.cpp:158). */
    public static final float FLOAT_VELOCITY_Z = 25.0f;

    private SwimRules() {
    }

    /** OpenMW physicssystem.cpp:889-895 @ f4bec41: level - 2*halfZ*fSwimHeightScale. */
    public static float swimLevelFeet(float waterLevel, float halfZ) {
        return waterLevel - 2f * halfZ * WaterRules.SWIM_HEIGHT_SCALE;
    }

    /** Feet-level swim test (worldimp.cpp:2100-2103 @ f4bec41). */
    public static boolean isSwimmingFeet(float feetZ, float halfZ, float waterLevel, boolean hasWater) {
        return WaterRules.isSwimming(feetZ, halfZ, waterLevel, hasWater);
    }

    /**
     * OpenMW movementsolver.cpp:208-214 @ f4bec41: a non-flier whose
     * next feet z would pass the swim level is clamped back to it.
     */
    public static float clampNextFeetZ(float curFeetZ, float nextFeetZ, float swimLevelFeet, boolean flying) {
        if (!flying && curFeetZ < swimLevelFeet && nextFeetZ > swimLevelFeet) {
            return swimLevelFeet;
        }
        return nextFeetZ;
    }

    /**
     * OpenMW movementsolver.cpp:157-160 @ f4bec41: inert upward
     * intent below the swim level floats at {@link #FLOAT_VELOCITY_Z}.
     */
    public static float floatVelocityZ(boolean inert, float moveZ, float feetZ, float swimLevelFeet) {
        if (inert && moveZ > 0f && feetZ < swimLevelFeet) {
            return FLOAT_VELOCITY_Z;
        }
        return 0f;
    }

    /** OpenMW movementsolver.cpp:161-165 @ f4bec41: forwardSpeed * sin(pitchRad). */
    public static float pitchVertical(float forwardSpeed, float pitchRad) {
        return forwardSpeed * (float) Math.sin(pitchRad);
    }
}

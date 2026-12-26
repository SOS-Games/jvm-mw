/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.nif;

import java.util.ArrayList;
import java.util.List;

// OpenMW components/nif/controller.hpp:111-162 @ f4bec41, read order
// in components/nif/controller.cpp:180-223 @ f4bec41. NiBSPArrayController
// is an alias for this type upstream (controller.hpp:162), so both
// record names construct this class. At VER_MW every version gate in
// that read (>= 3.3.0.13, >= 3.3.0.15) is satisfied. emitter is a
// record index (an NiAVObject in Morrowind files; there is no separate
// emitter record type at 4.0.0.2), and modifier/collider head the
// modifier and collider chains.
public final class NiParticleSystemController extends NifRecord {
    public static final int EMIT_FLAG_NO_AUTO_ADJUST = 0x1;
    public static final int BSP_ARRAY_AT_NODE = 0x8;
    public static final int BSP_ARRAY_AT_VERTEX = 0x10;

    // NiTimeController base (controller.cpp:19-29 @ f4bec41).
    public int next = -1;
    public int flags;
    public float frequency = 1f;
    public float phase;
    public float timeStart;
    public float timeStop;
    public int target = -1;

    public float speed;
    public float speedVariation;
    public float declination;
    public float declinationVariation;
    public float planarAngle;
    public float planarAngleVariation;
    public final float[] initialNormal = new float[3];
    public final float[] initialColor = new float[4];
    public float initialSize;
    public float emitStartTime;
    public float emitStopTime;
    public boolean resetParticleSystem;
    public float birthRate;
    public float lifetime;
    public float lifetimeVariation;
    public int emitFlags;
    public final float[] emitterDimensions = new float[3];
    public int emitter = -1;
    public int numSpawnGenerations;
    public float percentageSpawned;
    public int spawnMultiplier;
    public float spawnSpeedChaos;
    public float spawnDirChaos;
    public int numParticles;
    public int numValid;
    public final List<ParticleInfo> particles = new ArrayList<>();
    public int emitterModifier = -1;
    public int modifier = -1;
    public int collider = -1;
    public int staticTargetBound;

    public boolean noAutoAdjust() {
        return (emitFlags & EMIT_FLAG_NO_AUTO_ADJUST) != 0;
    }

    public boolean emitAtVertex() {
        return (flags & BSP_ARRAY_AT_VERTEX) != 0;
    }

    /** One stored particle (controller.hpp:98-109, controller.cpp:168-178 @ f4bec41). */
    public static final class ParticleInfo {
        public final float[] velocity = new float[3];
        public final float[] rotationAxis = new float[3];
        public float age;
        public float lifespan;
        public float lastUpdate;
        public int spawnGeneration;
        public int code;
    }
}

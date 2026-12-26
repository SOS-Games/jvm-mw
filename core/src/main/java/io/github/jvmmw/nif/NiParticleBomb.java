/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.nif;

// OpenMW components/nif/particle.hpp:43-80 @ f4bec41 (DecayType at
// :43-48, SymmetryType at :50-55), read in
// components/nif/particle.cpp:54-66 @ f4bec41.
public final class NiParticleBomb extends NiParticleModifier {
    public static final int DECAY_NONE = 0;
    public static final int DECAY_LINEAR = 1;
    public static final int DECAY_EXPONENTIAL = 2;

    public static final int SYMMETRY_SPHERICAL = 0;
    public static final int SYMMETRY_CYLINDRICAL = 1;
    public static final int SYMMETRY_PLANAR = 2;

    public float range;
    public float duration;
    public float strength;
    public float startTime;
    public int decayType;
    public int symmetryType;
    public final float[] position = new float[3];
    public final float[] direction = new float[3];
}

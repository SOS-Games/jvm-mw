/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.nif;

// OpenMW components/nif/particle.hpp:111-118 @ f4bec41, read in
// components/nif/particle.cpp:100-107 @ f4bec41. randomInitialAxis is
// a single byte upstream.
public final class NiParticleRotation extends NiParticleModifier {
    public boolean randomInitialAxis;
    public final float[] initialAxis = new float[3];
    public float rotationSpeed;
}

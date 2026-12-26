/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.nif;

// OpenMW components/nif/particle.hpp:103-109 @ f4bec41, read in
// components/nif/particle.cpp:92-98 @ f4bec41.
public final class NiSphericalCollider extends NiParticleCollider {
    public float radius;
    public final float[] center = new float[3];
}

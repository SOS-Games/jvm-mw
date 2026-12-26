/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.nif;

// OpenMW components/nif/particle.hpp:92-101 @ f4bec41, read in
// components/nif/particle.cpp:80-90 @ f4bec41.
public final class NiPlanarCollider extends NiParticleCollider {
    public final float[] extents = new float[2];
    public final float[] position = new float[3];
    public final float[] xVector = new float[3];
    public final float[] yVector = new float[3];
    public final float[] planeNormal = new float[3];
    public float planeDistance;
}

/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.nif;

// OpenMW components/nif/particle.hpp:432-447 @ f4bec41, read in
// components/nif/particle.cpp:558-574 @ f4bec41. radiusVariation is
// stored only at version >= 10.4.0.1, so at VER_MW it stays 0 and no
// bytes are consumed for it.
public class NiPSysEmitter extends NiPSysModifier {
    public float speed;
    public float speedVariation;
    public float declination;
    public float declinationVariation;
    public float planarAngle;
    public float planarAngleVariation;
    public final float[] initialColor = new float[4];
    public float initialRadius;
    public float radiusVariation;
    public float lifespan;
    public float lifespanVariation;
}

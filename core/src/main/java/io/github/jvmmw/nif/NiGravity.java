/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.nif;

// OpenMW components/nif/particle.hpp:37-66 @ f4bec41 (ForceType at
// :37-41), read in components/nif/particle.cpp:42-52 @ f4bec41. The
// decay float is present at VER_MW (version >= 3.3.0.13).
public final class NiGravity extends NiParticleModifier {
    public static final int FORCE_WIND = 0;
    public static final int FORCE_POINT = 1;

    public float decay;
    public float force;
    public int type;
    public final float[] position = new float[3];
    public final float[] direction = new float[3];
}

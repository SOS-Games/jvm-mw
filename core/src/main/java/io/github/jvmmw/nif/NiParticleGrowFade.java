/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.nif;

// OpenMW components/nif/particle.hpp:21-27 @ f4bec41, read in
// components/nif/particle.cpp:21-26 @ f4bec41.
public final class NiParticleGrowFade extends NiParticleModifier {
    public float growTime;
    public float fadeTime;
}

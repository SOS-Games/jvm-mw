/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.nif;

// OpenMW components/nif/particle.hpp:29-35 @ f4bec41, read in
// components/nif/particle.cpp:28-33 @ f4bec41. data is a record index
// (an NiColorData).
public final class NiParticleColorModifier extends NiParticleModifier {
    public int data = -1;
}

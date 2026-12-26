/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.nif;

// OpenMW components/nif/particle.hpp:12-19 @ f4bec41, read in
// components/nif/particle.cpp:8-13 @ f4bec41. At VER_MW the controller
// link is present (version >= 3.3.0.13).
public class NiParticleModifier extends NifRecord {
    public int next = -1;
    public int controller = -1;
}

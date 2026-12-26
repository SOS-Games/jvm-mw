/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.nif;

// OpenMW components/nif/particle.hpp:141-144 @ f4bec41. No new fields
// over NiParticlesData; its read adds the per-particle rotations
// (components/nif/particle.cpp:159-165 @ f4bec41), retained in the
// inherited rotations array.
public final class NiRotatingParticlesData extends NiParticlesData {
}

/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.nif;

// OpenMW components/nif/node.hpp:194-197 @ f4bec41 (NiParticles :
// NiGeometry, no extra fields). All three record names construct it
// (components/nif/niffile.cpp:312-317 @ f4bec41), so recordName keeps
// the NiParticles / NiRotatingParticles / NiAutoNormalParticles
// variant distinct. The inherited data index points at a
// NiParticlesData record and the ObjectNet controller index at its
// NiParticleSystemController. skipMeshes stays set: nothing is drawn
// until particle playback lands.
public final class NiParticleNode extends NiTriBasedGeom {
}

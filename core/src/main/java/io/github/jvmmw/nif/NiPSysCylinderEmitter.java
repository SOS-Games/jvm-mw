/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.nif;

// OpenMW components/nif/particle.hpp:467-473 @ f4bec41, read in
// components/nif/particle.cpp:600-606 @ f4bec41.
public final class NiPSysCylinderEmitter extends NiPSysVolumeEmitter {
    public float radius;
    public float height;
}

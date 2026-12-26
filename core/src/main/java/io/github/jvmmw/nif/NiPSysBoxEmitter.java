/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.nif;

// OpenMW components/nif/particle.hpp:458-465 @ f4bec41, read in
// components/nif/particle.cpp:591-598 @ f4bec41.
public final class NiPSysBoxEmitter extends NiPSysVolumeEmitter {
    public float width;
    public float height;
    public float depth;
}

/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.nif;

// OpenMW components/nif/particle.hpp:450-456 @ f4bec41, read in
// components/nif/particle.cpp:576-582 @ f4bec41. emitterObject is a
// record index stored only at version >= 10.1.0.0, so at VER_MW it
// stays -1. BSPSysArrayEmitter constructs this class upstream
// (components/nif/niffile.cpp:369 @ f4bec41).
public class NiPSysVolumeEmitter extends NiPSysEmitter {
    public int emitterObject = -1;
}

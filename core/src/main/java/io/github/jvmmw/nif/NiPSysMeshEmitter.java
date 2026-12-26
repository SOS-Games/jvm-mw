/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.nif;

import java.util.ArrayList;
import java.util.List;

// OpenMW components/nif/particle.hpp:475-484 @ f4bec41 (extends
// NiPSysEmitter directly, not the volume emitter), read in
// components/nif/particle.cpp:608-617 @ f4bec41.
public final class NiPSysMeshEmitter extends NiPSysEmitter {
    public final List<Integer> emitterMeshes = new ArrayList<>();
    public int initialVelocityType;
    public int emissionType;
    public final float[] emissionAxis = new float[3];
}

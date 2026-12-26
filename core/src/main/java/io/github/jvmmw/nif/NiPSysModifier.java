/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.nif;

// OpenMW components/nif/particle.hpp:200-226 @ f4bec41, read in
// components/nif/particle.cpp:273-279 @ f4bec41. The sized-string name
// lands in the inherited name field; order is the raw
// NiPSysModifierOrder value (Emitter = 1000 for emitters).
public class NiPSysModifier extends NifRecord {
    public int order;
    public int target = -1;
    public boolean active = true;
}

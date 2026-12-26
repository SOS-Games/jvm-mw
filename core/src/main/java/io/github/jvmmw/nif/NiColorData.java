/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.nif;

/**
 * Maps to {@code Nif::NiColorData} (components/nif/data.hpp:190-195
 * @ f4bec41): a single {@code Vector4KeyMap} (RGBA keys). Referenced
 * by index from NiParticleColorModifier and by the NiColorInterpolator
 * (components/nif/controller.hpp:469 @ f4bec41).
 */
public final class NiColorData extends NifRecord {
    public NifKeyMap keyMap = new NifKeyMap();
}

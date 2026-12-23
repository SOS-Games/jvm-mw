/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.nif;

// OpenMW components/nif/effect.hpp:59-65 @ f4bec41.
public class NiSpotLight extends NiPointLight {
    public float outerSpotAngle;
    public float innerSpotAngle;
    public float exponent;
}

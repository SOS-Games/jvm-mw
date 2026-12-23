/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.nif;

// OpenMW components/nif/effect.hpp:50-57 @ f4bec41.
public class NiPointLight extends NiLight {
    public float constantAttenuation;
    public float linearAttenuation;
    public float quadraticAttenuation;
}

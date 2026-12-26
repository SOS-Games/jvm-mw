/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.nif;

// OpenMW components/nif/particle.hpp:82-89 @ f4bec41, read in
// components/nif/particle.cpp:68-78 @ f4bec41. spawnOnCollision and
// dieOnCollision are stored only at version >= 4.2.0.2, so at VER_MW
// they stay false and no bytes are consumed for them.
public class NiParticleCollider extends NiParticleModifier {
    public float bounceFactor;
    public boolean spawnOnCollision;
    public boolean dieOnCollision;
}

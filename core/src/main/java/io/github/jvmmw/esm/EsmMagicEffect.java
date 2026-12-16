/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.esm;

/**
 * One magic effect kind from a {@code MGEF} record: its index in the
 * fixed 143-effect table, the school that governs it, what one point
 * of magnitude costs (base cost), the effect flags, and the speed of
 * a bolt fired with it. Spells and enchantments name effects by this
 * index; nothing renders icons or particles from the rest of the
 * record in this port.
 */
public final class EsmMagicEffect {
    public int index;
    /** Effect name. Empty when the record carries none and the index is unknown. */
    public String id = "";
    /** MEDT school index: 0 Alteration, 1 Conjuration, 2 Destruction, 3 Illusion, 4 Mysticism, 5 Restoration. */
    public int school;
    public float baseCost;
    public int flags;
    /** Projectile speed multiplier from MEDT. */
    public float speed;
    /** ITEX icon path as stored, for example {@code k\k_fireball.dds}. */
    public String icon = "";
}

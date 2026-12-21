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
 * index. The VFX fields below (particle/casting/hit/area/bolt
 * statics, sounds, glow colour) are parsed since batch-next28; the
 * hit-burst consumer reads the glow colour and hit static name.
 * Cast/area/bolt NIF-instance playback stays deferred (no retained
 * particle rendering yet).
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
    // OpenMW components/esm3/loadmgef.hpp:95-98 @ f4bec41: VFX
    // textures/statics/sounds. Empty when the subrecord is absent.
    /** PTEX particle texture path. */
    public String particle = "";
    /** CVFX casting static record id. */
    public String casting = "";
    /** HVFX hit static record id. */
    public String hit = "";
    /** AVFX area static record id. */
    public String area = "";
    /** BVFX bolt weapon record id. */
    public String bolt = "";
    /** CSND cast sound record id. */
    public String castSound = "";
    /** BSND bolt sound record id. */
    public String boltSound = "";
    /** HSND hit sound record id. */
    public String hitSound = "";
    /** ASND area sound record id. */
    public String areaSound = "";
    // MEDT glow colour (loadmgef.hpp:79, int32 each), stored as the
    // getColor() 0..1 floats (loadmgef.cpp:793-799 @ f4bec41):
    // value/255, NegativeLight (0x800) inverts to (1,1,1,2)-color.
    public float red;
    public float green;
    public float blue;
    // MEDT mUnknown1/mUnknown2 ("Size X"/"Size Cap", loadmgef.hpp:
    // 81-83 @ f4bec41). Parsed for completeness; no consumer exists
    // anywhere upstream (declared/zeroed/printed only), so nothing
    // scales bursts from them.
    public float sizeX;
    public float sizeCap;
}

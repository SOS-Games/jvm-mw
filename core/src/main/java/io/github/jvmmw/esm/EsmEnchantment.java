/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.List;

/**
 * One enchantment from an {@code ENCH} record: id, the stored type,
 * cost, and charge from {@code ENDT}, its flags, and its effect lines
 * in file order. Weapons, armor, clothes, and books name one of these
 * by id in their string {@code ENAM} subrecord.
 */
public final class EsmEnchantment {
    /** ENDT flag bit 0: cost and charge are computed from the effect lines. */
    public static final int AUTOCALC = 0x1;
    /** ENDT type: cast once and the item is consumed. */
    public static final int CAST_ONCE = 0;
    /** ENDT type: the effects land when the item strikes something. */
    public static final int WHEN_STRIKES = 1;
    /** ENDT type: cast on use, spending charge. */
    public static final int WHEN_USED = 2;
    /** ENDT type: effects always on while worn or carried. */
    public static final int CONSTANT_EFFECT = 3;

    public String id = "";
    public int type;
    public int cost;
    public int charge;
    public int flags;
    public final List<EsmEffect> effects = new ArrayList<>();

    public boolean autocalc() {
        return (flags & AUTOCALC) != 0;
    }
}

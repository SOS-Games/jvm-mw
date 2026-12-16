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
    /** ENDT type: the effects land when the item strikes something. */
    public static final int WHEN_STRIKES = 1;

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

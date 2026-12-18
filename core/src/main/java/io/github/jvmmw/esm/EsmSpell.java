/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.List;

/**
 * One spell from a {@code SPEL} record: id, display name, the stored
 * type and magicka cost from {@code SPDT}, its flags, and its effect
 * lines in file order. Type 0 is a normal spell.
 */
public final class EsmSpell {
    /** SPDT flag bit 0: cost is computed from the effect lines, not stored. */
    public static final int AUTOCALC = 0x1;
    /** SPDT flag bit 1: selectable by the player autocalc (loadspel.hpp:36 @ f4bec41). */
    public static final int PCSTART = 0x2;
    /** SPDT flag bit 2: casting always succeeds. */
    public static final int ALWAYS = 0x4;
    /** SPDT spell types (loadspel.hpp:23-31 @ f4bec41). */
    public static final int TYPE_SPELL = 0;
    public static final int TYPE_ABILITY = 1;
    public static final int TYPE_BLIGHT = 2;
    public static final int TYPE_DISEASE = 3;
    public static final int TYPE_CURSE = 4;
    /** SPDT type for a once-per-day power. */
    public static final int TYPE_POWER = 5;

    public String id = "";
    public String name = "";
    public int type;
    /** Stored SPDT cost, used verbatim when autocalc is clear. */
    public int storedCost;
    public int flags;
    public final List<EsmEffect> effects = new ArrayList<>();

    public boolean autocalc() {
        return (flags & AUTOCALC) != 0;
    }

    public boolean pcStart() {
        return (flags & PCSTART) != 0;
    }

    public boolean always() {
        return (flags & ALWAYS) != 0;
    }
}

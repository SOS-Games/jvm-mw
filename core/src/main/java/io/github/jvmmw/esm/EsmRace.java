/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.List;

/**
 * A race: male/female height and weight, beast flag. NPC scale comes from
 * here.
 */
public final class EsmRace {
    public static final int FLAG_BEAST = 0x02;

    public String id = "";
    public float maleHeight = 1f;
    public float femaleHeight = 1f;
    public float maleWeight = 1f;
    public float femaleWeight = 1f;
    public int flags;
    /** Racial power spell ids (lowercase), from NPCS subrecords. */
    public final List<String> powers = new ArrayList<>();

    public boolean beast() {
        return (flags & FLAG_BEAST) != 0;
    }
}

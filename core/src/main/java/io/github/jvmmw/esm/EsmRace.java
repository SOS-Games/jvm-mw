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
    /** Display name from FNAM (loadrace.hpp:65 @ f4bec41). */
    public String displayName = "";
    /** Description from DESC (loadrace.hpp:65 @ f4bec41). */
    public String description = "";
    /** RADT attribute values, male/female interleaved per attribute (loadrace.hpp:46 @ f4bec41). */
    public final int[] attributeValues = new int[16];
    /** RADT skill bonuses as seven [skill index, bonus] pairs (loadrace.hpp:28-43 @ f4bec41). */
    public final int[][] skillBonuses = new int[7][2];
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

    /** Playable race flag (loadrace.hpp:36 @ f4bec41). */
    public boolean playable() {
        return (flags & 0x01) != 0;
    }

    /** RADT attribute base for one attribute index and sex (loadrace.cpp:10-19 @ f4bec41). */
    public int attributeValue(int attributeIndex, boolean male) {
        if (attributeIndex < 0 || attributeIndex >= 8) {
            return 0;
        }
        int index = attributeIndex * 2 + (male ? 0 : 1);
        return attributeValues[index];
    }
}

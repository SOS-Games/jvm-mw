/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.esm;

/**
 * A character class: two favored attributes, a specialization, and five
 * minor/major skill pairs. Autocalc NPC numbers derive from this later.
 */
public final class EsmClass {
    public String id = "";
    /** Display name from FNAM (loadclas @ f4bec41). */
    public String displayName = "";
    /** Description from DESC (loadclas @ f4bec41). */
    public String description = "";
    /** Favored attribute indices from CLDT. */
    public final int[] favoredAttributes = new int[2];
    /** Specialization index from CLDT. */
    public int specialization;
    /** Five [minor, major] skill index pairs from CLDT. */
    public final int[][] skillPairs = new int[5][2];
    /** CLDT playable flag as stored. */
    public int playable;
    /** CLDT services bitfield as stored. */
    public int services;

    public boolean isPlayable() {
        return playable != 0;
    }

    /** Skill index for a pair slot, or -1 when the slot is out of range. */
    public int skillAt(int slot, boolean major) {
        if (slot < 0 || slot >= skillPairs.length) {
            return -1;
        }
        return skillPairs[slot][major ? 1 : 0];
    }
}

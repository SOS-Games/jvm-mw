/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.esm;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * One {@code FACT} record (loadfact.hpp:38-84 @ f4bec41): id,
 * display name, the FADT block (two favored attributes, ten
 * rank-data rows, seven required skill indexes, hidden flag),
 * directed reactions from ANAM/INTV pairs, and up to ten rank
 * names from sequential RNAM subrecords (empty string = no name
 * at that rank).
 */
public final class EsmFaction {

    /** One FADT rank row (loadfact.hpp:22-36 @ f4bec41): five i32 in file order. */
    public static final class RankData {
        public int attribute1;
        public int attribute2;
        public int primarySkill;
        public int favouredSkill;
        public int factReputation;
    }

    public String id = "";
    public String name = "";
    /** FADT mAttribute: the two favored attribute indexes. */
    public final int[] attributes = new int[2];
    /** FADT rank-data rows, 10 entries in file order. */
    public final RankData[] rankData = new RankData[10];
    /** FADT mSkills: required skill indexes, -1 for an empty slot. */
    public final int[] skills = new int[7];
    /** FADT mIsHidden (must be 0 or 1 upstream, loadfact.cpp:46-47 @ f4bec41). */
    public boolean hidden;
    /** Directed reactions by lowercase faction id; duplicates keep the lowest value. */
    public final Map<String, Integer> reactions = new LinkedHashMap<>();
    /** Rank names by rank index; empty string means no name at that rank. */
    public final String[] ranks = new String[10];

    public EsmFaction() {
        for (int i = 0; i < rankData.length; i++) {
            rankData[i] = new RankData();
        }
        Arrays.fill(ranks, "");
        Arrays.fill(skills, -1);
    }

    /** Record a reaction, keeping the lowest on duplicates (loadfact.cpp:99-104 @ f4bec41). */
    public void putReaction(String factionId, int reaction) {
        if (factionId == null) {
            return;
        }
        String key = factionId.toLowerCase(Locale.ROOT);
        Integer existing = reactions.get(key);
        if (existing == null || reaction < existing) {
            reactions.put(key, reaction);
        }
    }
}

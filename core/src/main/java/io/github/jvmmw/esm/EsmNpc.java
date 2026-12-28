/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.List;

/**
 * One NPC from the ESM: race, head, hair, female flag, equipped clothes,
 * the first wander radius, and the full AI package list. The viewer ignores
 * the mesh on this record and builds a dressed skeleton instead. The placed
 * actor walks the front row.
 */
public final class EsmNpc {
    public static final int FLAG_FEMALE = 0x01;
    /** Record-header persistence bit (ESM::FLAG_Persistent, esmcommon.hpp:20 @ f4bec41). */
    public static final int FLAG_PERSISTENT = 0x00000400;

    public String id = "";
    public String name = "";
    public String model = "";
    public String race = "";
    public String classId = "";
    /** Attached script id (SCRI); empty when the record carries none. */
    public String scriptId = "";
    public String factionId = "";
    public String head = "";
    public String hair = "";
    public int flags;
    /** Record-header flags (upstream {@code mRecordFlags}, loadnpc.cpp:37 @ f4bec41). */
    public int recordFlags;
    /** NPDT level, present in both NPDT forms. */
    public int level;
    /** NPDT disposition/reputation/rank bytes. -1 when the record carries none. */
    public int disposition = -1;
    public int reputation = -1;
    public int rank = -1;
    /** AIDT row values. -1 when the record has no AIDT. */
    public int aiHello = -1;
    public int aiFight = -1;
    public int aiFlee = -1;
    public int aiAlarm = -1;
    /** AIDT services bitfield (ESM::NPC::Services). 0 when absent. */
    public int services;
    /** NPDT gold pool. -1 when the record carries none. */
    public int gold = -1;
    /** NPDT attribute bytes in stored order (52-byte form only). Zeroed when autocalculating. */
    public final int[] attributes = new int[8];
    /** NPDT skill bytes in stored order (52-byte form only). Zeroed when autocalculating. */
    public final int[] skills = new int[27];
    /** True for the 12-byte NPDT form; its numbers derive from class, race, and level later. */
    public boolean autocalc;
    /** 52-byte NPDT skill/attribute reads for barter prices. -1 when absent. */
    public int mercantile = -1;
    public int personality = -1;
    public int luck = -1;
    /** NPCO item id (lowercase) → total count carried (worn copies included). */
    public final java.util.Map<String, Integer> inventoryCounts = new java.util.LinkedHashMap<>();
    /** NPDT pools (52-byte form only). Zero when the record autocalculates stats. */
    public int health;
    public int magicka;
    public int fatigue;
    public boolean hasStats;
    /** First AI_W distance, printed as wander=. The placed actor walks the front row instead. */
    public int wanderDistance;
    /** Every AI package in file order. Each placement copies this. */
    public final List<AiPackage> packages = new ArrayList<>();
    public final List<String> inventory = new ArrayList<>();
    /** Known spell ids (lowercase) from NPCS subrecords, in file order. */
    public final List<String> spells = new ArrayList<>();
    /** Travel destinations (DODT/DNAM pairs), in file order. Empty when this actor offers no travel. */
    public final List<TransportDest> transport = new ArrayList<>();

    /** One travel destination: landing position and rotation, plus the destination cell name. */
    public static final class TransportDest {
        public final float[] pos = new float[3];
        public final float[] rot = new float[3];
        public String cellName = "";
    }

    public boolean female() {
        return (flags & FLAG_FEMALE) != 0;
    }

    /** Upstream {@code Npc::isPersistent} (npc.cpp:431-435 @ f4bec41). */
    public boolean persistent() {
        return (recordFlags & FLAG_PERSISTENT) != 0;
    }
}

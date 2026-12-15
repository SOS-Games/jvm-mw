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

    public String id = "";
    public String name = "";
    public String model = "";
    public String race = "";
    public String classId = "";
    public String factionId = "";
    public String head = "";
    public String hair = "";
    public int flags;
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

    public boolean female() {
        return (flags & FLAG_FEMALE) != 0;
    }
}

/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.List;

/**
 * One creature from the ESM: mesh, flags (biped / swim / fly / walk), scale,
 * the first wander radius, and the full AI package list. Placed from its own
 * mesh file, not body parts. The placed actor walks the front row.
 */
public final class EsmCreature {
    public static final int BIPEDAL = 0x01;
    public static final int WEAPON = 0x04;
    public static final int SWIMS = 0x10;
    public static final int FLIES = 0x20;
    public static final int WALKS = 0x40;
    /** Record-header persistence bit (ESM::FLAG_Persistent, esmcommon.hpp:20 @ f4bec41). */
    public static final int FLAG_PERSISTENT = 0x00000400;

    public String id = "";
    public String name = "";
    public String model = "";
    public int flags;
    /** Record-header flags (upstream {@code mRecordFlags}, loadcrea.cpp:21 @ f4bec41). */
    public int recordFlags;
    public float scale = 1f;
    /** NPDT pools. Zero when the record carries none. */
    public int health;
    public int magicka;
    public int fatigue;
    public boolean hasStats;
    /** NPDT level and attributes. Zero-filled on records under 96 bytes (pools only). */
    public int level;
    public final int[] attributes = new int[8];
    /** Generalized combat stat standing in for weapon skills on creatures. */
    public int combat;
    /** Generalized magic stat standing in for magic skills on creatures (NPDT mMagic). */
    public int magic;
    /** NPDT soul value for soul gems. Zero on records under 96 bytes. */
    public int soul;
    /** NPDT stealth stat for awareness rolls. Zero on records under 96 bytes. */
    public int stealth;
    /** NPDT gold pool (loadcrea.cpp:14-15 @ f4bec41). Zero under 96 bytes. */
    public int gold;
    /** AIDT row values. -1 when the record has no AIDT (hello/flee like EsmNpc). */
    public int aiHello = -1;
    public int aiFlee = -1;
    /** True when an AIDT subrecord was present; absent fight reads the loadcrea default. */
    public boolean hasAidData;
    /** AIDT fight and alarm bytes; zero when the record carries none. */
    public int aiFight;
    public int aiAlarm;
    /** AIDT services bitfield (ESM::NPC::Services). 0 when absent. */
    public int services;
    /** NPDT attack damage: min and max pairs for attack types 0, 1, 2. */
    public final int[] attacks = new int[6];
    /** First AI_W distance, printed as wander=. The placed actor walks the front row instead. */
    public int wanderDistance;
    /** Every AI package in file order. Each placement copies this. */
    public final List<AiPackage> packages = new ArrayList<>();
    /** Known spell ids (lowercase) from NPCS subrecords, in file order. */
    public final List<String> spells = new ArrayList<>();
    /** Travel destinations (DODT/DNAM pairs), in file order. Empty when this actor offers no travel. */
    public final List<TransportDest> transport = new ArrayList<>();
    /**
     * Batch-next21 slice 1 (B6): NPCO template inventory counts
     * (lowercase item id -> count), mirroring EsmNpc. Dead-creature
     * corpse contents project from these (creature.cpp:172 @ f4bec41);
     * the NPDT gold pool is barter money, never loot.
     */
    public final java.util.Map<String, Integer> inventoryCounts = new java.util.LinkedHashMap<>();
    /** Batch-next21 slice 1 (B6): SCRI record script id, mirroring EsmNpc. */
    public String scriptId = "";

    /** One travel destination: landing position and rotation, plus the destination cell name. */
    public static final class TransportDest {
        public final float[] pos = new float[3];
        public final float[] rot = new float[3];
        public String cellName = "";
    }

    public boolean bipedal() {
        return (flags & BIPEDAL) != 0;
    }

    /** Upstream {@code Creature::isPersistent} (creature.cpp:615-619 @ f4bec41). */
    public boolean persistent() {
        return (recordFlags & FLAG_PERSISTENT) != 0;
    }

    public boolean weapon() {
        return (flags & WEAPON) != 0;
    }

    public boolean swims() {
        return (flags & SWIMS) != 0;
    }

    public boolean flies() {
        return (flags & FLIES) != 0;
    }

    public boolean walks() {
        return (flags & WALKS) != 0;
    }

    /** OpenMW isPureWaterCreature: swims, and not biped / fly / walk. */
    public boolean pureWater() {
        return swims() && !bipedal() && !flies() && !walks();
    }

    /** OpenMW Creature::canWalk (creature.cpp:705-708 @ f4bec41): Walks or Bipedal bit. */
    public boolean canWalkFlag() {
        return walks() || bipedal();
    }

    /** OpenMW Creature::canSwim (creature.cpp:700-703 @ f4bec41): Swims or Bipedal bit. */
    public boolean canSwimFlag() {
        return swims() || bipedal();
    }

    /** OpenMW isPureFlyingCreature (class.cpp:435-438 @ f4bec41). */
    public boolean pureFlying() {
        return flies() && !bipedal() && !canSwimFlag() && !canWalkFlag();
    }

    /** OpenMW isPureLandCreature (class.cpp:440-443 @ f4bec41). */
    public boolean pureLand() {
        return canWalkFlag() && !bipedal() && !flies() && !canSwimFlag();
    }
}

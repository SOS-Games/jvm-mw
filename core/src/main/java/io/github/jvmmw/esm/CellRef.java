/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.esm;

/**
 * One thing placed in a cell: which object, where, scale, and (for doors)
 * where it teleports.
 */
public final class CellRef {
    public int frmr;
    public String refId = "";
    public float scale = 1f;
    public boolean deleted;
    public boolean teleport;
    public String destCell = "";
    public final float[] pos = new float[3];
    public final float[] rot = new float[3];
    public final float[] destPos = new float[3];
    public final float[] destRot = new float[3];
    /** Per-unit state from ANAM/BNAM/XSOL/CNAM/INDX/XCHG/INTV/NAM9 (cellref.hpp:29-69 @ f4bec41). */
    public int chargeInt = -1;
    public float chargeFloat;
    public float chargeIntRemainder;
    public float enchantmentCharge = -1f;
    public String soul = "";
    public String owner = "";
    public String faction = "";
    public int factionRank = -2;
    public String globalVariable = "";
    /** Attached script id (SCRI); empty when the ref carries none. */
    public String scriptId = "";
    /** Placement lock/key/trap from FLTV/KNAM/TNAM/UNAM (cellref.cpp:80-132 @ f4bec41). */
    public int lockLevel;
    public boolean locked;
    public String key = "";
    public String trap = "";
    public int referenceBlocked = -1;
    public int count = 1;

    public String takeKey() {
        return frmr + ":" + refId + ":" + pos[0] + ":" + pos[1] + ":" + pos[2];
    }
}

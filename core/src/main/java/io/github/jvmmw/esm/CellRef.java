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
    /** RefData enabled flag (refdata.hpp:59 @ f4bec41); true on fresh cell load (refdata.cpp:81). */
    public boolean enabled = true;
    public boolean teleport;
    public String destCell = "";
    public final float[] pos = new float[3];
    public final float[] rot = new float[3];
    /**
     * ESM start pose (batch next26): copied from DATA at load and never
     * mutated by scripts. {@link #takeKey()} keys on these so a moved ref
     * keeps its save identity; GetStartingPos reads them. Live {@link #pos}
     * still moves under scripted Move/SetPos.
     */
    public final float[] startPos = new float[3];
    public final float[] startRot = new float[3];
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

    /** RefData activation flags (refdata.hpp:17-23 @ f4bec41): suppress / on-activate / buffered. */
    public static final int FLAG_SUPPRESS_ACTIVATE = 0x1;
    public static final int FLAG_ON_ACTIVATE = 0x2;
    public static final int FLAG_ACTIVATION_BUFFERED = 0x4;
    /** Live activation flags; starts 0 (refdata.cpp:79 @ f4bec41). */
    public int mFlags;

    // OpenMW apps/openmw/mwworld/refdata.cpp:277-282 @ f4bec41 (activateByScript)
    public boolean activateByScript() {
        boolean ret = (mFlags & FLAG_ACTIVATION_BUFFERED) != 0;
        mFlags &= ~(FLAG_SUPPRESS_ACTIVATE | FLAG_ON_ACTIVATE);
        return ret;
    }

    // OpenMW apps/openmw/mwworld/refdata.cpp:284-295 @ f4bec41 (activate)
    public boolean activate() {
        if ((mFlags & FLAG_SUPPRESS_ACTIVATE) != 0) {
            mFlags |= FLAG_ON_ACTIVATE | FLAG_ACTIVATION_BUFFERED;
            return false;
        } else {
            return true;
        }
    }

    // OpenMW apps/openmw/mwworld/refdata.cpp:297-303 @ f4bec41 (onActivate)
    public boolean onActivate() {
        boolean ret = (mFlags & FLAG_ON_ACTIVATE) != 0;
        mFlags |= FLAG_SUPPRESS_ACTIVATE;
        mFlags &= (~FLAG_ON_ACTIVATE);
        return ret;
    }

    public String takeKey() {
        // Start pose, not live pos: scripted Move mutates pos (batch next26)
        // and must not change save identity. Fresh-load refs have start == pos.
        return frmr + ":" + refId + ":" + startPos[0] + ":" + startPos[1] + ":" + startPos[2];
    }
}

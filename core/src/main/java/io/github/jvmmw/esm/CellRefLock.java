/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.esm;

import java.util.Locale;

/**
 * Placement lock/key/trap state of one {@link CellRef}: the Java holder for
 * the {@code mLockLevel}/{@code mIsLocked}/{@code mKey}/{@code mTrap}/
 * {@code mReferenceBlocked} fields of {@code ESM::CellRef}
 * (components/esm3/cellref.hpp:81-89 @ f4bec41) and the matching slice of
 * {@code MWWorld::CellRef} (apps/openmw/mwworld/cellref.hpp:192-232
 * @ f4bec41). The parent step adds the same five fields to {@link CellRef}
 * (contract section 4) and maps them 1:1 onto this holder when wiring the
 * FLTV/KNAM/TNAM/UNAM parse in {@code EsmFile.readRef}; until then this
 * class carries the state and the literal setter semantics.
 *
 * <p>{@code key}/{@code trap} are stored lowercase, as an OpenMW RefId
 * normalizes. {@code changed} tracks {@code mChanged}
 * (mwworld/cellref.hpp:265 @ f4bec41) exactly as the OpenMW setters flag
 * it, including {@code setLocked}, which sets no flag. The ESM4 arms of
 * every visitor (mwworld/cellref.cpp:311, :336, :345, :357, :371
 * @ f4bec41) are skipped: Java has no ESM4 refs.</p>
 *
 * <p>Save encoding (components/esm3/cellref.cpp:231-245 @ f4bec41): the
 * caller writes FLTV/KNAM only when not in inventory and locked (a locked
 * level of 0 encodes as {@link #ZERO_LOCK}), TNAM whenever not in
 * inventory, and UNAM only when {@code referenceBlocked != -1}.</p>
 */
public final class CellRefLock {
    // OpenMW components/esm3/cellref.cpp:13 @ f4bec41 (ZeroLock)
    public static final int ZERO_LOCK = Integer.MAX_VALUE;

    /** Lock level for doors and containers (mLockLevel); blank 0 (components/esm3/cellref.cpp:266 @ f4bec41). */
    public int lockLevel = 0;
    /** Locked flag (mIsLocked); blank false (components/esm3/cellref.cpp:267 @ f4bec41). */
    public boolean locked = false;
    /** Key id (mKey), lowercase; blank empty (components/esm3/cellref.cpp:268 @ f4bec41). */
    public String key = "";
    /** Trap id (mTrap), lowercase; blank empty (components/esm3/cellref.cpp:269 @ f4bec41). */
    public String trap = "";
    /** Reference-blocked marker (mReferenceBlocked, signed char upstream); blank -1 (components/esm3/cellref.cpp:270 @ f4bec41). */
    public int referenceBlocked = -1;

    private boolean changed;

    // OpenMW components/esm3/cellref.cpp:158-161 @ f4bec41 (loadData derive, locked half)
    public static boolean deriveLockedAfterLoad(boolean keyEmpty, int lockLevel, boolean contentFile) {
        if (contentFile) {
            return !keyEmpty || lockLevel > 0;
        }
        return lockLevel > 0;
    }

    // OpenMW components/esm3/cellref.cpp:162-163 @ f4bec41 (ZeroLock reads back as 0)
    public static int lockLevelAfterLoad(int lockLevel) {
        if (lockLevel == ZERO_LOCK) {
            return 0;
        }
        return lockLevel;
    }

    /**
     * OpenMW components/esm3/cellref.cpp:156-164 @ f4bec41 (loadData
     * post-loop, load arm): derive the locked flag from the loaded
     * key/lock level, then read a saved ZeroLock back as 0. The
     * caller passes whether the key is empty and whether the source
     * is a content file (default format version) or a save format.
     */
    public void deriveLockedAfterLoad(boolean keyEmpty, boolean contentFile) {
        locked = deriveLockedAfterLoad(keyEmpty, lockLevel, contentFile);
        lockLevel = lockLevelAfterLoad(lockLevel);
    }

    // OpenMW components/esm3/cellref.cpp:233-238 @ f4bec41 (save FLTV encoding, locked arm)
    public static int lockLevelForSave(boolean isLocked, int lockLevel) {
        int result = lockLevel;
        if (isLocked && result == 0) {
            result = ZERO_LOCK;
        }
        return result;
    }

    // OpenMW mwworld/cellref.hpp:195-204 @ f4bec41 (getLockLevel, ESM3 arm)
    public int getLockLevel() {
        return lockLevel;
    }

    // OpenMW mwworld/cellref.cpp:305-317 @ f4bec41 (setLockLevel, ESM3 arm; ESM4 int8 arm at :311 skipped)
    public void setLockLevel(int lockLevel) {
        if (lockLevel != getLockLevel()) {
            changed = true;
            this.lockLevel = lockLevel;
        }
    }

    // OpenMW mwworld/cellref.cpp:319-323 @ f4bec41 (lock)
    public void lock(int lockLevel) {
        setLockLevel(lockLevel);
        setLocked(true);
    }

    // OpenMW mwworld/cellref.cpp:325-329 @ f4bec41 (unlock)
    public void unlock() {
        setLockLevel(-getLockLevel());
        setLocked(false);
    }

    // OpenMW mwworld/cellref.cpp:331-340 @ f4bec41 (isLocked, ESM3 arm)
    public boolean isLocked() {
        return locked;
    }

    // OpenMW mwworld/cellref.cpp:342-350 @ f4bec41 (setLocked, ESM3 arm; sets no mChanged)
    public void setLocked(boolean locked) {
        this.locked = locked;
    }

    // OpenMW mwworld/cellref.hpp:211-220 @ f4bec41 (getKey, ESM3 arm)
    public String getKey() {
        return key;
    }

    // OpenMW mwworld/cellref.cpp:366-378 @ f4bec41 (setKey, ESM3 arm)
    public void setKey(String key) {
        String value = key == null ? "" : key.toLowerCase(Locale.ROOT);
        if (!value.equals(this.key)) {
            changed = true;
            this.key = value;
        }
    }

    // OpenMW mwworld/cellref.hpp:222-231 @ f4bec41 (getTrap, ESM3 arm)
    public String getTrap() {
        return trap;
    }

    // OpenMW mwworld/cellref.cpp:352-364 @ f4bec41 (setTrap, ESM3 arm)
    public void setTrap(String trap) {
        String value = trap == null ? "" : trap.toLowerCase(Locale.ROOT);
        if (!value.equals(this.trap)) {
            changed = true;
            this.trap = value;
        }
    }

    // OpenMW mwworld/cellref.hpp:265 @ f4bec41 (hasChanged)
    public boolean hasChanged() {
        return changed;
    }
}

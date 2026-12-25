/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.esm;

import java.util.Locale;

/**
 * One physical stack entry: the Java form of an OpenMW
 * {@code LiveCellRef<T>} in a container store (one object per stack,
 * multiplicity in its count). Identity is the object itself plus the
 * store-assigned {@code unitId}; state mirrors the per-unit fields of
 * {@code MWWorld::CellRef} over {@code ESM::CellRef} (components/esm3/
 * cellref.hpp:29-69 @ f4bec41). Placement fields (position, scale,
 * door destination, lock) stay on {@link CellRef} and are not here.
 *
 * <p>Both charges carry the -1 untouched sentinel, which reads as
 * full. {@code soul}/{@code owner}/{@code faction} are stored
 * lowercase, as an OpenMW RefId normalizes. {@code changed} tracks
 * whether a setter has moved the value, per {@code mChanged}
 * (cellref.hpp:265 @ f4bec41); which setters flag it follows
 * cellref.cpp literally, including the setters that do not.</p>
 *
 * <p>Disclosed deviation: OpenMW keeps the item charge in a union
 * (int for most items, float for lights, cellref.hpp:59-63); Java
 * holds {@code chargeInt} and {@code chargeFloat} as separate fields
 * per the wire_perunit design, so writing one never aliases the
 * other.</p>
 */
public final class ItemUnit {
    /** Store-assigned identity token; 0 until a store inserts this entry. */
    public long unitId;
    /** Lowercase record id (mRefID). */
    public final String recordId;
    /** The resolved record, refreshable like ItemInstance.obj. */
    public EsmObject obj;
    /** mRefNum; unset until placed or generated. */
    public ItemRefNum refNum = ItemRefNum.UNSET;

    /** Signed multiplicity (mCount); negative stacks are restock stacks. */
    public int count = 1;
    /** Item condition or uses (mChargeInt); -1 reads as full. */
    public int chargeInt = -1;
    /** Light remaining time (mChargeFloat, the union partner of chargeInt). */
    public float chargeFloat;
    /** Fractional condition remainder (mChargeIntRemainder). */
    public float chargeIntRemainder;
    /** Enchantment charge (mEnchantmentCharge); -1 reads as full. */
    public float enchantmentCharge = -1f;
    /** Soul creature id in a soul gem; empty when none (mSoul). */
    public String soul = "";
    /** Owning NPC id (mOwner); empty when unowned. */
    public String owner = "";
    /** Owning faction id (mFaction); empty when none. */
    public String faction = "";
    /** Required faction rank (mFactionRank); -2 default (blank, cellref.cpp:260). */
    public int factionRank = -2;
    /** Temporary-use global variable name (mGlobalVariable); empty when unset. */
    public String globalVariable = "";

    private boolean changed;

    public ItemUnit(String recordId, EsmObject obj, int count) {
        this(0L, recordId, obj, count);
    }

    public ItemUnit(long unitId, String recordId, EsmObject obj, int count) {
        this.unitId = unitId;
        this.recordId = recordId == null ? "" : recordId.toLowerCase(Locale.ROOT);
        this.obj = obj;
        this.count = count;
    }

    // OpenMW cellref.cpp:33-41 @ f4bec41 (getRefNum, ESM3 arm)
    public ItemRefNum getRefNum() {
        return refNum;
    }

    // OpenMW cellref.cpp:69-77 @ f4bec41 (setRefNum; sets no mChanged)
    public void setRefNum(ItemRefNum refNum) {
        this.refNum = refNum == null ? ItemRefNum.UNSET : refNum;
    }

    // OpenMW cellref.hpp:39 @ f4bec41 (unsetRefNum)
    public void unsetRefNum() {
        setRefNum(ItemRefNum.UNSET);
    }

    // OpenMW cellref.hpp:42 @ f4bec41 (hasContentFile)
    public boolean hasContentFile() {
        return getRefNum().hasContentFile();
    }

    /**
     * OpenMW cellref.cpp:43-67 @ f4bec41 (getOrAssignRefNum): an unset
     * refnum draws the next generated value from the counter and
     * flags the change; a set refnum returns as-is.
     */
    public ItemRefNum getOrAssignRefNum(ItemRefNum.Generator lastAssignedRefNum) {
        if (!refNum.isSet()) {
            refNum = lastAssignedRefNum.getOrAssign(refNum);
            changed = true;
        }
        return refNum;
    }

    // OpenMW cellref.cpp:136-144 @ f4bec41 (getEnchantmentCharge, ESM3 arm)
    public float getEnchantmentCharge() {
        return enchantmentCharge;
    }

    /**
     * OpenMW cellref.cpp:146-161 @ f4bec41
     * (getNormalizedEnchantmentCharge): a zero maximum reads 0, the
     * -1 sentinel reads full, else charge over maximum. The maximum
     * arrives as a parameter (no GMST/enchantment store in Java).
     */
    public float getNormalizedEnchantmentCharge(float maxCharge) {
        if (maxCharge == 0f) {
            return 0f;
        }
        if (getEnchantmentCharge() == -1f) {
            return 1f;
        }
        return getEnchantmentCharge() / maxCharge;
    }

    /**
     * The live enchantment charge with the -1 untouched sentinel
     * resolved to the maximum, without writing it back. The
     * condition pool ({@code chargeInt}) is a separate field and is
     * never consulted here.
     */
    public float resolvedEnchantmentCharge(float maxCharge) {
        return getEnchantmentCharge() == -1f ? maxCharge : getEnchantmentCharge();
    }

    // OpenMW cellref.cpp:163-176 @ f4bec41 (setEnchantmentCharge)
    public void setEnchantmentCharge(float charge) {
        if (charge != getEnchantmentCharge()) {
            changed = true;
            enchantmentCharge = charge;
        }
    }

    // OpenMW cellref.hpp:101-110 @ f4bec41 (getCharge, ESM3 arm)
    public int getCharge() {
        return chargeInt;
    }

    // OpenMW cellref.cpp:178-186 @ f4bec41 (setCharge; sets no mChanged)
    public void setCharge(int charge) {
        chargeInt = charge;
    }

    // OpenMW cellref.hpp:111-120 @ f4bec41 (getChargeFloat, ESM3 arm)
    public float getChargeFloat() {
        return chargeFloat;
    }

    // OpenMW cellref.cpp:219-227 @ f4bec41 (setChargeFloat; sets no mChanged)
    public void setChargeFloat(float charge) {
        chargeFloat = charge;
    }

    // OpenMW cellref.hpp:121-130 @ f4bec41 (getChargeIntRemainder, ESM3 arm)
    public float getChargeIntRemainder() {
        return chargeIntRemainder;
    }

    // OpenMW cellref.cpp:209-217 @ f4bec41 (setChargeIntRemainder; sets no mChanged)
    public void setChargeIntRemainder(float chargeRemainder) {
        chargeIntRemainder = chargeRemainder;
    }

    /**
     * OpenMW cellref.cpp:188-207 @ f4bec41
     * (applyChargeRemainderToBeSubtracted): the remainder absorbs the
     * subtracted amount; once it crosses -1 its whole part folds into
     * the integer charge (modf truncation toward zero), and the
     * charge clamps at 0. Java's float {@code %} truncates toward
     * zero like modf, so {@code r - r % 1} is the integral part.
     */
    public void applyChargeRemainderToBeSubtracted(float chargeRemainder) {
        chargeIntRemainder -= Math.abs(chargeRemainder);
        if (chargeIntRemainder <= -1.0f) {
            float newChargeRemainder = chargeIntRemainder % 1.0f;
            float integralPart = chargeIntRemainder - newChargeRemainder;
            chargeInt += (int) integralPart;
            chargeIntRemainder = newChargeRemainder;
            if (chargeInt < 0) {
                chargeInt = 0;
            }
        }
    }

    // OpenMW class.cpp:81-84 @ f4bec41 (hasItemHealth): weapons of
    // types 0-10 and all armor carry condition; other records do not.
    public boolean hasCondition() {
        return obj != null && CombatRules.hasItemHealth(obj);
    }

    /** Record maximum condition (getItemMaxHealth); 0 with no record. */
    public int maxCondition() {
        return obj == null ? 0 : CombatRules.maxItemHealth(obj);
    }

    // OpenMW class.cpp:86-92 @ f4bec41 (getItemHealth): the -1
    // untouched sentinel reads as the record maximum.
    public int condition() {
        return getCharge() == -1 ? maxCondition() : getCharge();
    }

    // OpenMW class.cpp:94-104 @ f4bec41 (getItemNormalizedHealth):
    // a zero maximum reads 0.
    public double normalizedCondition() {
        int max = maxCondition();
        return max == 0 ? 0.0 : (double) condition() / (double) max;
    }

    /**
     * Whether the condition is spent. Upstream refuses broken gear
     * on equip and unequips it at zero (combat.cpp:155-156,
     * :441-442 @ f4bec41); items without condition never break.
     */
    public boolean isBroken() {
        return hasCondition() && condition() == 0;
    }

    /**
     * Writes a condition value. Condition-carrying items clamp to
     * the record pool [0, maximum]; other items keep plain charge
     * semantics, since uses and light time ride the same field.
     */
    public void setCondition(int condition) {
        if (hasCondition()) {
            setCharge(Math.max(0, Math.min(maxCondition(), condition)));
        } else {
            setCharge(condition);
        }
    }

    // OpenMW cellref.hpp:139-143 @ f4bec41 (getOwner, ESM3 arm)
    public String getOwner() {
        return owner;
    }

    // OpenMW cellref.cpp:264-275 @ f4bec41 (setOwner; sets no mChanged, unlike setSoul)
    public void setOwner(String owner) {
        String value = owner == null ? "" : owner.toLowerCase(Locale.ROOT);
        if (!value.equals(this.owner)) {
            this.owner = value;
        }
    }

    // OpenMW cellref.hpp:152-163 @ f4bec41 (getSoul, ESM3 arm)
    public String getSoul() {
        return soul;
    }

    // OpenMW cellref.cpp:277-289 @ f4bec41 (setSoul)
    public void setSoul(String soul) {
        String value = soul == null ? "" : soul.toLowerCase(Locale.ROOT);
        if (!value.equals(this.soul)) {
            changed = true;
            this.soul = value;
        }
    }

    // OpenMW cellref.hpp:167-177 @ f4bec41 (getFaction, ESM3 arm)
    public String getFaction() {
        return faction;
    }

    // OpenMW cellref.cpp:291-303 @ f4bec41 (setFaction)
    public void setFaction(String faction) {
        String value = faction == null ? "" : faction.toLowerCase(Locale.ROOT);
        if (!value.equals(this.faction)) {
            changed = true;
            this.faction = value;
        }
    }

    // OpenMW cellref.hpp:181-190 @ f4bec41 (getFactionRank, ESM3 arm)
    public int getFactionRank() {
        return factionRank;
    }

    // OpenMW cellref.cpp:253-262 @ f4bec41 (setFactionRank)
    public void setFactionRank(int factionRank) {
        if (factionRank != this.factionRank) {
            changed = true;
            this.factionRank = factionRank;
        }
    }

    // OpenMW cellref.cpp:229-237 @ f4bec41 (getGlobalVariable, ESM3 arm)
    public String getGlobalVariable() {
        return globalVariable;
    }

    // OpenMW cellref.cpp:239-251 @ f4bec41 (resetGlobalVariable)
    public void resetGlobalVariable() {
        if (!globalVariable.isEmpty()) {
            changed = true;
            globalVariable = "";
        }
    }

    // OpenMW cellref.hpp:234-246 @ f4bec41 (getCount; absolute by default)
    public int getCount() {
        return getCount(true);
    }

    // OpenMW cellref.hpp:234-246 @ f4bec41 (getCount, ESM3 arm)
    public int getCount(boolean absolute) {
        return absolute ? Math.abs(count) : count;
    }

    // OpenMW cellref.hpp:248-257 @ f4bec41 (getAbsCount; int stands in for unsigned)
    public int getAbsCount() {
        return Math.abs(count);
    }

    /**
     * OpenMW cellref.cpp:380-394 @ f4bec41 (setCount). The zero arm
     * drops the ref script in OpenMW; Java has no per-unit script
     * surface, so nothing happens there.
     */
    public void setCount(int value) {
        if (value != getCount(false)) {
            changed = true;
            count = value;
        }
    }

    // OpenMW cellref.hpp:265 @ f4bec41 (hasChanged)
    public boolean hasChanged() {
        return changed;
    }

    /**
     * OpenMW livecellref.cpp:129-132 @ f4bec41 (isDeleted): deleted
     * by content file or by count. The content-file half lives on
     * the placement {@link CellRef#deleted} in Java; an entry here
     * reports its count half only.
     */
    public boolean isDeleted() {
        return getCount(false) == 0;
    }

    /**
     * Deep copy of the entry state with a fresh (unassigned) unitId
     * and an unset refnum: the Java form of the LiveCellRef copy
     * partial moves rely on (containerstore.cpp:527-530 comment
     * @ f4bec41). The resolved record is shared, as OpenMW shares
     * the base record pointer. A store assigns the unitId on insert.
     */
    public ItemUnit copy() {
        ItemUnit result = copyPreservingRefNum();
        result.unsetRefNum();
        return result;
    }

    /** Copy keeping the refnum, for the store copy constructor (clone unsets afterwards). */
    ItemUnit copyPreservingRefNum() {
        ItemUnit result = new ItemUnit(0L, recordId, obj, count);
        result.refNum = refNum;
        result.chargeInt = chargeInt;
        result.chargeFloat = chargeFloat;
        result.chargeIntRemainder = chargeIntRemainder;
        result.enchantmentCharge = enchantmentCharge;
        result.soul = soul;
        result.owner = owner;
        result.faction = faction;
        result.factionRank = factionRank;
        result.globalVariable = globalVariable;
        result.changed = changed;
        return result;
    }
}

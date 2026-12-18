/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.esm;

/**
 * One owned item unit's mutable state, mirroring the per-ref charges
 * OpenMW keeps on each LiveCellRef (cellref.hpp @ f4bec41):
 * {@code mChargeInt} for item condition, {@code mChargeIntRemainder}
 * for fractional wear, and {@code mEnchantmentCharge} for cast
 * charge. The -1 sentinel on both charges means untouched, which
 * reads as full (class.cpp:86-92 @ f4bec41, cellref.cpp:136-176).
 *
 * Java inventories still count units by record, so owners keep one
 * pooled instance per record id rather than one per physical unit:
 * two swords of the same record share this state. True per-unit
 * identity needs the counted inventory rebuilt around units.
 */
public final class ItemInstance {
    /** Lowercase record id this state belongs to. */
    public final String recordId;
    /** The record, resolved when the instance was created. */
    public EsmObject obj;
    /** Item condition charge (mChargeInt); -1 reads as the record maximum. */
    public int charge = -1;
    /** Fractional condition remainder (mChargeIntRemainder); carried for later writers. */
    public float remainder;
    /** Enchantment charge (mEnchantmentCharge); -1 reads as full. */
    public float enchantCharge = -1f;
    /**
     * Soul creature id captured in a soul gem; empty when none. Per-unit
     * truth needs the counted inventory rebuilt around units (see class
     * note); pooled state holds the last-written soul per record.
     */
    public String soul = "";

    public ItemInstance(String recordId, EsmObject obj) {
        this.recordId = recordId;
        this.obj = obj;
    }
}

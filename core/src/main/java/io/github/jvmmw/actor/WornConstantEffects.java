package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmEnchantment;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.ItemUnit;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * Pure worn-constant evaluation: given the items one actor wears,
 * computes the constant-effect grants that should be live on that
 * actor right now. No live instances are touched here; the caller
 * hands the grants to
 * {@link EffectInstances#refreshEquipmentUnits}, which lands the
 * missing ones and removes the rest, per the OpenMW equipment pass
 * (activespells.cpp:312-349 and 442-470 @ f4bec41).
 *
 * <p>Upstream keys a worn grant by the physical item, not its
 * record: two worn copies of the same record (both rings, say) are
 * two refnums and land two groups whose magnitudes aggregate, while
 * the same physical unit listed twice lands once. {@link WornUnit}
 * therefore carries a per-unit key beside the record id, and
 * {@link Grant} keeps both apart: the key is the instance itemRef,
 * the record id is the instance source.</p>
 *
 * <p>Only ConstantEffect enchantments grant, and only their
 * self-range lines, matching the upstream addEffects filter
 * (activespells.cpp:52-73 @ f4bec41). When-strikes, cast-on-use,
 * and cast-once enchantments never grant here.</p>
 */
public final class WornConstantEffects {
    private WornConstantEffects() {
    }

    /** One worn physical unit and its resolved enchantment, if any. */
    public static final class WornUnit {
        /** Per-physical-unit identity; blank falls back to the record id. */
        public final String unitKey;
        /** Lowercase record id of the worn item. */
        public final String recordId;
        /** The item enchantment, or null when it has none. */
        public final EsmEnchantment enchantment;

        public WornUnit(String unitKey, String recordId, EsmEnchantment enchantment) {
            String record = recordId == null ? "" : recordId.toLowerCase(Locale.ROOT);
            String key = unitKey == null ? "" : unitKey.trim().toLowerCase(Locale.ROOT);
            this.unitKey = key.isEmpty() ? record : key;
            this.recordId = record;
            this.enchantment = enchantment;
        }
    }

    /** One desired live grant: a worn unit's self-range constant lines. */
    public static final class Grant {
        /** Per-physical-unit identity (stored as the instance itemRef). */
        public final String unitKey;
        /** Lowercase worn-item record id (stored as the instance source). */
        public final String recordId;
        /** Self-range effect lines of the unit enchantment, in file order. */
        public final List<EsmEffect> lines;

        public Grant(String unitKey, String recordId, List<EsmEffect> lines) {
            this.unitKey = unitKey == null ? "" : unitKey.toLowerCase(Locale.ROOT);
            this.recordId = recordId == null ? "" : recordId.toLowerCase(Locale.ROOT);
            this.lines = lines == null ? List.of() : lines;
        }
    }

    /**
     * The desired constant grants for one worn set, in worn order.
     * A unit whose enchantment is missing, not ConstantEffect, or
     * carries no self-range line grants nothing. The same unit key
     * twice grants once (first entry wins); different keys grant
     * separately even for the same record, so their magnitudes
     * stack in the aggregates.
     */
    public static List<Grant> desired(Collection<WornUnit> worn) {
        List<Grant> out = new ArrayList<>();
        if (worn == null) {
            return out;
        }
        Map<String, Grant> byUnit = new LinkedHashMap<>();
        for (WornUnit unit : worn) {
            if (unit == null || unit.unitKey.isEmpty() || byUnit.containsKey(unit.unitKey)) {
                continue;
            }
            EsmEnchantment enchantment = unit.enchantment;
            if (enchantment == null || enchantment.type != EsmEnchantment.CONSTANT_EFFECT) {
                continue;
            }
            List<EsmEffect> self = new ArrayList<>();
            for (EsmEffect line : enchantment.effects) {
                if (line != null && line.range == 0) {
                    self.add(line);
                }
            }
            if (self.isEmpty()) {
                continue;
            }
            Grant grant = new Grant(unit.unitKey, unit.recordId, self);
            byUnit.put(grant.unitKey, grant);
            out.add(grant);
        }
        return out;
    }

    /**
     * Worn units off live stack entries. {@code objOf} resolves the
     * record for an entry (a null function, or a null result, falls
     * back to the entry record); {@code enchantById} resolves the
     * lowercase enchantment id named on that record. Entries whose
     * record names no enchantment are kept with a null enchantment
     * so {@link #desired} stays the single filter.
     */
    public static List<WornUnit> fromUnits(Collection<ItemUnit> units,
                                           Function<ItemUnit, EsmObject> objOf,
                                           Function<String, EsmEnchantment> enchantById) {
        List<WornUnit> out = new ArrayList<>();
        if (units == null) {
            return out;
        }
        for (ItemUnit unit : units) {
            if (unit == null) {
                continue;
            }
            EsmObject obj = objOf == null ? unit.obj : objOf.apply(unit);
            if (obj == null) {
                obj = unit.obj;
            }
            EsmEnchantment enchantment = null;
            if (obj != null && obj.enchantId != null && !obj.enchantId.isEmpty()
                && enchantById != null) {
                enchantment = enchantById.apply(obj.enchantId.toLowerCase(Locale.ROOT));
            }
            out.add(new WornUnit(unitKeyOf(unit), unit.recordId, enchantment));
        }
        return out;
    }

    /**
     * Stable per-unit key for one stack entry, in upstream identity
     * order: the refnum when set (activespells.cpp:334-336 keys on
     * {@code mItem == getRefNum()}), else the store-assigned unit
     * id, else object identity for an entry no store has stamped.
     */
    public static String unitKeyOf(ItemUnit unit) {
        if (unit == null) {
            return "";
        }
        if (unit.refNum != null && unit.refNum.isSet()) {
            return "refnum:" + unit.refNum.index + ":" + unit.refNum.contentFile;
        }
        if (unit.unitId != 0L) {
            return "unit:" + unit.unitId;
        }
        return "id:" + System.identityHashCode(unit);
    }
}

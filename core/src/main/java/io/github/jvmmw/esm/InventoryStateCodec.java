/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Plain-record save/load of a {@link ContainerStore}, ported from
 * {@code ContainerStore::writeState/readState}
 * (containerstore.cpp:1046-1125 @ f4bec41) over the per-entry
 * fields of {@code ESM::CellRef} (components/esm3/cellref.hpp:
 * 29-69 @ f4bec41). Java records stand in for
 * {@code ESM::ObjectState} + {@code ESM::InventoryState}
 * (inventorystate.hpp:18-32 @ f4bec41); script locals, Lua state,
 * equipment slots, and permanent-effect magnitudes have no record
 * fields yet.
 *
 * <p>Load drops records whose id no longer resolves (the warning
 * at containerstore.cpp:1116-1118 has no Java surface), clears a
 * soul whose creature is gone (livecellref.cpp:96-101 @ f4bec41),
 * and restores the selected enchant item by written index —
 * equipable record types only, as writeState records it
 * (:1053-1062) and readState restores it (:1087-1114). Entry
 * validity is always true here (checkStateImp,
 * livecellref.cpp:119-122 @ f4bec41). Loaded entries append
 * without stacking (getState, containerstore.cpp:93-112), with
 * fresh store-assigned unitIds.</p>
 *
 * <p>Disclosed deviation: the record carries every ItemUnit field
 * (owner, faction, faction rank included), where OpenMW's
 * in-inventory CellRef save omits owner/faction/rank
 * (components/esm3/cellref.cpp:201-214 @ f4bec41). The Java save
 * format is its own; nothing is lost either way.</p>
 */
public final class InventoryStateCodec {
    /** One saved entry: the ESM3 CellRef inventory fields of an ItemUnit. */
    public record ItemRecord(
        String recordId,
        int count,
        int chargeInt,
        float chargeFloat,
        float chargeIntRemainder,
        float enchantmentCharge,
        String soul,
        String owner,
        String faction,
        int factionRank,
        String globalVariable,
        ItemRefNum refNum) {
    }

    /** Saved store: written entries in order plus the selected index, when any. */
    public record InventoryData(List<ItemRecord> items, Integer selectedEnchantItem) {
    }

    private InventoryStateCodec() {
    }

    // OpenMW containerstore.cpp:1046-1063 @ f4bec41 (writeState) with
    // storeStates (:142-157: zero-count entries skipped) and
    // storeEquipmentState (:114-119: equipable types only).
    public static InventoryData writeState(ContainerStore store) {
        List<ItemRecord> items = new ArrayList<>();
        Integer selected = null;
        int index = 0;
        for (ItemUnit entry : store.entries()) {
            if (entry.getCount() == 0) {
                continue;
            }
            if (entry == store.getSelectedEnchantItem() && isEquipable(entry)) {
                selected = index;
            }
            items.add(toRecord(entry));
            index++;
        }
        return new InventoryData(items, selected);
    }

    private static ItemRecord toRecord(ItemUnit entry) {
        return new ItemRecord(
            entry.recordId,
            entry.getCount(false),
            entry.chargeInt,
            entry.chargeFloat,
            entry.chargeIntRemainder,
            entry.enchantmentCharge,
            entry.soul,
            entry.owner,
            entry.faction,
            entry.factionRank,
            entry.globalVariable,
            entry.refNum);
    }

    // Equipable set of writeState (containerstore.cpp:1053-1062 @ f4bec41):
    // armors, books, clothes, lockpicks, probes, weapons, lights.
    private static boolean isEquipable(ItemUnit entry) {
        if (entry.obj == null) {
            return false;
        }
        return switch (entry.obj.rec) {
            case "ARMO", "BOOK", "CLOT", "LOCK", "PROB", "WEAP", "LIGH" -> true;
            default -> false;
        };
    }

    /**
     * OpenMW containerstore.cpp:1065-1125 @ f4bec41 (readState):
     * a fresh store is filled record by record; unknown ids drop
     * (:1116-1119) and unknown types warn-and-skip (:1120-1122 —
     * here every resolved record loads, a wider net than the
     * twelve-type switch). The selected index counts input
     * records, dropped ones included (:1076), and restores only
     * when that record loaded as an equipable type (:1087-1114):
     * a dropped selection leaves the store with none.
     *
     * @param resolve lowercase record id to record, null when gone
     * @param creatureExists lowercase soul id to known-creature test
     *        (livecellref.cpp:96-101 @ f4bec41)
     */
    public static ContainerStore readState(InventoryData data,
                                           Function<String, EsmObject> resolve,
                                           Predicate<String> creatureExists) {
        ContainerStore store = new ContainerStore();
        if (data == null || data.items() == null) {
            return store;
        }
        List<ItemUnit> loadedByInput = new ArrayList<>();
        for (ItemRecord record : data.items()) {
            ItemUnit unit = fromRecord(record, resolve, creatureExists);
            if (unit != null) {
                store.appendLoadedEntry(unit);
            }
            loadedByInput.add(unit);
        }
        Integer selected = data.selectedEnchantItem();
        if (selected != null && selected >= 0 && selected < loadedByInput.size()) {
            ItemUnit unit = loadedByInput.get(selected);
            if (unit != null && isEquipable(unit)) {
                store.setSelectedEnchantItem(unit);
            }
        }
        return store;
    }

    /**
     * Save-load fill of an existing store (containerstore.cpp:1065-1125
     * @ f4bec41): appends each loaded record in order and restores the
     * selected enchant item exactly as {@link #readState} does.
     * Returns the loaded entry per input record, in input order, null
     * where the record dropped (unknown id), so a caller restoring
     * worn links by written index maps to the exact store entry.
     */
    public static List<ItemUnit> readStateInto(InventoryData data,
                                               Function<String, EsmObject> resolve,
                                               Predicate<String> creatureExists,
                                               ContainerStore target) {
        List<ItemUnit> loadedByInput = new ArrayList<>();
        if (data == null || data.items() == null || target == null) {
            return loadedByInput;
        }
        for (ItemRecord record : data.items()) {
            ItemUnit unit = fromRecord(record, resolve, creatureExists);
            if (unit != null) {
                target.appendLoadedEntry(unit);
            }
            loadedByInput.add(unit);
        }
        Integer selected = data.selectedEnchantItem();
        if (selected != null && selected >= 0 && selected < loadedByInput.size()) {
            ItemUnit unit = loadedByInput.get(selected);
            if (unit != null && isEquipable(unit)) {
                target.setSelectedEnchantItem(unit);
            }
        }
        return loadedByInput;
    }

    private static ItemUnit fromRecord(ItemRecord record,
                                       Function<String, EsmObject> resolve,
                                       Predicate<String> creatureExists) {
        if (record == null || record.recordId() == null || resolve == null) {
            return null;
        }
        String id = record.recordId().toLowerCase(Locale.ROOT);
        EsmObject obj = resolve.apply(id);
        if (obj == null) {
            return null;
        }
        ItemUnit unit = new ItemUnit(id, obj, record.count());
        unit.chargeInt = record.chargeInt();
        unit.chargeFloat = record.chargeFloat();
        unit.chargeIntRemainder = record.chargeIntRemainder();
        unit.enchantmentCharge = record.enchantmentCharge();
        unit.setSoul(record.soul());
        unit.setOwner(record.owner());
        unit.setFaction(record.faction());
        unit.factionRank = record.factionRank();
        unit.globalVariable = record.globalVariable() == null ? "" : record.globalVariable();
        unit.refNum = record.refNum() == null ? ItemRefNum.UNSET : record.refNum();
        // OpenMW livecellref.cpp:96-101 @ f4bec41: a soul naming no
        // known creature is removed from the gem.
        if (!unit.getSoul().isEmpty()
            && (creatureExists == null || !creatureExists.test(unit.getSoul()))) {
            unit.setSoul("");
        }
        return unit;
    }
}

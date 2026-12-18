package io.github.jvmmw.esm;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Find-or-insert for player-generated records (custom potions and
 * enchantments dedup over dynamic records only; custom spells always
 * insert new). Writes caller-supplied maps keyed by lowercase id, in
 * the EsmFile style. Id supply and collision avoidance are the
 * caller's (wire_batch_plan C-17 / spelltriggers R4): pass a fresh
 * {@code newId} per insert and a {@code dynamicIds} set holding the
 * lowercase keys this helper has inserted, which is how the
 * dynamic-only gate is told apart from content-file records (Java
 * maps carry no static/dynamic split).
 */
public final class GeneratedRecords {
    private GeneratedRecords() {
    }

    /**
     * Existing dynamic enchantment with identical type/cost/charge/
     * flags/effects, else a new record under {@code newId}. Content
     * records never match. A {@code newId} already in the map (with
     * no dedup hit) throws, mirroring the store insert guard.
     */
    // OpenMW mwmechanics/enchanting.cpp:233-268 @ f4bec41 (getRecord, dynamic-only scan)
    // OpenMW mwmechanics/enchanting.cpp:100-103 @ f4bec41 (find, else insert)
    // OpenMW mwworld/esmstore.hpp:241-242 @ f4bec41 (override guard)
    public static EsmEnchantment findOrInsertEnchantment(
            Map<String, EsmEnchantment> enchants, Set<String> dynamicIds, String newId,
            int type, int cost, int charge, int flags, List<EsmEffect> effects) {
        Objects.requireNonNull(enchants, "enchants");
        Objects.requireNonNull(dynamicIds, "dynamicIds");
        Objects.requireNonNull(newId, "newId");
        List<EsmEffect> want = effects == null ? List.of() : effects;
        for (Map.Entry<String, EsmEnchantment> entry : enchants.entrySet()) {
            if (!dynamicIds.contains(entry.getKey())) {
                continue;
            }
            EsmEnchantment candidate = entry.getValue();
            if (candidate.effects.size() != want.size()) {
                continue;
            }
            if (candidate.flags != flags || candidate.type != type
                    || candidate.cost != cost || candidate.charge != charge) {
                continue;
            }
            if (effectsEqual(candidate.effects, want)) {
                return candidate;
            }
        }
        String key = newId.toLowerCase(Locale.ROOT);
        if (enchants.containsKey(key)) {
            throw new IllegalStateException("Try to override existing record: " + newId);
        }
        EsmEnchantment record = new EsmEnchantment();
        record.id = key;
        record.type = type;
        record.cost = cost;
        record.charge = charge;
        record.flags = flags;
        record.effects.addAll(want);
        enchants.put(key, record);
        dynamicIds.add(key);
        return record;
    }

    /**
     * Existing dynamic potion with identical name/script/weight/
     * value/flags/effects, else a new ALCH record under {@code newId}.
     * Content records never match. The mesh/icon choice OpenMW rolls
     * per brew is not made here; model and icon stay empty for the
     * caller to fill.
     */
    // OpenMW mwmechanics/alchemy.cpp:239-281 @ f4bec41 (getRecord, dynamic-only scan)
    // OpenMW mwmechanics/alchemy.cpp:327-329 @ f4bec41 (find, else insert)
    // OpenMW mwworld/esmstore.hpp:241-242 @ f4bec41 (override guard)
    public static EsmObject findOrInsertPotion(
            Map<String, EsmObject> objects, Set<String> dynamicIds, String newId,
            String name, String scriptId, float weight, int value, int flags,
            List<EsmEffect> effects) {
        Objects.requireNonNull(objects, "objects");
        Objects.requireNonNull(dynamicIds, "dynamicIds");
        Objects.requireNonNull(newId, "newId");
        List<EsmEffect> want = effects == null ? List.of() : effects;
        String wantName = name == null ? "" : name;
        String wantScript = scriptId == null ? "" : scriptId;
        for (Map.Entry<String, EsmObject> entry : objects.entrySet()) {
            if (!dynamicIds.contains(entry.getKey())) {
                continue;
            }
            EsmObject candidate = entry.getValue();
            if (candidate.effects.size() != want.size()) {
                continue;
            }
            if (!wantName.equals(candidate.name == null ? "" : candidate.name)
                    || !wantScript.equals(candidate.scriptId == null ? "" : candidate.scriptId)
                    || candidate.weight != weight || candidate.value != value
                    || candidate.potionFlags != flags) {
                continue;
            }
            if (effectsEqual(candidate.effects, want)) {
                return candidate;
            }
        }
        String key = newId.toLowerCase(Locale.ROOT);
        if (objects.containsKey(key)) {
            throw new IllegalStateException("Try to override existing record: " + newId);
        }
        EsmObject record = new EsmObject();
        record.id = key;
        record.rec = "ALCH";
        record.name = wantName;
        record.scriptId = wantScript;
        record.weight = weight;
        record.value = value;
        record.potionFlags = flags;
        record.effects.addAll(want);
        objects.put(key, record);
        dynamicIds.add(key);
        return record;
    }

    /**
     * New custom spell under {@code newId}, always inserted: spell
     * creation has no dedup lookup in OpenMW, so two identical custom
     * spells are two records. (The spelltriggers spec names this
     * operation findOrInsertSpell; the OpenMW source governs.)
     */
    // OpenMW mwgui/spellcreationdialog.cpp:665 @ f4bec41 (direct insert, no getRecord)
    // OpenMW mwworld/esmstore.hpp:236-253 @ f4bec41 (generated-id insert, override guard)
    public static EsmSpell insertSpell(
            Map<String, EsmSpell> spells, Set<String> dynamicIds, String newId,
            String name, int type, int storedCost, int flags, List<EsmEffect> effects) {
        Objects.requireNonNull(spells, "spells");
        Objects.requireNonNull(dynamicIds, "dynamicIds");
        Objects.requireNonNull(newId, "newId");
        String key = newId.toLowerCase(Locale.ROOT);
        if (spells.containsKey(key)) {
            throw new IllegalStateException("Try to override existing record: " + newId);
        }
        EsmSpell record = new EsmSpell();
        record.id = key;
        record.name = name == null ? "" : name;
        record.type = type;
        record.storedCost = storedCost;
        record.flags = flags;
        if (effects != null) {
            record.effects.addAll(effects);
        }
        spells.put(key, record);
        dynamicIds.add(key);
        return record;
    }

    /**
     * Ordered pairwise effect equality over all eight ENAM fields.
     * OpenMW compares IndexedENAMstruct rows; Java rows carry no
     * index, and generated lists are built in effect order.
     */
    // OpenMW mwmechanics/alchemy.cpp:261-274 @ f4bec41 (field-by-field compare)
    // OpenMW mwmechanics/enchanting.cpp:252-261 @ f4bec41 (row compare)
    private static boolean effectsEqual(List<EsmEffect> first, List<EsmEffect> second) {
        if (first.size() != second.size()) {
            return false;
        }
        for (int i = 0; i < first.size(); i++) {
            EsmEffect a = first.get(i);
            EsmEffect b = second.get(i);
            if (a.effectId != b.effectId || a.skill != b.skill
                    || a.attribute != b.attribute || a.range != b.range
                    || a.area != b.area || a.duration != b.duration
                    || a.magnMin != b.magnMin || a.magnMax != b.magnMax) {
                return false;
            }
        }
        return true;
    }
}

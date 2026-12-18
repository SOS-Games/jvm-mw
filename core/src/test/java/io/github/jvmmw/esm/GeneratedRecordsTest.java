package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Dedup-over-dynamic-only inserts, always-new spells, id collisions. */
class GeneratedRecordsTest {
    private static EsmEffect effect(int effectId, int duration, int magn) {
        // (effectId, skill=-1, attribute=-1, range=0, area=0, duration, min=max)
        return new EsmEffect(effectId, -1, -1, 0, 0, duration, magn, magn);
    }

    @Test
    void enchantmentFindOrInsertDedupsDynamicOnly() {
        // enchanting.cpp:233-268 @ f4bec41: first dynamic record with
        // equal flags/type/cost/charge/effects wins; content ids skip.
        Map<String, EsmEnchantment> enchants = new LinkedHashMap<>();
        Set<String> dynamic = new HashSet<>();
        List<EsmEffect> lines = List.of(effect(0, 10, 5));

        EsmEnchantment first = GeneratedRecords.findOrInsertEnchantment(
            enchants, dynamic, "GEN_ENCH_A", 2, 10, 100, 0, lines);
        assertEquals("gen_ench_a", first.id); // map keys are lowercase
        assertEquals(2, first.type); // WHEN_USED
        assertEquals(10, first.cost);
        assertEquals(100, first.charge);
        assertEquals(1, enchants.size());
        assertTrue(dynamic.contains("gen_ench_a"));

        // Identical stats under a fresh id return the first record:
        // map stays at 1 entry (dedup hit, no insert, no throw).
        EsmEnchantment again = GeneratedRecords.findOrInsertEnchantment(
            enchants, dynamic, "gen_ench_b", 2, 10, 100, 0, lines);
        assertSame(first, again);
        assertEquals(1, enchants.size());

        // Charge 101 != 100 misses on mCharge (:245) and inserts new.
        EsmEnchantment other = GeneratedRecords.findOrInsertEnchantment(
            enchants, dynamic, "gen_ench_c", 2, 10, 101, 0, lines);
        assertEquals("gen_ench_c", other.id);
        assertEquals(2, enchants.size());
    }

    @Test
    void enchantmentDedupSkipsContentRecordsAndEffectOrderMatters() {
        Map<String, EsmEnchantment> enchants = new LinkedHashMap<>();
        Set<String> dynamic = new HashSet<>();
        // Content-file record with identical stats, NOT in dynamicIds:
        // getRecord skips it (:249), so a new dynamic record inserts.
        EsmEnchantment content = new EsmEnchantment();
        content.id = "vanilla_ench";
        content.type = 2;
        content.cost = 10;
        content.charge = 100;
        content.flags = 0;
        content.effects.add(effect(0, 10, 5));
        content.effects.add(effect(1, 20, 3));
        enchants.put("vanilla_ench", content);

        List<EsmEffect> lines = List.of(effect(0, 10, 5), effect(1, 20, 3));
        EsmEnchantment made = GeneratedRecords.findOrInsertEnchantment(
            enchants, dynamic, "gen_ench_d", 2, 10, 100, 0, lines);
        assertEquals("gen_ench_d", made.id);
        assertEquals(2, enchants.size());

        // Reversed effect order is a mismatch (:254-261 pairwise), inserts.
        List<EsmEffect> reversed = List.of(effect(1, 20, 3), effect(0, 10, 5));
        EsmEnchantment rev = GeneratedRecords.findOrInsertEnchantment(
            enchants, dynamic, "gen_ench_e", 2, 10, 100, 0, reversed);
        assertEquals("gen_ench_e", rev.id);
        assertEquals(3, enchants.size());
    }

    @Test
    void potionFindOrInsertDedupsDynamicOnly() {
        // alchemy.cpp:239-281 @ f4bec41: equal name/script/weight/
        // value/flags/effects over dynamic potions only (:254-257).
        Map<String, EsmObject> objects = new LinkedHashMap<>();
        Set<String> dynamic = new HashSet<>();
        List<EsmEffect> lines = List.of(effect(0, 10, 5));

        EsmObject first = GeneratedRecords.findOrInsertPotion(
            objects, dynamic, "gen_potion_a", "Test Tonic", "", 0.5f, 25, 0, lines);
        assertEquals("gen_potion_a", first.id);
        assertEquals("ALCH", first.rec);
        assertEquals("Test Tonic", first.name);
        assertEquals(0.5f, first.weight);
        assertEquals(25, first.value);
        assertEquals(1, objects.size());

        EsmObject again = GeneratedRecords.findOrInsertPotion(
            objects, dynamic, "gen_potion_b", "Test Tonic", "", 0.5f, 25, 0, lines);
        assertSame(first, again);
        assertEquals(1, objects.size());

        // Value 26 != 25 misses on mValue (:250) and inserts new.
        EsmObject other = GeneratedRecords.findOrInsertPotion(
            objects, dynamic, "gen_potion_c", "Test Tonic", "", 0.5f, 26, 0, lines);
        assertEquals("gen_potion_c", other.id);
        assertEquals(2, objects.size());

        // A content potion never dedups (:256-257): distinct stats
        // (name "Content Tonic", weight 0.9, value 99, effect 2/30/7),
        // absent from dynamicIds, so the identical brew inserts anew
        // instead of returning the content record.
        EsmObject content = new EsmObject();
        content.id = "potion_tinz_01";
        content.rec = "ALCH";
        content.name = "Content Tonic";
        content.weight = 0.9f;
        content.value = 99;
        content.potionFlags = 0;
        content.effects.add(effect(2, 30, 7));
        objects.put("potion_tinz_01", content);
        EsmObject made = GeneratedRecords.findOrInsertPotion(
            objects, dynamic, "gen_potion_d", "Content Tonic", "", 0.9f, 99, 0,
            List.of(effect(2, 30, 7)));
        assertEquals("gen_potion_d", made.id);
        // a + c + content + d = 4 entries.
        assertEquals(4, objects.size());
    }

    @Test
    void spellsAlwaysInsertNew() {
        // spellcreationdialog.cpp:665 @ f4bec41: direct store insert,
        // no dedup lookup exists for spells. Two identical custom
        // spells are two records under two caller ids.
        Map<String, EsmSpell> spells = new LinkedHashMap<>();
        Set<String> dynamic = new HashSet<>();
        List<EsmEffect> lines = List.of(effect(0, 10, 5));

        EsmSpell first = GeneratedRecords.insertSpell(
            spells, dynamic, "gen_spell_a", "My Charm", 0, 12, 0, lines);
        EsmSpell second = GeneratedRecords.insertSpell(
            spells, dynamic, "gen_spell_b", "My Charm", 0, 12, 0, lines);
        assertEquals("gen_spell_a", first.id);
        assertEquals("gen_spell_b", second.id);
        assertEquals(12, first.storedCost);
        assertEquals(2, spells.size());
        assertTrue(dynamic.contains("gen_spell_a"));
        assertTrue(dynamic.contains("gen_spell_b"));
    }

    @Test
    void reusedNewIdThrowsOnInsertPath() {
        // esmstore.hpp:241-242 @ f4bec41: insert throws when the id
        // already exists. Dedup hits return before the guard, so the
        // throw needs a stat miss under a taken id.
        Map<String, EsmEnchantment> enchants = new LinkedHashMap<>();
        Set<String> dynamic = new HashSet<>();
        GeneratedRecords.findOrInsertEnchantment(
            enchants, dynamic, "gen_taken", 2, 10, 100, 0, List.of(effect(0, 10, 5)));
        // Same id, charge 200 (miss): guard fires.
        assertThrows(IllegalStateException.class, () -> GeneratedRecords.findOrInsertEnchantment(
            enchants, dynamic, "gen_taken", 2, 10, 200, 0, List.of(effect(0, 10, 5))));
        assertEquals(1, enchants.size());

        Map<String, EsmSpell> spells = new LinkedHashMap<>();
        Set<String> spellDynamic = new HashSet<>();
        GeneratedRecords.insertSpell(
            spells, spellDynamic, "gen_taken_spell", "S", 0, 1, 0, List.of());
        assertThrows(IllegalStateException.class, () -> GeneratedRecords.insertSpell(
            spells, spellDynamic, "GEN_TAKEN_SPELL", "S", 0, 1, 0, List.of()));
    }
}

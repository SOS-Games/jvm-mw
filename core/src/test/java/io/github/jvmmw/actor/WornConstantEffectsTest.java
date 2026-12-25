package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmEnchantment;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.ItemRefNum;
import io.github.jvmmw.esm.ItemUnit;
import io.github.jvmmw.esm.MagicRules;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Worn constant effects (activespells.cpp:312-349, 442-470 and
 * addEffects 52-73 @ f4bec41): grants key by physical worn unit,
 * land permanent while worn, and leave with reversal on unequip.
 */
class WornConstantEffectsTest {
    private static EsmMagicEffect mgef(int index, int flags) {
        EsmMagicEffect mgef = new EsmMagicEffect();
        mgef.index = index;
        mgef.id = "E" + index;
        mgef.flags = flags;
        return mgef;
    }

    private static EsmMagicEffect[] byIndex(EsmMagicEffect... rows) {
        EsmMagicEffect[] byIndex = new EsmMagicEffect[MagicRules.EFFECT_COUNT];
        for (EsmMagicEffect row : rows) {
            byIndex[row.index] = row;
        }
        return byIndex;
    }

    private static EsmEffect line(int effectId, int attribute, int range, int duration,
                                  int magnMin, int magnMax) {
        return new EsmEffect(effectId, -1, attribute, range, 0, duration, magnMin, magnMax);
    }

    private static EsmEnchantment enchant(int type, EsmEffect... lines) {
        EsmEnchantment enchantment = new EsmEnchantment();
        enchantment.type = type;
        enchantment.effects.addAll(List.of(lines));
        return enchantment;
    }

    private static EsmEnchantment constant(EsmEffect... lines) {
        return enchant(EsmEnchantment.CONSTANT_EFFECT, lines);
    }

    private static WornConstantEffects.WornUnit worn(String unitKey, String recordId,
                                                     EsmEnchantment enchantment) {
        return new WornConstantEffects.WornUnit(unitKey, recordId, enchantment);
    }

    private static ActorStats npcStats() {
        ActorStats stats = ActorStats.empty(true);
        for (int i = 0; i < stats.attributes.length; i++) {
            stats.attributes[i].setBase(40);
        }
        return stats;
    }

    private static List<WornConstantEffects.Grant> desired(WornConstantEffects.WornUnit... worn) {
        return WornConstantEffects.desired(List.of(worn));
    }

    @Test
    void constantGrantLandsPermanentPerUnit() {
        EsmMagicEffect[] byIndex = byIndex(mgef(90, 0));
        List<EffectInstance> list = new ArrayList<>();
        EsmEnchantment ench = constant(line(90, -1, 0, 0, 10, 10));
        var grants = desired(worn("refnum:7:-1", "Ring X", ench));
        assertEquals(1, grants.size());
        EffectInstances.refreshEquipmentUnits(list, null, "player", grants, byIndex, null);
        assertEquals(1, list.size());
        EffectInstance instance = list.get(0);
        assertTrue(instance.equipment);
        assertTrue(instance.permanent);
        assertEquals(-1f, instance.durationTotal, 0.0001f);
        assertEquals("refnum:7:-1", instance.itemRef);
        assertEquals("ring x", instance.sourceId);
        assertEquals(10f, EffectInstances.aggregate(list, 90, -1, -1), 0.0001f);
    }

    @Test
    void emptyWornSetLandsNothing() {
        EsmMagicEffect[] byIndex = byIndex(mgef(90, 0));
        List<EffectInstance> list = new ArrayList<>();
        assertTrue(WornConstantEffects.desired(List.of()).isEmpty());
        assertTrue(WornConstantEffects.desired(null).isEmpty());
        EffectInstances.refreshEquipmentUnits(list, null, "player", List.of(), byIndex, null);
        assertTrue(list.isEmpty());
        EffectInstances.refreshEquipmentUnits(list, null, "player", null, byIndex, null);
        assertTrue(list.isEmpty());
    }

    @Test
    void unequipRemovesWithReversalAndNeverExpiresByTime() {
        EsmMagicEffect[] byIndex = byIndex(mgef(79, MagicRules.FLAG_APPLIED_ONCE));
        List<EffectInstance> list = new ArrayList<>();
        ActorVitals vitals = ActorVitals.person();
        ActorStats stats = npcStats();
        EsmEnchantment ench = constant(line(79, 0, 0, 0, 10, 10));
        var grants = desired(worn("unit:3", "boots x", ench));
        EffectInstances.refreshEquipmentUnits(list, stats, "player", grants, byIndex, null);
        EffectInstances.tick(list, vitals, stats, 0f, true, null);
        assertEquals(50f, stats.attributes[0].getBase(), 0.0001f);
        // Permanent while worn: a long tick neither expires nor re-lands it.
        EffectInstances.tick(list, vitals, stats, 100f, true, null);
        assertEquals(1, list.size());
        assertEquals(50f, stats.attributes[0].getBase(), 0.0001f);
        // Unequip: group leaves and the base edit reverses.
        EffectInstances.refreshEquipmentUnits(list, stats, "player", List.of(), byIndex, null);
        assertTrue(list.isEmpty());
        assertEquals(40f, stats.attributes[0].getBase(), 0.0001f);
    }

    @Test
    void twoCopiesOfOneRecordStackByUnit() {
        EsmMagicEffect[] byIndex = byIndex(mgef(90, 0));
        List<EffectInstance> list = new ArrayList<>();
        EsmEnchantment ench = constant(line(90, -1, 0, 0, 10, 10));
        // Upstream keys on the item refnum (activespells.cpp:334-336):
        // both rings worn are two units and both groups aggregate.
        var grants = desired(
            worn("refnum:1:-1", "ring x", ench),
            worn("refnum:2:-1", "ring x", ench));
        assertEquals(2, grants.size());
        EffectInstances.refreshEquipmentUnits(list, null, "player", grants, byIndex, null);
        assertEquals(2, list.size());
        assertEquals(20f, EffectInstances.aggregate(list, 90, -1, -1), 0.0001f);
        // The same physical unit listed twice grants once.
        var doubled = desired(
            worn("refnum:1:-1", "ring x", ench),
            worn("refnum:1:-1", "ring x", ench));
        assertEquals(1, doubled.size());
        // Removing one copy leaves the other group live.
        EffectInstances.refreshEquipmentUnits(list, null, "player",
            desired(worn("refnum:1:-1", "ring x", ench)), byIndex, null);
        assertEquals(1, list.size());
        assertEquals("refnum:1:-1", list.get(0).itemRef);
    }

    @Test
    void twoRecordsGrantingOneEffectStack() {
        EsmMagicEffect[] byIndex = byIndex(mgef(90, 0));
        List<EffectInstance> list = new ArrayList<>();
        var grants = desired(
            worn("unit:1", "amulet a", constant(line(90, -1, 0, 0, 10, 10))),
            worn("unit:2", "ring b", constant(line(90, -1, 0, 0, 15, 15))));
        EffectInstances.refreshEquipmentUnits(list, null, "player", grants, byIndex, null);
        assertEquals(2, list.size());
        assertEquals(25f, EffectInstances.aggregate(list, 90, -1, -1), 0.0001f);
    }

    @Test
    void nonConstantEnchantmentsNeverGrant() {
        EsmEffect self = line(90, -1, 0, 0, 10, 10);
        var grants = desired(
            worn("unit:1", "blade a", enchant(EsmEnchantment.WHEN_STRIKES, self)),
            worn("unit:2", "wand b", enchant(EsmEnchantment.WHEN_USED, self)),
            worn("unit:3", "scroll c", enchant(EsmEnchantment.CAST_ONCE, self)),
            worn("unit:4", "plain d", null));
        assertTrue(grants.isEmpty());
        List<EffectInstance> list = new ArrayList<>();
        EffectInstances.refreshEquipmentUnits(list, null, "player", grants,
            byIndex(mgef(90, 0)), null);
        assertTrue(list.isEmpty());
    }

    @Test
    void onlySelfRangeLinesGrant() {
        EsmEnchantment ench = constant(
            line(90, -1, 2, 0, 10, 10),
            line(91, -1, 0, 0, 5, 5));
        var grants = desired(worn("unit:1", "robe x", ench));
        assertEquals(1, grants.size());
        assertEquals(1, grants.get(0).lines.size());
        assertEquals(91, grants.get(0).lines.get(0).effectId);
    }

    @Test
    void magnitudeRollsOnceAtLanding() {
        EsmMagicEffect[] byIndex = byIndex(mgef(80, 0));
        List<EffectInstance> list = new ArrayList<>();
        EsmEnchantment ench = constant(line(80, -1, 0, 0, 5, 15));
        var grants = desired(worn("unit:9", "belt x", ench));
        EffectInstances.refreshEquipmentUnits(list, null, "player", grants, byIndex, new Random(42));
        assertEquals(1, list.size());
        float rolled = list.get(0).lastRolled;
        assertTrue(rolled >= 5f && rolled <= 15f, "rolled " + rolled);
        // Still worn: refresh keeps the landed roll, no re-roll.
        EffectInstances.refreshEquipmentUnits(list, null, "player", grants, byIndex, new Random(7));
        assertEquals(1, list.size());
        assertEquals(rolled, list.get(0).lastRolled, 0.0001f);
    }

    @Test
    void continuousPermanentKindTicksByDtWhileWorn() {
        EsmMagicEffect[] byIndex = byIndex(mgef(75, 0));
        List<EffectInstance> list = new ArrayList<>();
        ActorVitals vitals = ActorVitals.person();
        vitals.health = 50f;
        EsmEnchantment ench = constant(line(75, -1, 0, 0, 2, 2));
        EffectInstances.refreshEquipmentUnits(list, null, "player",
            desired(worn("unit:5", "amulet x", ench)), byIndex, null);
        EffectInstances.tick(list, vitals, null, 1f, true, null);
        assertEquals(52f, vitals.health, 0.0001f);
        EffectInstances.tick(list, vitals, null, 1f, true, null);
        assertEquals(54f, vitals.health, 0.0001f);
        assertEquals(1, list.size());
    }

    @Test
    void legacyRecordMapRefreshLandsPermanent() {
        EsmMagicEffect[] byIndex = byIndex(mgef(80, 0));
        List<EffectInstance> list = new ArrayList<>();
        ActorVitals vitals = ActorVitals.person();
        Map<String, List<EsmEffect>> wornMap = Map.of("boots x",
            List.of(line(80, -1, 0, 0, 10, 10)));
        EffectInstances.refreshEquipment(list, null, "player", wornMap, byIndex, null);
        assertEquals(1, list.size());
        assertTrue(list.get(0).permanent);
        assertEquals("boots x", list.get(0).itemRef);
        EffectInstances.tick(list, vitals, null, 5f, true, null);
        assertEquals(1, list.size());
        EffectInstances.refreshEquipment(list, null, "player", Map.of(), byIndex, null);
        assertTrue(list.isEmpty());
    }

    @Test
    void fromUnitsResolvesRecordsAndKeysByRefNum() {
        EsmObject ring = new EsmObject();
        ring.id = "ring x";
        ring.enchantId = "ench_x";
        EsmEnchantment ench = constant(line(90, -1, 0, 0, 10, 10));
        Map<String, EsmEnchantment> enchants = Map.of("ench_x", ench);

        ItemUnit placed = new ItemUnit("ring x", ring, 1);
        placed.refNum = new ItemRefNum(4, -1);
        ItemUnit stocked = new ItemUnit(31L, "ring x", ring, 1);
        ItemUnit plain = new ItemUnit("rock", new EsmObject(), 1);

        assertEquals("refnum:4:-1", WornConstantEffects.unitKeyOf(placed));
        assertEquals("unit:31", WornConstantEffects.unitKeyOf(stocked));
        assertFalse(WornConstantEffects.unitKeyOf(plain).isEmpty());

        var units = WornConstantEffects.fromUnits(List.of(placed, stocked, plain),
            unit -> unit.obj, enchants::get);
        var grants = WornConstantEffects.desired(units);
        assertEquals(2, grants.size());
        assertEquals("refnum:4:-1", grants.get(0).unitKey);
        assertEquals("ring x", grants.get(0).recordId);
    }
}

package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.EsmSpell;
import io.github.jvmmw.esm.MagicRules;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Instance application, refresh, aggregates, recast check, and the pure tick. */
class EffectInstancesTest {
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

    private static EsmEffect line(int effectId, int range, int area, int duration, int magnMin, int magnMax) {
        return new EsmEffect(effectId, -1, -1, range, area, duration, magnMin, magnMax);
    }

    private static MagicRules.Caster caster() {
        return new MagicRules.Caster(40, 40, 1.0, 100);
    }

    private static MagicRules.Target selfTarget() {
        return new MagicRules.Target(40, 40, 1.0, 100, true);
    }

    private static EffectInstance live(int effectId, float lastRolled, String sourceId) {
        EffectInstance instance = new EffectInstance();
        instance.effectId = effectId;
        instance.skill = -1;
        instance.attribute = -1;
        instance.lastRolled = lastRolled;
        instance.sourceId = sourceId;
        instance.durationTotal = 10f;
        instance.timeLeft = 10f;
        return instance;
    }

    @Test
    void continuousDamageTicksAndExpires() {
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 0));
        List<EffectInstance> list = new ArrayList<>();
        ActorVitals vitals = ActorVitals.person();
        EffectInstances.applyLines(list, List.of(line(14, 0, 0, 10, 5, 5)), byIndex,
            "test spell", caster(), selfTarget(), new int[]{0}, new int[]{0});
        assertEquals(1, list.size());
        assertEquals(5f, list.get(0).lastRolled, 0.0001f);
        EffectInstances.tick(list, vitals, 1f, true);
        assertEquals(95f, vitals.health, 0.0001f);
        for (int i = 0; i < 9; i++) {
            EffectInstances.tick(list, vitals, 1f, true);
        }
        assertEquals(50f, vitals.health, 0.0001f);
        assertTrue(list.isEmpty());
        EffectInstances.tick(list, vitals, 1f, true);
        assertEquals(50f, vitals.health, 0.0001f);
    }

    @Test
    void appliedOnceLandsInFullAtDtZero() {
        EsmMagicEffect[] byIndex = byIndex(mgef(23, MagicRules.FLAG_APPLIED_ONCE));
        List<EffectInstance> list = new ArrayList<>();
        ActorVitals vitals = ActorVitals.person();
        EffectInstances.applyLines(list, List.of(line(23, 0, 0, 0, 7, 7)), byIndex,
            "test spell", caster(), selfTarget(), new int[]{0}, new int[]{0});
        EffectInstances.tick(list, vitals, 0f, true);
        assertEquals(93f, vitals.health, 0.0001f);
        assertTrue(list.isEmpty());
        EffectInstances.tick(list, vitals, 0f, true);
        assertEquals(93f, vitals.health, 0.0001f);
    }

    @Test
    void restoreHealsToCapAndExpires() {
        EsmMagicEffect[] byIndex = byIndex(mgef(75, 0));
        List<EffectInstance> list = new ArrayList<>();
        ActorVitals vitals = ActorVitals.person();
        vitals.health = 50f;
        EffectInstances.applyLines(list, List.of(line(75, 0, 0, 5, 10, 10)), byIndex,
            "test spell", caster(), selfTarget(), new int[]{0}, new int[]{0});
        EffectInstances.tick(list, vitals, 1f, true);
        assertEquals(60f, vitals.health, 0.0001f);
        EffectInstances.tick(list, vitals, 4f, true);
        assertEquals(100f, vitals.health, 0.0001f);
        assertTrue(list.isEmpty());
    }

    @Test
    void fortifyRaisesCapThenClampsOnExpiry() {
        EsmMagicEffect[] byIndex = byIndex(mgef(80, 0));
        List<EffectInstance> list = new ArrayList<>();
        ActorVitals vitals = ActorVitals.person();
        EffectInstances.applyLines(list, List.of(line(80, 0, 0, 10, 20, 20)), byIndex,
            "test spell", caster(), selfTarget(), new int[]{0}, new int[]{0});
        EffectInstances.tick(list, vitals, 1f, true);
        assertEquals(20f, vitals.bonusHealth, 0.0001f);
        assertEquals(120f, vitals.maxHealth(), 0.0001f);
        assertEquals(100f, vitals.health, 0.0001f);
        vitals.restore();
        assertEquals(120f, vitals.health, 0.0001f);
        EffectInstances.tick(list, vitals, 10f, true);
        assertEquals(0f, vitals.bonusHealth, 0.0001f);
        assertEquals(100f, vitals.maxHealth(), 0.0001f);
        assertEquals(100f, vitals.health, 0.0001f);
        assertTrue(list.isEmpty());
    }

    @Test
    void harmfulGateBlocksDamageButNotRestore() {
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 0), mgef(75, 0));
        ActorVitals vitals = ActorVitals.person();
        List<EffectInstance> damage = new ArrayList<>();
        EffectInstances.applyLines(damage, List.of(line(14, 0, 0, 10, 5, 5)), byIndex,
            "test spell", caster(), selfTarget(), new int[]{0}, new int[]{0});
        for (int i = 0; i < 10; i++) {
            EffectInstances.tick(damage, vitals, 1f, false);
        }
        assertEquals(100f, vitals.health, 0.0001f);
        assertTrue(damage.isEmpty());

        vitals.health = 50f;
        List<EffectInstance> restore = new ArrayList<>();
        EffectInstances.applyLines(restore, List.of(line(75, 0, 0, 5, 10, 10)), byIndex,
            "test spell", caster(), selfTarget(), new int[]{0}, new int[]{0});
        EffectInstances.tick(restore, vitals, 1f, false);
        assertEquals(60f, vitals.health, 0.0001f);
    }

    @Test
    void refreshesSameSourceAndStacksDifferentSources() {
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 0));
        List<EffectInstance> list = new ArrayList<>();
        ActorVitals vitals = ActorVitals.person();
        EffectInstances.applyLines(list, List.of(line(14, 0, 0, 30, 2, 2)), byIndex,
            "a", caster(), selfTarget(), new int[]{0}, new int[]{0});
        EffectInstances.tick(list, vitals, 5f, true);
        assertEquals(90f, vitals.health, 0.0001f);
        assertEquals(25f, list.get(0).timeLeft, 0.0001f);

        EffectInstances.applyLines(list, List.of(line(14, 0, 0, 30, 8, 8)), byIndex,
            "a", caster(), selfTarget(), new int[]{0}, new int[]{0});
        assertEquals(1, list.size());
        assertEquals(30f, list.get(0).timeLeft, 0.0001f);
        EffectInstances.tick(list, vitals, 1f, true);
        assertEquals(82f, vitals.health, 0.0001f);

        EffectInstances.applyLines(list, List.of(line(14, 0, 0, 30, 3, 3)), byIndex,
            "b", caster(), selfTarget(), new int[]{0}, new int[]{0});
        assertEquals(2, list.size());
        assertEquals(11f, EffectInstances.aggregate(list, 14, -1, -1), 0.0001f);
        EffectInstances.tick(list, vitals, 1f, true);
        assertEquals(71f, vitals.health, 0.0001f);
    }

    @Test
    void resistAtCreationScalesOrSkipsEntry() {
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 0));
        MagicRules.Target enemy = new MagicRules.Target(40, 40, 1.0, 100, false);

        List<EffectInstance> warded = new ArrayList<>();
        warded.add(live(90, 100f, "ward"));
        EffectInstances.applyLines(warded, List.of(line(14, 0, 0, 10, 10, 10)), byIndex,
            "test spell", caster(), enemy, new int[]{0}, new int[]{22});
        assertEquals(1, warded.size());

        List<EffectInstance> halfWarded = new ArrayList<>();
        halfWarded.add(live(90, 50f, "ward"));
        EffectInstances.applyLines(halfWarded, List.of(line(14, 0, 0, 10, 10, 10)), byIndex,
            "test spell", caster(), enemy, new int[]{0}, new int[]{22});
        assertEquals(2, halfWarded.size());
        assertEquals(5f, halfWarded.get(1).lastRolled, 0.0001f);
    }

    @Test
    void canRecastChecksLiveNonRecastableSource() {
        EsmMagicEffect[] byIndex = byIndex(
            mgef(14, MagicRules.FLAG_NON_RECASTABLE), mgef(75, 0));
        List<EffectInstance> list = new ArrayList<>();
        list.add(live(14, 5f, "test spell"));

        EsmSpell single = new EsmSpell();
        single.id = "test spell";
        single.effects.add(line(14, 0, 0, 10, 5, 5));
        assertFalse(EffectInstances.canRecast(list, single, byIndex));

        EsmSpell mixed = new EsmSpell();
        mixed.id = "test spell";
        mixed.effects.add(line(14, 0, 0, 10, 5, 5));
        mixed.effects.add(line(75, 0, 0, 5, 10, 10));
        assertTrue(EffectInstances.canRecast(list, mixed, byIndex));

        EsmSpell inactive = new EsmSpell();
        inactive.id = "other spell";
        inactive.effects.add(line(14, 0, 0, 10, 5, 5));
        assertTrue(EffectInstances.canRecast(list, inactive, byIndex));
    }
}

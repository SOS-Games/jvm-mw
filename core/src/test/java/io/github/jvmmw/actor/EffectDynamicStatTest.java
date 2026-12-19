package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.MagicRules;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Drain, absorb, and base-value dynamic kinds (spelleffects.cpp @ f4bec41). */
class EffectDynamicStatTest {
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

    private static EsmEffect line(int effectId, int duration, int magn) {
        return new EsmEffect(effectId, -1, -1, 0, 0, duration, magn, magn);
    }

    private static MagicRules.Caster caster() {
        return new MagicRules.Caster(40, 40, 1.0, 100);
    }

    private static MagicRules.Target selfTarget() {
        return new MagicRules.Target(40, 40, 1.0, 100, true);
    }

    private static ActorStats npcStats() {
        ActorStats stats = ActorStats.empty(true);
        for (int i = 0; i < stats.attributes.length; i++) {
            stats.attributes[i].setBase(40);
        }
        stats.skills[10].setBase(30);
        return stats;
    }

    // spelleffects.cpp:767-777 + removal 1118-1119 @ f4bec41: applied-once
    // Drain Health lands the full 10 once (100 -> 90) and expiry adds
    // the roll back (90 -> 100).
    @Test
    void drainHealthLandsOnceAndRestoresOnExpiry() {
        EsmMagicEffect[] byIndex = byIndex(mgef(18, MagicRules.FLAG_APPLIED_ONCE));
        List<EffectInstance> list = new ArrayList<>();
        ActorVitals vitals = ActorVitals.person();
        ActorStats stats = npcStats();
        EffectInstances.applyLines(list, List.of(line(18, 2, 10)), byIndex,
            "s", caster(), selfTarget(), new int[]{0}, new float[]{0f});
        EffectInstances.tick(list, vitals, stats, 0f, true, null);
        assertEquals(90f, vitals.health, 0.0001f);
        EffectInstances.tick(list, vitals, stats, 1f, true, null);
        assertEquals(90f, vitals.health, 0.0001f);
        EffectInstances.tick(list, vitals, stats, 1f, true, null);
        assertEquals(100f, vitals.health, 0.0001f);
        assertTrue(list.isEmpty());
    }

    // spelleffects.cpp:876-886 + removal 1120-1121 @ f4bec41: Absorb
    // Magicka 20 moves 50 -> 30 on the target and 10 -> 30 on the
    // carried caster, then expiry moves both back.
    @Test
    void absorbMagickaFeedsCarriedCaster() {
        EsmMagicEffect[] byIndex = byIndex(mgef(87, MagicRules.FLAG_APPLIED_ONCE));
        List<EffectInstance> list = new ArrayList<>();
        ActorVitals vitals = ActorVitals.person();
        ActorVitals casterVitals = ActorVitals.person();
        vitals.magicka = 50f;
        casterVitals.magicka = 10f;
        EffectInstances.applyLines(list, List.of(line(87, 2, 20)), byIndex,
            "s", caster(), selfTarget(), new int[]{0}, new float[]{0f});
        list.get(0).casterVitals = casterVitals;
        EffectInstances.tick(list, vitals, null, 0f, true, null);
        assertEquals(30f, vitals.magicka, 0.0001f);
        assertEquals(30f, casterVitals.magicka, 0.0001f);
        EffectInstances.tick(list, vitals, null, 1f, true, null);
        EffectInstances.tick(list, vitals, null, 1f, true, null);
        assertEquals(50f, vitals.magicka, 0.0001f);
        assertEquals(10f, casterVitals.magicka, 0.0001f);
        assertTrue(list.isEmpty());
    }

    // spelleffects.cpp:798-804 + removal 1124-1130 @ f4bec41: equipment
    // Fortify Health 20 edits base and current (100 -> 120), never the
    // bonus pool, and expiry reverses both (120 -> 100).
    @Test
    void baseFortifyHealthEditsBasePool() {
        EsmMagicEffect[] byIndex = byIndex(mgef(80, MagicRules.FLAG_APPLIED_ONCE));
        List<EffectInstance> list = new ArrayList<>();
        ActorVitals vitals = ActorVitals.person();
        EffectInstances.Ctx ctx = new EffectInstances.Ctx("self", "ring", false);
        ctx.equipment = true;
        EffectInstances.applyLinesEx(list, List.of(line(80, 2, 20)), byIndex,
            "ring", caster(), selfTarget(), new int[]{0}, new float[]{0f}, ctx);
        EffectInstances.tick(list, vitals, null, 0f, true, null);
        assertEquals(120f, vitals.baseHealth, 0.0001f);
        assertEquals(120f, vitals.health, 0.0001f);
        assertEquals(0f, vitals.bonusHealth, 0.0001f);
        EffectInstances.tick(list, vitals, null, 1f, true, null);
        EffectInstances.tick(list, vitals, null, 1f, true, null);
        assertEquals(100f, vitals.baseHealth, 0.0001f);
        assertEquals(100f, vitals.health, 0.0001f);
        assertTrue(list.isEmpty());
    }

    // spelleffects.cpp:723-729 @ f4bec41: spell-store Damage Skill 50 on
    // base 30 floors the base at 0 and never touches the damage pool.
    @Test
    void baseDamageSkillReducesBase() {
        EsmMagicEffect[] byIndex = byIndex(mgef(26, MagicRules.FLAG_APPLIED_ONCE));
        List<EffectInstance> list = new ArrayList<>();
        ActorVitals vitals = ActorVitals.person();
        ActorStats stats = npcStats();
        EffectInstances.Ctx ctx = new EffectInstances.Ctx("self", "", false);
        ctx.spellStore = true;
        EffectInstances.applyLinesEx(list,
            List.of(new EsmEffect(26, 10, -1, 0, 0, 2, 50, 50)), byIndex,
            "ability", caster(), selfTarget(), new int[]{0}, new float[]{0f}, ctx);
        EffectInstances.tick(list, vitals, stats, 0f, true, null);
        assertEquals(0f, stats.skills[10].getBase(), 0.0001f);
        assertEquals(0f, stats.skills[10].getDamage(), 0.0001f);
    }

    // spelleffects.cpp:898-908 + removal 1183-1189 @ f4bec41: Absorb
    // Attribute 12 drains the target (40 -> 28) and fortifies the
    // carried caster (40 -> 52); expiry restores both to 40.
    @Test
    void absorbAttributeFeedsCasterAndReverses() {
        EsmMagicEffect[] byIndex = byIndex(mgef(85, MagicRules.FLAG_APPLIED_ONCE));
        List<EffectInstance> list = new ArrayList<>();
        ActorVitals vitals = ActorVitals.person();
        ActorStats stats = npcStats();
        ActorStats casterStats = npcStats();
        EffectInstances.applyLines(list,
            List.of(new EsmEffect(85, -1, 0, 0, 0, 2, 12, 12)), byIndex,
            "s", caster(), selfTarget(), new int[]{0}, new float[]{0f});
        list.get(0).casterStats = casterStats;
        EffectInstances.tick(list, vitals, stats, 0f, true, null);
        assertEquals(28f, stats.modifiedAttribute(0), 0.0001f);
        assertEquals(52f, casterStats.modifiedAttribute(0), 0.0001f);
        EffectInstances.tick(list, vitals, stats, 1f, true, null);
        EffectInstances.tick(list, vitals, stats, 1f, true, null);
        assertEquals(40f, stats.modifiedAttribute(0), 0.0001f);
        assertEquals(40f, casterStats.modifiedAttribute(0), 0.0001f);
        assertTrue(list.isEmpty());
    }
}

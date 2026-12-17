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

    // OpenMW spelleffects.cpp:1354 @ f4bec41: continuous magnitudes re-roll
    // each tick (here a fixed roll of 42 in span 0..100, self target so no
    // resistance scaling); the null-rng path keeps the application roll.
    @Test
    void continuousKindsRerollEachTick() {
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 0));
        List<EffectInstance> list = new ArrayList<>();
        ActorVitals vitals = ActorVitals.person();
        EffectInstances.applyLines(list, List.of(line(14, 0, 0, 10, 0, 100)), byIndex,
            "test spell", caster(), selfTarget(), new int[]{0}, new int[]{0});
        java.util.Random fixed = new java.util.Random() {
            @Override
            public int nextInt(int bound) {
                return 42;
            }
        };
        EffectInstances.tick(list, vitals, 1f, true, fixed);
        assertEquals(58f, vitals.health, 0.0001f);
        assertEquals(42f, list.get(0).lastRolled, 0.0001f);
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

    private static EsmEffect attrLine(int effectId, int attribute, int duration, int magn) {
        return new EsmEffect(effectId, -1, attribute, 0, 0, duration, magn, magn);
    }

    private static EsmEffect skillLine(int effectId, int skill, int duration, int magn) {
        return new EsmEffect(effectId, skill, -1, 0, 0, duration, magn, magn);
    }

    private static ActorStats npcStats() {
        ActorStats stats = ActorStats.empty(true);
        for (int i = 0; i < stats.attributes.length; i++) {
            stats.attributes[i].setBase(40);
        }
        stats.skills[10].setBase(30);
        return stats;
    }

    // spelleffects.cpp:825-837 + removal 1147-1159 @ f4bec41: Fortify Attribute
    // writes the modifier pool once (applied once), expiry subtracts the roll.
    @Test
    void fortifyAttributeLandsOnceAndReverses() {
        EsmMagicEffect[] byIndex = byIndex(mgef(79, MagicRules.FLAG_APPLIED_ONCE));
        List<EffectInstance> list = new ArrayList<>();
        ActorVitals vitals = ActorVitals.person();
        ActorStats stats = npcStats();
        EffectInstances.applyLines(list, List.of(attrLine(79, 0, 3, 10)), byIndex,
            "s", caster(), selfTarget(), new int[]{0}, new int[]{0});
        EffectInstances.tick(list, vitals, stats, 0f, true, null);
        assertEquals(50f, stats.modifiedAttribute(0), 0.0001f);
        EffectInstances.tick(list, vitals, stats, 1f, true, null);
        EffectInstances.tick(list, vitals, stats, 1f, true, null);
        assertEquals(50f, stats.modifiedAttribute(0), 0.0001f);
        EffectInstances.tick(list, vitals, stats, 1f, true, null);
        assertEquals(40f, stats.modifiedAttribute(0), 0.0001f);
        assertEquals(0f, stats.attributes[0].getModifier(), 0.0001f);
        assertTrue(list.isEmpty());
    }

    // spelleffects.cpp:819-824 + removal 1145-1146: Drain Attribute fills the
    // damage pool once, expiry restores the roll out of it.
    @Test
    void drainAttributeDamagesPoolAndRestores() {
        EsmMagicEffect[] byIndex = byIndex(mgef(17, MagicRules.FLAG_APPLIED_ONCE));
        List<EffectInstance> list = new ArrayList<>();
        ActorVitals vitals = ActorVitals.person();
        ActorStats stats = npcStats();
        EffectInstances.applyLines(list, List.of(attrLine(17, 1, 2, 15)), byIndex,
            "s", caster(), selfTarget(), new int[]{0}, new int[]{0});
        EffectInstances.tick(list, vitals, stats, 0f, true, null);
        assertEquals(25f, stats.modifiedAttribute(1), 0.0001f);
        assertEquals(15f, stats.attributes[1].getDamage(), 0.0001f);
        EffectInstances.tick(list, vitals, stats, 1f, true, null);
        assertEquals(25f, stats.modifiedAttribute(1), 0.0001f);
        EffectInstances.tick(list, vitals, stats, 1f, true, null);
        assertEquals(40f, stats.modifiedAttribute(1), 0.0001f);
        assertEquals(0f, stats.attributes[1].getDamage(), 0.0001f);
    }

    // spelleffects.cpp:87-96: Damage Attribute caps the hit at the modified
    // value and the pool damage is permanent.
    @Test
    void damageAttributeCapsAtModifiedAndSticks() {
        EsmMagicEffect[] byIndex = byIndex(mgef(22, 0));
        List<EffectInstance> list = new ArrayList<>();
        ActorVitals vitals = ActorVitals.person();
        ActorStats stats = npcStats();
        EffectInstances.applyLines(list, List.of(attrLine(22, 2, 0, 55)), byIndex,
            "s", caster(), selfTarget(), new int[]{0}, new int[]{0});
        EffectInstances.tick(list, vitals, stats, 0f, true, null);
        assertEquals(0f, stats.modifiedAttribute(2), 0.0001f);
        assertEquals(40f, stats.attributes[2].getDamage(), 0.0001f);
        EffectInstances.tick(list, vitals, stats, 1f, true, null);
        assertEquals(40f, stats.attributes[2].getDamage(), 0.0001f);
    }

    // spelleffects.cpp:734-735 + 98-105: Restore Attribute lowers the damage pool.
    @Test
    void restoreAttributeReducesDamagePool() {
        EsmMagicEffect[] byIndex = byIndex(mgef(74, 0));
        List<EffectInstance> list = new ArrayList<>();
        ActorVitals vitals = ActorVitals.person();
        ActorStats stats = npcStats();
        stats.attributes[2].damage(30);
        EffectInstances.applyLines(list, List.of(attrLine(74, 2, 0, 10)), byIndex,
            "s", caster(), selfTarget(), new int[]{0}, new int[]{0});
        EffectInstances.tick(list, vitals, stats, 0f, true, null);
        assertEquals(20f, stats.attributes[2].getDamage(), 0.0001f);
        assertEquals(20f, stats.modifiedAttribute(2), 0.0001f);
    }

    // spelleffects.cpp:116-137: Damage Skill caps like Damage Attribute;
    // Restore Skill lowers the pool.
    @Test
    void damageSkillCapsAndRestoreSkillHeals() {
        EsmMagicEffect[] byIndex = byIndex(mgef(26, 0), mgef(78, 0));
        List<EffectInstance> list = new ArrayList<>();
        ActorVitals vitals = ActorVitals.person();
        ActorStats stats = npcStats();
        EffectInstances.applyLines(list, List.of(skillLine(26, 10, 0, 50)), byIndex,
            "s", caster(), selfTarget(), new int[]{0}, new int[]{0});
        EffectInstances.tick(list, vitals, stats, 0f, true, null);
        assertEquals(0f, stats.modifiedSkill(10), 0.0001f);
        assertEquals(30f, stats.skills[10].getDamage(), 0.0001f);
        EffectInstances.applyLines(list, List.of(skillLine(78, 10, 0, 5)), byIndex,
            "s", caster(), selfTarget(), new int[]{0}, new int[]{0});
        EffectInstances.tick(list, vitals, stats, 0f, true, null);
        assertEquals(25f, stats.skills[10].getDamage(), 0.0001f);
        assertEquals(5f, stats.modifiedSkill(10), 0.0001f);
    }

    // spelleffects.cpp:1251-1255: re-applying a landed applied-once effect
    // from the same source does not write the pools again; a new source does.
    @Test
    void fortifyRefreshDoesNotDoubleApply() {
        EsmMagicEffect[] byIndex = byIndex(mgef(79, MagicRules.FLAG_APPLIED_ONCE));
        List<EffectInstance> list = new ArrayList<>();
        ActorVitals vitals = ActorVitals.person();
        ActorStats stats = npcStats();
        EffectInstances.applyLines(list, List.of(attrLine(79, 0, 10, 10)), byIndex,
            "s", caster(), selfTarget(), new int[]{0}, new int[]{0});
        EffectInstances.tick(list, vitals, stats, 0f, true, null);
        assertEquals(50f, stats.modifiedAttribute(0), 0.0001f);
        EffectInstances.applyLines(list, List.of(attrLine(79, 0, 10, 10)), byIndex,
            "s", caster(), selfTarget(), new int[]{0}, new int[]{0});
        EffectInstances.tick(list, vitals, stats, 0f, true, null);
        assertEquals(50f, stats.modifiedAttribute(0), 0.0001f);
        assertEquals(10f, stats.attributes[0].getModifier(), 0.0001f);
        EffectInstances.applyLines(list, List.of(attrLine(79, 0, 10, 10)), byIndex,
            "other", caster(), selfTarget(), new int[]{0}, new int[]{0});
        EffectInstances.tick(list, vitals, stats, 0f, true, null);
        assertEquals(60f, stats.modifiedAttribute(0), 0.0001f);
    }

    // spelleffects.cpp:839-859: skill kinds skip creatures; attribute kinds land.
    @Test
    void creatureSkipsSkillKindsButNotAttributes() {
        EsmMagicEffect[] byIndex = byIndex(
            mgef(83, MagicRules.FLAG_APPLIED_ONCE), mgef(21, MagicRules.FLAG_APPLIED_ONCE),
            mgef(17, MagicRules.FLAG_APPLIED_ONCE));
        List<EffectInstance> list = new ArrayList<>();
        ActorVitals vitals = ActorVitals.person();
        ActorStats stats = ActorStats.empty(false);
        stats.attributes[1].setBase(40);
        stats.skills[10].setBase(30);
        EffectInstances.applyLines(list, List.of(skillLine(83, 10, 5, 15)), byIndex,
            "s", caster(), selfTarget(), new int[]{0}, new int[]{0});
        EffectInstances.applyLines(list, List.of(skillLine(21, 10, 5, 10)), byIndex,
            "s", caster(), selfTarget(), new int[]{0}, new int[]{0});
        EffectInstances.applyLines(list, List.of(attrLine(17, 1, 5, 15)), byIndex,
            "s", caster(), selfTarget(), new int[]{0}, new int[]{0});
        EffectInstances.tick(list, vitals, stats, 0f, true, null);
        assertEquals(30f, stats.modifiedSkill(10), 0.0001f);
        assertEquals(0f, stats.skills[10].getModifier(), 0.0001f);
        assertEquals(0f, stats.skills[10].getDamage(), 0.0001f);
        assertEquals(25f, stats.modifiedAttribute(1), 0.0001f);
    }

    // stat.cpp:149-158 via removal: expiring a fortify whose pool already
    // shrank converts the shortfall into damage.
    @Test
    void fortifyExpiryConvertsShortfallToDamage() {
        EsmMagicEffect[] byIndex = byIndex(mgef(79, MagicRules.FLAG_APPLIED_ONCE));
        List<EffectInstance> list = new ArrayList<>();
        ActorVitals vitals = ActorVitals.person();
        ActorStats stats = npcStats();
        EffectInstances.applyLines(list, List.of(attrLine(79, 0, 2, 20)), byIndex,
            "s", caster(), selfTarget(), new int[]{0}, new int[]{0});
        EffectInstances.tick(list, vitals, stats, 0f, true, null);
        assertEquals(60f, stats.modifiedAttribute(0), 0.0001f);
        stats.attributes[0].setModifier(5);
        EffectInstances.tick(list, vitals, stats, 1f, true, null);
        EffectInstances.tick(list, vitals, stats, 1f, true, null);
        assertEquals(0f, stats.attributes[0].getModifier(), 0.0001f);
        assertEquals(15f, stats.attributes[0].getDamage(), 0.0001f);
        assertEquals(25f, stats.modifiedAttribute(0), 0.0001f);
    }

    @Test
    void clearReversesLandedInstances() {
        EsmMagicEffect[] byIndex = byIndex(mgef(79, MagicRules.FLAG_APPLIED_ONCE));
        List<EffectInstance> list = new ArrayList<>();
        ActorVitals vitals = ActorVitals.person();
        ActorStats stats = npcStats();
        EffectInstances.applyLines(list, List.of(attrLine(79, 0, 100, 10)), byIndex,
            "s", caster(), selfTarget(), new int[]{0}, new int[]{0});
        EffectInstances.tick(list, vitals, stats, 0f, true, null);
        assertEquals(50f, stats.modifiedAttribute(0), 0.0001f);
        EffectInstances.clear(list, stats);
        assertTrue(list.isEmpty());
        assertEquals(40f, stats.modifiedAttribute(0), 0.0001f);
    }
}

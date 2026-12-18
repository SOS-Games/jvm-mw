package io.github.jvmmw.actor;

import io.github.jvmmw.esm.CombatRules;
import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.EsmSpell;
import io.github.jvmmw.esm.MagicRules;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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
            "test spell", caster(), selfTarget(), new int[]{0}, new float[]{0f});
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
            "test spell", caster(), selfTarget(), new int[]{0}, new float[]{0f});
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
            "test spell", caster(), selfTarget(), new int[]{0}, new float[]{0f});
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
            "test spell", caster(), selfTarget(), new int[]{0}, new float[]{0f});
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
            "test spell", caster(), selfTarget(), new int[]{0}, new float[]{0f});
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
            "test spell", caster(), selfTarget(), new int[]{0}, new float[]{0f});
        for (int i = 0; i < 10; i++) {
            EffectInstances.tick(damage, vitals, 1f, false);
        }
        assertEquals(100f, vitals.health, 0.0001f);
        assertTrue(damage.isEmpty());

        vitals.health = 50f;
        List<EffectInstance> restore = new ArrayList<>();
        EffectInstances.applyLines(restore, List.of(line(75, 0, 0, 5, 10, 10)), byIndex,
            "test spell", caster(), selfTarget(), new int[]{0}, new float[]{0f});
        EffectInstances.tick(restore, vitals, 1f, false);
        assertEquals(60f, vitals.health, 0.0001f);
    }

    @Test
    void refreshesSameSourceAndStacksDifferentSources() {
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 0));
        List<EffectInstance> list = new ArrayList<>();
        ActorVitals vitals = ActorVitals.person();
        EffectInstances.applyLines(list, List.of(line(14, 0, 0, 30, 2, 2)), byIndex,
            "a", caster(), selfTarget(), new int[]{0}, new float[]{0f});
        EffectInstances.tick(list, vitals, 5f, true);
        assertEquals(90f, vitals.health, 0.0001f);
        assertEquals(25f, list.get(0).timeLeft, 0.0001f);

        EffectInstances.applyLines(list, List.of(line(14, 0, 0, 30, 8, 8)), byIndex,
            "a", caster(), selfTarget(), new int[]{0}, new float[]{0f});
        assertEquals(1, list.size());
        assertEquals(30f, list.get(0).timeLeft, 0.0001f);
        EffectInstances.tick(list, vitals, 1f, true);
        assertEquals(82f, vitals.health, 0.0001f);

        EffectInstances.applyLines(list, List.of(line(14, 0, 0, 30, 3, 3)), byIndex,
            "b", caster(), selfTarget(), new int[]{0}, new float[]{0f});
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
            "test spell", caster(), enemy, new int[]{0}, new float[]{22f});
        assertEquals(1, warded.size());

        List<EffectInstance> halfWarded = new ArrayList<>();
        halfWarded.add(live(90, 50f, "ward"));
        EffectInstances.applyLines(halfWarded, List.of(line(14, 0, 0, 10, 10, 10)), byIndex,
            "test spell", caster(), enemy, new int[]{0}, new float[]{22f});
        assertEquals(2, halfWarded.size());
        assertEquals(5f, halfWarded.get(1).lastRolled, 0.0001f);
    }

    @Test
    void selfCastRollsResistance() {
        // Self-casts roll resistance too (spelleffects.cpp:369-375
        // @ f4bec41): x = (40 + 0.1*40) * 1.0 scaled by 50/100 = 22,
        // roll 22 meets it, so percent is the ward alone.
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 0), mgef(90, 0));
        MagicRules.Target selfCaster = new MagicRules.Target(40, 40, 1.0, 100, true);
        List<EffectInstance> fullWard = new ArrayList<>(List.of(live(90, 100, "ward")));
        EffectInstances.applyLines(fullWard, List.of(line(14, 0, 0, 0, 5, 5)), byIndex, "self",
            caster(), selfCaster, new int[]{0}, new float[]{22f});
        assertEquals(1, fullWard.size()); // percent 100: nothing created

        List<EffectInstance> halfWard = new ArrayList<>(List.of(live(90, 50, "ward")));
        EffectInstances.applyLines(halfWard, List.of(line(14, 0, 0, 0, 5, 5)), byIndex, "self",
            caster(), selfCaster, new int[]{0}, new float[]{22f});
        assertEquals(2.5f, halfWard.get(1).lastRolled, 1e-4); // percent 50 halves it
    }

    @Test
    void effectParamTruncatesOnMerge() {
        // magiceffects.cpp:19-23, 101-115 @ f4bec41: each merge truncates
        // the modifier to 1/1024 steps toward zero. 0.1f merges to
        // 102/1024; a second 0.1f merges to 204/1024 = 0.19921875.
        EffectParam param = new EffectParam();
        EffectParam tenth = new EffectParam();
        tenth.setModifier(0.1f);
        param.add(tenth);
        assertEquals(102f / 1024f, param.getModifier(), 1e-9);
        param.add(tenth);
        assertEquals(204f / 1024f, param.getModifier(), 1e-9);
        param.setBase(5);
        param.modifyBase(3);
        assertEquals(8, param.getBase());
        assertEquals(8f + 204f / 1024f, param.getMagnitude(), 1e-9);
        param.subtract(tenth); // 204/1024 - 0.1 truncates to 101/1024
        assertEquals(101f / 1024f, param.getModifier(), 1e-9);
    }

    @Test
    void magicEffectsStoreAggregatesWithTruncation() {
        // magiceffects.cpp:117-129 @ f4bec41: first insert untruncated,
        // merges truncated per add; absent kinds read zero.
        MagicEffects store = new MagicEffects();
        store.rebuildFrom(List.of(live(14, 0.1f, "a"), live(14, 0.1f, "b"), live(90, 50f, "ward")));
        assertEquals(204f / 1024f, store.magnitudeOf(14), 1e-9);
        assertEquals(50f, store.magnitudeOf(90), 1e-9);
        assertEquals(0f, store.magnitudeOf(75), 1e-9);
        assertEquals(0f, store.getOrDefault(75).getMagnitude(), 1e-9);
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
            "s", caster(), selfTarget(), new int[]{0}, new float[]{0f});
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
            "s", caster(), selfTarget(), new int[]{0}, new float[]{0f});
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
            "s", caster(), selfTarget(), new int[]{0}, new float[]{0f});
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
            "s", caster(), selfTarget(), new int[]{0}, new float[]{0f});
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
            "s", caster(), selfTarget(), new int[]{0}, new float[]{0f});
        EffectInstances.tick(list, vitals, stats, 0f, true, null);
        assertEquals(0f, stats.modifiedSkill(10), 0.0001f);
        assertEquals(30f, stats.skills[10].getDamage(), 0.0001f);
        EffectInstances.applyLines(list, List.of(skillLine(78, 10, 0, 5)), byIndex,
            "s", caster(), selfTarget(), new int[]{0}, new float[]{0f});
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
            "s", caster(), selfTarget(), new int[]{0}, new float[]{0f});
        EffectInstances.tick(list, vitals, stats, 0f, true, null);
        assertEquals(50f, stats.modifiedAttribute(0), 0.0001f);
        EffectInstances.applyLines(list, List.of(attrLine(79, 0, 10, 10)), byIndex,
            "s", caster(), selfTarget(), new int[]{0}, new float[]{0f});
        EffectInstances.tick(list, vitals, stats, 0f, true, null);
        assertEquals(50f, stats.modifiedAttribute(0), 0.0001f);
        assertEquals(10f, stats.attributes[0].getModifier(), 0.0001f);
        EffectInstances.applyLines(list, List.of(attrLine(79, 0, 10, 10)), byIndex,
            "other", caster(), selfTarget(), new int[]{0}, new float[]{0f});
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
            "s", caster(), selfTarget(), new int[]{0}, new float[]{0f});
        EffectInstances.applyLines(list, List.of(skillLine(21, 10, 5, 10)), byIndex,
            "s", caster(), selfTarget(), new int[]{0}, new float[]{0f});
        EffectInstances.applyLines(list, List.of(attrLine(17, 1, 5, 15)), byIndex,
            "s", caster(), selfTarget(), new int[]{0}, new float[]{0f});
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
            "s", caster(), selfTarget(), new int[]{0}, new float[]{0f});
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
            "s", caster(), selfTarget(), new int[]{0}, new float[]{0f});
        EffectInstances.tick(list, vitals, stats, 0f, true, null);
        assertEquals(50f, stats.modifiedAttribute(0), 0.0001f);
        EffectInstances.clear(list, stats);
        assertTrue(list.isEmpty());
        assertEquals(40f, stats.modifiedAttribute(0), 0.0001f);
    }

    // activespells.cpp:487-512 @ f4bec41: a temporary re-application merges
    // only the line indexes the live group does not carry yet.
    @Test
    void mergeAppendsMissingLinesOnly() {
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 0), mgef(15, 0), mgef(16, 0));
        List<EffectInstance> list = new ArrayList<>();
        EffectInstances.Ctx ctx = new EffectInstances.Ctx("caster a", "", true);
        EffectInstances.applyLinesEx(list, List.of(line(14, 0, 0, 10, 5, 5), line(15, 0, 0, 10, 5, 5)),
            byIndex, "spell x", caster(), selfTarget(), new int[]{0, 0}, new float[]{0f, 0f}, ctx);
        assertEquals(2, list.size());
        EffectInstance fire = list.get(0);
        fire.timeLeft = 3f;
        EffectInstances.applyLinesEx(list, List.of(line(16, 0, 0, 10, 5, 5)),
            byIndex, "spell x", caster(), selfTarget(), new int[]{0}, new float[]{0f}, ctx);
        assertEquals(3, list.size());
        assertTrue(list.get(0) == fire);
        assertEquals(3f, fire.timeLeft, 0.0001f);
        assertEquals(16, list.get(2).effectId);
        assertEquals("caster a", list.get(2).casterRef);
    }

    // activespells.cpp:505-510 @ f4bec41: a clashing temporary re-application
    // zeroes the old group (it expires next tick) and lands fresh lines.
    @Test
    void mergeClashExpiresOldGroup() {
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 0));
        List<EffectInstance> list = new ArrayList<>();
        ActorVitals vitals = ActorVitals.person();
        EffectInstances.Ctx ctx = new EffectInstances.Ctx("caster a", "", true);
        EffectInstances.applyLinesEx(list, List.of(line(14, 0, 0, 10, 5, 5)), byIndex,
            "spell x", caster(), selfTarget(), new int[]{0}, new float[]{0f}, ctx);
        EffectInstance old = list.get(0);
        EffectInstances.applyLinesEx(list, List.of(line(14, 0, 0, 10, 7, 7)), byIndex,
            "spell x", caster(), selfTarget(), new int[]{0}, new float[]{0f}, ctx);
        assertEquals(2, list.size());
        assertEquals(0f, old.timeLeft, 0.0001f);
        EffectInstances.tick(list, vitals, 0.1f, true);
        assertEquals(1, list.size());
        assertTrue(list.get(0) != old);
        assertEquals(7f, list.get(0).lastRolled, 0.0001f);
    }

    // activespells.cpp:503-504 @ f4bec41: a non-temporary re-application
    // against a live group is dropped entirely.
    @Test
    void nonTemporaryKeepsExistingGroup() {
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 0));
        List<EffectInstance> list = new ArrayList<>();
        EffectInstances.Ctx ctx = new EffectInstances.Ctx("caster a", "", false);
        EffectInstances.applyLinesEx(list, List.of(line(14, 0, 0, 10, 5, 5)), byIndex,
            "spell x", caster(), selfTarget(), new int[]{0}, new float[]{0f}, ctx);
        EffectInstances.applyLinesEx(list, List.of(line(14, 0, 0, 10, 5, 9)), byIndex,
            "spell x", caster(), selfTarget(), new int[]{4}, new float[]{0f}, ctx);
        assertEquals(1, list.size());
        assertEquals(5f, list.get(0).lastRolled, 0.0001f);
    }

    // spellcasting.cpp:375,450 @ f4bec41: potions and ingredients stack.
    @Test
    void stackableAlwaysAddsGroup() {
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 0));
        List<EffectInstance> list = new ArrayList<>();
        EffectInstances.Ctx ctx = new EffectInstances.Ctx("player", "", true);
        ctx.stackable = true;
        for (int drink = 0; drink < 2; drink++) {
            EffectInstances.applyLinesEx(list, List.of(line(14, 0, 0, 10, 5, 5)), byIndex,
                "potion x", caster(), selfTarget(), new int[]{0}, new float[]{0f}, ctx);
        }
        assertEquals(2, list.size());
    }

    // activespells.cpp:667-670 @ f4bec41: purge by caster removes only
    // that caster's groups and reverses landed writes.
    @Test
    void purgeByCasterReversesAndSparesOthers() {
        EsmMagicEffect[] byIndex = byIndex(mgef(79, MagicRules.FLAG_APPLIED_ONCE), mgef(14, 0));
        List<EffectInstance> list = new ArrayList<>();
        ActorVitals vitals = ActorVitals.person();
        ActorStats stats = npcStats();
        EffectInstances.applyLinesEx(list, List.of(attrLine(79, 0, 100, 10)), byIndex,
            "spell x", caster(), selfTarget(), new int[]{0}, new float[]{0f},
            new EffectInstances.Ctx("caster a", "", true));
        EffectInstances.applyLinesEx(list, List.of(line(14, 0, 0, 10, 5, 5)), byIndex,
            "spell y", caster(), selfTarget(), new int[]{0}, new float[]{0f},
            new EffectInstances.Ctx("caster b", "", true));
        EffectInstances.tick(list, vitals, stats, 0f, true, null);
        assertEquals(50f, stats.modifiedAttribute(0), 0.0001f);
        assertEquals(1, EffectInstances.purgeByCaster(list, "caster a", stats));
        assertEquals(40f, stats.modifiedAttribute(0), 0.0001f);
        assertEquals(1, list.size());
        assertEquals("caster b", list.get(0).casterRef);
    }

    // activespells.cpp:644-647 @ f4bec41: remove by source spell id.
    @Test
    void removeBySourceSpellId() {
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 0), mgef(15, 0));
        List<EffectInstance> list = new ArrayList<>();
        EffectInstances.applyLinesEx(list, List.of(line(14, 0, 0, 10, 5, 5)), byIndex,
            "spell x", caster(), selfTarget(), new int[]{0}, new float[]{0f},
            new EffectInstances.Ctx("caster a", "", true));
        EffectInstances.applyLinesEx(list, List.of(line(15, 0, 0, 10, 5, 5)), byIndex,
            "spell y", caster(), selfTarget(), new int[]{0}, new float[]{0f},
            new EffectInstances.Ctx("caster a", "", true));
        assertEquals(1, EffectInstances.removeEffectsBySourceSpellId(list, "SPELL X", null));
        assertEquals(1, list.size());
        assertEquals("spell y", list.get(0).sourceId);
    }

    // activespells.cpp:654-665 @ f4bec41: purgeEffect skips unlanded
    // applied-once instances (Flag_Applied predicate), takes landed ones.
    @Test
    void purgeEffectLandedGate() {
        EsmMagicEffect[] byIndex = byIndex(mgef(23, MagicRules.FLAG_APPLIED_ONCE));
        List<EffectInstance> list = new ArrayList<>();
        ActorVitals vitals = ActorVitals.person();
        EffectInstances.applyLines(list, List.of(line(23, 0, 0, 5, 7, 7)), byIndex,
            "cure x", caster(), selfTarget(), new int[]{0}, new float[]{0f});
        assertEquals(0, EffectInstances.purgeEffect(list, 23, -1, -1, null));
        EffectInstances.tick(list, vitals, 0f, true);
        assertEquals(1, EffectInstances.purgeEffect(list, 23, -1, -1, null));
        assertTrue(list.isEmpty());
    }

    // activespells.cpp:312-349 @ f4bec41: worn constant effects land once
    // per item and leave with the item.
    @Test
    void equipmentRefreshAddRemove() {
        EsmMagicEffect[] byIndex = byIndex(mgef(80, 0));
        List<EffectInstance> list = new ArrayList<>();
        Map<String, List<EsmEffect>> worn = Map.of("boots x", List.of(line(80, 0, 0, 0, 10, 10)));
        EffectInstances.refreshEquipment(list, null, "player", worn, byIndex, null);
        assertEquals(1, list.size());
        assertTrue(list.get(0).equipment);
        assertEquals("boots x", list.get(0).itemRef);
        EffectInstances.refreshEquipment(list, null, "player", worn, byIndex, null);
        assertEquals(1, list.size());
        EffectInstances.refreshEquipment(list, null, "player", Map.of(), byIndex, null);
        assertTrue(list.isEmpty());
    }

    // activespells.cpp:245-262, 298-310 @ f4bec41: spell-store grants land
    // for abilities and leave when the record is a plain spell again.
    @Test
    void spellStoreRefreshAddRemove() {
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 0));
        List<EffectInstance> list = new ArrayList<>();
        EsmSpell ability = new EsmSpell();
        ability.id = "test ability";
        ability.type = EsmSpell.TYPE_ABILITY;
        ability.effects.add(line(14, 0, 0, 10, 5, 5));
        Map<String, EsmSpell> known = new HashMap<>();
        known.put("test ability", ability);
        EffectInstances.refreshSpellStore(list, null, "player", known, byIndex, null);
        assertEquals(1, list.size());
        assertTrue(list.get(0).spellStore);
        assertTrue(list.get(0).ignoreResistances);
        ability.type = EsmSpell.TYPE_SPELL;
        EffectInstances.refreshSpellStore(list, null, "player", known, byIndex, null);
        assertTrue(list.isEmpty());
    }

    // spelleffects.cpp:370-389 @ f4bec41: protections scale the stored
    // range every tick, compounding against live totals. Expected
    // percent comes from MagicRules (covered in MagicRulesTest); this
    // test pins the compounding wiring with resist rolls of 0.
    @Test
    void perTickResistanceScalesRange() {
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 0), mgef(MagicRules.EFFECT_RESIST_FIRE, 0));
        List<EffectInstance> list = new ArrayList<>();
        ActorVitals vitals = ActorVitals.person();
        ActorStats stats = npcStats();
        EffectInstance ward = live(MagicRules.EFFECT_RESIST_FIRE, 50f, "ward");
        ward.magnMin = 50;
        ward.magnMax = 50;
        ward.magnMinF = 50f;
        ward.magnMaxF = 50f;
        list.add(ward);
        EffectInstances.applyLinesEx(list, List.of(line(14, 0, 0, 10, 0, 100)), byIndex,
            "fire x", caster(), selfTarget(), new int[]{0}, new float[]{100f},
            new EffectInstances.Ctx("caster a", "", true));
        EffectInstance fire = list.get(1);
        assertEquals(100f, fire.magnMaxF, 0.0001f);
        double percent = MagicRules.resistancePercent(14, MagicRules.resistanceAttr(list, 14), false,
            stats.modifiedAttribute(2), stats.modifiedAttribute(7),
            CombatRules.fatigueTerm(vitals.fatigue, vitals.baseFatigue), 100.0, 0);
        double multiplier = 1.0 - percent / 100.0;
        java.util.Random zeros = new java.util.Random() {
            @Override
            public int nextInt(int bound) {
                return 0;
            }
        };
        EffectInstances.tick(list, vitals, stats, 1f, true, zeros);
        assertEquals(100f * multiplier, fire.magnMaxF, 0.01f);
        EffectInstances.tick(list, vitals, stats, 1f, true, zeros);
        assertEquals(100f * multiplier * multiplier, fire.magnMaxF, 0.01f);
        assertEquals(100.0, fire.casterUncapped, 0.0001f);
    }

    // spelleffects.cpp:448-453 @ f4bec41: cure kinds purge their kind.
    @Test
    void curePoisonAndParalyzationPurge() {
        EsmMagicEffect[] byIndex = byIndex(mgef(27, 0), mgef(45, 0),
            mgef(72, MagicRules.FLAG_APPLIED_ONCE), mgef(73, MagicRules.FLAG_APPLIED_ONCE));
        List<EffectInstance> poisoned = new ArrayList<>();
        ActorVitals vitals = ActorVitals.person();
        EffectInstances.applyLines(poisoned, List.of(line(27, 0, 0, 10, 5, 5)), byIndex,
            "poison x", caster(), selfTarget(), new int[]{0}, new float[]{0f});
        EffectInstances.applyLines(poisoned, List.of(line(72, 0, 0, 0, 1, 1)), byIndex,
            "cure x", caster(), selfTarget(), new int[]{0}, new float[]{0f});
        EffectInstances.tick(poisoned, vitals, null, 0f, true, null, id -> null, 0f);
        assertTrue(poisoned.isEmpty());
        List<EffectInstance> paralyzed = new ArrayList<>();
        EffectInstances.applyLines(paralyzed, List.of(line(45, 0, 0, 10, 5, 5)), byIndex,
            "paralyze x", caster(), selfTarget(), new int[]{0}, new float[]{0f});
        EffectInstances.applyLines(paralyzed, List.of(line(73, 0, 0, 0, 1, 1)), byIndex,
            "cure x", caster(), selfTarget(), new int[]{0}, new float[]{0f});
        EffectInstances.tick(paralyzed, vitals, null, 0f, true, null, id -> null, 0f);
        assertTrue(paralyzed.isEmpty());
    }

    // spelleffects.cpp:439-444 @ f4bec41: cure common disease purges
    // spell-store groups of disease type; without a resolver it cannot.
    @Test
    void cureCommonPurgesSpellStoreByType() {
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 0), mgef(69, MagicRules.FLAG_APPLIED_ONCE));
        EsmSpell disease = new EsmSpell();
        disease.id = "disease x";
        disease.type = EsmSpell.TYPE_DISEASE;
        disease.effects.add(line(14, 0, 0, 10, 5, 5));
        Map<String, EsmSpell> known = Map.of("disease x", disease);
        Map<String, Integer> types = Map.of("disease x", EsmSpell.TYPE_DISEASE);
        List<EffectInstance> list = new ArrayList<>();
        ActorVitals vitals = ActorVitals.person();
        EffectInstances.refreshSpellStore(list, null, "player", known, byIndex, null);
        assertEquals(1, list.size());
        EffectInstances.applyLines(list, List.of(line(69, 0, 0, 0, 1, 1)), byIndex,
            "cure x", caster(), selfTarget(), new int[]{0}, new float[]{0f});
        EffectInstances.tick(list, vitals, null, 0f, true, null, types::get, 0f);
        assertTrue(list.isEmpty());
        List<EffectInstance> unresolved = new ArrayList<>();
        EffectInstances.refreshSpellStore(unresolved, null, "player", known, byIndex, null);
        EffectInstances.applyLines(unresolved, List.of(line(69, 0, 0, 0, 1, 1)), byIndex,
            "cure x", caster(), selfTarget(), new int[]{0}, new float[]{0f});
        EffectInstances.tick(unresolved, vitals, null, 0f, true, null);
        assertEquals(1, unresolved.size());
        assertEquals("disease x", unresolved.get(0).sourceId);
    }

    // spelleffects.cpp:454-469 @ f4bec41: dispel rolls once per
    // temporary plain-spell group against its magnitude.
    @Test
    void dispelRemovesGroupsOnSuccessRoll() {
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 0), mgef(57, MagicRules.FLAG_APPLIED_ONCE));
        List<EffectInstance> list = new ArrayList<>();
        ActorVitals vitals = ActorVitals.person();
        EffectInstances.applyLinesEx(list, List.of(line(14, 0, 0, 10, 5, 5)), byIndex,
            "spell x", caster(), selfTarget(), new int[]{0}, new float[]{0f},
            new EffectInstances.Ctx("caster a", "", true));
        EffectInstances.applyLines(list, List.of(line(57, 0, 0, 0, 50, 50)), byIndex,
            "dispel x", caster(), selfTarget(), new int[]{0}, new float[]{0f});
        java.util.Random zeros = new java.util.Random() {
            @Override
            public int nextInt(int bound) {
                return 0;
            }
        };
        EffectInstances.tick(list, vitals, null, 0f, true, zeros, id -> EsmSpell.TYPE_SPELL, 0f);
        assertTrue(list.isEmpty());
        // A zero-magnitude dispel amounts to nothing and purges nothing.
        List<EffectInstance> kept = new ArrayList<>();
        EffectInstances.applyLinesEx(kept, List.of(line(14, 0, 0, 10, 5, 5)), byIndex,
            "spell x", caster(), selfTarget(), new int[]{0}, new float[]{0f},
            new EffectInstances.Ctx("caster a", "", true));
        EffectInstances.applyLines(kept, List.of(line(57, 0, 0, 0, 0, 0)), byIndex,
            "dispel x", caster(), selfTarget(), new int[]{0}, new float[]{0f});
        EffectInstances.tick(kept, vitals, null, 0f, true, zeros, id -> EsmSpell.TYPE_SPELL, 0f);
        assertEquals(1, kept.size());
        assertEquals("spell x", kept.get(0).sourceId);
    }

    // spelleffects.cpp:750-766 @ f4bec41: sun damage scales by the
    // caller-provided daylight factor; zero scale is a no-op.
    @Test
    void sunDamageScales() {
        EsmMagicEffect[] byIndex = byIndex(mgef(135, 0));
        EffectInstances.Ctx ctx = new EffectInstances.Ctx("caster a", "", true);
        ctx.ignoreResistances = true;
        List<EffectInstance> list = new ArrayList<>();
        ActorVitals vitals = ActorVitals.person();
        EffectInstances.applyLinesEx(list, List.of(line(135, 0, 0, 10, 10, 10)), byIndex,
            "sun x", caster(), selfTarget(), new int[]{0}, new float[]{0f}, ctx);
        EffectInstances.tick(list, vitals, null, 1f, true, null, id -> null, 0.5f);
        assertEquals(95f, vitals.health, 0.0001f);
        List<EffectInstance> shaded = new ArrayList<>();
        ActorVitals shadedVitals = ActorVitals.person();
        EffectInstances.applyLinesEx(shaded, List.of(line(135, 0, 0, 10, 10, 10)), byIndex,
            "sun x", caster(), selfTarget(), new int[]{0}, new float[]{0f}, ctx);
        EffectInstances.tick(shaded, shadedVitals, null, 1f, true, null, id -> null, 0f);
        assertEquals(100f, shadedVitals.health, 0.0001f);
    }

    // spelleffects.cpp:825-837 @ f4bec41: equipment and spell-store
    // fortifies edit the base pool, and expiry subtracts from base.
    @Test
    void fortifyEquipmentEditsBase() {
        EsmMagicEffect[] byIndex = byIndex(mgef(79, MagicRules.FLAG_APPLIED_ONCE));
        List<EffectInstance> list = new ArrayList<>();
        ActorVitals vitals = ActorVitals.person();
        ActorStats stats = npcStats();
        EffectInstances.Ctx ctx = new EffectInstances.Ctx("player", "boots x", false);
        ctx.equipment = true;
        EffectInstances.applyLinesEx(list, List.of(attrLine(79, 0, 100, 10)), byIndex,
            "boots x", caster(), selfTarget(), new int[]{0}, new float[]{0f}, ctx);
        EffectInstances.tick(list, vitals, stats, 0f, true, null);
        assertEquals(50f, stats.attributes[0].getBase(), 0.0001f);
        assertEquals(0f, stats.attributes[0].getModifier(), 0.0001f);
        assertEquals(50f, stats.modifiedAttribute(0), 0.0001f);
        EffectInstances.tick(list, vitals, stats, 100f, true, null);
        assertTrue(list.isEmpty());
        assertEquals(40f, stats.attributes[0].getBase(), 0.0001f);
        assertEquals(40f, stats.modifiedAttribute(0), 0.0001f);
    }
}

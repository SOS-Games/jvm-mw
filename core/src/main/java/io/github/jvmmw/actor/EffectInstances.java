package io.github.jvmmw.actor;

import io.github.jvmmw.esm.CombatRules;
import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.EsmSpell;
import io.github.jvmmw.esm.MagicRules;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Live-effect storage operations: landing effect lines on one
 * actor's list with refresh-not-stack semantics, and the pure
 * tick that moves {@link ActorVitals} pools over time. Every
 * actor owns one list; this class holds no state of its own.
 * A tick allocates nothing.
 */
public final class EffectInstances {
    private EffectInstances() {
    }

    /**
     * Lands effect lines on {@code list}. Magnitude rolls once per
     * application, then scales by the resistance multiplier unless
     * the kind has no resistance entry; self-casts roll resistance
     * too (spelleffects.cpp:369-375 @ f4bec41). OpenMW skips
     * resistance only via Flag_Ignore_Resistances on spell-store
     * effects, which lands with the activespells pass. A zero
     * multiplier creates nothing. An entry with the same
     * effect, skill, attribute, and source refreshes in place; a
     * different source coexists. {@code magnitudeRolls} and
     * {@code resistRolls} run parallel to {@code lines}; missing
     * entries read as 0.
     */
    public static void applyLines(List<EffectInstance> list, List<EsmEffect> lines,
                                  EsmMagicEffect[] mgefs, String sourceId,
                                  MagicRules.Caster caster, MagicRules.Target target,
                                  int[] magnitudeRolls, float[] resistRolls) {
        if (list == null || lines == null) {
            return;
        }
        String source = sourceId == null ? "" : sourceId.toLowerCase(Locale.ROOT);
        double casterUncapped = caster == null ? 100.0 : caster.uncappedChance;
        double targetWillpower = target == null ? 0.0 : target.willpower;
        double targetLuck = target == null ? 0.0 : target.luck;
        double targetFatigueTerm = target == null ? 1.0 : target.fatigueTerm;
        Ctx ctx = new Ctx();
        for (int i = 0; i < lines.size(); i++) {
            EsmEffect line = lines.get(i);
            EsmMagicEffect mgef = MagicRules.mgefAt(mgefs, line.effectId);
            if (mgef == null) {
                continue;
            }
            int magnitudeRoll = magnitudeRolls != null && i < magnitudeRolls.length ? magnitudeRolls[i] : 0;
            float resistRoll = resistRolls != null && i < resistRolls.length ? resistRolls[i] : 0;
            Rolled rolled = rollLine(list, line, mgef, magnitudeRoll, resistRoll, false,
                casterUncapped, targetWillpower, targetLuck, targetFatigueTerm);
            if (rolled.skip) {
                continue;
            }
            EffectInstance existing = find(list, line.effectId, line.skill, line.attribute, source);
            // OpenMW spelleffects.cpp:1251-1255 @ f4bec41: a landed applied-once effect
            // ignores later applications, so a refresh keeps its roll and only
            // restarts the clock. Re-rolling here would double-apply the pools.
            boolean keepLanded = existing != null && existing.appliedOnceDone
                && (mgef.flags & MagicRules.FLAG_APPLIED_ONCE) != 0;
            if (existing == null) {
                list.add(newInstance(line, mgef, source, ctx, rolled, casterUncapped));
            } else {
                fillInstance(existing, line, mgef, source, ctx, rolled, casterUncapped, keepLanded);
            }
        }
    }

    /**
     * OpenMW ActiveSpellParams identity (activespells.cpp:487-512 @ f4bec41):
     * who cast it, from what item, and the temporary, stackable,
     * equipment, and spell-store flags. Defaults match a landed spell.
     */
    public static final class Ctx {
        public String casterRef = "";
        public String itemRef = "";
        public boolean temporary = true;
        public boolean stackable;
        public boolean equipment;
        public boolean spellStore;
        public boolean ignoreResistances;
        /** Permanent while live (upstream mDuration -1): never expires by time, only by removal. */
        public boolean permanent;

        public Ctx() {
        }

        public Ctx(String casterRef, String itemRef, boolean temporary) {
            this.casterRef = casterRef == null ? "" : casterRef.toLowerCase(Locale.ROOT);
            this.itemRef = itemRef == null ? "" : itemRef.toLowerCase(Locale.ROOT);
            this.temporary = temporary;
        }
    }

    /**
     * Lands lines with OpenMW addToSpells merge semantics
     * (activespells.cpp:487-512 @ f4bec41). A live group with the
     * same source, caster, and item absorbs a non-temporary
     * re-application untouched; a temporary one merges only the
     * line indexes it does not already carry, and on any clash the
     * old group expires this tick with reversal while the new
     * lines land fresh. Stackable applications always add a new
     * group. Line identity here is effect, skill, and attribute,
     * standing in for OpenMW's per-line effect index.
     */
    public static void applyLinesEx(List<EffectInstance> list, List<EsmEffect> lines,
                                    EsmMagicEffect[] mgefs, String sourceId,
                                    MagicRules.Caster caster, MagicRules.Target target,
                                    int[] magnitudeRolls, float[] resistRolls, Ctx ctx) {
        if (list == null || lines == null) {
            return;
        }
        if (ctx == null) {
            ctx = new Ctx();
        }
        String source = sourceId == null ? "" : sourceId.toLowerCase(Locale.ROOT);
        String casterRef = ctx.casterRef == null ? "" : ctx.casterRef.toLowerCase(Locale.ROOT);
        String itemRef = ctx.itemRef == null ? "" : ctx.itemRef.toLowerCase(Locale.ROOT);
        Ctx normalized = new Ctx(casterRef, itemRef, ctx.temporary);
        normalized.stackable = ctx.stackable;
        normalized.equipment = ctx.equipment;
        normalized.spellStore = ctx.spellStore;
        normalized.ignoreResistances = ctx.ignoreResistances;
        normalized.permanent = ctx.permanent;
        double casterUncapped = caster == null ? 100.0 : caster.uncappedChance;
        double targetWillpower = target == null ? 0.0 : target.willpower;
        double targetLuck = target == null ? 0.0 : target.luck;
        double targetFatigueTerm = target == null ? 1.0 : target.fatigueTerm;
        List<EffectInstance> candidates = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            EsmEffect line = lines.get(i);
            EsmMagicEffect mgef = MagicRules.mgefAt(mgefs, line.effectId);
            if (mgef == null) {
                continue;
            }
            int magnitudeRoll = magnitudeRolls != null && i < magnitudeRolls.length ? magnitudeRolls[i] : 0;
            float resistRoll = resistRolls != null && i < resistRolls.length ? resistRolls[i] : 0;
            Rolled rolled = rollLine(list, line, mgef, magnitudeRoll, resistRoll,
                normalized.ignoreResistances,
                casterUncapped, targetWillpower, targetLuck, targetFatigueTerm);
            if (rolled.skip) {
                continue;
            }
            candidates.add(newInstance(line, mgef, source, normalized, rolled, casterUncapped));
        }
        if (candidates.isEmpty()) {
            return;
        }
        List<EffectInstance> group = new ArrayList<>();
        for (EffectInstance instance : list) {
            if (instance != null && source.equals(instance.sourceId)
                && casterRef.equals(instance.casterRef) && itemRef.equals(instance.itemRef)) {
                group.add(instance);
            }
        }
        if (!group.isEmpty() && !normalized.stackable) {
            if (!normalized.temporary) {
                return;
            }
            boolean clash = false;
            for (EffectInstance candidate : candidates) {
                for (EffectInstance instance : group) {
                    if (sameIndex(candidate, instance)) {
                        clash = true;
                        break;
                    }
                }
                if (clash) {
                    break;
                }
            }
            if (!clash) {
                for (EffectInstance candidate : candidates) {
                    boolean present = false;
                    for (EffectInstance instance : group) {
                        if (sameIndex(candidate, instance)) {
                            present = true;
                            break;
                        }
                    }
                    if (!present) {
                        list.add(candidate);
                    }
                }
                return;
            }
            for (EffectInstance instance : group) {
                instance.timeLeft = 0f;
            }
        }
        list.addAll(candidates);
    }

    private static boolean sameIndex(EffectInstance a, EffectInstance b) {
        return a.effectId == b.effectId && a.skill == b.skill && a.attribute == b.attribute;
    }

    private static final class Rolled {
        float magnitude;
        float multiplier = 1f;
        boolean skip;
    }

    /** One application-frame roll: magnitude, then resistance scaling (spelleffects.cpp:369-389 @ f4bec41). */
    private static Rolled rollLine(List<EffectInstance> list, EsmEffect line, EsmMagicEffect mgef,
                                   int magnitudeRoll, float resistRoll, boolean ignoreResistances,
                                   double casterUncapped, double targetWillpower, double targetLuck,
                                   double targetFatigueTerm) {
        Rolled rolled = new Rolled();
        rolled.magnitude = MagicRules.magnitudeFor(line, mgef, magnitudeRoll);
        if (!ignoreResistances && MagicRules.hasResistEntry(line.effectId)) {
            boolean noMagnitude = (mgef.flags & MagicRules.FLAG_NO_MAGNITUDE) != 0;
            double percent = MagicRules.resistancePercent(line.effectId,
                MagicRules.resistanceAttr(list, line.effectId), noMagnitude,
                targetWillpower, targetLuck, targetFatigueTerm, casterUncapped, resistRoll);
            double multiplier = 1.0 - percent / 100.0;
            if (multiplier == 0.0) {
                rolled.skip = true;
                return rolled;
            }
            rolled.multiplier = (float) multiplier;
            rolled.magnitude = (float) (rolled.magnitude * multiplier);
        }
        return rolled;
    }

    private static EffectInstance newInstance(EsmEffect line, EsmMagicEffect mgef, String source,
                                              Ctx ctx, Rolled rolled, double casterUncapped) {
        EffectInstance instance = new EffectInstance();
        fillInstance(instance, line, mgef, source, ctx, rolled, casterUncapped, false);
        return instance;
    }

    private static void fillInstance(EffectInstance instance, EsmEffect line, EsmMagicEffect mgef,
                                     String source, Ctx ctx, Rolled rolled, double casterUncapped,
                                     boolean keepLanded) {
        instance.effectId = line.effectId;
        instance.skill = line.skill;
        instance.attribute = line.attribute;
        instance.magnMin = line.magnMin;
        instance.magnMax = line.magnMax;
        instance.magnMinF = line.magnMin;
        instance.magnMaxF = line.magnMax;
        if (!keepLanded) {
            instance.lastRolled = rolled.magnitude;
            instance.resistMultiplier = rolled.multiplier;
            instance.appliedOnceDone = false;
        }
        instance.flags = mgef.flags;
        instance.harmful = (mgef.flags & MagicRules.FLAG_HARMFUL) != 0;
        instance.sourceId = source;
        // Permanent grants (equipment, spell store) carry upstream
        // mDuration -1 (activespells.cpp:69-70 @ f4bec41): the line
        // duration is ignored and only removal ends them. The -1 pair
        // is the same permanent sentinel StuntedMagickaDuration reads;
        // the tick branches on the permanent flag, not the clock.
        instance.permanent = ctx.permanent;
        instance.durationTotal = ctx.permanent ? -1f
            : (mgef.flags & MagicRules.FLAG_NO_DURATION) != 0 ? 1f : line.duration;
        instance.timeLeft = instance.durationTotal;
        instance.casterRef = ctx.casterRef;
        instance.itemRef = ctx.itemRef;
        instance.temporary = ctx.temporary;
        instance.stackable = ctx.stackable;
        instance.equipment = ctx.equipment;
        instance.spellStore = ctx.spellStore;
        instance.ignoreResistances = ctx.ignoreResistances;
        instance.casterUncapped = (float) casterUncapped;
    }

    private static EffectInstance find(List<EffectInstance> list, int effectId, int skill,
                                       int attribute, String sourceId) {
        for (EffectInstance instance : list) {
            if (instance != null
                && instance.effectId == effectId
                && instance.skill == skill
                && instance.attribute == attribute
                && sourceId.equals(instance.sourceId)) {
                return instance;
            }
        }
        return null;
    }

    /**
     * One tick over {@code list}. Fortify bonuses recompute from
     * the live aggregates first and again after expiry, with pools
     * clamped to the fortified maxima both times. Damage kinds
     * move pools only while {@code harmfulOn} holds; restore kinds
     * always heal. A {@code dt} of 0 lands applied-once kinds in
     * full and continuous kinds not at all.
     */
    public static void tick(List<EffectInstance> list, ActorVitals vitals, float dt, boolean harmfulOn) {
        tick(list, vitals, dt, harmfulOn, null);
    }

    /**
     * Tick with per-tick re-rolls for continuous kinds.
     * OpenMW spelleffects.cpp:1354 @ f4bec41 re-rolls the magnitude on
     * every application frame; continuous kinds here re-roll each
     * tick against the resistance multiplier fixed at application,
     * and passive aggregates read the fresh roll. A null rng keeps
     * the rolled-once behavior. Applied-once kinds never re-roll.
     */
    public static void tick(List<EffectInstance> list, ActorVitals vitals, float dt, boolean harmfulOn,
                            java.util.Random rng) {
        tick(list, vitals, null, dt, harmfulOn, rng);
    }

    /**
     * Tick with attribute and skill pools. A null {@code stats} skips
     * the attribute and skill kinds (the vitals-only behavior). Landed
     * drain, fortify, and absorb instances reverse their pool writes
     * once when they expire, per removeMagicEffect.
     */
    public static void tick(List<EffectInstance> list, ActorVitals vitals, ActorStats stats, float dt,
                            boolean harmfulOn, java.util.Random rng) {
        tick(list, vitals, stats, dt, harmfulOn, rng, null, 0f);
    }

    /**
     * Tick with spell-type lookup and sun scale for the cure, dispel,
     * and sun-damage kinds (spelleffects.cpp:439-469 and 750-766
     * @ f4bec41). A null {@code spellTypes} disables type-based purges;
     * a zero {@code sunScale} makes sun damage a no-op.
     */
    public static void tick(List<EffectInstance> list, ActorVitals vitals, ActorStats stats, float dt,
                            boolean harmfulOn, java.util.Random rng,
                            java.util.function.Function<String, Integer> spellTypes, float sunScale) {
        if (list == null) {
            return;
        }
        recomputeBonuses(list, vitals);
        List<EffectInstance> cureLanded = null;
        List<Float> cureAmounts = null;
        for (int i = 0; i < list.size(); i++) {
            EffectInstance instance = list.get(i);
            if (instance == null) {
                continue;
            }
            boolean appliedOnce = (instance.flags & MagicRules.FLAG_APPLIED_ONCE) != 0;
            // Zero-duration kinds land in full once, like the wrapper's
            // duration==0 path (spelleffects.cpp:1360 @ f4bec41).
            boolean onceKind = appliedOnce || (!instance.permanent && instance.durationTotal <= 0f);
            boolean pending = onceKind && !instance.appliedOnceDone;
            float rolled = instance.lastRolled;
            if (rng != null && !appliedOnce) {
                boolean recomputed = false;
                // OpenMW spelleffects.cpp:370-389 @ f4bec41: protections run
                // every tick and scale the stored magnitude range by this
                // tick's resistance multiplier, against live totals.
                if (stats != null && vitals != null && !instance.ignoreResistances
                    && MagicRules.hasResistEntry(instance.effectId)
                    && (instance.flags & MagicRules.FLAG_NO_MAGNITUDE) == 0) {
                    if (instance.magnMaxF == 0f && instance.magnMax != 0) {
                        instance.magnMinF = instance.magnMin;
                        instance.magnMaxF = instance.magnMax;
                    }
                    double willpower = stats.modifiedAttribute(2);
                    double luck = stats.modifiedAttribute(7);
                    double fatigueTerm = CombatRules.fatigueTerm(vitals.fatigue, vitals.baseFatigue);
                    double percent = MagicRules.resistancePercent(instance.effectId,
                        MagicRules.resistanceAttr(list, instance.effectId), false,
                        willpower, luck, fatigueTerm, instance.casterUncapped, rng.nextInt(100));
                    double multiplier = 1.0 - percent / 100.0;
                    recomputed = true;
                    if (multiplier == 0.0) {
                        instance.timeLeft = 0f;
                        rolled = 0f;
                        instance.lastRolled = 0f;
                    } else {
                        instance.magnMinF *= (float) multiplier;
                        instance.magnMaxF *= (float) multiplier;
                        int spanF = Math.max(0, Math.round(instance.magnMaxF - instance.magnMinF));
                        rolled = instance.magnMinF + (spanF == 0 ? 0 : rng.nextInt(spanF + 1));
                        instance.lastRolled = rolled;
                    }
                }
                if (!recomputed) {
                    int span = Math.max(0, instance.magnMax - instance.magnMin);
                    float fresh = instance.magnMin + (span == 0 ? 0 : rng.nextInt(span + 1));
                    rolled = fresh * instance.resistMultiplier;
                    instance.lastRolled = rolled;
                }
            }
            // OpenMW spelleffects.cpp:1251-1255 @ f4bec41: a landed applied-once
            // effect is not applied again while it stays active.
            float amount = onceKind && !pending ? 0f
                : MagicRules.tickAmount(rolled, dt,
                    instance.permanent ? Float.POSITIVE_INFINITY : instance.timeLeft, pending);
            if (amount != 0f && isCureKind(instance.effectId)) {
                // Cure and dispel purges run after the apply loop so list
                // removals cannot shift the iteration (spelleffects.cpp:439-469).
                if (cureLanded == null) {
                    cureLanded = new ArrayList<>();
                    cureAmounts = new ArrayList<>();
                }
                cureLanded.add(instance);
                cureAmounts.add(amount);
            } else if (vitals != null && amount != 0f) {
                applyKind(instance, vitals, stats, amount, harmfulOn, sunScale);
            }
            if (pending) {
                instance.appliedOnceDone = true;
            }
        }
        if (cureLanded != null) {
            for (int c = 0; c < cureLanded.size(); c++) {
                EffectInstance cure = cureLanded.get(c);
                if (containsIdentity(list, cure)) {
                    purgeForCure(list, cure, stats, spellTypes, rng, cureAmounts.get(c));
                }
            }
        }
        for (int i = list.size() - 1; i >= 0; i--) {
            EffectInstance instance = list.get(i);
            if (instance == null) {
                list.remove(i);
                continue;
            }
            if (instance.permanent) {
                continue;
            }
            instance.timeLeft = Math.max(0f, instance.timeLeft - dt);
            if (instance.timeLeft <= 0f) {
                if ((vitals != null || stats != null) && instance.appliedOnceDone) {
                    reverseKind(instance, stats, vitals);
                }
                list.remove(i);
            }
        }
        recomputeBonuses(list, vitals);
    }

    private static void applyKind(EffectInstance instance, ActorVitals vitals, ActorStats stats, float amount,
                                  boolean harmfulOn, float sunScale) {
        switch (instance.effectId) {
            case MagicRules.EFFECT_FIRE_DAMAGE, MagicRules.EFFECT_SHOCK_DAMAGE,
                 MagicRules.EFFECT_FROST_DAMAGE, MagicRules.EFFECT_DAMAGE_HEALTH,
                 MagicRules.EFFECT_POISON -> {
                if (harmfulOn) {
                    // spelleffects.cpp:702-703 @ f4bec41: base-value sources
                    // (abilities, equipment) reduce the base pool instead.
                    if (affectsBaseValues(instance)) {
                        modDynamicStat(vitals, 0, -amount);
                    } else {
                        vitals.damage(amount);
                    }
                }
            }
            case MagicRules.EFFECT_DAMAGE_MAGICKA -> {
                if (harmfulOn) {
                    if (affectsBaseValues(instance)) {
                        modDynamicStat(vitals, 1, -amount);
                    } else {
                        vitals.magicka = Math.max(0f, vitals.magicka - amount);
                    }
                }
            }
            case MagicRules.EFFECT_DAMAGE_FATIGUE -> {
                if (harmfulOn) {
                    if (affectsBaseValues(instance)) {
                        modDynamicStat(vitals, 2, -amount);
                    } else {
                        vitals.fatigue = Math.max(0f, vitals.fatigue - amount);
                    }
                }
            }
            // spelleffects.cpp:767-797 @ f4bec41: drains may take the
            // pool below zero; expiry adds the roll back (see reverseKind).
            case MagicRules.EFFECT_DRAIN_HEALTH -> {
                if (harmfulOn) {
                    adjustDynamicStat(vitals, 0, -amount, true);
                }
            }
            case MagicRules.EFFECT_DRAIN_MAGICKA -> {
                if (harmfulOn) {
                    adjustDynamicStat(vitals, 1, -amount, true);
                }
            }
            case MagicRules.EFFECT_DRAIN_FATIGUE -> {
                if (harmfulOn) {
                    adjustDynamicStat(vitals, 2, -amount, true);
                }
            }
            // spelleffects.cpp:862-897 @ f4bec41: absorb drains the target
            // and feeds the caster the same amount when one is carried.
            case MagicRules.EFFECT_ABSORB_HEALTH -> {
                if (harmfulOn) {
                    adjustDynamicStat(vitals, 0, -amount, false);
                    if (instance.casterVitals != null) {
                        adjustDynamicStat(instance.casterVitals, 0, amount, false);
                    }
                }
            }
            case MagicRules.EFFECT_ABSORB_MAGICKA -> {
                if (harmfulOn) {
                    adjustDynamicStat(vitals, 1, -amount, false);
                    if (instance.casterVitals != null) {
                        adjustDynamicStat(instance.casterVitals, 1, amount, false);
                    }
                }
            }
            case MagicRules.EFFECT_ABSORB_FATIGUE -> {
                if (harmfulOn) {
                    adjustDynamicStat(vitals, 2, -amount, false);
                    if (instance.casterVitals != null) {
                        adjustDynamicStat(instance.casterVitals, 2, amount, false);
                    }
                }
            }
            // spelleffects.cpp:798-818 @ f4bec41: base-value fortifies edit
            // base plus current; temporary fortifies feed the bonus pool
            // in recomputeBonuses instead (see sumKind exclusion below).
            case MagicRules.EFFECT_FORTIFY_HEALTH -> {
                if (affectsBaseValues(instance)) {
                    modDynamicStat(vitals, 0, amount);
                }
            }
            case MagicRules.EFFECT_FORTIFY_MAGICKA -> {
                if (affectsBaseValues(instance)) {
                    modDynamicStat(vitals, 1, amount);
                }
            }
            case MagicRules.EFFECT_FORTIFY_FATIGUE -> {
                if (affectsBaseValues(instance)) {
                    modDynamicStat(vitals, 2, amount);
                }
            }
            case MagicRules.EFFECT_SUN_DAMAGE -> {
                // spelleffects.cpp:750-766 @ f4bec41: exterior daylight
                // only; the caller folds visibility into sunScale.
                if (harmfulOn && sunScale > 0f) {
                    vitals.damage(amount * sunScale);
                }
            }
            case MagicRules.EFFECT_RESTORE_HEALTH -> {
                if (amount > 0f) {
                    vitals.health = Math.min(vitals.maxHealth(), vitals.health + amount);
                }
            }
            case MagicRules.EFFECT_RESTORE_MAGICKA -> {
                if (amount > 0f) {
                    vitals.magicka = Math.min(vitals.maxMagicka(), vitals.magicka + amount);
                }
            }
            case MagicRules.EFFECT_RESTORE_FATIGUE -> {
                if (amount > 0f) {
                    vitals.fatigue = Math.min(vitals.maxFatigue(), vitals.fatigue + amount);
                }
            }
            case MagicRules.EFFECT_DAMAGE_ATTRIBUTE -> {
                if (harmfulOn && stats != null) {
                    damageAttribute(instance, stats, amount);
                }
            }
            case MagicRules.EFFECT_DRAIN_ATTRIBUTE -> {
                if (harmfulOn && stats != null) {
                    AttributeValue pool = attributePool(stats, instance.attribute);
                    if (pool != null) {
                        pool.damage(amount);
                    }
                }
            }
            case MagicRules.EFFECT_FORTIFY_ATTRIBUTE -> {
                if (stats != null) {
                    if (instance.spellStore || instance.equipment) {
                        // spelleffects.cpp:825-837 @ f4bec41: abilities and
                        // equipment edit base values (not for drain kinds).
                        AttributeValue pool = attributePool(stats, instance.attribute);
                        if (pool != null) {
                            pool.setBase(pool.getBase() + amount);
                        }
                    } else {
                        fortifyAttribute(instance, stats, amount);
                    }
                }
            }
            case MagicRules.EFFECT_RESTORE_ATTRIBUTE -> {
                if (stats != null) {
                    restoreAttribute(instance, stats, amount);
                }
            }
            case MagicRules.EFFECT_ABSORB_ATTRIBUTE -> {
                // spelleffects.cpp:898-908 @ f4bec41: target drains, caster
                // fortifies when a caster pool is carried on the instance.
                if (harmfulOn && stats != null) {
                    AttributeValue pool = attributePool(stats, instance.attribute);
                    if (pool != null) {
                        pool.damage(amount);
                    }
                }
                if (harmfulOn && instance.casterStats != null) {
                    fortifyAttribute(instance, instance.casterStats, amount);
                }
            }
            case MagicRules.EFFECT_DAMAGE_SKILL -> {
                if (harmfulOn && stats != null && stats.npcKind) {
                    // spelleffects.cpp:723-729 @ f4bec41: base-value sources
                    // reduce the base skill, floored at zero.
                    if (affectsBaseValues(instance)) {
                        SkillValue pool = skillPool(stats, instance.skill);
                        if (pool != null) {
                            pool.setBase(Math.max(0f, pool.getBase() - amount));
                        }
                    } else {
                        damageSkill(instance, stats, amount);
                    }
                }
            }
            case MagicRules.EFFECT_DRAIN_SKILL -> {
                if (harmfulOn && stats != null && stats.npcKind) {
                    SkillValue pool = skillPool(stats, instance.skill);
                    if (pool != null) {
                        pool.damage(amount);
                    }
                }
            }
            case MagicRules.EFFECT_FORTIFY_SKILL -> {
                if (stats != null && stats.npcKind) {
                    if (instance.spellStore || instance.equipment) {
                        // spelleffects.cpp:845-858 @ f4bec41: base-value branch.
                        SkillValue pool = skillPool(stats, instance.skill);
                        if (pool != null) {
                            pool.setBase(pool.getBase() + amount);
                        }
                    } else {
                        fortifySkill(instance, stats, amount);
                    }
                }
            }
            case MagicRules.EFFECT_RESTORE_SKILL -> {
                if (stats != null && stats.npcKind) {
                    restoreSkill(instance, stats, amount);
                }
            }
            case MagicRules.EFFECT_ABSORB_SKILL -> {
                // spelleffects.cpp:909-920 @ f4bec41: both sides need an
                // NPC-kind pool (target drain, caster fortify).
                if (harmfulOn && stats != null && stats.npcKind) {
                    SkillValue pool = skillPool(stats, instance.skill);
                    if (pool != null) {
                        pool.damage(amount);
                    }
                }
                if (harmfulOn && instance.casterStats != null && instance.casterStats.npcKind) {
                    fortifySkill(instance, instance.casterStats, amount);
                }
            }
            default -> {
                // Fortify pool kinds feed the bonus recompute; resist, weakness,
                // shield, silence, and sound are passive aggregates.
            }
        }
    }

    private static boolean isCureKind(int effectId) {
        return effectId == MagicRules.EFFECT_CURE_POISON
            || effectId == MagicRules.EFFECT_CURE_PARALYZATION
            || effectId == MagicRules.EFFECT_CURE_CORPRUS_DISEASE
            || effectId == MagicRules.EFFECT_CURE_COMMON_DISEASE
            || effectId == MagicRules.EFFECT_CURE_BLIGHT_DISEASE
            || effectId == MagicRules.EFFECT_REMOVE_CURSE
            || effectId == MagicRules.EFFECT_DISPEL;
    }

    private static boolean containsIdentity(List<EffectInstance> list, EffectInstance needle) {
        for (EffectInstance instance : list) {
            if (instance == needle) {
                return true;
            }
        }
        return false;
    }

    /** OpenMW spelleffects.cpp:439-469 @ f4bec41: cure and dispel purges for one landed cure instance. */
    private static void purgeForCure(List<EffectInstance> list, EffectInstance cure, ActorStats stats,
                                     java.util.function.Function<String, Integer> spellTypes,
                                     java.util.Random rng, float amount) {
        switch (cure.effectId) {
            case MagicRules.EFFECT_CURE_POISON ->
                purgeEffect(list, MagicRules.EFFECT_POISON, -1, -1, stats);
            case MagicRules.EFFECT_CURE_PARALYZATION ->
                purgeEffect(list, MagicRules.EFFECT_PARALYZE, -1, -1, stats);
            case MagicRules.EFFECT_CURE_CORPRUS_DISEASE ->
                purgeEffect(list, MagicRules.EFFECT_CORPRUS, -1, -1, stats);
            case MagicRules.EFFECT_CURE_COMMON_DISEASE ->
                purgeSpellStoreType(list, stats, spellTypes, EsmSpell.TYPE_DISEASE);
            case MagicRules.EFFECT_CURE_BLIGHT_DISEASE ->
                purgeSpellStoreType(list, stats, spellTypes, EsmSpell.TYPE_BLIGHT);
            case MagicRules.EFFECT_REMOVE_CURSE ->
                purgeSpellStoreType(list, stats, spellTypes, EsmSpell.TYPE_CURSE);
            case MagicRules.EFFECT_DISPEL ->
                purgeDispel(list, stats, spellTypes, rng, amount);
            default -> {
            }
        }
    }

    /** Removes spell-store instances whose source spell has the given type (spelleffects.cpp:412-426 @ f4bec41). */
    private static void purgeSpellStoreType(List<EffectInstance> list, ActorStats stats,
                                            java.util.function.Function<String, Integer> spellTypes, int type) {
        if (spellTypes == null) {
            return;
        }
        for (int i = list.size() - 1; i >= 0; i--) {
            EffectInstance instance = list.get(i);
            if (instance != null && instance.spellStore) {
                Integer spellType = spellTypes.apply(instance.sourceId);
                if (spellType != null && spellType == type) {
                    if (stats != null && instance.appliedOnceDone) {
                        reverseKind(instance, stats);
                    }
                    list.remove(i);
                }
            }
        }
    }

    /** Dispel: each temporary plain-spell group rolls once against the magnitude (spelleffects.cpp:454-469 @ f4bec41). */
    private static void purgeDispel(List<EffectInstance> list, ActorStats stats,
                                    java.util.function.Function<String, Integer> spellTypes,
                                    java.util.Random rng, float magnitude) {
        if (spellTypes == null || rng == null) {
            return;
        }
        List<String> rolledGroups = new ArrayList<>();
        for (int i = list.size() - 1; i >= 0; i--) {
            EffectInstance instance = list.get(i);
            if (instance == null || !instance.temporary || instance.spellStore || instance.equipment) {
                continue;
            }
            Integer spellType = spellTypes.apply(instance.sourceId);
            if (spellType == null || spellType != EsmSpell.TYPE_SPELL) {
                continue;
            }
            String groupKey = instance.sourceId + "\0" + instance.casterRef + "\0" + instance.itemRef;
            if (rolledGroups.contains(groupKey)) {
                continue;
            }
            rolledGroups.add(groupKey);
            if (rng.nextInt(100) < magnitude) {
                for (int j = list.size() - 1; j >= 0; j--) {
                    EffectInstance group = list.get(j);
                    if (group != null && instance.sourceId.equals(group.sourceId)
                        && instance.casterRef.equals(group.casterRef)
                        && instance.itemRef.equals(group.itemRef)) {
                        if (stats != null && group.appliedOnceDone) {
                            reverseKind(group, stats);
                        }
                        list.remove(j);
                    }
                }
            }
        }
    }

    /**
     * OpenMW activespells.cpp:667-670 @ f4bec41: removes every group
     * cast by one actor, reversing landed writes. Returns the count.
     */
    public static int purgeByCaster(List<EffectInstance> list, String casterRef, ActorStats stats) {
        if (list == null) {
            return 0;
        }
        String caster = casterRef == null ? "" : casterRef.toLowerCase(Locale.ROOT);
        int removed = 0;
        for (int i = list.size() - 1; i >= 0; i--) {
            EffectInstance instance = list.get(i);
            if (instance != null && caster.equals(instance.casterRef)) {
                if (stats != null && instance.appliedOnceDone) {
                    reverseKind(instance, stats);
                }
                list.remove(i);
                removed++;
            }
        }
        return removed;
    }

    /**
     * OpenMW activespells.cpp:644-647 @ f4bec41: removes every group
     * from one source spell, reversing landed writes. Returns the count.
     */
    public static int removeEffectsBySourceSpellId(List<EffectInstance> list, String sourceId, ActorStats stats) {
        if (list == null) {
            return 0;
        }
        String source = sourceId == null ? "" : sourceId.toLowerCase(Locale.ROOT);
        int removed = 0;
        for (int i = list.size() - 1; i >= 0; i--) {
            EffectInstance instance = list.get(i);
            if (instance != null && source.equals(instance.sourceId)) {
                if (stats != null && instance.appliedOnceDone) {
                    reverseKind(instance, stats);
                }
                list.remove(i);
                removed++;
            }
        }
        return removed;
    }

    /**
     * OpenMW activespells.cpp:654-665 @ f4bec41: removes landed
     * instances of one effect kind, optionally narrowed to one
     * skill or attribute (-1 matches either). Unlanded applied-once
     * instances stay, mirroring the Flag_Applied predicate. Returns
     * the count.
     */
    public static int purgeEffect(List<EffectInstance> list, int effectId, int skill, int attribute,
                                  ActorStats stats) {
        if (list == null) {
            return 0;
        }
        int removed = 0;
        for (int i = list.size() - 1; i >= 0; i--) {
            EffectInstance instance = list.get(i);
            if (instance == null || instance.effectId != effectId) {
                continue;
            }
            if ((instance.flags & MagicRules.FLAG_APPLIED_ONCE) != 0 && !instance.appliedOnceDone) {
                continue;
            }
            if (skill >= 0 && instance.skill != skill) {
                continue;
            }
            if (attribute >= 0 && instance.attribute != attribute) {
                continue;
            }
            if (stats != null && instance.appliedOnceDone) {
                reverseKind(instance, stats);
            }
            list.remove(i);
            removed++;
        }
        return removed;
    }

    /**
     * OpenMW activespells.cpp:312-349 and 442-470 @ f4bec41: constant
     * effects of worn items, keyed by physical unit. Groups whose
     * unit is no longer worn are removed with reversal; worn units
     * not yet represented land their self-range lines permanently
     * (upstream mDuration -1, activespells.cpp:69-70). Two worn
     * copies of one record are two units and land two groups.
     * {@code grants} comes from
     * {@link WornConstantEffects#desired}.
     */
    public static void refreshEquipmentUnits(List<EffectInstance> list, ActorStats stats, String selfRef,
                                             List<WornConstantEffects.Grant> grants,
                                             EsmMagicEffect[] mgefs, java.util.Random rng) {
        if (list == null || grants == null) {
            return;
        }
        java.util.Set<String> desiredKeys = new java.util.HashSet<>();
        for (WornConstantEffects.Grant grant : grants) {
            if (grant != null) {
                desiredKeys.add(grant.unitKey);
            }
        }
        for (int i = list.size() - 1; i >= 0; i--) {
            EffectInstance instance = list.get(i);
            if (instance != null && instance.equipment && !desiredKeys.contains(instance.itemRef)) {
                if (stats != null && instance.appliedOnceDone) {
                    reverseKind(instance, stats);
                }
                list.remove(i);
            }
        }
        for (WornConstantEffects.Grant grant : grants) {
            if (grant == null || grant.unitKey.isEmpty()) {
                continue;
            }
            boolean active = false;
            for (EffectInstance instance : list) {
                if (instance != null && instance.equipment && grant.unitKey.equals(instance.itemRef)) {
                    active = true;
                    break;
                }
            }
            if (!active) {
                Ctx ctx = new Ctx(selfRef, grant.unitKey, false);
                ctx.equipment = true;
                applySelfLines(list, grant.lines, mgefs, grant.recordId, ctx, rng);
            }
        }
    }

    /**
     * Record-keyed form of {@link #refreshEquipmentUnits}: the unit
     * key and the source are both the lowercase item id, so two worn
     * copies of one record share one group. Kept for callers that
     * still build the worn map by record id.
     */
    public static void refreshEquipment(List<EffectInstance> list, ActorStats stats, String selfRef,
                                        Map<String, List<EsmEffect>> wornConstantByItem,
                                        EsmMagicEffect[] mgefs, java.util.Random rng) {
        if (list == null || wornConstantByItem == null) {
            return;
        }
        List<WornConstantEffects.Grant> grants = new ArrayList<>();
        for (Map.Entry<String, List<EsmEffect>> entry : wornConstantByItem.entrySet()) {
            String itemId = entry.getKey() == null ? "" : entry.getKey().toLowerCase(Locale.ROOT);
            grants.add(new WornConstantEffects.Grant(itemId, itemId, entry.getValue()));
        }
        refreshEquipmentUnits(list, stats, selfRef, grants, mgefs, rng);
    }

    /**
     * OpenMW activespells.cpp:245-262 and 298-310 @ f4bec41: grants
     * from the spell store. Live groups whose spell became a plain
     * spell or power are removed with reversal; known ability,
     * blight, disease, and curse spells not yet active land their
     * self-range lines ignoring resistances.
     */
    public static void refreshSpellStore(List<EffectInstance> list, ActorStats stats, String selfRef,
                                         Map<String, EsmSpell> knownSpells,
                                         EsmMagicEffect[] mgefs, java.util.Random rng) {
        if (list == null || knownSpells == null) {
            return;
        }
        for (int i = list.size() - 1; i >= 0; i--) {
            EffectInstance instance = list.get(i);
            if (instance != null && instance.spellStore) {
                EsmSpell spell = knownSpells.get(instance.sourceId);
                if (spell != null && (spell.type == EsmSpell.TYPE_SPELL || spell.type == EsmSpell.TYPE_POWER)) {
                    if (stats != null && instance.appliedOnceDone) {
                        reverseKind(instance, stats);
                    }
                    list.remove(i);
                }
            }
        }
        for (EsmSpell spell : knownSpells.values()) {
            if (spell == null || spell.type == EsmSpell.TYPE_SPELL || spell.type == EsmSpell.TYPE_POWER) {
                continue;
            }
            String spellId = spell.id == null ? "" : spell.id.toLowerCase(Locale.ROOT);
            boolean active = false;
            for (EffectInstance instance : list) {
                if (instance != null && spellId.equals(instance.sourceId)) {
                    active = true;
                    break;
                }
            }
            if (!active) {
                Ctx ctx = new Ctx(selfRef, "", false);
                ctx.spellStore = true;
                ctx.ignoreResistances = true;
                applySelfLines(list, spell.effects, mgefs, spellId, ctx, rng);
            }
        }
    }

    /**
     * Lands the self-range lines of a constant grant, rolling
     * magnitudes from {@code rng} when present. Grants are
     * permanent while live (upstream mDuration -1).
     */
    private static void applySelfLines(List<EffectInstance> list, List<EsmEffect> lines,
                                       EsmMagicEffect[] mgefs, String sourceId, Ctx ctx,
                                       java.util.Random rng) {
        if (lines == null) {
            return;
        }
        List<EsmEffect> self = new ArrayList<>();
        for (EsmEffect line : lines) {
            if (line != null && line.range == 0) {
                self.add(line);
            }
        }
        if (self.isEmpty()) {
            return;
        }
        int[] magnitudeRolls = new int[self.size()];
        float[] resistRolls = new float[self.size()];
        for (int i = 0; i < self.size(); i++) {
            EsmEffect line = self.get(i);
            int span = Math.max(0, line.magnMax - line.magnMin);
            magnitudeRolls[i] = rng == null || span == 0 ? 0 : rng.nextInt(span + 1);
            resistRolls[i] = rng == null ? 0f : rng.nextFloat() * 100f;
        }
        ctx.permanent = true;
        applyLinesEx(list, self, mgefs, sourceId, null, null, magnitudeRolls, resistRolls, ctx);
    }

    /**
     * Drops every instance, reversing landed pool writes first. Used when
     * a whole list goes away at once (respawn, cell change) instead of
     * expiring one by one.
     */
    public static void clear(List<EffectInstance> list, ActorStats stats) {
        if (list == null) {
            return;
        }
        if (stats != null) {
            for (EffectInstance instance : list) {
                if (instance != null && instance.appliedOnceDone) {
                    reverseKind(instance, stats);
                }
            }
        }
        list.clear();
    }

    /**
     * Removes every temporary instance, reversing landed pool writes
     * first (mechanicsmanagerimp.cpp:1973-1975 setWerewolf purge of
     * Flag_Temporary @ f4bec41). Permanent entries (abilities, cast
     * spells, equipment) stay.
     */
    public static void purgeTemporary(List<EffectInstance> list, ActorStats stats) {
        if (list == null) {
            return;
        }
        java.util.Iterator<EffectInstance> it = list.iterator();
        while (it.hasNext()) {
            EffectInstance instance = it.next();
            if (instance != null && instance.temporary) {
                if (stats != null && instance.appliedOnceDone) {
                    reverseKind(instance, stats);
                }
                it.remove();
            }
        }
    }

    /**
     * Undoes a landed instance's pool writes once at expiry, per
     * removeMagicEffect (spelleffects.cpp:1145-1197 @ f4bec41). Damage
     * and restore kinds are permanent or instant and never reverse.
     * Absorb reverses the target side only.
     */
    private static void reverseKind(EffectInstance instance, ActorStats stats) {
        reverseKind(instance, stats, null);
    }

    // A null vitals skips the dynamic-pool reversals (purge helpers carry
    // no vitals); the attribute and skill pools reverse either way.
    private static void reverseKind(EffectInstance instance, ActorStats stats, ActorVitals vitals) {
        float roll = instance.lastRolled;
        switch (instance.effectId) {
            case MagicRules.EFFECT_DRAIN_ATTRIBUTE -> {
                if (stats != null) {
                    restoreAttribute(instance, stats, roll);
                }
            }
            case MagicRules.EFFECT_ABSORB_ATTRIBUTE -> {
                // spelleffects.cpp:1183-1189 @ f4bec41: target restores,
                // caster loses the fortify again.
                if (stats != null) {
                    restoreAttribute(instance, stats, roll);
                }
                if (instance.casterStats != null) {
                    fortifyAttribute(instance, instance.casterStats, -roll);
                }
            }
            case MagicRules.EFFECT_FORTIFY_ATTRIBUTE -> {
                if (stats != null) {
                    if (instance.spellStore || instance.equipment) {
                        AttributeValue pool = attributePool(stats, instance.attribute);
                        if (pool != null) {
                            pool.setBase(pool.getBase() - roll);
                        }
                    } else {
                        fortifyAttribute(instance, stats, -roll);
                    }
                }
            }
            case MagicRules.EFFECT_DRAIN_SKILL -> {
                if (stats != null && stats.npcKind) {
                    restoreSkill(instance, stats, roll);
                }
            }
            case MagicRules.EFFECT_ABSORB_SKILL -> {
                // spelleffects.cpp:1190-1197 @ f4bec41.
                if (stats != null && stats.npcKind) {
                    restoreSkill(instance, stats, roll);
                }
                if (instance.casterStats != null && instance.casterStats.npcKind) {
                    fortifySkill(instance, instance.casterStats, -roll);
                }
            }
            case MagicRules.EFFECT_FORTIFY_SKILL -> {
                if (stats != null && stats.npcKind) {
                    if (instance.spellStore || instance.equipment) {
                        SkillValue pool = skillPool(stats, instance.skill);
                        if (pool != null) {
                            pool.setBase(pool.getBase() - roll);
                        }
                    } else {
                        fortifySkill(instance, stats, -roll);
                    }
                }
            }
            // spelleffects.cpp:1118-1144 @ f4bec41: drains add the roll
            // back; base fortifies reverse through modDynamicStat, while
            // temporary fortifies reverse via the bonus recompute.
            case MagicRules.EFFECT_DRAIN_HEALTH -> {
                if (vitals != null) {
                    adjustDynamicStat(vitals, 0, roll, false);
                }
            }
            case MagicRules.EFFECT_DRAIN_MAGICKA -> {
                if (vitals != null) {
                    adjustDynamicStat(vitals, 1, roll, false);
                }
            }
            case MagicRules.EFFECT_DRAIN_FATIGUE -> {
                if (vitals != null) {
                    adjustDynamicStat(vitals, 2, roll, false);
                }
            }
            case MagicRules.EFFECT_FORTIFY_HEALTH -> {
                if (vitals != null && affectsBaseValues(instance)) {
                    modDynamicStat(vitals, 0, -roll);
                }
            }
            case MagicRules.EFFECT_FORTIFY_MAGICKA -> {
                if (vitals != null && affectsBaseValues(instance)) {
                    modDynamicStat(vitals, 1, -roll);
                }
            }
            case MagicRules.EFFECT_FORTIFY_FATIGUE -> {
                if (vitals != null && affectsBaseValues(instance)) {
                    modDynamicStat(vitals, 2, -roll);
                }
            }
            case MagicRules.EFFECT_ABSORB_HEALTH -> {
                if (vitals != null) {
                    adjustDynamicStat(vitals, 0, roll, false);
                }
                if (instance.casterVitals != null) {
                    adjustDynamicStat(instance.casterVitals, 0, -roll, false);
                }
            }
            case MagicRules.EFFECT_ABSORB_MAGICKA -> {
                if (vitals != null) {
                    adjustDynamicStat(vitals, 1, roll, false);
                }
                if (instance.casterVitals != null) {
                    adjustDynamicStat(instance.casterVitals, 1, -roll, false);
                }
            }
            case MagicRules.EFFECT_ABSORB_FATIGUE -> {
                if (vitals != null) {
                    adjustDynamicStat(vitals, 2, roll, false);
                }
                if (instance.casterVitals != null) {
                    adjustDynamicStat(instance.casterVitals, 2, -roll, false);
                }
            }
            default -> {
            }
        }
    }

    /** Flag_AffectsBaseValues (spelleffects.cpp:702 @ f4bec41): spell-store or equipment source. */
    private static boolean affectsBaseValues(EffectInstance instance) {
        return instance.spellStore || instance.equipment;
    }

    // OpenMW spelleffects.cpp:77-85 @ f4bec41 (modDynamicStat): the base
    // floors at zero, then the current moves by the same amount under
    // the default setCurrent clamps (stat.cpp:69-91 @ f4bec41).
    private static void modDynamicStat(ActorVitals vitals, int index, float amount) {
        switch (index) {
            case 0 -> {
                vitals.baseHealth = Math.max(0f, vitals.baseHealth + amount);
                vitals.health = clampCurrent(vitals.health, amount, vitals.maxHealth());
            }
            case 1 -> {
                vitals.baseMagicka = Math.max(0f, vitals.baseMagicka + amount);
                vitals.magicka = clampCurrent(vitals.magicka, amount, vitals.maxMagicka());
            }
            default -> {
                vitals.baseFatigue = Math.max(0f, vitals.baseFatigue + amount);
                vitals.fatigue = clampCurrent(vitals.fatigue, amount, vitals.maxFatigue());
            }
        }
    }

    // OpenMW spelleffects.cpp:68-75 @ f4bec41 (adjustDynamicStat) with
    // allowIncreaseAboveModified false: increases clamp at the modified
    // maximum, decreases at zero unless allowed below.
    private static void adjustDynamicStat(ActorVitals vitals, int index, float amount, boolean allowDecreaseBelowZero) {
        switch (index) {
            case 0 -> vitals.health = clampCurrent(vitals.health, amount, vitals.maxHealth(), allowDecreaseBelowZero);
            case 1 -> vitals.magicka = clampCurrent(vitals.magicka, amount, vitals.maxMagicka(), allowDecreaseBelowZero);
            default -> vitals.fatigue = clampCurrent(vitals.fatigue, amount, vitals.maxFatigue(), allowDecreaseBelowZero);
        }
    }

    private static float clampCurrent(float current, float amount, float maximum) {
        return clampCurrent(current, amount, maximum, false);
    }

    private static float clampCurrent(float current, float amount, float maximum, boolean allowDecreaseBelowZero) {
        float value = current + amount;
        if (amount > 0f) {
            // stat.cpp:76-77 @ f4bec41: already above the maximum stays put.
            return current > maximum ? current : Math.min(value, maximum);
        }
        return allowDecreaseBelowZero ? value : Math.max(0f, value);
    }

    // OpenMW spelleffects.cpp:87-96 @ f4bec41: Damage Attribute caps at the modified value.
    private static void damageAttribute(EffectInstance instance, ActorStats stats, float amount) {
        AttributeValue pool = attributePool(stats, instance.attribute);
        if (pool != null) {
            pool.damage(Math.min(pool.getModified(), amount));
        }
    }

    // OpenMW spelleffects.cpp:98-105 @ f4bec41
    private static void restoreAttribute(EffectInstance instance, ActorStats stats, float amount) {
        AttributeValue pool = attributePool(stats, instance.attribute);
        if (pool != null) {
            pool.restore(amount);
        }
    }

    // OpenMW spelleffects.cpp:107-114 @ f4bec41
    private static void fortifyAttribute(EffectInstance instance, ActorStats stats, float amount) {
        AttributeValue pool = attributePool(stats, instance.attribute);
        if (pool != null) {
            pool.setModifier(pool.getModifier() + amount);
        }
    }

    // OpenMW spelleffects.cpp:116-123 @ f4bec41: Damage Skill caps at the modified value.
    private static void damageSkill(EffectInstance instance, ActorStats stats, float amount) {
        SkillValue pool = skillPool(stats, instance.skill);
        if (pool != null) {
            pool.damage(Math.min(pool.getModified(), amount));
        }
    }

    // OpenMW spelleffects.cpp:125-130 @ f4bec41
    private static void restoreSkill(EffectInstance instance, ActorStats stats, float amount) {
        SkillValue pool = skillPool(stats, instance.skill);
        if (pool != null) {
            pool.restore(amount);
        }
    }

    // OpenMW spelleffects.cpp:132-137 @ f4bec41
    private static void fortifySkill(EffectInstance instance, ActorStats stats, float amount) {
        SkillValue pool = skillPool(stats, instance.skill);
        if (pool != null) {
            pool.setModifier(pool.getModifier() + amount);
        }
    }

    private static AttributeValue attributePool(ActorStats stats, int index) {
        return stats != null && index >= 0 && index < stats.attributes.length ? stats.attributes[index] : null;
    }

    private static SkillValue skillPool(ActorStats stats, int index) {
        return stats != null && index >= 0 && index < stats.skills.length ? stats.skills[index] : null;
    }

    /** Fortify pool bonuses are the live kind sums, never a stored delta. */
    private static void recomputeBonuses(List<EffectInstance> list, ActorVitals vitals) {
        if (vitals == null) {
            return;
        }
        vitals.bonusHealth = sumKind(list, MagicRules.EFFECT_FORTIFY_HEALTH);
        vitals.bonusMagicka = sumKind(list, MagicRules.EFFECT_FORTIFY_MAGICKA);
        vitals.bonusFatigue = sumKind(list, MagicRules.EFFECT_FORTIFY_FATIGUE);
        vitals.clampPools();
    }

    private static float sumKind(List<EffectInstance> list, int effectId) {
        float sum = 0f;
        for (int i = 0; i < list.size(); i++) {
            EffectInstance instance = list.get(i);
            // Base-value fortifies edit the base pool directly (applyKind);
            // counting them here too would double them.
            if (instance != null && instance.effectId == effectId && !affectsBaseValues(instance)) {
                sum += instance.lastRolled;
            }
        }
        return sum;
    }

    /** Sum of rolled magnitudes over entries matching kind, skill, and attribute. */
    public static float aggregate(List<EffectInstance> list, int effectId, int skill, int attribute) {
        if (list == null) {
            return 0f;
        }
        float sum = 0f;
        for (EffectInstance instance : list) {
            if (instance != null
                && instance.effectId == effectId
                && instance.skill == skill
                && instance.attribute == attribute) {
                sum += instance.lastRolled;
            }
        }
        return sum;
    }

    /**
     * False only when the spell has at least one line, every line's
     * effect row carries the non-recastable flag, and an instance
     * from this spell is already live.
     */
    public static boolean canRecast(List<EffectInstance> list, EsmSpell spell, EsmMagicEffect[] mgefs) {
        if (spell == null || spell.effects.isEmpty() || list == null) {
            return true;
        }
        for (EsmEffect line : spell.effects) {
            EsmMagicEffect mgef = MagicRules.mgefAt(mgefs, line.effectId);
            if (mgef == null || (mgef.flags & MagicRules.FLAG_NON_RECASTABLE) == 0) {
                return true;
            }
        }
        String source = spell.id == null ? "" : spell.id.toLowerCase(Locale.ROOT);
        for (EffectInstance instance : list) {
            if (instance != null && source.equals(instance.sourceId)) {
                return false;
            }
        }
        return true;
    }
}
